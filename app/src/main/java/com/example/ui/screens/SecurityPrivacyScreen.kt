package com.example.ui.screens

import android.Manifest
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.LanguageMode
import com.example.data.model.PermissionAuditEntry
import com.example.i18n.LocalStrings
import com.example.system.TimeAndSizeFormatters
import com.example.ui.theme.DrxCustomModal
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SecurityPrivacyScreen(
  viewModel: DrxMainViewModel,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
  val audit by viewModel.securityAudit.collectAsStateWithLifecycle()
  val auditLogs by viewModel.permissionAuditLogs.collectAsStateWithLifecycle()
  val isIndo = prefs.language == LanguageMode.INDONESIAN

  var confirmClearLogs by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    viewModel.refreshSecurityAudit()
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.refreshSecurityAudit()
  }

  val runtimePermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.logPermissionAction(
        permissionKey = "runtime_permission",
        actionLabel = if (granted) "Granted via Android Dialog" else "Denied via Android Dialog",
        granted = granted,
      )
    }

  fun openPermissionAction(entry: PermissionAuditEntry) {
    viewModel.logPermissionAction(
      permissionKey = entry.key,
      actionLabel = if (isIndo) "Membuka setelan/izin" else "Requested/Opened settings",
      granted = entry.isGranted,
    )
    when (entry.key) {
      "overlay" -> viewModel.tweaksManager.openOverlayPermissionSettings()
      "usage_stats" -> viewModel.tweaksManager.openUsageAccessSettings()
      "write_settings" -> viewModel.tweaksManager.openWriteSettingsPermission()
      "dnd" -> viewModel.tweaksManager.openDndPolicySettings()
      "notif_listener" -> viewModel.tweaksManager.openSystemSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
      "record_audio" ->
        if (entry.isGranted) {
          viewModel.tweaksManager.openSystemSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        } else {
          runtimePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
      "notifications" ->
        if (entry.isGranted || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
          viewModel.tweaksManager.openSystemSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        } else {
          runtimePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
      else -> viewModel.tweaksManager.openSystemSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }
  }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .testTag("security_privacy_screen"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.securityPrivacyTitle,
        subtitle = strings.securityPrivacySub,
        onBack = onBack,
        trailing = {
          DrxStatusPill(
            text = if (audit?.noRootVerified == true) "ZERO-ROOT" else "AUDIT",
            color = drxColors.optimalGreen,
          )
        },
      )
    }

    val snap = audit
    if (snap == null) {
      item {
        DrxGlassCard {
          Text(
            text = if (isIndo) "Memeriksa status keamanan & izin..." else "Auditing app security & permissions...",
            style = MaterialTheme.typography.bodyMedium,
            color = drxColors.silver,
          )
        }
      }
    } else {
      item {
        DrxNotificationBanner(
          title = if (isIndo) "Status Tangkapan Layar & Mikrofon" else "Screen Capture & Microphone Status",
          body = snap.activeScreenCaptureOrMicNote,
          accentColor = drxColors.neonCyan,
          icon = Icons.Default.Lock,
        )
      }

      // App Integrity & Zero-Root Card
      item {
        DrxGlassCard(
          accentColor = drxColors.electricBlue,
          highlighted = true,
          cornerRadius = 22.dp,
          modifier = Modifier.testTag("security_integrity_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = drxColors.optimalGreen)
              Spacer(Modifier.width(8.dp))
              Text(
                text = if (isIndo) "Integritas & Arsitektur Aman" else "Integrity & Safe Architecture",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              )
            }
            DrxSecondaryButton(
              label = if (isIndo) "Periksa" else "Recheck",
              icon = Icons.Default.Refresh,
              onClick = { viewModel.refreshSecurityAudit() },
              modifier = Modifier.testTag("security_refresh_btn"),
            )
          }
          Spacer(Modifier.height(10.dp))
          Text(
            text = "Package: ${snap.packageName} • v${snap.versionName} (#${snap.versionCode})",
            style = DrxTypographyTokens.caption,
            color = drxColors.silver,
          )
          Text(
            text = "Signing SHA-256: ${snap.signingSha256Short} • ${if (snap.isDebugBuild) "DEBUG" else "RELEASE"}",
            style = DrxTypographyTokens.caption,
            color = drxColors.neonCyan,
          )
          Spacer(Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DrxStatusPill(
              text = if (snap.noRootVerified) "NO ROOT ACCESS" else "CHECK ROOT",
              color = drxColors.optimalGreen,
            )
            DrxStatusPill(
              text = if (snap.noAccessibilityServiceVerified) "NO ACCESSIBILITY HACK" else "CHECK SERVICE",
              color = drxColors.optimalGreen,
            )
          }
          DrxHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
          Text(
            text =
              if (isIndo) {
                "Jejak Data Lokal • Room DB: ${TimeAndSizeFormatters.formatBytesAuto(snap.dbFootprintBytes)} • Cache: ${TimeAndSizeFormatters.formatBytesAuto(snap.cacheFootprintBytes)} • Media: ${TimeAndSizeFormatters.formatBytesAuto(snap.mediaFootprintBytes)}"
              } else {
                "Local Storage Footprint • Room DB: ${TimeAndSizeFormatters.formatBytesAuto(snap.dbFootprintBytes)} • Cache: ${TimeAndSizeFormatters.formatBytesAuto(snap.cacheFootprintBytes)} • Media: ${TimeAndSizeFormatters.formatBytesAuto(snap.mediaFootprintBytes)}"
              },
            style = DrxTypographyTokens.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Android Permission Audit List
      item {
        DrxSectionHeader(
          title = if (isIndo) "Audit Izin Android" else "Android Permission Audit",
        )
      }

      items(snap.permissions, key = { it.key }) { entry ->
        DrxGlassCard(
          accentColor = if (entry.isGranted) drxColors.optimalGreen else drxColors.warningAmber,
          cornerRadius = 18.dp,
          modifier = Modifier.testTag("permission_audit_card_${entry.key}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                tint = if (entry.isGranted) drxColors.optimalGreen else drxColors.warningAmber,
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              )
            }
            DrxStatusPill(
              text = if (entry.isGranted) (if (isIndo) "AKTIF" else "GRANTED") else (if (isIndo) "NONAKTIF" else "NOT SET"),
              color = if (entry.isGranted) drxColors.optimalGreen else drxColors.warningAmber,
            )
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text = entry.purpose,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(10.dp))
          DrxSecondaryButton(
            label =
              if (entry.isGranted) (if (isIndo) "Kelola di Setelan OS" else "Manage in OS Settings")
              else (if (isIndo) "Berikan Izin Sekarang" else "Grant Permission"),
            icon = Icons.Default.Settings,
            onClick = { openPermissionAction(entry) },
            modifier = Modifier.fillMaxWidth().testTag("permission_audit_action_${entry.key}"),
          )
        }
      }

      // Permission Audit Log History
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DrxSectionHeader(
            title = if (isIndo) "Riwayat Audit Izin" else "Permission Audit History",
            modifier = Modifier.weight(1f),
          )
          if (auditLogs.isNotEmpty()) {
            DrxSecondaryButton(
              label = if (isIndo) "Bersihkan" else "Clear",
              icon = Icons.Default.DeleteSweep,
              onClick = { confirmClearLogs = true },
              modifier = Modifier.testTag("clear_permission_logs_btn"),
            )
          }
        }
      }

      if (auditLogs.isEmpty()) {
        item {
          DrxGlassCard {
            Text(
              text =
                if (isIndo) "Belum ada aktivitas perubahan izin tercatat."
                else "No permission audit actions recorded yet.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        items(auditLogs.take(20), key = { it.id }) { log ->
          val timeText = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(log.timestampMs))
          DrxGlassCard(cornerRadius = 16.dp) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${log.permissionKey} — ${log.actionLabel}",
                  style = MaterialTheme.typography.labelLarge,
                  color = drxColors.neonCyan,
                )
                Text(
                  text = timeText,
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              DrxStatusPill(
                text = if (log.granted) "GRANTED" else "OFF",
                color = if (log.granted) drxColors.optimalGreen else drxColors.warningAmber,
              )
            }
          }
        }
      }
    }
  }

  if (confirmClearLogs) {
    DrxCustomModal(
      title = if (isIndo) "Hapus Riwayat Audit" else "Clear Audit Logs",
      onDismiss = { confirmClearLogs = false },
    ) {
      Text(
        text =
          if (isIndo) "Hapus seluruh catatan audit izin lokal?"
          else "Delete all local permission audit log records?",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(12.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSecondaryButton(
          label = if (isIndo) "Batal" else "Cancel",
          onClick = { confirmClearLogs = false },
          modifier = Modifier.weight(1f),
        )
        DrxPrimaryButton(
          label = if (isIndo) "Hapus" else "Clear",
          accentColor = drxColors.alertCrimson,
          onClick = {
            viewModel.clearPermissionAuditLogs()
            confirmClearLogs = false
          },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}
