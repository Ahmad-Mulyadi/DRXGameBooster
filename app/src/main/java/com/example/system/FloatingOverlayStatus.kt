package com.example.system

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.core.net.toUri
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class FloatingOverlayStatus {
  RUNNING,
  INITIALIZING,
  RECOVERING,
  PERMISSION_REQUIRED,
  STOPPED,
  UNSUPPORTED,
}

enum class FloatingDiagnosticCategory {
  SESSION,
  STATE_TRANSITION,
  OVERLAY_VISIBILITY,
  SERVICE,
  PERMISSION,
  WINDOW_MANAGER,
  RECOVERY,
  SCREEN_LIFECYCLE,
}

data class FloatingDiagnosticEntry(
  val timestampMs: Long,
  val category: FloatingDiagnosticCategory,
  val summary: String,
  val detail: String = "",
  val gamePackage: String? = null,
  val sessionState: String? = null,
  val overlayState: String? = null,
) {
  fun formatLine(): String {
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    val timeStr = fmt.format(Date(timestampMs))
    return if (detail.isBlank()) {
      "[$timeStr] [${category.name}] $summary"
    } else {
      "[$timeStr] [${category.name}] $summary — $detail"
    }
  }
}

data class FloatingOverlayStatusSnapshot(
  val status: FloatingOverlayStatus = FloatingOverlayStatus.STOPPED,
  val lastRecoveryAtMs: Long = 0L,
  val recoveryCount: Int = 0,
  val windowErrorCount: Int = 0,
  val recentLogs: List<String> = emptyList(),
  val diagnosticEntries: List<FloatingDiagnosticEntry> = emptyList(),
  val isBatteryOptimizationIgnored: Boolean = false,
  val isUsageAccessGranted: Boolean = false,
  val isOverlayPermissionGranted: Boolean = false,
  val lastUpdatedMs: Long = 0L,
)

object FloatingOverlayStatusTracker {
  private const val MAX_RECENT_LOGS = 30
  private const val MAX_DIAGNOSTIC_ENTRIES = 120
  private val lock = Any()
  private val ringBuffer = ArrayDeque<String>(MAX_RECENT_LOGS)
  private val entriesBuffer = ArrayDeque<FloatingDiagnosticEntry>(MAX_DIAGNOSTIC_ENTRIES)

  private val _state = MutableStateFlow(FloatingOverlayStatusSnapshot())
  val state: StateFlow<FloatingOverlayStatusSnapshot> = _state.asStateFlow()

  fun updateStatus(
    status: FloatingOverlayStatus,
    message: String? = null,
    isRecovery: Boolean = false,
    category: FloatingDiagnosticCategory = if (isRecovery) FloatingDiagnosticCategory.RECOVERY else FloatingDiagnosticCategory.SERVICE,
    gamePackage: String? = null,
    sessionState: String? = null,
    overlayState: String? = null,
  ) {
    val now = System.currentTimeMillis()
    synchronized(lock) {
      if (!message.isNullOrBlank()) {
        appendDiagnosticLocked(
          FloatingDiagnosticEntry(
            timestampMs = now,
            category = category,
            summary = "${status.name}: $message",
            gamePackage = gamePackage,
            sessionState = sessionState,
            overlayState = overlayState,
          )
        )
      }
      val prev = _state.value
      _state.value =
        prev.copy(
          status = status,
          lastRecoveryAtMs = if (isRecovery) now else prev.lastRecoveryAtMs,
          recoveryCount = if (isRecovery) prev.recoveryCount + 1 else prev.recoveryCount,
          recentLogs = ringBuffer.toList(),
          diagnosticEntries = entriesBuffer.toList(),
          lastUpdatedMs = now,
        )
    }
  }

  fun logDiagnostic(
    category: FloatingDiagnosticCategory,
    summary: String,
    detail: String = "",
    gamePackage: String? = null,
    sessionState: String? = null,
    overlayState: String? = null,
    isWindowError: Boolean = false,
    isRecovery: Boolean = false,
  ) {
    if (summary.isBlank()) return
    val now = System.currentTimeMillis()
    synchronized(lock) {
      appendDiagnosticLocked(
        FloatingDiagnosticEntry(
          timestampMs = now,
          category = category,
          summary = summary,
          detail = detail,
          gamePackage = gamePackage,
          sessionState = sessionState,
          overlayState = overlayState,
        )
      )
      val prev = _state.value
      _state.value =
        prev.copy(
          windowErrorCount = if (isWindowError) prev.windowErrorCount + 1 else prev.windowErrorCount,
          recoveryCount = if (isRecovery) prev.recoveryCount + 1 else prev.recoveryCount,
          lastRecoveryAtMs = if (isRecovery) now else prev.lastRecoveryAtMs,
          recentLogs = ringBuffer.toList(),
          diagnosticEntries = entriesBuffer.toList(),
          lastUpdatedMs = now,
        )
    }
  }

  fun logEvent(message: String) {
    logDiagnostic(
      category = FloatingDiagnosticCategory.SERVICE,
      summary = message,
    )
  }

  fun refreshPermissionsSnapshot(context: Context) {
    val overlayOk = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
    val usageOk = runCatching { SystemTweaksManager(context).hasUsageStatsPermission() }.getOrDefault(false)
    val batteryOk = isIgnoringBatteryOptimizations(context)
    synchronized(lock) {
      _state.value =
        _state.value.copy(
          isBatteryOptimizationIgnored = batteryOk,
          isOverlayPermissionGranted = overlayOk,
          isUsageAccessGranted = usageOk,
          lastUpdatedMs = System.currentTimeMillis(),
        )
    }
  }

  fun refreshBatteryOptimization(context: Context): Boolean {
    val ignored = isIgnoringBatteryOptimizations(context)
    val overlayOk = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
    val usageOk = runCatching { SystemTweaksManager(context).hasUsageStatsPermission() }.getOrDefault(false)
    synchronized(lock) {
      _state.value =
        _state.value.copy(
          isBatteryOptimizationIgnored = ignored,
          isOverlayPermissionGranted = overlayOk,
          isUsageAccessGranted = usageOk,
          lastUpdatedMs = System.currentTimeMillis(),
        )
    }
    return ignored
  }

  fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    return runCatching {
      val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
      pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }.getOrDefault(false)
  }

  fun openBatteryOptimizationSettings(context: Context): Boolean {
    val intents = listOf(
      Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:${context.packageName}".toUri()
      },
    )
    for (intent in intents) {
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      val started = runCatching {
        context.startActivity(intent)
        true
      }.getOrDefault(false)
      if (started) return true
    }
    return false
  }

  fun clearDiagnostics() {
    synchronized(lock) {
      ringBuffer.clear()
      entriesBuffer.clear()
      _state.value =
        _state.value.copy(
          recentLogs = emptyList(),
          diagnosticEntries = emptyList(),
          recoveryCount = 0,
          windowErrorCount = 0,
          lastRecoveryAtMs = 0L,
          lastUpdatedMs = System.currentTimeMillis(),
        )
    }
  }

  fun resetForTests() {
    synchronized(lock) {
      ringBuffer.clear()
      entriesBuffer.clear()
      _state.value = FloatingOverlayStatusSnapshot()
    }
  }

  private fun appendDiagnosticLocked(entry: FloatingDiagnosticEntry) {
    if (ringBuffer.size >= MAX_RECENT_LOGS) {
      ringBuffer.removeFirst()
    }
    if (entriesBuffer.size >= MAX_DIAGNOSTIC_ENTRIES) {
      entriesBuffer.removeFirst()
    }
    ringBuffer.addLast(entry.formatLine())
    entriesBuffer.addLast(entry)
  }
}
