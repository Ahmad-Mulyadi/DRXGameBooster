package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.GameEntity
import com.example.data.model.LanguageMode
import com.example.i18n.LocalStrings
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxMainViewModel

@Composable
fun GamingAssistantScreen(
  viewModel: DrxMainViewModel,
  onNavigateRoute: (String) -> Unit,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val activity = LocalActivity.current
  val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
  val games by viewModel.games.collectAsStateWithLifecycle()
  val digest by viewModel.gamingAssistantDigest.collectAsStateWithLifecycle()
  val isIndo = prefs.language == LanguageMode.INDONESIAN

  var selectedGame by remember { mutableStateOf<GameEntity?>(null) }
  var appliedBanner by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(selectedGame?.packageName) {
    viewModel.refreshGamingAssistant(selectedGame)
  }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .testTag("gaming_assistant_screen"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.gamingAssistantTitle,
        subtitle = strings.gamingAssistantSub,
        onBack = onBack,
        trailing = {
          DrxStatusPill(
            text = digest?.targetCategory?.name ?: "DRX",
            color = drxColors.neonCyan,
          )
        },
      )
    }

    item {
      DrxPrimaryButton(
        label = if (isIndo) "Tanya DRXBOT (Gemini AI Chat)" else "Chat with DRXBOT (Gemini AI)",
        icon = Icons.Default.SmartToy,
        onClick = { onNavigateRoute(ToolRoutes.DRXBOT) },
        modifier = Modifier.fillMaxWidth().testTag("assistant_open_drxbot_btn"),
      )
    }

    appliedBanner?.let { msg ->
      item {
        DrxNotificationBanner(
          title = if (isIndo) "Profil Diterapkan" else "Profile Applied",
          body = msg,
          accentColor = drxColors.optimalGreen,
          icon = Icons.Default.CheckCircle,
          onDismiss = { appliedBanner = null },
        )
      }
    }

    if (games.isNotEmpty()) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = if (isIndo) "Target Analisis Game" else "Target Game Context",
            style = MaterialTheme.typography.labelLarge,
            color = drxColors.silver,
          )
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = selectedGame == null,
              onClick = { selectedGame = null },
              label = { Text(if (isIndo) "Otomatis (Terakhir Dimainkan)" else "Auto (Last Played)") },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = drxColors.electricBlue.copy(alpha = 0.25f),
                  selectedLabelColor = drxColors.neonCyan,
                ),
            )
            games.take(8).forEach { game ->
              FilterChip(
                selected = selectedGame?.packageName == game.packageName,
                onClick = { selectedGame = game },
                label = { Text(game.appName, maxLines = 1) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = drxColors.electricBlue.copy(alpha = 0.25f),
                    selectedLabelColor = drxColors.neonCyan,
                  ),
              )
            }
          }
        }
      }
    }

    val currentDigest = digest
    if (currentDigest == null) {
      item {
        DrxGlassCard {
          Text(
            text = if (isIndo) "Menganalisis telemetri perangkat..." else "Analyzing device telemetry...",
            style = MaterialTheme.typography.bodyMedium,
            color = drxColors.silver,
          )
        }
      }
    } else {
      // Recommended Profile Card
      item {
        DrxGlassCard(
          accentColor = drxColors.electricBlue,
          highlighted = true,
          cornerRadius = 22.dp,
          modifier = Modifier.testTag("assistant_recommendation_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = drxColors.neonCyan,
              )
              Spacer(Modifier.width(8.dp))
              Column {
                Text(
                  text =
                    if (isIndo) "Rekomendasi Profil" else "Recommended Profile",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                  text = currentDigest.targetGameName ?: (if (isIndo) "Kondisi Umum Perangkat" else "General Device State"),
                  style = DrxTypographyTokens.caption,
                  color = drxColors.neonCyan,
                )
              }
            }
            DrxStatusPill(
              text = currentDigest.recommendedProfile.name,
              color = drxColors.optimalGreen,
            )
          }

          Spacer(Modifier.height(10.dp))
          Text(
            text = currentDigest.profileReason,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(12.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            DrxPrimaryButton(
              label =
                if (isIndo) "Terapkan ${currentDigest.recommendedProfile.name}"
                else "Apply ${currentDigest.recommendedProfile.name}",
              icon = Icons.Default.Bolt,
              onClick = {
                viewModel.selectProfile(
                  profile = currentDigest.recommendedProfile,
                  activity = activity,
                  applyNow = true,
                )
                appliedBanner =
                  if (isIndo) "Profil ${currentDigest.recommendedProfile.name} telah diaktifkan."
                  else "${currentDigest.recommendedProfile.name} profile is now active."
              },
              modifier = Modifier.weight(1f).testTag("assistant_apply_profile_btn"),
            )
            DrxSecondaryButton(
              label = if (isIndo) "Segarkan" else "Refresh",
              icon = Icons.Default.Refresh,
              onClick = { viewModel.refreshGamingAssistant(selectedGame) },
              modifier = Modifier.testTag("assistant_refresh_btn"),
            )
          }
        }
      }

      // Live Alerts
      if (currentDigest.liveAlerts.isNotEmpty()) {
        item {
          DrxGlassCard(
            accentColor = drxColors.warningAmber,
            highlighted = true,
            modifier = Modifier.testTag("assistant_live_alerts_card"),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Warning, contentDescription = null, tint = drxColors.warningAmber)
              Spacer(Modifier.width(8.dp))
              Text(
                text = if (isIndo) "Peringatan Telemetri Langsung" else "Live Telemetry Alerts",
                style = MaterialTheme.typography.titleMedium,
                color = drxColors.warningAmber,
              )
            }
            Spacer(Modifier.height(8.dp))
            currentDigest.liveAlerts.forEach { alert ->
              Text(
                text = "• $alert",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(vertical = 2.dp),
              )
            }
          }
        }
      }

      // Network & Session Summary
      item {
        DrxGlassCard(cornerRadius = 20.dp) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = drxColors.neonCyan)
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (isIndo) "Ringkasan Jaringan" else "Network Readiness",
              style = MaterialTheme.typography.titleSmall,
            )
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text = currentDigest.networkSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          DrxHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Timeline, contentDescription = null, tint = drxColors.electricBlue)
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (isIndo) "Sesi Gaming Terakhir" else "Latest Recorded Session",
              style = MaterialTheme.typography.titleSmall,
            )
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text = currentDigest.lastSessionSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Context Tips
      item {
        DrxSectionHeader(
          title = if (isIndo) "Tips Kesiapan Kontekstual" else "Context-Aware Tips",
        )
      }

      items(currentDigest.contextTips, key = { it.id }) { tip ->
        DrxGlassCard(cornerRadius = 18.dp) {
          Text(
            text = tip.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = drxColors.neonCyan,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = tip.body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          val route = tip.actionRoute
          val label = tip.actionLabel
          if (!route.isNullOrBlank() && !label.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            DrxSecondaryButton(
              label = label,
              onClick = { onNavigateRoute(route) },
              modifier = Modifier.fillMaxWidth().testTag("assistant_tip_btn_${tip.id}"),
            )
          }
        }
      }

      // Troubleshooting Guide
      item {
        DrxSectionHeader(
          title = if (isIndo) "Panduan Pemecahan Masalah" else "Troubleshooting Guide",
        )
      }

      item {
        DrxGlassCard(cornerRadius = 20.dp) {
          currentDigest.troubleshootingItems.forEachIndexed { idx, (question, answer) ->
            if (idx > 0) {
              DrxHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
            }
            Row(verticalAlignment = Alignment.Top) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                contentDescription = null,
                tint = drxColors.electricBlue,
              )
              Spacer(Modifier.width(8.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = question,
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                  text = answer,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}
