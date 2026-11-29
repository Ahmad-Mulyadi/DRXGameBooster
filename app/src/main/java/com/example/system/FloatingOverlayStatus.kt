package com.example.system

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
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

data class FloatingOverlayStatusSnapshot(
  val status: FloatingOverlayStatus = FloatingOverlayStatus.STOPPED,
  val lastRecoveryAtMs: Long = 0L,
  val recoveryCount: Int = 0,
  val recentLogs: List<String> = emptyList(),
  val isBatteryOptimizationIgnored: Boolean = false,
  val lastUpdatedMs: Long = 0L,
)

object FloatingOverlayStatusTracker {
  private const val MAX_LOG_ENTRIES = 30
  private val lock = Any()
  private val ringBuffer = ArrayDeque<String>(MAX_LOG_ENTRIES)

  private val _state = MutableStateFlow(FloatingOverlayStatusSnapshot())
  val state: StateFlow<FloatingOverlayStatusSnapshot> = _state.asStateFlow()

  fun updateStatus(
    status: FloatingOverlayStatus,
    message: String? = null,
    isRecovery: Boolean = false,
  ) {
    val now = System.currentTimeMillis()
    synchronized(lock) {
      if (!message.isNullOrBlank()) {
        appendLogLocked(now, "${status.name}: $message")
      }
      val prev = _state.value
      _state.value =
        prev.copy(
          status = status,
          lastRecoveryAtMs = if (isRecovery) now else prev.lastRecoveryAtMs,
          recoveryCount = if (isRecovery) prev.recoveryCount + 1 else prev.recoveryCount,
          recentLogs = ringBuffer.toList(),
          lastUpdatedMs = now,
        )
    }
  }

  fun logEvent(message: String) {
    if (message.isBlank()) return
    val now = System.currentTimeMillis()
    synchronized(lock) {
      appendLogLocked(now, message)
      _state.value =
        _state.value.copy(
          recentLogs = ringBuffer.toList(),
          lastUpdatedMs = now,
        )
    }
  }

  fun refreshBatteryOptimization(context: Context): Boolean {
    val ignored = isIgnoringBatteryOptimizations(context)
    synchronized(lock) {
      _state.value =
        _state.value.copy(
          isBatteryOptimizationIgnored = ignored,
          lastUpdatedMs = System.currentTimeMillis(),
        )
    }
    return ignored
  }

  fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
      }.getOrDefault(false)
    } else {
      true
    }
  }

  fun openBatteryOptimizationSettings(context: Context): Boolean {
    val intents = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
      }
      add(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = android.net.Uri.parse("package:${context.packageName}")
        }
      )
    }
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

  fun resetForTests() {
    synchronized(lock) {
      ringBuffer.clear()
      _state.value = FloatingOverlayStatusSnapshot()
    }
  }

  private fun appendLogLocked(timestampMs: Long, message: String) {
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    val line = "[${fmt.format(Date(timestampMs))}] $message"
    if (ringBuffer.size >= MAX_LOG_ENTRIES) {
      ringBuffer.removeFirst()
    }
    ringBuffer.addLast(line)
  }
}
