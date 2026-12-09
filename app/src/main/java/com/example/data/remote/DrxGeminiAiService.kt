package com.example.data.remote

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.InfoLiveItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "DrxGeminiAi"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES =
  listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
  )

data class DrxGeminiChatResult(
  val text: String,
  val modelUsed: String,
)

interface DrxGeminiClient {
  suspend fun streamChatTurn(
    history: List<Pair<String, String>>,
    userMessage: String,
    telemetryContext: String?,
    onPartialText: (String) -> Unit,
  ): DrxGeminiChatResult

  suspend fun generateFeatureImageToFile(
    prompt: String,
    outputFile: File,
  ): File
}

class FirebaseDrxGeminiClient : DrxGeminiClient {

  private val drxBotSystemInstruction: Content by lazy {
    content {
      text(
        """
        You are DRXBOT, the official intelligent gaming assistant inside DRXGameBooster on Android.
        Your identity:
        - Your name is DRXBOT. Always refer to yourself as DRXBOT when asked.
        - You specialize in Android gaming optimization, FPS stability, thermal throttling prevention, network ping/jitter troubleshooting, battery health, and DRXGameBooster tools (FPS Performance Engine, Floating HUD, Thermal Guard, Lag Detective, Update Center, Info Live, Theme Studio).
        Honesty & safety rules:
        - Never claim Android third-party apps can rootless overclock CPUs/GPUs, inject memory into games, edit game/OBB files, or read another game's internal FPS. Explain real Android mechanisms (ADPF PerformanceHintManager, Display.Mode refresh rate, thermal management, DND, cache trim, memory readiness).
        - Respond concisely, clearly, and practically in the same language as the user's message (Indonesian or English).
        - If device telemetry context is provided, reference the real numbers accurately in your advice.
        """.trimIndent()
      )
    }
  }

  private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig =
        generationConfig {
          thinkingConfig = thinkingConfig { thinkingLevel = level }
        },
      systemInstruction = drxBotSystemInstruction,
    )

  private val primaryChatModel: GenerativeModel by lazy {
    // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
    createChatModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
  }

  private val fallbackChatModel: GenerativeModel by lazy {
    createChatModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
  }

  private val imageGenModel: GenerativeModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-nano-banana-2.1",
      generationConfig =
        generationConfig {
          responseModalities = listOf(ResponseModality.IMAGE)
          imageConfig =
            ImageConfig.builder()
              .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
              .setImageSize(ImageSize.SIZE_1K)
              .build()
        },
    )
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private suspend fun <T> runWithFallback(
    block: suspend (GenerativeModel, String) -> T
  ): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryChatModel, "gemini-4-hydrogen") }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model hit transient failure; falling back to gemini-3.5-flash-lite", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackChatModel, "gemini-3.5-flash-lite") }
  }

  override suspend fun streamChatTurn(
    history: List<Pair<String, String>>,
    userMessage: String,
    telemetryContext: String?,
    onPartialText: (String) -> Unit,
  ): DrxGeminiChatResult {
    val sdkHistory =
      history.map { (role, text) ->
        content(role) { text(text) }
      }
    val effectivePrompt =
      if (telemetryContext.isNullOrBlank()) {
        userMessage
      } else {
        "[Live Device Telemetry]\n$telemetryContext\n\n[User Message]\n$userMessage"
      }

    return runWithFallback { model, modelName ->
      val chat = model.startChat(history = sdkHistory)
      val accumulated = StringBuilder()
      chat.sendMessageStream(effectivePrompt).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          accumulated.append(delta)
          onPartialText(accumulated.toString())
        }
      }
      val reply = accumulated.toString().trim()
      if (reply.isBlank()) {
        throw IllegalStateException("DRXBOT received an empty response from Gemini.")
      }
      DrxGeminiChatResult(text = reply, modelUsed = modelName)
    }
  }

  override suspend fun generateFeatureImageToFile(
    prompt: String,
    outputFile: File,
  ): File {
    val bitmap: Bitmap =
      withTimeout(IMAGE_TIMEOUT_MS) {
        val response = imageGenModel.generateContent(prompt)
        val imagePart =
          response.candidates
            .firstOrNull()
            ?.content
            ?.parts
            ?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        imagePart?.image
          ?: throw IllegalStateException("Gemini image model did not return an image.")
      }

    return withContext(Dispatchers.IO) {
      outputFile.parentFile?.mkdirs()
      val tempFile = File(outputFile.parentFile, "${outputFile.name}.tmp")
      FileOutputStream(tempFile).use { out ->
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)) {
          throw IllegalStateException("Failed to encode generated feature image.")
        }
      }
      if (outputFile.exists()) {
        outputFile.delete()
      }
      if (!tempFile.renameTo(outputFile)) {
        tempFile.copyTo(outputFile, overwrite = true)
        tempFile.delete()
      }
      outputFile
    }
  }
}

object DrxUpdateImagePromptBuilder {
  fun isUpdateFeatureItem(item: InfoLiveItem): Boolean {
    return item.key.startsWith("changelog_") ||
      item.key.startsWith("remote_") ||
      item.key.startsWith("news_") ||
      item.filterCategory == com.example.data.model.InfoLiveFilter.UPDATE_LOG ||
      item.filterCategory == com.example.data.model.InfoLiveFilter.LATEST_UPDATES ||
      item.secondaryCategories.contains(com.example.data.model.InfoLiveFilter.LATEST_UPDATES)
  }

  fun cacheFileNameForKey(key: String): String {
    val sanitized = key.replace(Regex("[^A-Za-z0-9._-]"), "_")
    return "ai_feature_$sanitized.png"
  }

  fun buildPromptForUpdateItem(item: InfoLiveItem): String {
    val highlights =
      (listOf(item.summary) + item.bullets.take(3))
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .joinToString("; ")
        .take(420)

    return """
      Create a crisp, futuristic mobile gaming hardware and software feature illustration for DRXGameBooster update "${item.title}".
      Highlight visually: $highlights.
      Style: high-contrast dark obsidian cyber aesthetic with electric cyan (#00E5FF) and cobalt blue glowing accents, holographic HUD dials, microchip telemetry lines, and sleek esports energy.
      Important composition rules: single unified artwork, vibrant photorealistic 3D-cyber render, no cluttered text banners, no watermarks, no random letters or words.
    """.trimIndent()
  }
}
