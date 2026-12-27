package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.LanguageMode
import com.example.data.model.SystemTelemetry
import com.example.i18n.LocalStrings
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxAiViewModel
import com.example.ui.viewmodel.DrxBotGenerationState
import com.example.ui.viewmodel.DrxBotMessage
import com.example.ui.viewmodel.DrxBotRole

@Composable
fun DrxBotScreen(
  aiViewModel: DrxAiViewModel,
  telemetry: SystemTelemetry? = null,
  language: LanguageMode = LanguageMode.INDONESIAN,
  onOpenAiStudio: () -> Unit = {},
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val botState by aiViewModel.drxBotState.collectAsStateWithLifecycle()
  val isIndo = language == LanguageMode.INDONESIAN

  var inputText by remember { mutableStateOf("") }
  val listState = rememberLazyListState()
  val isBusy =
    botState.generationState is DrxBotGenerationState.Loading ||
      botState.generationState is DrxBotGenerationState.Streaming

  val streamingText = (botState.generationState as? DrxBotGenerationState.Streaming)?.partialText
  LaunchedEffect(botState.messages.size, streamingText, botState.generationState) {
    val totalCount =
      botState.messages.size +
        (if (botState.generationState is DrxBotGenerationState.Loading ||
          botState.generationState is DrxBotGenerationState.Streaming ||
          botState.generationState is DrxBotGenerationState.Error
        ) 1 else 0)
    if (totalCount > 0) {
      listState.animateScrollToItem(totalCount)
    }
  }

  val quickPrompts =
    remember(isIndo) {
      if (isIndo) {
        listOf(
          "Analisis suhu & RAM perangkatku saat ini",
          "Cara cegah lag & thermal throttling saat ranked",
          "Jelaskan cara kerja DRX FPS Performance Engine",
          "Tips kurangi ping spike tanpa VPN",
        )
      } else {
        listOf(
          "Analyze my current RAM & thermal telemetry",
          "How to prevent FPS drops & thermal throttling",
          "Explain how DRX FPS Performance Engine works",
          "Best way to reduce ping spikes without VPN",
        )
      }
    }

  val submitPrompt: (String) -> Unit = { raw ->
    val cleaned = raw.trim()
    if (cleaned.isNotBlank() && !isBusy) {
      aiViewModel.sendMessage(cleaned, telemetry = telemetry)
      if (raw == inputText) {
        inputText = ""
      }
    }
  }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .imePadding()
        .testTag("drxbot_screen"),
  ) {
    Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
      DrxScreenHeader(
        title = strings.drxBotTitle,
        subtitle = strings.drxBotSub,
        onBack = onBack,
        trailing = {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DrxStatusPill(
              text = "${botState.promptUsageCount} AI",
              color = drxColors.neonCyan,
            )
            IconButton(
              onClick = { aiViewModel.createNewConversation() },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("drxbot_new_chat_btn"),
            ) {
              Icon(
                imageVector = Icons.Default.AddComment,
                contentDescription = strings.drxBotClearChat,
                tint = drxColors.iceBlue,
              )
            }
            if (botState.messages.isNotEmpty()) {
              IconButton(
                onClick = { aiViewModel.clearChat() },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("drxbot_clear_btn"),
              ) {
                Icon(
                  imageVector = Icons.Default.DeleteSweep,
                  contentDescription = strings.drxBotClearChat,
                  tint = drxColors.silver,
                )
              }
            }
          }
        },
      )
    }

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilterChip(
        selected = botState.attachLiveTelemetry,
        onClick = { aiViewModel.setAttachLiveTelemetry(!botState.attachLiveTelemetry) },
        leadingIcon = {
          Icon(
            imageVector = Icons.Default.Memory,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
        label = {
          Text(
            text =
              if (isIndo) {
                if (botState.attachLiveTelemetry) "Telemetri Aktif" else "Telemetri Nonaktif"
              } else {
                if (botState.attachLiveTelemetry) "Telemetry On" else "Telemetry Off"
              },
            style = MaterialTheme.typography.labelMedium,
          )
        },
        colors =
          FilterChipDefaults.filterChipColors(
            selectedContainerColor = drxColors.electricBlue.copy(alpha = 0.22f),
            selectedLabelColor = drxColors.neonCyan,
          ),
        modifier = Modifier.testTag("drxbot_telemetry_chip"),
      )

      AssistChip(
        onClick = onOpenAiStudio,
        leadingIcon = {
          Icon(
            imageVector = Icons.Default.Brush,
            contentDescription = null,
            tint = drxColors.neonCyan,
            modifier = Modifier.size(16.dp),
          )
        },
        label = {
          Text(
            text = strings.drxBotOpenStudioBtn,
            style = MaterialTheme.typography.labelMedium,
            color = drxColors.iceBlue,
          )
        },
        colors =
          AssistChipDefaults.assistChipColors(
            containerColor = drxColors.elevatedSurface.copy(alpha = 0.85f),
          ),
        border = BorderStroke(1.dp, drxColors.neonCyan.copy(alpha = 0.35f)),
        modifier = Modifier.testTag("drxbot_open_studio_btn"),
      )
    }

    if (botState.conversations.isNotEmpty()) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        botState.conversations.take(8).forEach { conv ->
          val isSelected = conv.id == botState.activeConversationId
          FilterChip(
            selected = isSelected,
            onClick = { aiViewModel.selectConversation(conv.id) },
            label = {
              Text(
                text = conv.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.widthIn(max = 150.dp),
              )
            },
            trailingIcon = {
              IconButton(
                onClick = { aiViewModel.deleteConversation(conv.id) },
                modifier = Modifier.size(20.dp).testTag("drxbot_delete_conv_${conv.id}"),
              ) {
                Icon(
                  imageVector = Icons.Default.Close,
                  contentDescription = strings.aiStudioDeleteBtn,
                  modifier = Modifier.size(14.dp),
                )
              }
            },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = drxColors.neonCyan.copy(alpha = 0.16f),
                selectedLabelColor = drxColors.neonCyan,
              ),
            modifier = Modifier.testTag("drxbot_conv_chip_${conv.id}"),
          )
        }
      }
    }

    LazyColumn(
      state = listState,
      modifier = Modifier.weight(1f).fillMaxWidth().testTag("drxbot_messages_list"),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item(key = "drxbot_welcome_card") {
        DrxGlassCard(
          accentColor = drxColors.neonCyan,
          highlighted = botState.messages.isEmpty(),
          cornerRadius = 22.dp,
          modifier = Modifier.testTag("drxbot_welcome_card"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier =
                Modifier
                  .size(40.dp)
                  .clip(CircleShape)
                  .background(drxColors.electricBlue.copy(alpha = 0.22f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.SmartToy,
                contentDescription = "DRXBOT",
                tint = drxColors.neonCyan,
                modifier = Modifier.size(22.dp),
              )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "DRXBOT",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  if (isIndo) {
                    "Didukung Gemini AI • Riwayat tersimpan lokal & mendukung batal streaming."
                  } else {
                    "Powered by Gemini AI • Saved locally with multi-chat & cancelable streaming."
                  },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          if (botState.messages.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
              text = if (isIndo) "Coba pertanyaan cepat:" else "Try a quick prompt:",
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.iceBlue,
            )
            Spacer(Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              quickPrompts.forEachIndexed { idx, promptText ->
                Surface(
                  onClick = { submitPrompt(promptText) },
                  enabled = !isBusy,
                  shape = RoundedCornerShape(14.dp),
                  color = drxColors.elevatedSurface.copy(alpha = 0.9f),
                  border = BorderStroke(1.dp, drxColors.neonCyan.copy(alpha = 0.35f)),
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("drxbot_quick_prompt_$idx"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(
                      imageVector = Icons.Default.AutoAwesome,
                      contentDescription = null,
                      tint = drxColors.neonCyan,
                      modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                      text = promptText,
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }
            }
          }
        }
      }

      items(botState.messages, key = { it.id }) { message ->
        DrxBotMessageBubble(message = message)
      }

      when (val gen = botState.generationState) {
        is DrxBotGenerationState.Loading -> {
          item(key = "drxbot_loading_bubble") {
            DrxGlassCard(
              accentColor = drxColors.neonCyan,
              cornerRadius = 18.dp,
              contentPadding = PaddingValues(14.dp),
              modifier = Modifier.testTag("drxbot_loading_indicator"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = drxColors.neonCyan,
                  )
                  Spacer(Modifier.width(10.dp))
                  Text(
                    text = if (isIndo) "DRXBOT sedang menganalisis..." else "DRXBOT is thinking...",
                    style = MaterialTheme.typography.bodySmall,
                    color = drxColors.iceBlue,
                  )
                }
                Surface(
                  onClick = { aiViewModel.cancelStreaming() },
                  shape = RoundedCornerShape(10.dp),
                  color = drxColors.alertCrimson.copy(alpha = 0.16f),
                  border = BorderStroke(1.dp, drxColors.alertCrimson.copy(alpha = 0.45f)),
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("drxbot_cancel_loading_btn"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(Icons.Default.Stop, contentDescription = strings.drxBotStopBtn, tint = drxColors.alertCrimson, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.drxBotStopBtn, style = MaterialTheme.typography.labelSmall, color = drxColors.alertCrimson)
                  }
                }
              }
            }
          }
        }
        is DrxBotGenerationState.Streaming -> {
          item(key = "drxbot_streaming_bubble") {
            DrxBotMessageBubble(
              message =
                DrxBotMessage(
                  id = "streaming",
                  role = DrxBotRole.MODEL,
                  text = gen.partialText,
                  modelUsed = "streaming...",
                ),
            )
          }
        }
        is DrxBotGenerationState.Error -> {
          item(key = "drxbot_error_card") {
            DrxGlassCard(
              accentColor = drxColors.alertCrimson,
              highlighted = true,
              cornerRadius = 18.dp,
              modifier = Modifier.testTag("drxbot_error_card"),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Default.ErrorOutline,
                  contentDescription = null,
                  tint = drxColors.alertCrimson,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                  text = if (isIndo) "DRXBOT Gagal Merespons" else "DRXBOT Response Error",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = drxColors.alertCrimson,
                )
              }
              Spacer(Modifier.height(6.dp))
              Text(
                text = gen.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(Modifier.height(10.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                DrxPrimaryButton(
                  label = strings.aiFeatureImageRetryBtn,
                  icon = Icons.Default.Refresh,
                  accentColor = drxColors.alertCrimson,
                  onClick = { aiViewModel.retryLastMessage() },
                  modifier = Modifier.weight(1f).testTag("drxbot_retry_btn"),
                )
                DrxSecondaryButton(
                  label = strings.closeLabel,
                  onClick = { aiViewModel.dismissChatError() },
                  modifier = Modifier.weight(1f).testTag("drxbot_dismiss_error_btn"),
                )
              }
            }
          }
        }
        else -> Unit
      }
    }

    Surface(
      color = drxColors.secondaryBg.copy(alpha = 0.94f),
      tonalElevation = 4.dp,
      border = BorderStroke(1.dp, drxColors.glassBorder),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = inputText,
          onValueChange = { inputText = it },
          placeholder = {
            Text(
              text = strings.drxBotInputPlaceholder,
              style = MaterialTheme.typography.bodySmall,
            )
          },
          maxLines = 4,
          shape = RoundedCornerShape(18.dp),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions = KeyboardActions(onSend = { submitPrompt(inputText) }),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedTextColor = MaterialTheme.colorScheme.onSurface,
              unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
              focusedBorderColor = drxColors.neonCyan,
              unfocusedBorderColor = drxColors.glassBorder,
            ),
          modifier = Modifier.weight(1f).testTag("drxbot_input_field"),
        )
        if (isBusy) {
          Surface(
            onClick = { aiViewModel.cancelStreaming() },
            shape = CircleShape,
            color = drxColors.alertCrimson,
            contentColor = Color.White,
            modifier = Modifier.minimumInteractiveComponentSize().size(48.dp).testTag("drxbot_stop_btn"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.Stop,
                contentDescription = strings.drxBotStopBtn,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        } else {
          Surface(
            onClick = { submitPrompt(inputText) },
            enabled = inputText.isNotBlank(),
            shape = CircleShape,
            color = if (inputText.isNotBlank()) drxColors.electricBlue else drxColors.elevatedSurface,
            contentColor = Color.White,
            modifier = Modifier.minimumInteractiveComponentSize().size(48.dp).testTag("drxbot_send_btn"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = "Send to DRXBOT",
                tint =
                  if (inputText.isNotBlank()) Color.White
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DrxBotMessageBubble(message: DrxBotMessage) {
  val drxColors = LocalDrxColors.current
  val isUser = message.role == DrxBotRole.USER

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
  ) {
    if (isUser) {
      Surface(
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
        color = drxColors.electricBlue.copy(alpha = 0.24f),
        border = BorderStroke(1.dp, drxColors.neonCyan.copy(alpha = 0.42f)),
        modifier = Modifier.widthIn(max = 520.dp).padding(start = 42.dp).testTag("drxbot_user_msg_${message.id}"),
      ) {
        SelectionContainer {
          Text(
            text = message.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          )
        }
      }
    } else {
      DrxGlassCard(
        accentColor = drxColors.neonCyan,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier.widthIn(max = 560.dp).padding(end = 26.dp).testTag("drxbot_model_msg_${message.id}"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.SmartToy,
              contentDescription = null,
              tint = drxColors.neonCyan,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = "DRXBOT",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = drxColors.neonCyan,
            )
          }
          message.modelUsed?.takeIf { it.isNotBlank() }?.let { model ->
            Text(
              text = model,
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Spacer(Modifier.height(6.dp))
        SelectionContainer {
          Text(
            text = message.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}
