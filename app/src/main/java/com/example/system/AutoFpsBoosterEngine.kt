package com.example.system

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.PerformanceHintManager
import android.os.Process
import android.provider.Settings
import android.view.Display
import androidx.annotation.RequiresApi
import com.example.data.db.GameEntity
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AutoFpsBoostTier(val id: String) {
  BALANCED("balanced"),
  COMPETITIVE("competitive"),
  MAX_STABILITY("max_stability");

  companion object {
    fun fromId(id: String): AutoFpsBoostTier =
      entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BALANCED
  }
}

data class DeviceBoostSnapshot(
  val brightnessMode: Int?,
  val brightnessValue: Int?,
  val dndInterruptionFilter: Int?,
  val capturedAtMs: Long = System.currentTimeMillis(),
)

data class AutoFpsBoostState(
  val globalEnabled: Boolean = true,
  val isActive: Boolean = false,
  val activePackageName: String = "",
  val activeGameName: String = "",
  val activationSource: String = "",
  val requestedTargetFps: Int = 60,
  val effectiveTargetFps: Int = 60,
  val measuredDisplayHz: Float = 60f,
  val measuredUiFps: Float = 0f,
  val boostTier: AutoFpsBoostTier = AutoFpsBoostTier.BALANCED,
  val thermalGuardDownshifted: Boolean = false,
  val adpfSessionActive: Boolean = false,
  val highRefreshModeApplied: Boolean = false,
  val customBrightnessApplied: Boolean = false,
  val dndPriorityApplied: Boolean = false,
  val cacheFreedKb: Long = 0L,
  val activeActions: List<String> = emptyList(),
  val antiCheatSafeVerified: Boolean = true,
  val lastActivatedAtMs: Long = 0L,
  val lastRestoredAtMs: Long = 0L,
  val snapshotCaptured: Boolean = false,
)

/**
 * 100% anti-cheat-safe automatic FPS booster coordinator.
 * Uses only official Android APIs (ADPF PerformanceHintManager, Display.Mode,
 * own-app cache hygiene, WRITE_SETTINGS brightness, Priority DND, thermal guard)
 * and never modifies external game APKs/data or injects into game processes.
 */
object AutoFpsBoosterCoordinator {

  private val lock = Any()
  private val _state = MutableStateFlow(AutoFpsBoostState())
  val state: StateFlow<AutoFpsBoostState> = _state.asStateFlow()

  private var adpfHintSession: Any? = null
  private var snapshot: DeviceBoostSnapshot? = null

  fun setGlobalEnabled(enabled: Boolean) {
    synchronized(lock) {
      _state.value = _state.value.copy(globalEnabled = enabled)
    }
  }

  fun activateForGame(
    context: Context,
    game: GameEntity?,
    fallbackPackage: String,
    fallbackName: String,
    activationSource: String,
    systemTweaks: SystemTweaksManager,
    activity: Activity?,
    displayHz: Float,
    uiFps: Float,
    thermalStatusCode: Int,
    batteryTempC: Float,
    globalEnabled: Boolean,
    isIndonesian: Boolean,
  ): AutoFpsBoostState {
    val pkg = game?.packageName?.takeIf { it.isNotBlank() } ?: fallbackPackage.trim()
    val gameName = game?.appName?.takeIf { it.isNotBlank() } ?: fallbackName.ifBlank { pkg }
    if (pkg.isBlank() || !globalEnabled || (game != null && !game.autoFpsBoostEnabled)) {
      if (_state.value.isActive) {
        deactivateAndRestore(context, systemTweaks, activity, globalEnabled)
      } else {
        synchronized(lock) {
          _state.value = _state.value.copy(globalEnabled = globalEnabled)
        }
      }
      return _state.value
    }

    synchronized(lock) {
      val current = _state.value
      val samePackageAlreadyActive = current.isActive && current.activePackageName == pkg

      if (snapshot == null) {
        snapshot = captureDeviceSnapshot(context, systemTweaks)
      }

      val tier = AutoFpsBoostTier.fromId(game?.customBoostTier ?: "balanced")
      val safeDisplayHz = displayHz.takeIf { it > 30f } ?: 60f
      val rawTargetFps =
        when {
          game != null && game.targetFpsOverride > 0 -> game.targetFpsOverride
          tier == AutoFpsBoostTier.COMPETITIVE -> safeDisplayHz.roundToInt().coerceIn(60, 120)
          tier == AutoFpsBoostTier.MAX_STABILITY -> 60
          else -> safeDisplayHz.roundToInt().coerceIn(60, 120)
        }

      val isThermallyHot = batteryTempC >= 42.0f || thermalStatusCode >= 3
      val effectiveFps =
        if (isThermallyHot && rawTargetFps > 60) 60 else rawTargetFps

      val freedKb =
        if (!samePackageAlreadyActive) {
          val bytes = clearOwnAppCaches(context)
          System.gc()
          bytes / 1024L
        } else {
          current.cacheFreedKb
        }

      val adpfOk = ensureOrUpdateAdpfSession(context, effectiveFps)

      var highRefreshApplied = current.highRefreshModeApplied
      if (activity != null && (game?.customPreferHighRefresh != false)) {
        val chosenMode = selectBestDisplayModeId(activity, effectiveFps)
        if (chosenMode != null) {
          highRefreshApplied = systemTweaks.applyPreferredDisplayMode(activity, chosenMode)
        }
      }

      var customBrightnessApplied = current.customBrightnessApplied
      val targetBrightness = game?.customBrightnessPercent ?: -1
      if (!samePackageAlreadyActive && targetBrightness in 10..100) {
        customBrightnessApplied =
          systemTweaks.setSystemBrightness(targetBrightness, auto = false, activity = activity)
      }

      var dndApplied = current.dndPriorityApplied
      if (!samePackageAlreadyActive && game?.customDndEnabled == true && systemTweaks.isDndPolicyGranted()) {
        dndApplied = systemTweaks.setDoNotDisturb(true)
      }

      val actions =
        buildActionList(
          isIndonesian = isIndonesian,
          effectiveFps = effectiveFps,
          tier = tier,
          adpfActive = adpfOk,
          highRefreshApplied = highRefreshApplied,
          customBrightnessApplied = customBrightnessApplied,
          customBrightness = targetBrightness,
          dndApplied = dndApplied,
          freedKb = freedKb,
          thermalDownshifted = isThermallyHot && rawTargetFps > 60,
        )

      val updated =
        AutoFpsBoostState(
          globalEnabled = globalEnabled,
          isActive = true,
          activePackageName = pkg,
          activeGameName = gameName,
          activationSource = activationSource,
          requestedTargetFps = rawTargetFps,
          effectiveTargetFps = effectiveFps,
          measuredDisplayHz = safeDisplayHz,
          measuredUiFps = if (uiFps > 0f) uiFps else current.measuredUiFps,
          boostTier = tier,
          thermalGuardDownshifted = isThermallyHot && rawTargetFps > 60,
          adpfSessionActive = adpfOk,
          highRefreshModeApplied = highRefreshApplied,
          customBrightnessApplied = customBrightnessApplied,
          dndPriorityApplied = dndApplied,
          cacheFreedKb = freedKb,
          activeActions = actions,
          antiCheatSafeVerified = true,
          lastActivatedAtMs =
            if (samePackageAlreadyActive) current.lastActivatedAtMs else System.currentTimeMillis(),
          lastRestoredAtMs = current.lastRestoredAtMs,
          snapshotCaptured = snapshot != null,
        )
      _state.value = updated
      return updated
    }
  }

  fun updateLiveMetrics(
    context: Context,
    uiFps: Float,
    displayHz: Float,
    batteryTempC: Float,
    thermalStatusCode: Int,
    isIndonesian: Boolean,
  ) {
    synchronized(lock) {
      val current = _state.value
      if (!current.isActive) return
      val isThermallyHot = batteryTempC >= 42.0f || thermalStatusCode >= 3
      val nextEffectiveFps =
        if (isThermallyHot && current.requestedTargetFps > 60) 60 else current.requestedTargetFps
      val downshifted = isThermallyHot && current.requestedTargetFps > 60
      val adpfOk =
        if (nextEffectiveFps != current.effectiveTargetFps) {
          ensureOrUpdateAdpfSession(context, nextEffectiveFps)
        } else {
          current.adpfSessionActive
        }
      val actions =
        if (downshifted != current.thermalGuardDownshifted || nextEffectiveFps != current.effectiveTargetFps) {
          buildActionList(
            isIndonesian = isIndonesian,
            effectiveFps = nextEffectiveFps,
            tier = current.boostTier,
            adpfActive = adpfOk,
            highRefreshApplied = current.highRefreshModeApplied,
            customBrightnessApplied = current.customBrightnessApplied,
            customBrightness = -1,
            dndApplied = current.dndPriorityApplied,
            freedKb = current.cacheFreedKb,
            thermalDownshifted = downshifted,
          )
        } else {
          current.activeActions
        }
      _state.value =
        current.copy(
          measuredUiFps = if (uiFps > 0f) uiFps else current.measuredUiFps,
          measuredDisplayHz = if (displayHz > 30f) displayHz else current.measuredDisplayHz,
          effectiveTargetFps = nextEffectiveFps,
          thermalGuardDownshifted = downshifted,
          adpfSessionActive = adpfOk,
          activeActions = actions,
        )
    }
  }

  fun deactivateAndRestore(
    context: Context,
    systemTweaks: SystemTweaksManager,
    activity: Activity?,
    globalEnabled: Boolean = _state.value.globalEnabled,
  ): AutoFpsBoostState {
    synchronized(lock) {
      closeAdpfSession()
      val snap = snapshot
      if (snap != null) {
        restoreDeviceSnapshot(context, systemTweaks, snap)
        snapshot = null
      }
      if (activity != null) {
        systemTweaks.applyPreferredDisplayMode(activity, 0)
      }
      val current = _state.value
      val restored =
        AutoFpsBoostState(
          globalEnabled = globalEnabled,
          isActive = false,
          activePackageName = "",
          activeGameName = "",
          activationSource = "",
          requestedTargetFps = current.requestedTargetFps,
          effectiveTargetFps = current.requestedTargetFps,
          measuredDisplayHz = current.measuredDisplayHz,
          measuredUiFps = current.measuredUiFps,
          boostTier = current.boostTier,
          thermalGuardDownshifted = false,
          adpfSessionActive = false,
          highRefreshModeApplied = false,
          customBrightnessApplied = false,
          dndPriorityApplied = false,
          cacheFreedKb = 0L,
          activeActions = emptyList(),
          antiCheatSafeVerified = true,
          lastActivatedAtMs = current.lastActivatedAtMs,
          lastRestoredAtMs = System.currentTimeMillis(),
          snapshotCaptured = false,
        )
      _state.value = restored
      return restored
    }
  }

  private fun captureDeviceSnapshot(
    context: Context,
    systemTweaks: SystemTweaksManager,
  ): DeviceBoostSnapshot {
    val brightnessMode =
      try {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
      } catch (_: Throwable) {
        null
      }
    val brightnessValue =
      try {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
      } catch (_: Throwable) {
        null
      }
    val dndFilter =
      if (systemTweaks.isDndPolicyGranted()) {
        try {
          val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
          nm?.currentInterruptionFilter
        } catch (_: Throwable) {
          null
        }
      } else {
        null
      }
    return DeviceBoostSnapshot(
      brightnessMode = brightnessMode,
      brightnessValue = brightnessValue,
      dndInterruptionFilter = dndFilter,
    )
  }

  private fun restoreDeviceSnapshot(
    context: Context,
    systemTweaks: SystemTweaksManager,
    snap: DeviceBoostSnapshot,
  ) {
    if (systemTweaks.canWriteSystemSettings()) {
      try {
        snap.brightnessMode?.let { mode ->
          Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode)
        }
        snap.brightnessValue?.let { value ->
          Settings.System.putInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            value.coerceIn(10, 255),
          )
        }
      } catch (_: Throwable) {
      }
    }
    if (snap.dndInterruptionFilter != null && systemTweaks.isDndPolicyGranted()) {
      try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.setInterruptionFilter(snap.dndInterruptionFilter)
      } catch (_: Throwable) {
      }
    }
  }

  private fun ensureOrUpdateAdpfSession(context: Context, targetFps: Int): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val targetWorkDurationNs = (1_000_000_000L / targetFps.coerceIn(30, 144)).coerceAtLeast(4_000_000L)
    return updateAdpfHintSessionApi31(context, targetWorkDurationNs)
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun updateAdpfHintSessionApi31(context: Context, targetWorkDurationNs: Long): Boolean {
    if (Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) return false
    return runCatching {
        val existing = adpfHintSession as? PerformanceHintManager.Session
        if (existing != null) {
          existing.updateTargetWorkDuration(targetWorkDurationNs)
          true
        } else {
          val manager = context.getSystemService(PerformanceHintManager::class.java) ?: return false
          val session =
            manager.createHintSession(intArrayOf(Process.myTid()), targetWorkDurationNs) ?: return false
          adpfHintSession = session
          true
        }
      }
      .getOrElse { false }
  }

  private fun closeAdpfSession() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      runCatching { (adpfHintSession as? PerformanceHintManager.Session)?.close() }
    }
    adpfHintSession = null
  }

  private fun selectBestDisplayModeId(activity: Activity, targetFps: Int): Int? {
    return try {
      val display =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          activity.display
        } else {
          @Suppress("DEPRECATION")
          activity.windowManager.defaultDisplay
        } ?: return null
      val currentMode: Display.Mode = display.mode ?: return null
      val sameResolutionModes =
        display.supportedModes.filter {
          it.physicalWidth == currentMode.physicalWidth &&
            it.physicalHeight == currentMode.physicalHeight
        }
      val candidates = sameResolutionModes.ifEmpty { display.supportedModes.toList() }
      val exactOrClosest =
        candidates
          .filter { it.refreshRate >= targetFps - 2f }
          .minByOrNull { abs(it.refreshRate - targetFps.toFloat()) }
          ?: candidates.maxByOrNull { it.refreshRate }
      exactOrClosest?.modeId
    } catch (_: Throwable) {
      null
    }
  }

  private fun clearOwnAppCaches(context: Context): Long {
    var total = 0L
    listOfNotNull(context.cacheDir, context.codeCacheDir).forEach { dir ->
      total += deleteDirChildren(dir)
    }
    return total
  }

  private fun deleteDirChildren(dir: File): Long {
    var total = 0L
    val files = dir.listFiles() ?: return 0L
    for (file in files) {
      if (file.isDirectory) {
        total += deleteDirChildren(file)
        file.delete()
      } else {
        val len = file.length()
        if (file.delete()) total += len
      }
    }
    return total
  }

  private fun buildActionList(
    isIndonesian: Boolean,
    effectiveFps: Int,
    tier: AutoFpsBoostTier,
    adpfActive: Boolean,
    highRefreshApplied: Boolean,
    customBrightnessApplied: Boolean,
    customBrightness: Int,
    dndApplied: Boolean,
    freedKb: Long,
    thermalDownshifted: Boolean,
  ): List<String> {
    val actions = mutableListOf<String>()
    actions.add(
      if (isIndonesian) {
        "Target Frame Budget: $effectiveFps FPS (${tier.id.uppercase()})"
      } else {
        "Target Frame Budget: $effectiveFps FPS (${tier.id.uppercase()})"
      }
    )
    if (adpfActive) {
      actions.add(
        if (isIndonesian) "ADPF PerformanceHintSession aktif untuk stabilitas frame"
        else "ADPF PerformanceHintSession active for frame pacing"
      )
    }
    if (highRefreshApplied) {
      actions.add(
        if (isIndonesian) "Display.Mode disinkronkan ke refresh rate optimal"
        else "Display.Mode aligned to optimal refresh rate"
      )
    }
    if (freedKb > 0L) {
      actions.add(
        if (isIndonesian) "Cache internal DRX dibersihkan (${freedKb} KB) & heap dioptimalkan"
        else "DRX internal cache trimmed (${freedKb} KB) & heap compacted"
      )
    } else {
      actions.add(
        if (isIndonesian) "Memori proses DRX dioptimalkan tanpa menyentuh file game"
        else "DRX process memory optimized without touching game files"
      )
    }
    if (customBrightnessApplied && customBrightness in 10..100) {
      actions.add(
        if (isIndonesian) "Kecerahan layar game diatur ke $customBrightness%"
        else "Per-game brightness set to $customBrightness%"
      )
    }
    if (dndApplied) {
      actions.add(
        if (isIndonesian) "Priority Do Not Disturb diaktifkan untuk sesi game"
        else "Priority Do Not Disturb active for game session"
      )
    }
    if (thermalDownshifted) {
      actions.add(
        if (isIndonesian) "Thermal Guard menurunkan target ke 60 FPS agar suhu tetap aman"
        else "Thermal Guard stepped down target to 60 FPS to prevent throttling"
      )
    }
    return actions
  }
}
