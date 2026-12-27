package com.example.ui.viewmodel

import android.app.Application
import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AiChatMessageEntity
import com.example.data.db.AiGeneratedImageEntity
import com.example.data.db.DrxDatabase
import com.example.data.db.DrxRepository
import com.example.data.model.AiStudioAspectRatio
import com.example.data.model.AiStudioResolution
import com.example.data.model.AiStudioStyle
import com.example.data.model.InfoLiveItem
import com.example.data.model.SystemTelemetry
import com.example.data.prefs.DrxPreferences
import com.example.data.remote.DrxControlRemoteRepository
import com.example.data.remote.DrxGeminiClient
import com.example.data.remote.DrxUpdateImagePromptBuilder
import com.example.data.remote.FirebaseDrxGeminiClient
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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

data class DrxBotConversationSummary(
  val id: String,
  val title: String,
  val preview: String,
  val messageCount: Int,
  val updatedAtMs: Long,
)

sealed interface DrxBotGenerationState {
  data object Idle : DrxBotGenerationState
  data object Loading : DrxBotGenerationState
  data class Streaming(val partialText: String) : DrxBotGenerationState
  data class Success(val lastReply: String, val modelUsed: String) : DrxBotGenerationState
  data class Error(val message: String) : DrxBotGenerationState
}

data class DrxBotUiState(
  val activeConversationId: String = "conv_${System.currentTimeMillis()}",
  val conversations: List<DrxBotConversationSummary> = emptyList(),
  val messages: List<DrxBotMessage> = emptyList(),
  val generationState: DrxBotGenerationState = DrxBotGenerationState.Idle,
  val attachLiveTelemetry: Boolean = true,
  val lastFailedPrompt: String? = null,
  val lastTelemetryContext: String? = null,
  val promptUsageCount: Int = 0,
)

sealed interface LiveInfoImageState {
  data object Idle : LiveInfoImageState
  data object Loading : LiveInfoImageState
  data class Ready(val filePath: String, val generatedAtMs: Long) : LiveInfoImageState
  data class Error(val message: String) : LiveInfoImageState
}

sealed interface AiStudioGenerationState {
  data object Idle : AiStudioGenerationState
  data class Loading(
    val prompt: String,
    val aspectRatio: AiStudioAspectRatio,
    val resolution: AiStudioResolution,
  ) : AiStudioGenerationState
  data class Success(val image: AiGeneratedImageEntity) : AiStudioGenerationState
  data class Error(val message: String) : AiStudioGenerationState
}

data class DrxAiStudioUiState(
  val prompt: String = "",
  val selectedStyle: AiStudioStyle = AiStudioStyle.GAMING_ARTWORK,
  val aspectRatio: AiStudioAspectRatio = AiStudioAspectRatio.SQUARE_1_1,
  val resolution: AiStudioResolution = AiStudioResolution.RES_1K,
  val referenceBitmap: Bitmap? = null,
  val generationState: AiStudioGenerationState = AiStudioGenerationState.Idle,
  val gallery: List<AiGeneratedImageEntity> = emptyList(),
  val selectedPreview: AiGeneratedImageEntity? = null,
  val statusMessage: String? = null,
  val promptUsageCount: Int = 0,
)

class DrxAiViewModel @JvmOverloads constructor(
  application: Application,
  private val geminiClient: DrxGeminiClient = FirebaseDrxGeminiClient(),
  private val repository: DrxRepository = DrxRepository(DrxDatabase.getInstance(application)),
  private val prefsStore: DrxPreferences = DrxPreferences(application),
) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val aiImageDir = File(appContext.filesDir, "drx_live_info_ai_images")
  private val aiStudioDir = File(appContext.filesDir, "drx_ai_studio_images")

  private val _drxBotState = MutableStateFlow(DrxBotUiState())
  val drxBotState: StateFlow<DrxBotUiState> = _drxBotState.asStateFlow()

  private val _liveInfoImages = MutableStateFlow<Map<String, LiveInfoImageState>>(emptyMap())
  val liveInfoImages: StateFlow<Map<String, LiveInfoImageState>> = _liveInfoImages.asStateFlow()

  private val _aiStudioState = MutableStateFlow(DrxAiStudioUiState())
  val aiStudioState: StateFlow<DrxAiStudioUiState> = _aiStudioState.asStateFlow()

  private var chatJob: Job? = null
  private var studioJob: Job? = null
  private val imageGenMutex = Mutex()
  private val inFlightOrAttemptedKeys = LinkedHashSet<String>()
  private var cachedAllChatEntities: List<AiChatMessageEntity> = emptyList()
  private var hasBoundInitialConversation = false

  init {
    viewModelScope.launch {
      prefsStore.prefsFlow.collect { prefs ->
        _drxBotState.update { it.copy(promptUsageCount = prefs.aiPromptUsageCount) }
        _aiStudioState.update { it.copy(promptUsageCount = prefs.aiPromptUsageCount) }
      }
    }

    viewModelScope.launch {
      repository.aiChatMessages.collect { allEntities ->
        cachedAllChatEntities = allEntities
        val grouped = allEntities.groupBy { it.conversationId }
        val summaries =
          grouped.map { (convId, msgs) ->
            val sorted = msgs.sortedBy { it.createdAtMs }
            val last = sorted.lastOrNull()
            DrxBotConversationSummary(
              id = convId,
              title = sorted.firstOrNull()?.conversationTitle?.ifBlank { "DRXBOT Chat" } ?: "DRXBOT Chat",
              preview = last?.text?.take(72).orEmpty(),
              messageCount = sorted.size,
              updatedAtMs = last?.createdAtMs ?: 0L,
            )
          }.sortedByDescending { it.updatedAtMs }

        _drxBotState.update { current ->
          val shouldAutoBind =
            !hasBoundInitialConversation &&
              current.messages.isEmpty() &&
              current.generationState is DrxBotGenerationState.Idle &&
              summaries.isNotEmpty()
          hasBoundInitialConversation = true
          val targetConvId =
            if (shouldAutoBind) summaries.first().id else current.activeConversationId
          val isActivelyGenerating =
            current.generationState is DrxBotGenerationState.Loading ||
              current.generationState is DrxBotGenerationState.Streaming
          val resolvedMessages =
            if (isActivelyGenerating) {
              current.messages
            } else {
              val dbMessages = grouped[targetConvId]?.sortedBy { it.createdAtMs }.orEmpty()
              if (dbMessages.isNotEmpty()) {
                dbMessages.map { entity ->
                  DrxBotMessage(
                    id = entity.id,
                    role = if (entity.role == "USER") DrxBotRole.USER else DrxBotRole.MODEL,
                    text = entity.text,
                    timestampMs = entity.createdAtMs,
                    modelUsed = entity.modelUsed.ifBlank { null },
                  )
                }
              } else {
                current.messages
              }
            }
          current.copy(
            activeConversationId = targetConvId,
            conversations = summaries,
            messages = resolvedMessages,
          )
        }
      }
    }

    viewModelScope.launch {
      repository.aiGeneratedImages.collect { images ->
        _aiStudioState.update { it.copy(gallery = images) }
      }
    }
  }

  fun setAttachLiveTelemetry(enabled: Boolean) {
    _drxBotState.update { it.copy(attachLiveTelemetry = enabled) }
  }

  fun createNewConversation() {
    hasBoundInitialConversation = true
    chatJob?.cancel()
    val nextId = "conv_${System.currentTimeMillis()}"
    _drxBotState.update {
      DrxBotUiState(
        activeConversationId = nextId,
        conversations = it.conversations,
        messages = emptyList(),
        generationState = DrxBotGenerationState.Idle,
        attachLiveTelemetry = it.attachLiveTelemetry,
        promptUsageCount = it.promptUsageCount,
      )
    }
  }

  fun selectConversation(conversationId: String) {
    hasBoundInitialConversation = true
    chatJob?.cancel()
    val convMessages =
      cachedAllChatEntities
        .filter { it.conversationId == conversationId }
        .sortedBy { it.createdAtMs }
        .map { entity ->
          DrxBotMessage(
            id = entity.id,
            role = if (entity.role == "USER") DrxBotRole.USER else DrxBotRole.MODEL,
            text = entity.text,
            timestampMs = entity.createdAtMs,
            modelUsed = entity.modelUsed.ifBlank { null },
          )
        }
    _drxBotState.update {
      it.copy(
        activeConversationId = conversationId,
        messages = convMessages,
        generationState = DrxBotGenerationState.Idle,
        lastFailedPrompt = null,
      )
    }
  }

  fun deleteConversation(conversationId: String) {
    viewModelScope.launch {
      repository.deleteAiChatConversation(conversationId)
      if (_drxBotState.value.activeConversationId == conversationId) {
        createNewConversation()
      }
    }
  }

  fun clearChat() {
    createNewConversation()
  }

  fun cancelStreaming() {
    val current = _drxBotState.value
    val partial = (current.generationState as? DrxBotGenerationState.Streaming)?.partialText?.trim().orEmpty()
    chatJob?.cancel()
    chatJob = null
    if (partial.isNotBlank()) {
      val convId = current.activeConversationId
      val title = current.messages.firstOrNull { it.role == DrxBotRole.USER }?.text?.take(42) ?: "DRXBOT Chat"
      val partialMsg =
        DrxBotMessage(
          id = "m_${System.currentTimeMillis()}_${current.messages.size}",
          role = DrxBotRole.MODEL,
          text = partial,
          modelUsed = "stopped",
        )
      _drxBotState.update { state ->
        state.copy(
          messages = state.messages + partialMsg,
          generationState = DrxBotGenerationState.Idle,
          lastFailedPrompt = null,
        )
      }
      viewModelScope.launch {
        runCatching {
          repository.upsertAiChatMessage(
            AiChatMessageEntity(
              id = partialMsg.id,
              conversationId = convId,
              conversationTitle = title,
              role = "ASSISTANT",
              text = partialMsg.text,
              modelUsed = "stopped",
              createdAtMs = partialMsg.timestampMs,
            )
          )
        }
      }
    } else {
      _drxBotState.update { state ->
        state.copy(generationState = DrxBotGenerationState.Idle)
      }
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
    hasBoundInitialConversation = true

    val convId = _drxBotState.value.activeConversationId
    val convTitle =
      _drxBotState.value.messages.firstOrNull { it.role == DrxBotRole.USER }?.text?.take(42)
        ?: prompt.take(42)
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

    viewModelScope.launch {
      runCatching {
        repository.upsertAiChatMessage(
          AiChatMessageEntity(
            id = userMsg.id,
            conversationId = convId,
            conversationTitle = convTitle,
            role = "USER",
            text = userMsg.text,
            modelUsed = "",
            createdAtMs = userMsg.timestampMs,
          )
        )
        prefsStore.incrementAiPromptUsage()
      }
    }

    launchChatTurn(
      conversationId = convId,
      conversationTitle = convTitle,
      historyPairs = historyPairs,
      prompt = prompt,
      telemetrySummary = telemetrySummary,
    )
  }

  fun retryLastMessage() {
    val stateNow = _drxBotState.value
    val prompt = stateNow.lastFailedPrompt ?: return
    val convId = stateNow.activeConversationId
    val convTitle =
      stateNow.messages.firstOrNull { it.role == DrxBotRole.USER }?.text?.take(42) ?: prompt.take(42)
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
      conversationId = convId,
      conversationTitle = convTitle,
      historyPairs = historyPairs,
      prompt = prompt,
      telemetrySummary = stateNow.lastTelemetryContext,
    )
  }

  private fun launchChatTurn(
    conversationId: String,
    conversationTitle: String,
    historyPairs: List<Pair<String, String>>,
    prompt: String,
    telemetrySummary: String?,
  ) {
    chatJob?.cancel()
    chatJob =
      viewModelScope.launch {
        try {
          val result =
            try {
              geminiClient.streamChatTurn(
                history = historyPairs,
                userMessage = prompt,
                telemetryContext = telemetrySummary,
              ) { partial ->
                _drxBotState.update { state ->
                  state.copy(generationState = DrxBotGenerationState.Streaming(partial))
                }
              }
            } catch (primaryErr: Exception) {
              if (primaryErr is CancellationException && primaryErr !is TimeoutCancellationException) {
                throw primaryErr
              }
              val backendFallback =
                if (geminiClient is FirebaseDrxGeminiClient) {
                  val currentPrefs = runCatching { prefsStore.prefsFlow.first() }.getOrNull()
                  if (currentPrefs != null && DrxControlRemoteRepository.resolveBaseUrl(currentPrefs).isNotBlank()) {
                    DrxControlRemoteRepository.sendBackendAiChat(
                      prefs = currentPrefs,
                      history = historyPairs,
                      prompt = prompt,
                      telemetryContext = telemetrySummary,
                    ).getOrNull()
                  } else {
                    null
                  }
                } else {
                  null
                }
              if (backendFallback != null) {
                com.example.data.remote.DrxGeminiChatResult(
                  text = backendFallback.text,
                  modelUsed = backendFallback.modelUsed,
                )
              } else {
                throw primaryErr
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
          runCatching {
            repository.upsertAiChatMessage(
              AiChatMessageEntity(
                id = botMsg.id,
                conversationId = conversationId,
                conversationTitle = conversationTitle,
                role = "ASSISTANT",
                text = botMsg.text,
                modelUsed = botMsg.modelUsed.orEmpty(),
                createdAtMs = botMsg.timestampMs,
              )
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

  // ==================== Dedicated AI Image Studio ====================

  fun updateStudioPrompt(prompt: String) {
    _aiStudioState.update { it.copy(prompt = prompt, statusMessage = null) }
  }

  fun selectStudioAspectRatio(aspectRatio: AiStudioAspectRatio) {
    _aiStudioState.update { it.copy(aspectRatio = aspectRatio) }
  }

  fun selectStudioStyle(style: AiStudioStyle) {
    _aiStudioState.update { it.copy(selectedStyle = style) }
  }

  fun selectStudioResolution(resolution: AiStudioResolution, isPremiumActive: Boolean) {
    if (resolution.requiresPremium && !isPremiumActive) {
      _aiStudioState.update {
        it.copy(
          resolution = AiStudioResolution.RES_1K,
          statusMessage = "Resolusi 2K HD hanya tersedia untuk akun DRX Premium.",
        )
      }
      return
    }
    _aiStudioState.update { it.copy(resolution = resolution, statusMessage = null) }
  }

  fun setStudioReferenceBitmap(bitmap: Bitmap?) {
    _aiStudioState.update { it.copy(referenceBitmap = bitmap, statusMessage = null) }
  }

  fun selectStudioPreview(entity: AiGeneratedImageEntity?) {
    _aiStudioState.update { it.copy(selectedPreview = entity) }
  }

  fun clearStudioStatusMessage() {
    _aiStudioState.update { it.copy(statusMessage = null) }
  }

  fun dismissStudioError() {
    _aiStudioState.update { state ->
      if (state.generationState is AiStudioGenerationState.Error) {
        state.copy(generationState = AiStudioGenerationState.Idle)
      } else {
        state
      }
    }
  }

  fun generateStudioImage(isPremiumActive: Boolean) {
    val stateNow = _aiStudioState.value
    val cleanedPrompt = stateNow.prompt.trim()
    if (cleanedPrompt.isBlank()) {
      _aiStudioState.update {
        it.copy(generationState = AiStudioGenerationState.Error("Masukkan deskripsi gambar terlebih dahulu."))
      }
      return
    }
    val effectiveResolution =
      if (stateNow.resolution.requiresPremium && !isPremiumActive) {
        _aiStudioState.update {
          it.copy(
            generationState = AiStudioGenerationState.Error("Resolusi 2K HD memerlukan status DRX Premium aktif."),
            resolution = AiStudioResolution.RES_1K,
          )
        }
        return
      } else {
        stateNow.resolution
      }

    if (stateNow.generationState is AiStudioGenerationState.Loading) return

    studioJob?.cancel()
    studioJob =
      viewModelScope.launch {
        _aiStudioState.update {
          it.copy(
            generationState =
              AiStudioGenerationState.Loading(
                prompt = cleanedPrompt,
                aspectRatio = stateNow.aspectRatio,
                resolution = effectiveResolution,
              ),
            statusMessage = null,
          )
        }
        try {
          val outFile = File(aiStudioDir, "drx_studio_${System.currentTimeMillis()}.png")
          val styledPrompt = "${cleanedPrompt}, ${stateNow.selectedStyle.promptModifier}"
          val result =
            try {
              geminiClient.generateStudioImageToFile(
                prompt = styledPrompt,
                aspectRatio = stateNow.aspectRatio,
                resolution = effectiveResolution,
                outputFile = outFile,
                referenceBitmap = stateNow.referenceBitmap,
              )
            } catch (primaryErr: Exception) {
              if (primaryErr is CancellationException && primaryErr !is TimeoutCancellationException) {
                throw primaryErr
              }
              val backendRes =
                if (geminiClient is FirebaseDrxGeminiClient) {
                  val currentPrefs = runCatching { prefsStore.prefsFlow.first() }.getOrNull()
                  if (currentPrefs != null && DrxControlRemoteRepository.resolveBaseUrl(currentPrefs).isNotBlank()) {
                    DrxControlRemoteRepository.generateBackendAiImage(
                      prefs = currentPrefs,
                      prompt = styledPrompt,
                      aspectRatio = stateNow.aspectRatio,
                      resolution = effectiveResolution,
                      referenceBitmap = stateNow.referenceBitmap,
                    ).getOrNull()
                  } else {
                    null
                  }
                } else {
                  null
                }
              if (backendRes != null) {
                withContext(Dispatchers.IO) {
                  outFile.parentFile?.mkdirs()
                  FileOutputStream(outFile).use { fos -> fos.write(backendRes.bytes) }
                }
                com.example.data.remote.DrxStudioImageResult(
                  file = outFile,
                  modelUsed = backendRes.modelUsed,
                )
              } else {
                throw primaryErr
              }
            }

          val entityToInsert =
            AiGeneratedImageEntity(
              prompt = cleanedPrompt,
              aspectRatio = stateNow.aspectRatio.apiValue,
              resolution = effectiveResolution.apiValue,
              localPath = result.file.absolutePath,
              galleryUri = "",
              modelUsed = result.modelUsed,
              createdAtMs = System.currentTimeMillis(),
            )
          val rowId = repository.insertAiGeneratedImage(entityToInsert)
          prefsStore.incrementAiPromptUsage()
          val persisted = entityToInsert.copy(id = rowId)
          _aiStudioState.update {
            it.copy(
              generationState = AiStudioGenerationState.Success(persisted),
              selectedPreview = persisted,
            )
          }
        } catch (e: TimeoutCancellationException) {
          Log.e(TAG, "AI Studio timed out", e)
          _aiStudioState.update {
            it.copy(
              generationState =
                AiStudioGenerationState.Error("Pembuatan gambar melebihi batas waktu 60 detik. Coba lagi.")
            )
          }
        } catch (e: QuotaExceededException) {
          Log.e(TAG, "AI Studio quota exceeded", e)
          _aiStudioState.update {
            it.copy(
              generationState =
                AiStudioGenerationState.Error(
                  e.localizedMessage ?: "Kuota Gemini habis atau Firebase Blaze plan diperlukan."
                )
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "AI Studio generation failed", e)
          _aiStudioState.update {
            it.copy(
              generationState =
                AiStudioGenerationState.Error(e.localizedMessage ?: "Gagal menghasilkan gambar AI.")
            )
          }
        }
      }
  }

  fun regenerateStudioImage(item: AiGeneratedImageEntity, isPremiumActive: Boolean) {
    val ratio = AiStudioAspectRatio.fromApiValue(item.aspectRatio)
    val res =
      AiStudioResolution.fromApiValue(item.resolution).let { desired ->
        if (desired.requiresPremium && !isPremiumActive) AiStudioResolution.RES_1K else desired
      }
    _aiStudioState.update {
      it.copy(
        prompt = item.prompt,
        aspectRatio = ratio,
        resolution = res,
      )
    }
    generateStudioImage(isPremiumActive = isPremiumActive)
  }

  fun deleteStudioImage(item: AiGeneratedImageEntity) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        runCatching { File(item.localPath).delete() }
      }
      repository.deleteAiGeneratedImage(item.id)
      _aiStudioState.update { state ->
        state.copy(
          selectedPreview = if (state.selectedPreview?.id == item.id) null else state.selectedPreview,
          generationState =
            if ((state.generationState as? AiStudioGenerationState.Success)?.image?.id == item.id) {
              AiStudioGenerationState.Idle
            } else {
              state.generationState
            },
        )
      }
    }
  }

  fun saveStudioImageToGallery(item: AiGeneratedImageEntity) {
    viewModelScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          runCatching {
            val sourceFile = File(item.localPath)
            if (!sourceFile.exists() || sourceFile.length() == 0L) {
              throw IllegalStateException("File gambar lokal tidak ditemukan.")
            }
            val resolver = appContext.contentResolver
            val displayName = "DRX_AI_Studio_${item.createdAtMs}.png"
            val values =
              ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                  put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/DRXGameBooster/AIStudio",
                  )
                  put(MediaStore.Images.Media.IS_PENDING, 1)
                }
              }
            val uri =
              resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Gagal membuat entri galeri MediaStore.")
            resolver.openOutputStream(uri)?.use { out ->
              sourceFile.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("Gagal membuka stream galeri.")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              val doneValues = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
              resolver.update(uri, doneValues, null, null)
            }
            uri.toString()
          }
        }
      result
        .onSuccess { uriStr ->
          repository.updateAiImageGalleryUri(item.id, uriStr)
          _aiStudioState.update { state ->
            val updatedPreview =
              if (state.selectedPreview?.id == item.id) {
                state.selectedPreview.copy(galleryUri = uriStr)
              } else {
                state.selectedPreview
              }
            state.copy(
              selectedPreview = updatedPreview,
              statusMessage = "Tersimpan ke Galeri (Pictures/DRXGameBooster/AIStudio).",
            )
          }
        }
        .onFailure { err ->
          _aiStudioState.update {
            it.copy(statusMessage = err.localizedMessage ?: "Gagal menyimpan ke galeri.")
          }
        }
    }
  }

  // ==================== Info Live Feature Images ====================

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
