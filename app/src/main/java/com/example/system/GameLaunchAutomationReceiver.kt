package com.example.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.provider.Settings
import android.util.Log
import com.example.data.db.DrxDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Detects game launch & exit events via explicit/local Broadcasts and queries Room Database
 * (`game_profile_automations` & `games`) to automatically apply and restore per-app Gaming Profile
 * settings (screen brightness, media/ring volume, and Do Not Disturb mode).
 */
class GameLaunchAutomationReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME)?.trim().orEmpty()
    val appName = intent.getStringExtra(EXTRA_APP_NAME)?.trim().orEmpty()
    if (pkg.isBlank() && action == ACTION_GAME_LAUNCHED) return

    val pendingResult = goAsync()
    val appCtx = context.applicationContext
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        when (action) {
          ACTION_GAME_LAUNCHED -> handleGameLaunched(appCtx, pkg, appName.ifBlank { null })
          ACTION_GAME_EXITED -> handleGameExited(appCtx, pkg.ifBlank { null })
        }
      } catch (t: Throwable) {
        Log.e(TAG, "Error handling $action for $pkg", t)
      } finally {
        pendingResult.finish()
      }
    }
  }

  data class AutomationApplySummary(
    val packageName: String,
    val appliedBrightnessPercent: Int? = null,
    val appliedMediaVolumePercent: Int? = null,
    val appliedRingVolumePercent: Int? = null,
    val appliedDnd: Boolean = false,
  )

  companion object {
    private const val TAG = "GameLaunchReceiver"
    const val ACTION_GAME_LAUNCHED = "com.example.drx.ACTION_GAME_LAUNCHED"
    const val ACTION_GAME_EXITED = "com.example.drx.ACTION_GAME_EXITED"
    const val EXTRA_PACKAGE_NAME = "extra_package_name"
    const val EXTRA_APP_NAME = "extra_app_name"

    private const val PREFS_NAME = "drx_game_automation_restore"
    private const val KEY_HAS_SNAPSHOT = "has_snapshot"
    private const val KEY_ACTIVE_PKG = "active_package"
    private const val KEY_AUTO_RESTORE = "auto_restore"
    private const val KEY_PREV_BRIGHTNESS_MODE = "prev_brightness_mode"
    private const val KEY_PREV_BRIGHTNESS_VAL = "prev_brightness_val"
    private const val KEY_PREV_MEDIA_VOL = "prev_media_vol"
    private const val KEY_PREV_RING_VOL = "prev_ring_vol"
    private const val KEY_PREV_DND = "prev_dnd"

    fun createIntentFilter(): IntentFilter =
      IntentFilter().apply {
        addAction(ACTION_GAME_LAUNCHED)
        addAction(ACTION_GAME_EXITED)
      }

    fun dispatchGameLaunchedBroadcast(
      context: Context,
      packageName: String,
      appName: String? = null,
    ) {
      if (packageName.isBlank()) return
      runCatching {
        val intent =
          Intent(context.applicationContext, GameLaunchAutomationReceiver::class.java).apply {
            action = ACTION_GAME_LAUNCHED
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            if (!appName.isNullOrBlank()) {
              putExtra(EXTRA_APP_NAME, appName)
            }
          }
        context.applicationContext.sendBroadcast(intent)
      }.onFailure { e -> Log.w(TAG, "Failed to dispatch ACTION_GAME_LAUNCHED", e) }
    }

    fun dispatchGameExitedBroadcast(context: Context, packageName: String? = null) {
      runCatching {
        val intent =
          Intent(context.applicationContext, GameLaunchAutomationReceiver::class.java).apply {
            action = ACTION_GAME_EXITED
            if (!packageName.isNullOrBlank()) {
              putExtra(EXTRA_PACKAGE_NAME, packageName)
            }
          }
        context.applicationContext.sendBroadcast(intent)
      }.onFailure { e -> Log.w(TAG, "Failed to dispatch ACTION_GAME_EXITED", e) }
    }

    suspend fun handleGameLaunched(
      context: Context,
      packageName: String,
      @Suppress("UNUSED_PARAMETER") fallbackAppName: String? = null,
      database: DrxDatabase = DrxDatabase.getInstance(context),
      tweaksManager: SystemTweaksManager = SystemTweaksManager(context),
    ): AutomationApplySummary? {
      if (packageName.isBlank()) return null

      val automation = database.gameProfileAutomationDao().getByPackage(packageName)
      val game = database.gameDao().getGame(packageName)

      if (automation == null && game == null) return null
      if (automation != null && !automation.enabled) return null

      val targetBrightness =
        when {
          automation != null && automation.brightnessPercent in 5..100 -> automation.brightnessPercent
          game != null && game.customBrightnessPercent in 5..100 -> game.customBrightnessPercent
          else -> -1
        }
      val targetMediaVol = automation?.mediaVolumePercent?.takeIf { it in 0..100 } ?: -1
      val targetRingVol = automation?.ringVolumePercent?.takeIf { it in 0..100 } ?: -1
      val targetDnd =
        (automation?.enableDnd == true) ||
          (automation?.muteNotificationsDuringGame == true) ||
          (game?.customDndEnabled == true)

      val autoRestore = automation?.autoRestoreOnExit ?: true
      val hasAnyChange =
        targetBrightness in 5..100 || targetMediaVol in 0..100 || targetRingVol in 0..100 || targetDnd
      if (!hasAnyChange) return null

      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      if (!prefs.getBoolean(KEY_HAS_SNAPSHOT, false)) {
        val prevMode =
          runCatching {
            Settings.System.getInt(
              context.contentResolver,
              Settings.System.SCREEN_BRIGHTNESS_MODE,
              Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            )
          }.getOrDefault(Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val prevBrightness =
          runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
          }.getOrDefault(128)
        val prevMediaVol = tweaksManager.getStreamVolumePercent(AudioManager.STREAM_MUSIC)
        val prevRingVol = tweaksManager.getStreamVolumePercent(AudioManager.STREAM_RING)
        val prevDnd = tweaksManager.isDndEnabled()

        prefs
          .edit()
          .putBoolean(KEY_HAS_SNAPSHOT, true)
          .putString(KEY_ACTIVE_PKG, packageName)
          .putBoolean(KEY_AUTO_RESTORE, autoRestore)
          .putInt(KEY_PREV_BRIGHTNESS_MODE, prevMode)
          .putInt(KEY_PREV_BRIGHTNESS_VAL, prevBrightness)
          .putInt(KEY_PREV_MEDIA_VOL, prevMediaVol)
          .putInt(KEY_PREV_RING_VOL, prevRingVol)
          .putBoolean(KEY_PREV_DND, prevDnd)
          .apply()
      } else {
        prefs.edit().putString(KEY_ACTIVE_PKG, packageName).putBoolean(KEY_AUTO_RESTORE, autoRestore).apply()
      }

      var appliedBrightness: Int? = null
      if (targetBrightness in 5..100 && tweaksManager.setSystemBrightness(targetBrightness, auto = false)) {
        appliedBrightness = targetBrightness
      }

      var appliedMediaVol: Int? = null
      if (targetMediaVol in 0..100) {
        tweaksManager.setStreamVolumePercent(AudioManager.STREAM_MUSIC, targetMediaVol)
        appliedMediaVol = targetMediaVol
      }

      var appliedRingVol: Int? = null
      if (targetRingVol in 0..100) {
        tweaksManager.setStreamVolumePercent(AudioManager.STREAM_RING, targetRingVol)
        appliedRingVol = targetRingVol
      }

      var appliedDnd = false
      if (targetDnd && tweaksManager.setDoNotDisturb(true)) {
        appliedDnd = true
      }

      Log.d(
        TAG,
        "Applied gaming profile for $packageName: bright=$appliedBrightness mediaVol=$appliedMediaVol ringVol=$appliedRingVol dnd=$appliedDnd",
      )
      return AutomationApplySummary(
        packageName = packageName,
        appliedBrightnessPercent = appliedBrightness,
        appliedMediaVolumePercent = appliedMediaVol,
        appliedRingVolumePercent = appliedRingVol,
        appliedDnd = appliedDnd,
      )
    }

    suspend fun handleGameExited(
      context: Context,
      packageName: String? = null,
      database: DrxDatabase = DrxDatabase.getInstance(context),
      tweaksManager: SystemTweaksManager = SystemTweaksManager(context),
    ): Boolean {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      if (!prefs.getBoolean(KEY_HAS_SNAPSHOT, false)) return false

      val savedPkg = prefs.getString(KEY_ACTIVE_PKG, "").orEmpty()
      if (!packageName.isNullOrBlank() && savedPkg.isNotBlank() && packageName != savedPkg) {
        return false
      }

      val dbAutoRestore =
        if (savedPkg.isNotBlank()) {
          runCatching { database.gameProfileAutomationDao().getByPackage(savedPkg)?.autoRestoreOnExit }.getOrNull()
        } else null
      val shouldRestore = dbAutoRestore ?: prefs.getBoolean(KEY_AUTO_RESTORE, true)

      if (shouldRestore) {
        if (tweaksManager.canWriteSystemSettings()) {
          val prevMode = prefs.getInt(KEY_PREV_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
          val prevVal = prefs.getInt(KEY_PREV_BRIGHTNESS_VAL, 128).coerceIn(10, 255)
          runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, prevMode)
            if (prevMode == Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) {
              Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, prevVal)
            }
          }
        }
        val prevMedia = prefs.getInt(KEY_PREV_MEDIA_VOL, -1)
        if (prevMedia in 0..100) {
          tweaksManager.setStreamVolumePercent(AudioManager.STREAM_MUSIC, prevMedia)
        }
        val prevRing = prefs.getInt(KEY_PREV_RING_VOL, -1)
        if (prevRing in 0..100) {
          tweaksManager.setStreamVolumePercent(AudioManager.STREAM_RING, prevRing)
        }
        val prevDnd = prefs.getBoolean(KEY_PREV_DND, false)
        tweaksManager.setDoNotDisturb(prevDnd)
        Log.d(TAG, "Restored pre-game system settings after $savedPkg exited")
      }

      prefs.edit().clear().apply()
      return shouldRestore
    }
  }
}
