package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.InfoLiveItem
import com.example.data.model.SystemTelemetry
import com.example.data.remote.DrxGeminiClient
import com.example.data.remote.DrxUpdateImagePromptBuilder
import com.example.data.remote.FirebaseDrxGeminiClient
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "DrxAiViewModel"

enum class DrxBotRole {
  USER,
  MODEL,
}

data class DrxBotMessage(
  val id: String,
  val role: DrxBotRole,
  val text: String,
  val timestampMs: Long = System.currentTimeMillis(),
  val modelUsed: String? = null,
)

sealed interface DrxBotGenerationState {
  data object Idle : DrxBotGenerationState
  data object Loading : DrxBotGenerationState
  data class Streaming(val partialText: String) : DrxBotGenerationState
  data class Success(val lastReply: String, val modelUsed: String) : DrxBotGenerationState
  data class Error(val message: String) : DrxBotGenerationState
}

data class DrxBotUiState(
  val messages: List<DrxBotMessage> = emptyList(),
  val generationState: DrxBotGenerationState = DrxBotGenerationState.Idle,
  val attachLiveTelemetry: Boolean = true,
  val lastFailedPrompt: String? = null,
  val lastTelemetryContext: String? = null,
)

sealed interface LiveInfoImageState {
  data object Idle : LiveInfoImageState
  data object Loading : LiveInfoImageState
  data class Ready(val filePath: String, val generatedAtMs: Long) : LiveInfoImageState
  data class Error(val message: String) : LiveInfoImageState
}

class DrxAiViewModel @JvmOverloads constructor(
  application: Application,
  private val geminiClient: DrxGeminiClient = FirebaseDrxGeminiClient(),
) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val aiImageDir = File(appContext.filesDir, "drx_live_info_ai_images")

  private val _drxBotState = MutableStateFlow(DrxBotUiState())
  val drxBotState: StateFlow<DrxBotUiState> = _drxBotState.asStateFlow()

  private val _liveInfoImages = MutableStateFlow<Map<String, LiveInfoImageState>>(emptyMap())
  val liveInfoImages: StateFlow<Map<String, LiveInfoImageState>> = _liveInfoImages.asStateFlow()

  private var chatJob: Job? = null
  private val imageGenMutex = Mutex()
  private val inFlightOrAttemptedKeys = LinkedHashSet<String>()

  fun setAttachLiveTelemetry(enabled: Boolean) {
    _drxBotState.update { it.copy(attachLiveTelemetry = enabled) }
  }

  fun clearChat() {
    chatJob?.cancel()
    _drxBotState.update {
      DrxBotUiState(attachLiveTelemetry = it.attachLiveTelemetry)
    }
  }

  fun dismissChatError() {
    _drxBotState.update { state ->
      if (state.generationState is DrxBotGenerationState.Error) {
        state.copy(generationState = DrxBotGenerationState.Idle)
      } else {
        state
      }
    }
  }

  fun formatTelemetryContext(telemetry: SystemTelemetry?): String? {
    telemetry ?: return null
    val freeRamMb = telemetry.memoryInfo.availBytes / (1024L * 1024L)
    val totalRamMb = telemetry.memoryInfo.totalBytes / (1024L * 1024L)
    return String.format(
      Locale.US,
      "UI FPS: %.0f | Refresh Rate: %.0f Hz | RAM Free: %d/%d MB (%.0f%% used) | Battery: %d%% | Temp: %.1f°C | Network: %s (%s)",
      telemetry.uiFps,
      telemetry.displayInfo.refreshRateHz,
      freeRamMb,
      totalRamMb,
      telemetry.memoryInfo.usedPercent,
      telemetry.batteryInfo.levelPercent,
      telemetry.batteryInfo.temperatureC,
      if (telemetry.networkSnapshot.isConnected) telemetry.networkSnapshot.transportType else "Offline",
      telemetry.networkSnapshot.networkSubType,
    )
  }

  fun sendMessage(
    rawPrompt: String,
    telemetry: SystemTelemetry? = null,
  ) {
    val prompt = rawPrompt.trim()
    if (prompt.isBlank()) return
    val currentGen = _drxBotState.value.generationState
    if (currentGen is DrxBotGenerationState.Loading || currentGen is DrxBotGenerationState.Streaming) {
      return
    }

    val historyPairs =
      _drxBotState.value.messages.map { msg ->
        val roleStr = if (msg.role == DrxBotRole.USER) "user" else "model"
        roleStr to msg.text
      }
    val telemetrySummary =
      if (_drxBotState.value.attachLiveTelemetry) formatTelemetryContext(telemetry) else null

    val userMsg =
      DrxBotMessage(
        id = "u_${System.currentTimeMillis()}_${historyPairs.size}",
        role = DrxBotRole.USER,
        text = prompt,
      )

    _drxBotState.update { state ->
      state.copy(
        messages = state.messages + userMsg,
        generationState = DrxBotGenerationState.Loading,
        lastFailedPrompt = null,
        lastTelemetryContext = telemetrySummary,
      )
    }

    launchChatTurn(
      historyPairs = historyPairs,
      prompt = prompt,
      telemetrySummary = telemetrySummary,
    )
  }

  fun retryLastMessage() {
    val stateNow = _drxBotState.value
    val prompt = stateNow.lastFailedPrompt ?: return
    val lastMsg = stateNow.messages.lastOrNull()
    val priorMessages =
      if (lastMsg?.role == DrxBotRole.USER && lastMsg.text == prompt) {
        stateNow.messages.dropLast(1)
      } else {
        stateNow.messages
      }
    val historyPairs =
      priorMessages.map { msg ->
        (if (msg.role == DrxBotRole.USER) "user" else "model") to msg.text
      }
    val userMsg =
      if (lastMsg?.role == DrxBotRole.USER && lastMsg.text == prompt) {
        lastMsg
      } else {
        DrxBotMessage(
          id = "u_${System.currentTimeMillis()}_${historyPairs.size}",
          role = DrxBotRole.USER,
          text = prompt,
        )
      }

    _drxBotState.update { state ->
      state.copy(
        messages = priorMessages + userMsg,
        generationState = DrxBotGenerationState.Loading,
        lastFailedPrompt = null,
      )
    }

    launchChatTurn(
      historyPairs = historyPairs,
      prompt = prompt,
      telemetrySummary = stateNow.lastTelemetryContext,
    )
  }

  private fun launchChatTurn(
    historyPairs: List<Pair<String, String>>,
    prompt: String,
    telemetrySummary: String?,
  ) {
    chatJob?.cancel()
    chatJob =
      viewModelScope.launch {
        try {
          val result =
            geminiClient.streamChatTurn(
              history = historyPairs,
              userMessage = prompt,
              telemetryContext = telemetrySummary,
            ) { partial ->
              _drxBotState.update { state ->
                state.copy(generationState = DrxBotGenerationState.Streaming(partial))
              }
            }

          val botMsg =
            DrxBotMessage(
              id = "m_${System.currentTimeMillis()}_${historyPairs.size + 1}",
              role = DrxBotRole.MODEL,
              text = result.text,
              modelUsed = result.modelUsed,
            )
          _drxBotState.update { state ->
            state.copy(
              messages = state.messages + botMsg,
              generationState = DrxBotGenerationState.Success(result.text, result.modelUsed),
              lastFailedPrompt = null,
            )
          }
        } catch (e: TimeoutCancellationException) {
          Log.e(TAG, "DRXBOT timed out after fallback attempt", e)
          _drxBotState.update { state ->
            state.copy(
              generationState = DrxBotGenerationState.Error("DRXBOT request timed out. Please try again."),
              lastFailedPrompt = prompt,
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: QuotaExceededException) {
          Log.e(TAG, "DRXBOT quota exceeded", e)
          _drxBotState.update { state ->
            state.copy(
              generationState =
                DrxBotGenerationState.Error(
                  e.localizedMessage ?: "Rate limit exceeded. Please try again shortly."
                ),
              lastFailedPrompt = prompt,
            )
          }
        } catch (e: Exception) {
          Log.e(TAG, "DRXBOT generation failed", e)
          _drxBotState.update { state ->
            state.copy(
              generationState =
                DrxBotGenerationState.Error(
                  e.localizedMessage ?: "DRXBOT failed to respond."
                ),
              lastFailedPrompt = prompt,
            )
          }
        }
      }
  }

  fun ensureUpdateImagesGenerated(items: List<InfoLiveItem>) {
    val updateItems = items.filter { DrxUpdateImagePromptBuilder.isUpdateFeatureItem(it) }
    if (updateItems.isEmpty()) return

    viewModelScope.launch {
      // First surface any already-cached files synchronously from disk
      val cachedUpdates =
        withContext(Dispatchers.IO) {
          updateItems.mapNotNull { item ->
            val file = File(aiImageDir, DrxUpdateImagePromptBuilder.cacheFileNameForKey(item.key))
            if (file.exists() && file.length() > 0L) {
              item.key to LiveInfoImageState.Ready(file.absolutePath, file.lastModified())
            } else {
              null
            }
          }
        }
      if (cachedUpdates.isNotEmpty()) {
        _liveInfoImages.update { current ->
          val next = current.toMutableMap()
          cachedUpdates.forEach { (key, state) ->
            next[key] = state
            inFlightOrAttemptedKeys.add(key)
          }
          next
        }
      }

      // Queue uncached update items sequentially with bounded concurrency
      updateItems.forEach { item ->
        val existingState = _liveInfoImages.value[item.key]
        val shouldGenerate =
          existingState == null && !inFlightOrAttemptedKeys.contains(item.key)
        if (shouldGenerate) {
          inFlightOrAttemptedKeys.add(item.key)
          generateSingleUpdateImage(item, forceRegenerate = false)
        }
      }
    }
  }

  fun retryOrRegenerateUpdateImage(item: InfoLiveItem, forceRegenerate: Boolean = true) {
    viewModelScope.launch {
      inFlightOrAttemptedKeys.add(item.key)
      generateSingleUpdateImage(item, forceRegenerate = forceRegenerate)
    }
  }

  private suspend fun generateSingleUpdateImage(
    item: InfoLiveItem,
    forceRegenerate: Boolean,
  ) {
    imageGenMutex.withLock {
      val outFile =
        File(aiImageDir, DrxUpdateImagePromptBuilder.cacheFileNameForKey(item.key))
      val hasCached = withContext(Dispatchers.IO) { outFile.exists() && outFile.length() > 0L }
      if (hasCached && !forceRegenerate) {
        _liveInfoImages.update {
          it + (item.key to LiveInfoImageState.Ready(outFile.absolutePath, outFile.lastModified()))
        }
        return@withLock
      }

      _liveInfoImages.update { it + (item.key to LiveInfoImageState.Loading) }
      try {
        val prompt = DrxUpdateImagePromptBuilder.buildPromptForUpdateItem(item)
        val generatedFile = geminiClient.generateFeatureImageToFile(prompt = prompt, outputFile = outFile)
        _liveInfoImages.update {
          it +
            (item.key to
              LiveInfoImageState.Ready(
                filePath = generatedFile.absolutePath,
                generatedAtMs = System.currentTimeMillis(),
              ))
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Image generation timed out for ${item.key}", e)
        _liveInfoImages.update {
          it + (item.key to LiveInfoImageState.Error("Image generation timed out after 60 seconds."))
        }
      } catch (e: RequestTimeoutException) {
        Log.e(TAG, "Image generation request timed out for ${item.key}", e)
        _liveInfoImages.update {
          it + (item.key to LiveInfoImageState.Error(e.localizedMessage ?: "Request timed out."))
        }
      } catch (e: QuotaExceededException) {
        Log.e(TAG, "Image generation quota exceeded for ${item.key}", e)
        _liveInfoImages.update {
          it +
            (item.key to
              LiveInfoImageState.Error(
                e.localizedMessage ?: "Quota exceeded or Firebase Blaze plan required for Gemini image generation."
              ))
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Image generation failed for ${item.key}", e)
        _liveInfoImages.update {
          it +
            (item.key to
              LiveInfoImageState.Error(
                e.localizedMessage ?: "AI image generation failed."
              ))
        }
      }
    }
  }
}
