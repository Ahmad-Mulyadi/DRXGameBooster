package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AdaptiveDeviceMode
import com.example.data.model.AnimationIntensity
import com.example.data.model.DrxThemePreset
import com.example.data.model.FloatingPanelStyle
import com.example.data.model.FloatingTriggerStyle
import com.example.data.model.FpsStabilityMode
import com.example.data.model.GamingProfile
import com.example.data.model.HudDisplayMode
import com.example.data.model.HudIconStyle
import com.example.data.model.LanguageMode
import com.example.data.model.LaunchAnimationQuality
import com.example.data.model.ProfileConfig
import com.example.data.model.QuickOverlayProfile
import com.example.data.model.SoundPreset
import com.example.data.model.StatDisplayDensity
import com.example.data.model.TextScalePreset
import com.example.system.DrxKeystoreCryptoManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.drxDataStore: DataStore<Preferences> by preferencesDataStore(name = "drx_prefs")

data class DrxUserPrefs(
  val darkMode: Boolean = true,
  val language: LanguageMode = LanguageMode.INDONESIAN,
  val animationsEnabled: Boolean = true,
  val launchAnimationEnabled: Boolean = true,
  val launchAnimationQuality: LaunchAnimationQuality = LaunchAnimationQuality.HIGH,
  val launchSoundEnabled: Boolean = true,
  val gamesGridView: Boolean = false,
  val activeProfile: GamingProfile = GamingProfile.BALANCED,
  val customBrightnessPercent: Int = 80,
  val customAutoBrightness: Boolean = false,
  val customEnableDnd: Boolean = true,
  val customOrientationMode: Int = 0,
  val customImmersiveMode: Boolean = true,
  val customSoundPreset: SoundPreset = SoundPreset.FPS_FOOTSTEPS,
  val customAutoFloatingSidebar: Boolean = true,
  // Floating Edge Control Center prefs
  val floatingSidebarEnabled: Boolean = false,
  val floatingAlpha: Float = 0.90f,
  val floatingScale: Float = 1.0f,
  val floatingPosX: Int = 0,
  val floatingPosY: Int = 260,
  val floatingEdgeSide: Int = 0, // 0 = Left (Swipe L->R), 1 = Right (Swipe R->L)
  val floatingHandleThicknessDp: Int = 12, // 8..22 dp
  val floatingHandleAlpha: Float = 0.72f, // 0.25..1.0
  val floatingAutoHide: Boolean = true,
  val floatingAutoCloseOnExit: Boolean = false,
  val floatingAutoGameControlEnabled: Boolean = true,
  val floatingHapticsEnabled: Boolean = true,
  val floatingSwipeSensitivity: Float = 1.0f,
  val floatingPinnedApps: Set<String> = emptySet(),
  val floatingLastTab: String = "PERFORMANCE",
  val floatingVisibleStats: Set<String> = setOf("FPS", "CPU", "RAM", "BATTERY", "TEMP", "NETWORK"),
  val floatingGestureDragEnabled: Boolean = true,
  val floatingGestureSwipeExpandEnabled: Boolean = true,
  val floatingAnimationSpeed: Float = 1.0f,
  val miniWindowX: Int = 60,
  val miniWindowY: Int = 180,
  val miniWindowW: Int = 280,
  val miniWindowH: Int = 310,
  val miniWindowAlpha: Float = 0.94f,
  // Custom saved Voice Studio preset
  val customVoicePitch: Float = 1.0f,
  val customVoiceBass: Float = 1.0f,
  val customVoiceTreble: Float = 1.0f,
  val customVoiceEcho: Float = 0f,
  val customVoiceReverb: Float = 0f,
  val customVoiceRobot: Float = 0f,
  // Notifications & boost tracking
  val boostNotificationsEnabled: Boolean = true,
  val timerNotificationsEnabled: Boolean = true,
  val totalBoostCount: Int = 0,
  val lastBoostTimestamp: Long = 0L,
  val gamingModeActive: Boolean = false,
  val supporterAvatarPath: String = "",
  // Update log & Smart Announcement preferences
  val readUpdateVersions: Set<String> = emptySet(),
  val announcementsEnabled: Boolean = true,
  val announcementMinPerDay: Int = 1,
  val announcementMaxPerDay: Int = 4,
  val quietHoursStartHour: Int = 22,
  val quietHoursEndHour: Int = 7,
  val announcementSoundEnabled: Boolean = true,
  val announcementVibrationEnabled: Boolean = true,
  val enabledAnnouncementCategories: Set<String> = emptySet(),
  val recentAnnouncementIds: List<String> = emptyList(),
  val lastAnnouncementCategoryId: String = "",
  val scheduledSlotsSummary: String = "",
  val lastScheduleDateKey: String = "",
  val lastNotificationDate: String = "",
  val dailyNotificationCount: Int = 0,
  val lastNotificationId: String = "",
  val lastNotificationTimestamp: Long = 0L,
  // Customization Center & Theme System
  val themePreset: DrxThemePreset = DrxThemePreset.DRX_DEFAULT,
  val customAccentArgb: Long = 0L,
  val customWallpaperPath: String = "",
  val uiSoundsEnabled: Boolean = false,
  val hapticFeedbackEnabled: Boolean = true,
  // Optional Manual Social Stats fallback & persistent live cache
  val manualYtSubscribers: String = "",
  val manualTtFollowers: String = "",
  val cachedYtMetric: String = "",
  val cachedYtViewCount: String = "",
  val cachedYtVideoCount: String = "",
  val cachedTtMetric: String = "",
  val cachedSupporterTtMetric: String = "",
  val cachedSocialTimestampMs: Long = 0L,
  // Live HUD Overlay & Diagnostics / Storage prefs
  val hudOverlayEnabled: Boolean = false,
  val hudMode: HudDisplayMode = HudDisplayMode.STANDARD,
  val hudOpacity: Float = 0.90f,
  val hudAutoHide: Boolean = false,
  val hudPosX: Int = 24,
  val hudPosY: Int = 140,
  val safRootTreeUri: String = "",
  val lagRamWarningMb: Int = 0, // 0 = auto device-calibrated
  val lagThermalWarningC: Float = 40.0f,
  val lagPingWarningMs: Int = 90,
  val lagStorageWarningMb: Int = 1024,
  // v1.9.0 Game Notification Viewer & Privacy Controls
  val gameNotificationViewerEnabled: Boolean = true,
  val excludedNotificationPackages: Set<String> = emptySet(),
  val customNotificationGamePackages: Set<String> = emptySet(),
  // v1.9.0 Smart Update Center & Skip Policy
  val skippedUpdateVersionCode: Int = 0,
  val updateSkipCount: Int = 0,
  val lastOfferedUpdateVersionCode: Int = 0,
  val customUpdateManifestUrl: String = "",
  val cachedUpdateManifestJson: String = "",
  val lastUpdateCheckAtMs: Long = 0L,
  val lastNotifiedUpdateVersionCode: Int = 0,
  // v1.10.0 Quick Overlay Profile, Media Hub Favorites & Recorder Countdown
  val quickOverlayProfile: QuickOverlayProfile = QuickOverlayProfile.BALANCED,
  val favoriteMediaUris: Set<String> = emptySet(),
  val recorderCountdownSec: Int = 3,
  // v1.25.5 Display Intelligence, Pre-Game Check & Gaming Focus Mode
  val preferredDisplayModeId: Int = 0,
  val preGameCheckBeforeLaunch: Boolean = true,
  val focusSessionTargetMinutes: Int = 45,
  val lastFocusSummaryText: String = "",
  // v1.25.5 DRX Session Guard
  val sessionGuardEnabled: Boolean = true,
  val sessionGuardBreakEnabled: Boolean = true,
  val sessionGuardBreakMinutes: Int = 60,
  val sessionGuardBatteryEnabled: Boolean = true,
  val sessionGuardBatteryLowPct: Int = 20,
  val sessionGuardThermalEnabled: Boolean = true,
  val sessionGuardThermalC: Float = 41.0f,
  val deviceMonitoringActive: Boolean = true,
  // v1.35.0 Customization Studio & Smart Automation
  val floatingPanelStyle: FloatingPanelStyle = FloatingPanelStyle.DRX_GLASS,
  val animationIntensity: AnimationIntensity = AnimationIntensity.FULL,
  val statDisplayDensity: StatDisplayDensity = StatDisplayDensity.DETAILED,
  val textScalePreset: TextScalePreset = TextScalePreset.DEFAULT,
  val hudIconStyle: HudIconStyle = HudIconStyle.NEON_VECTOR,
  val autoRestoreProfileOnExit: Boolean = true,
  val autoStopHudOnSessionEnd: Boolean = false,
  val autoLowBatterySaverPrompt: Boolean = true,
  val autoThermalWarningEnabled: Boolean = true,
  val autoPostSessionReportEnabled: Boolean = true,
  val autoLowStorageAlertEnabled: Boolean = true,
  val savedPreGameProfileId: String = "",
  // v1.35.0 DRX Control & Live Announcement System
  val controlApiBaseUrl: String = "",
  val deviceInstallationId: String = "",
  val remoteMaintenanceEnabled: Boolean = false,
  val remoteMaintenanceTitle: String = "",
  val remoteMaintenanceDesc: String = "",
  val remoteMaintenanceEta: String = "",
  val remoteAnnouncementEnabled: Boolean = true,
  val remotePopupEnabled: Boolean = true,
  val remoteMinimumSupportedVersion: Int = 1,
  val lastRemoteSyncAtMs: Long = 0L,
  val lastPopupShownAtMs: Long = 0L,
  val lastPopupAnnouncementId: String = "",
  val autoFpsBoosterEnabled: Boolean = true,
  // v1.50.0 Performance Engine & Theme HUD Sync
  val hudFollowAppTheme: Boolean = true,
  val fpsStabilityMode: FpsStabilityMode = FpsStabilityMode.BALANCED,
  // v1.60.0 Adaptive Device Mode, Gaming Orb & AI Studio Usage
  val adaptiveDeviceMode: AdaptiveDeviceMode = AdaptiveDeviceMode.AUTO,
  val floatingTriggerStyle: FloatingTriggerStyle = FloatingTriggerStyle.GAMING_ORB,
  val aiPromptUsageCount: Int = 0,
  // DRX Streak Pet companion settings
  val streakPetEnabled: Boolean = true,
  val streakPetPosX: Int = -1,
  val streakPetPosY: Int = -1,
  val streakPetSizeScale: Float = 1.0f,
  val streakPetAlpha: Float = 1.0f,
  val streakPetWardrobeBgId: String = "drx_neon",
  val streakPetDailyMinMinutes: Int = 10,
  val streakPetAnimationsEnabled: Boolean = true,
  val streakPetAutoHideInGames: Boolean = true,
  val streakPetSpeechBubblesEnabled: Boolean = true,
  val streakPetLastNotifiedAtMs: Long = 0L,
) {
  fun resolveProfileConfig(profile: GamingProfile = activeProfile): ProfileConfig =
    when (profile) {
      GamingProfile.PERFORMANCE ->
        ProfileConfig(
          profile = GamingProfile.PERFORMANCE,
          brightnessPercent = 90,
          autoBrightness = false,
          enableDnd = true,
          orientationMode = 0,
          immersiveMode = true,
          soundPreset = SoundPreset.FPS_FOOTSTEPS,
          autoFloatingSidebar = true,
        )
      GamingProfile.BALANCED ->
        ProfileConfig(
          profile = GamingProfile.BALANCED,
          brightnessPercent = 65,
          autoBrightness = true,
          enableDnd = false,
          orientationMode = 0,
          immersiveMode = true,
          soundPreset = SoundPreset.BALANCED,
          autoFloatingSidebar = true,
        )
      GamingProfile.BATTERY_SAVER ->
        ProfileConfig(
          profile = GamingProfile.BATTERY_SAVER,
          brightnessPercent = 40,
          autoBrightness = false,
          enableDnd = false,
          orientationMode = 0,
          immersiveMode = false,
          soundPreset = SoundPreset.BALANCED,
          autoFloatingSidebar = false,
        )
      GamingProfile.CUSTOM ->
        ProfileConfig(
          profile = GamingProfile.CUSTOM,
          brightnessPercent = customBrightnessPercent,
          autoBrightness = customAutoBrightness,
          enableDnd = customEnableDnd,
          orientationMode = customOrientationMode,
          immersiveMode = customImmersiveMode,
          soundPreset = customSoundPreset,
          autoFloatingSidebar = customAutoFloatingSidebar,
        )
    }
}

class DrxPreferences(private val context: Context) {
  private object Keys {
    val DARK_MODE = booleanPreferencesKey("dark_mode")
    val LANGUAGE = stringPreferencesKey("language")
    val ANIMATIONS = booleanPreferencesKey("animations_enabled")
    val LAUNCH_ANIM = booleanPreferencesKey("launch_anim_enabled")
    val LAUNCH_QUALITY = stringPreferencesKey("launch_anim_quality")
    val LAUNCH_SOUND = booleanPreferencesKey("launch_sound_enabled")
    val GAMES_GRID_VIEW = booleanPreferencesKey("games_grid_view")
    val ACTIVE_PROFILE = stringPreferencesKey("active_profile")
    val CUSTOM_BRIGHTNESS = intPreferencesKey("custom_brightness")
    val CUSTOM_AUTO_BRIGHTNESS = booleanPreferencesKey("custom_auto_brightness")
    val CUSTOM_DND = booleanPreferencesKey("custom_dnd")
    val CUSTOM_ORIENTATION = intPreferencesKey("custom_orientation")
    val CUSTOM_IMMERSIVE = booleanPreferencesKey("custom_immersive")
    val CUSTOM_SOUND_PRESET = stringPreferencesKey("custom_sound_preset")
    val CUSTOM_AUTO_SIDEBAR = booleanPreferencesKey("custom_auto_sidebar")
    val FLOATING_ENABLED = booleanPreferencesKey("floating_enabled")
    val FLOATING_ALPHA = floatPreferencesKey("floating_alpha")
    val FLOATING_SCALE = floatPreferencesKey("floating_scale")
    val FLOATING_X = intPreferencesKey("floating_x")
    val FLOATING_Y = intPreferencesKey("floating_y")
    val FLOATING_EDGE_SIDE = intPreferencesKey("floating_edge_side")
    val FLOATING_HANDLE_THICKNESS = intPreferencesKey("floating_handle_thickness")
    val FLOATING_HANDLE_ALPHA = floatPreferencesKey("floating_handle_alpha")
    val FLOATING_AUTO_HIDE = booleanPreferencesKey("floating_auto_hide")
    val FLOATING_AUTO_CLOSE_ON_EXIT = booleanPreferencesKey("floating_auto_close_on_exit")
    val FLOATING_AUTO_GAME_CONTROL = booleanPreferencesKey("floating_auto_game_control")
    val FLOATING_HAPTICS = booleanPreferencesKey("floating_haptics")
    val FLOATING_SWIPE_SENS = floatPreferencesKey("floating_swipe_sens")
    val FLOATING_PINNED_APPS = stringSetPreferencesKey("floating_pinned_apps")
    val FLOATING_LAST_TAB = stringPreferencesKey("floating_last_tab")
    val FLOATING_VISIBLE_STATS = stringSetPreferencesKey("floating_visible_stats")
    val FLOATING_GESTURE_DRAG = booleanPreferencesKey("floating_gesture_drag")
    val FLOATING_GESTURE_SWIPE = booleanPreferencesKey("floating_gesture_swipe")
    val FLOATING_ANIM_SPEED = floatPreferencesKey("floating_anim_speed")
    val MINI_WIN_X = intPreferencesKey("mini_win_x")
    val MINI_WIN_Y = intPreferencesKey("mini_win_y")
    val MINI_WIN_W = intPreferencesKey("mini_win_w")
    val MINI_WIN_H = intPreferencesKey("mini_win_h")
    val MINI_WIN_ALPHA = floatPreferencesKey("mini_win_alpha")
    val CUSTOM_VOICE_PITCH = floatPreferencesKey("custom_voice_pitch")
    val CUSTOM_VOICE_BASS = floatPreferencesKey("custom_voice_bass")
    val CUSTOM_VOICE_TREBLE = floatPreferencesKey("custom_voice_treble")
    val CUSTOM_VOICE_ECHO = floatPreferencesKey("custom_voice_echo")
    val CUSTOM_VOICE_REVERB = floatPreferencesKey("custom_voice_reverb")
    val CUSTOM_VOICE_ROBOT = floatPreferencesKey("custom_voice_robot")
    val BOOST_NOTIFS = booleanPreferencesKey("boost_notifs")
    val TIMER_NOTIFS = booleanPreferencesKey("timer_notifs")
    val TOTAL_BOOSTS = intPreferencesKey("total_boosts")
    val LAST_BOOST_TS = longPreferencesKey("last_boost_ts")
    val GAMING_MODE_ACTIVE = booleanPreferencesKey("gaming_mode_active")
    val SUPPORTER_AVATAR_PATH = stringPreferencesKey("supporter_avatar_path")
    val READ_UPDATE_VERSIONS = stringSetPreferencesKey("read_update_versions")
    val ANNOUNCEMENTS_ENABLED = booleanPreferencesKey("announcements_enabled")
    val ANNOUNCEMENT_MIN_PER_DAY = intPreferencesKey("announcement_min_per_day")
    val ANNOUNCEMENT_MAX_PER_DAY = intPreferencesKey("announcement_max_per_day")
    val QUIET_START_HOUR = intPreferencesKey("quiet_hours_start_hour")
    val QUIET_END_HOUR = intPreferencesKey("quiet_hours_end_hour")
    val ANNOUNCEMENT_SOUND = booleanPreferencesKey("announcement_sound")
    val ANNOUNCEMENT_VIBRATION = booleanPreferencesKey("announcement_vibration")
    val ENABLED_ANNOUNCEMENT_CATS = stringSetPreferencesKey("enabled_announcement_cats")
    val RECENT_ANNOUNCEMENT_IDS = stringPreferencesKey("recent_announcement_ids")
    val LAST_ANNOUNCEMENT_CAT = stringPreferencesKey("last_announcement_cat")
    val SCHEDULED_SLOTS_SUMMARY = stringPreferencesKey("scheduled_slots_summary")
    val LAST_SCHEDULE_DATE_KEY = stringPreferencesKey("last_schedule_date_key")
    val LAST_NOTIFICATION_DATE = stringPreferencesKey("last_notification_date")
    val DAILY_NOTIFICATION_COUNT = intPreferencesKey("daily_notification_count")
    val LAST_NOTIFICATION_ID = stringPreferencesKey("last_notification_id")
    val LAST_NOTIFICATION_TIMESTAMP = longPreferencesKey("last_notification_timestamp")
    val THEME_PRESET = stringPreferencesKey("theme_preset")
    val CUSTOM_ACCENT_ARGB = longPreferencesKey("custom_accent_argb")
    val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
    val UI_SOUNDS_ENABLED = booleanPreferencesKey("ui_sounds_enabled")
    val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
    val MANUAL_YT_SUBS = stringPreferencesKey("manual_yt_subs")
    val MANUAL_TT_FOLLOWERS = stringPreferencesKey("manual_tt_followers")
    val CACHED_YT_METRIC = stringPreferencesKey("cached_yt_metric")
    val CACHED_YT_VIEW_COUNT = stringPreferencesKey("cached_yt_view_count")
    val CACHED_YT_VIDEO_COUNT = stringPreferencesKey("cached_yt_video_count")
    val CACHED_TT_METRIC = stringPreferencesKey("cached_tt_metric")
    val CACHED_SUPPORTER_TT_METRIC = stringPreferencesKey("cached_supporter_tt_metric")
    val CACHED_SOCIAL_TS_MS = longPreferencesKey("cached_social_ts_ms")
    val HUD_OVERLAY_ENABLED = booleanPreferencesKey("hud_overlay_enabled")
    val HUD_MODE = stringPreferencesKey("hud_mode")
    val HUD_OPACITY = floatPreferencesKey("hud_opacity")
    val HUD_AUTO_HIDE = booleanPreferencesKey("hud_auto_hide")
    val HUD_POS_X = intPreferencesKey("hud_pos_x")
    val HUD_POS_Y = intPreferencesKey("hud_pos_y")
    val SAF_ROOT_TREE_URI = stringPreferencesKey("saf_root_tree_uri")
    val LAG_RAM_WARNING_MB = intPreferencesKey("lag_ram_warning_mb")
    val LAG_THERMAL_WARNING_C = floatPreferencesKey("lag_thermal_warning_c")
    val LAG_PING_WARNING_MS = intPreferencesKey("lag_ping_warning_ms")
    val LAG_STORAGE_WARNING_MB = intPreferencesKey("lag_storage_warning_mb")
    val GAME_NOTIF_VIEWER_ENABLED = booleanPreferencesKey("game_notif_viewer_enabled")
    val EXCLUDED_NOTIF_PACKAGES = stringSetPreferencesKey("excluded_notif_packages")
    val CUSTOM_NOTIF_GAME_PACKAGES = stringSetPreferencesKey("custom_notif_game_packages")
    val SKIPPED_UPDATE_VERSION_CODE = intPreferencesKey("skipped_update_version_code")
    val UPDATE_SKIP_COUNT = intPreferencesKey("update_skip_count")
    val LAST_OFFERED_UPDATE_VC = intPreferencesKey("last_offered_update_vc")
    val CUSTOM_UPDATE_MANIFEST_URL = stringPreferencesKey("custom_update_manifest_url")
    val CACHED_UPDATE_MANIFEST_JSON = stringPreferencesKey("cached_update_manifest_json")
    val LAST_UPDATE_CHECK_AT_MS = longPreferencesKey("last_update_check_at_ms")
    val LAST_NOTIFIED_UPDATE_VC = intPreferencesKey("last_notified_update_vc")
    val QUICK_OVERLAY_PROFILE = stringPreferencesKey("quick_overlay_profile")
    val FAVORITE_MEDIA_URIS = stringSetPreferencesKey("favorite_media_uris")
    val RECORDER_COUNTDOWN_SEC = intPreferencesKey("recorder_countdown_sec")
    val PREFERRED_DISPLAY_MODE_ID = intPreferencesKey("preferred_display_mode_id")
    val PRE_GAME_CHECK_BEFORE_LAUNCH = booleanPreferencesKey("pre_game_check_before_launch")
    val FOCUS_SESSION_TARGET_MIN = intPreferencesKey("focus_session_target_min")
    val LAST_FOCUS_SUMMARY_TEXT = stringPreferencesKey("last_focus_summary_text")
    val SESSION_GUARD_ENABLED = booleanPreferencesKey("session_guard_enabled")
    val SESSION_GUARD_BREAK_ENABLED = booleanPreferencesKey("session_guard_break_enabled")
    val SESSION_GUARD_BREAK_MIN = intPreferencesKey("session_guard_break_min")
    val SESSION_GUARD_BATTERY_ENABLED = booleanPreferencesKey("session_guard_battery_enabled")
    val SESSION_GUARD_BATTERY_LOW_PCT = intPreferencesKey("session_guard_battery_low_pct")
    val SESSION_GUARD_THERMAL_ENABLED = booleanPreferencesKey("session_guard_thermal_enabled")
    val SESSION_GUARD_THERMAL_C = floatPreferencesKey("session_guard_thermal_c")
    val DEVICE_MONITORING_ACTIVE = booleanPreferencesKey("device_monitoring_active")
    val FLOATING_PANEL_STYLE = stringPreferencesKey("floating_panel_style")
    val ANIMATION_INTENSITY = stringPreferencesKey("animation_intensity")
    val STAT_DISPLAY_DENSITY = stringPreferencesKey("stat_display_density")
    val TEXT_SCALE_PRESET = stringPreferencesKey("text_scale_preset")
    val HUD_ICON_STYLE = stringPreferencesKey("hud_icon_style")
    val AUTO_RESTORE_PROFILE_ON_EXIT = booleanPreferencesKey("auto_restore_profile_on_exit")
    val AUTO_STOP_HUD_ON_SESSION_END = booleanPreferencesKey("auto_stop_hud_on_session_end")
    val AUTO_LOW_BATTERY_SAVER_PROMPT = booleanPreferencesKey("auto_low_battery_saver_prompt")
    val AUTO_THERMAL_WARNING_ENABLED = booleanPreferencesKey("auto_thermal_warning_enabled")
    val AUTO_POST_SESSION_REPORT_ENABLED = booleanPreferencesKey("auto_post_session_report_enabled")
    val AUTO_LOW_STORAGE_ALERT_ENABLED = booleanPreferencesKey("auto_low_storage_alert_enabled")
    val SAVED_PRE_GAME_PROFILE_ID = stringPreferencesKey("saved_pre_game_profile_id")
    val CONTROL_API_BASE_URL = stringPreferencesKey("control_api_base_url")
    val DEVICE_INSTALLATION_ID = stringPreferencesKey("device_installation_id")
    val REMOTE_MAINTENANCE_ENABLED = booleanPreferencesKey("remote_maintenance_enabled")
    val REMOTE_MAINTENANCE_TITLE = stringPreferencesKey("remote_maintenance_title")
    val REMOTE_MAINTENANCE_DESC = stringPreferencesKey("remote_maintenance_desc")
    val REMOTE_MAINTENANCE_ETA = stringPreferencesKey("remote_maintenance_eta")
    val REMOTE_ANNOUNCEMENT_ENABLED = booleanPreferencesKey("remote_announcement_enabled")
    val REMOTE_POPUP_ENABLED = booleanPreferencesKey("remote_popup_enabled")
    val REMOTE_MIN_SUPPORTED_VERSION = intPreferencesKey("remote_min_supported_version")
    val LAST_REMOTE_SYNC_AT_MS = longPreferencesKey("last_remote_sync_at_ms")
    val LAST_POPUP_SHOWN_AT_MS = longPreferencesKey("last_popup_shown_at_ms")
    val LAST_POPUP_ANNOUNCEMENT_ID = stringPreferencesKey("last_popup_announcement_id")
    val AUTO_FPS_BOOSTER_ENABLED = booleanPreferencesKey("auto_fps_booster_enabled")
    val HUD_FOLLOW_APP_THEME = booleanPreferencesKey("hud_follow_app_theme")
    val FPS_STABILITY_MODE = stringPreferencesKey("fps_stability_mode")
    val ADAPTIVE_DEVICE_MODE = stringPreferencesKey("adaptive_device_mode")
    val FLOATING_TRIGGER_STYLE = stringPreferencesKey("floating_trigger_style")
    val AI_PROMPT_USAGE_COUNT = intPreferencesKey("ai_prompt_usage_count")
    val STREAK_PET_ENABLED = booleanPreferencesKey("streak_pet_enabled")
    val STREAK_PET_POS_X = intPreferencesKey("streak_pet_pos_x")
    val STREAK_PET_POS_Y = intPreferencesKey("streak_pet_pos_y")
    val STREAK_PET_SIZE_SCALE = floatPreferencesKey("streak_pet_size_scale")
    val STREAK_PET_ALPHA = floatPreferencesKey("streak_pet_alpha")
    val STREAK_PET_WARDROBE_BG = stringPreferencesKey("streak_pet_wardrobe_bg")
    val STREAK_PET_DAILY_MIN_MINUTES = intPreferencesKey("streak_pet_daily_min_minutes")
    val STREAK_PET_ANIMATIONS_ENABLED = booleanPreferencesKey("streak_pet_animations_enabled")
    val STREAK_PET_AUTO_HIDE_IN_GAMES = booleanPreferencesKey("streak_pet_auto_hide_in_games")
    val STREAK_PET_SPEECH_BUBBLES = booleanPreferencesKey("streak_pet_speech_bubbles")
    val STREAK_PET_LAST_NOTIFIED_MS = longPreferencesKey("streak_pet_last_notified_ms")
  }

  val prefsFlow: Flow<DrxUserPrefs> =
    context.drxDataStore.data.map { p ->
      DrxUserPrefs(
        darkMode = p[Keys.DARK_MODE] ?: true,
        language =
          LanguageMode.entries.find { it.code == p[Keys.LANGUAGE] } ?: LanguageMode.INDONESIAN,
        animationsEnabled = p[Keys.ANIMATIONS] ?: true,
        launchAnimationEnabled = p[Keys.LAUNCH_ANIM] ?: true,
        launchAnimationQuality =
          LaunchAnimationQuality.entries.find { it.id == p[Keys.LAUNCH_QUALITY] }
            ?: LaunchAnimationQuality.HIGH,
        launchSoundEnabled = p[Keys.LAUNCH_SOUND] ?: true,
        gamesGridView = p[Keys.GAMES_GRID_VIEW] ?: false,
        activeProfile =
          GamingProfile.entries.find { it.id == p[Keys.ACTIVE_PROFILE] }
            ?: GamingProfile.BALANCED,
        customBrightnessPercent = p[Keys.CUSTOM_BRIGHTNESS] ?: 80,
        customAutoBrightness = p[Keys.CUSTOM_AUTO_BRIGHTNESS] ?: false,
        customEnableDnd = p[Keys.CUSTOM_DND] ?: true,
        customOrientationMode = p[Keys.CUSTOM_ORIENTATION] ?: 0,
        customImmersiveMode = p[Keys.CUSTOM_IMMERSIVE] ?: true,
        customSoundPreset =
          SoundPreset.entries.find { it.id == p[Keys.CUSTOM_SOUND_PRESET] }
            ?: SoundPreset.FPS_FOOTSTEPS,
        customAutoFloatingSidebar = p[Keys.CUSTOM_AUTO_SIDEBAR] ?: true,
        floatingSidebarEnabled = p[Keys.FLOATING_ENABLED] ?: false,
        floatingAlpha = p[Keys.FLOATING_ALPHA] ?: 0.90f,
        floatingScale = p[Keys.FLOATING_SCALE] ?: 1.0f,
        floatingPosX = p[Keys.FLOATING_X] ?: 0,
        floatingPosY = p[Keys.FLOATING_Y] ?: 260,
        floatingEdgeSide = p[Keys.FLOATING_EDGE_SIDE] ?: 0,
        floatingHandleThicknessDp = p[Keys.FLOATING_HANDLE_THICKNESS] ?: 12,
        floatingHandleAlpha = p[Keys.FLOATING_HANDLE_ALPHA] ?: 0.72f,
        floatingAutoHide = p[Keys.FLOATING_AUTO_HIDE] ?: true,
        floatingAutoCloseOnExit = p[Keys.FLOATING_AUTO_CLOSE_ON_EXIT] ?: false,
        floatingAutoGameControlEnabled = p[Keys.FLOATING_AUTO_GAME_CONTROL] ?: true,
        floatingHapticsEnabled = p[Keys.FLOATING_HAPTICS] ?: true,
        floatingSwipeSensitivity = p[Keys.FLOATING_SWIPE_SENS] ?: 1.0f,
        floatingPinnedApps = p[Keys.FLOATING_PINNED_APPS] ?: emptySet(),
        floatingLastTab = p[Keys.FLOATING_LAST_TAB] ?: "PERFORMANCE",
        floatingVisibleStats =
          p[Keys.FLOATING_VISIBLE_STATS]?.takeIf { it.isNotEmpty() }
            ?: setOf("FPS", "CPU", "RAM", "BATTERY", "TEMP", "NETWORK"),
        floatingGestureDragEnabled = p[Keys.FLOATING_GESTURE_DRAG] ?: true,
        floatingGestureSwipeExpandEnabled = p[Keys.FLOATING_GESTURE_SWIPE] ?: true,
        floatingAnimationSpeed = (p[Keys.FLOATING_ANIM_SPEED] ?: 1.0f).coerceIn(0.5f, 1.5f),
        miniWindowX = p[Keys.MINI_WIN_X] ?: 60,
        miniWindowY = p[Keys.MINI_WIN_Y] ?: 180,
        miniWindowW = p[Keys.MINI_WIN_W] ?: 280,
        miniWindowH = p[Keys.MINI_WIN_H] ?: 310,
        miniWindowAlpha = p[Keys.MINI_WIN_ALPHA] ?: 0.94f,
        customVoicePitch = p[Keys.CUSTOM_VOICE_PITCH] ?: 1.0f,
        customVoiceBass = p[Keys.CUSTOM_VOICE_BASS] ?: 1.0f,
        customVoiceTreble = p[Keys.CUSTOM_VOICE_TREBLE] ?: 1.0f,
        customVoiceEcho = p[Keys.CUSTOM_VOICE_ECHO] ?: 0f,
        customVoiceReverb = p[Keys.CUSTOM_VOICE_REVERB] ?: 0f,
        customVoiceRobot = p[Keys.CUSTOM_VOICE_ROBOT] ?: 0f,
        boostNotificationsEnabled = p[Keys.BOOST_NOTIFS] ?: true,
        timerNotificationsEnabled = p[Keys.TIMER_NOTIFS] ?: true,
        totalBoostCount = p[Keys.TOTAL_BOOSTS] ?: 0,
        lastBoostTimestamp = p[Keys.LAST_BOOST_TS] ?: 0L,
        gamingModeActive = p[Keys.GAMING_MODE_ACTIVE] ?: false,
        supporterAvatarPath = p[Keys.SUPPORTER_AVATAR_PATH] ?: "",
        readUpdateVersions = p[Keys.READ_UPDATE_VERSIONS] ?: emptySet(),
        announcementsEnabled = p[Keys.ANNOUNCEMENTS_ENABLED] ?: true,
        announcementMinPerDay = (p[Keys.ANNOUNCEMENT_MIN_PER_DAY] ?: 1).coerceIn(1, 4),
        announcementMaxPerDay = (p[Keys.ANNOUNCEMENT_MAX_PER_DAY] ?: 4).coerceIn(1, 4),
        quietHoursStartHour = (p[Keys.QUIET_START_HOUR] ?: 22).coerceIn(0, 23),
        quietHoursEndHour = (p[Keys.QUIET_END_HOUR] ?: 7).coerceIn(0, 23),
        announcementSoundEnabled = p[Keys.ANNOUNCEMENT_SOUND] ?: true,
        announcementVibrationEnabled = p[Keys.ANNOUNCEMENT_VIBRATION] ?: true,
        enabledAnnouncementCategories = p[Keys.ENABLED_ANNOUNCEMENT_CATS] ?: emptySet(),
        recentAnnouncementIds =
          (p[Keys.RECENT_ANNOUNCEMENT_IDS] ?: "")
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() },
        lastAnnouncementCategoryId = p[Keys.LAST_ANNOUNCEMENT_CAT] ?: "",
        scheduledSlotsSummary = p[Keys.SCHEDULED_SLOTS_SUMMARY] ?: "",
        lastScheduleDateKey = p[Keys.LAST_SCHEDULE_DATE_KEY] ?: "",
        lastNotificationDate = p[Keys.LAST_NOTIFICATION_DATE] ?: "",
        dailyNotificationCount = (p[Keys.DAILY_NOTIFICATION_COUNT] ?: 0).coerceAtLeast(0),
        lastNotificationId = p[Keys.LAST_NOTIFICATION_ID] ?: "",
        lastNotificationTimestamp = p[Keys.LAST_NOTIFICATION_TIMESTAMP] ?: 0L,
        themePreset =
          DrxThemePreset.entries.find { it.id == p[Keys.THEME_PRESET] } ?: DrxThemePreset.DRX_DEFAULT,
        customAccentArgb = p[Keys.CUSTOM_ACCENT_ARGB] ?: 0L,
        customWallpaperPath = p[Keys.CUSTOM_WALLPAPER_PATH] ?: "",
        uiSoundsEnabled = p[Keys.UI_SOUNDS_ENABLED] ?: false,
        hapticFeedbackEnabled = p[Keys.HAPTIC_FEEDBACK_ENABLED] ?: true,
        manualYtSubscribers = p[Keys.MANUAL_YT_SUBS] ?: "",
        manualTtFollowers = p[Keys.MANUAL_TT_FOLLOWERS] ?: "",
        cachedYtMetric = p[Keys.CACHED_YT_METRIC] ?: "",
        cachedYtViewCount = p[Keys.CACHED_YT_VIEW_COUNT] ?: "",
        cachedYtVideoCount = p[Keys.CACHED_YT_VIDEO_COUNT] ?: "",
        cachedTtMetric = p[Keys.CACHED_TT_METRIC] ?: "",
        cachedSupporterTtMetric = p[Keys.CACHED_SUPPORTER_TT_METRIC] ?: "",
        cachedSocialTimestampMs = p[Keys.CACHED_SOCIAL_TS_MS] ?: 0L,
        hudOverlayEnabled = p[Keys.HUD_OVERLAY_ENABLED] ?: false,
        hudMode = HudDisplayMode.entries.find { it.id == p[Keys.HUD_MODE] } ?: HudDisplayMode.STANDARD,
        hudOpacity = (p[Keys.HUD_OPACITY] ?: 0.90f).coerceIn(0.35f, 1.0f),
        hudAutoHide = p[Keys.HUD_AUTO_HIDE] ?: false,
        hudPosX = p[Keys.HUD_POS_X] ?: 24,
        hudPosY = p[Keys.HUD_POS_Y] ?: 140,
        safRootTreeUri = p[Keys.SAF_ROOT_TREE_URI] ?: "",
        lagRamWarningMb = (p[Keys.LAG_RAM_WARNING_MB] ?: 0).coerceIn(0, 8192),
        lagThermalWarningC = (p[Keys.LAG_THERMAL_WARNING_C] ?: 40.0f).coerceIn(34f, 52f),
        lagPingWarningMs = (p[Keys.LAG_PING_WARNING_MS] ?: 90).coerceIn(20, 400),
        lagStorageWarningMb = (p[Keys.LAG_STORAGE_WARNING_MB] ?: 1024).coerceIn(200, 16384),
        gameNotificationViewerEnabled = p[Keys.GAME_NOTIF_VIEWER_ENABLED] ?: true,
        excludedNotificationPackages = p[Keys.EXCLUDED_NOTIF_PACKAGES] ?: emptySet(),
        customNotificationGamePackages = p[Keys.CUSTOM_NOTIF_GAME_PACKAGES] ?: emptySet(),
        skippedUpdateVersionCode = p[Keys.SKIPPED_UPDATE_VERSION_CODE] ?: 0,
        updateSkipCount = (p[Keys.UPDATE_SKIP_COUNT] ?: 0).coerceAtLeast(0),
        lastOfferedUpdateVersionCode = p[Keys.LAST_OFFERED_UPDATE_VC] ?: 0,
        customUpdateManifestUrl = p[Keys.CUSTOM_UPDATE_MANIFEST_URL] ?: "",
        cachedUpdateManifestJson = p[Keys.CACHED_UPDATE_MANIFEST_JSON] ?: "",
        lastUpdateCheckAtMs = p[Keys.LAST_UPDATE_CHECK_AT_MS] ?: 0L,
        lastNotifiedUpdateVersionCode = p[Keys.LAST_NOTIFIED_UPDATE_VC] ?: 0,
        quickOverlayProfile = QuickOverlayProfile.fromId(p[Keys.QUICK_OVERLAY_PROFILE] ?: ""),
        favoriteMediaUris = p[Keys.FAVORITE_MEDIA_URIS] ?: emptySet(),
        recorderCountdownSec = (p[Keys.RECORDER_COUNTDOWN_SEC] ?: 3).coerceIn(0, 10),
        preferredDisplayModeId = (p[Keys.PREFERRED_DISPLAY_MODE_ID] ?: 0).coerceAtLeast(0),
        preGameCheckBeforeLaunch = p[Keys.PRE_GAME_CHECK_BEFORE_LAUNCH] ?: true,
        focusSessionTargetMinutes = (p[Keys.FOCUS_SESSION_TARGET_MIN] ?: 45).coerceIn(5, 240),
        lastFocusSummaryText = p[Keys.LAST_FOCUS_SUMMARY_TEXT] ?: "",
        sessionGuardEnabled = p[Keys.SESSION_GUARD_ENABLED] ?: true,
        sessionGuardBreakEnabled = p[Keys.SESSION_GUARD_BREAK_ENABLED] ?: true,
        sessionGuardBreakMinutes = (p[Keys.SESSION_GUARD_BREAK_MIN] ?: 60).coerceIn(15, 180),
        sessionGuardBatteryEnabled = p[Keys.SESSION_GUARD_BATTERY_ENABLED] ?: true,
        sessionGuardBatteryLowPct = (p[Keys.SESSION_GUARD_BATTERY_LOW_PCT] ?: 20).coerceIn(10, 45),
        sessionGuardThermalEnabled = p[Keys.SESSION_GUARD_THERMAL_ENABLED] ?: true,
        sessionGuardThermalC = (p[Keys.SESSION_GUARD_THERMAL_C] ?: 41.0f).coerceIn(36.0f, 47.0f),
        deviceMonitoringActive = p[Keys.DEVICE_MONITORING_ACTIVE] ?: true,
        floatingPanelStyle = FloatingPanelStyle.fromId(p[Keys.FLOATING_PANEL_STYLE] ?: ""),
        animationIntensity = AnimationIntensity.fromId(p[Keys.ANIMATION_INTENSITY] ?: ""),
        statDisplayDensity = StatDisplayDensity.fromId(p[Keys.STAT_DISPLAY_DENSITY] ?: ""),
        textScalePreset = TextScalePreset.fromId(p[Keys.TEXT_SCALE_PRESET] ?: ""),
        hudIconStyle = HudIconStyle.fromId(p[Keys.HUD_ICON_STYLE] ?: ""),
        autoRestoreProfileOnExit = p[Keys.AUTO_RESTORE_PROFILE_ON_EXIT] ?: true,
        autoStopHudOnSessionEnd = p[Keys.AUTO_STOP_HUD_ON_SESSION_END] ?: false,
        autoLowBatterySaverPrompt = p[Keys.AUTO_LOW_BATTERY_SAVER_PROMPT] ?: true,
        autoThermalWarningEnabled = p[Keys.AUTO_THERMAL_WARNING_ENABLED] ?: true,
        autoPostSessionReportEnabled = p[Keys.AUTO_POST_SESSION_REPORT_ENABLED] ?: true,
        autoLowStorageAlertEnabled = p[Keys.AUTO_LOW_STORAGE_ALERT_ENABLED] ?: true,
        savedPreGameProfileId = p[Keys.SAVED_PRE_GAME_PROFILE_ID] ?: "",
        controlApiBaseUrl = DrxKeystoreCryptoManager.decrypt(context, p[Keys.CONTROL_API_BASE_URL].orEmpty()),
        deviceInstallationId = DrxKeystoreCryptoManager.decrypt(context, p[Keys.DEVICE_INSTALLATION_ID].orEmpty()),
        remoteMaintenanceEnabled = p[Keys.REMOTE_MAINTENANCE_ENABLED] ?: false,
        remoteMaintenanceTitle = p[Keys.REMOTE_MAINTENANCE_TITLE] ?: "",
        remoteMaintenanceDesc = p[Keys.REMOTE_MAINTENANCE_DESC] ?: "",
        remoteMaintenanceEta = p[Keys.REMOTE_MAINTENANCE_ETA] ?: "",
        remoteAnnouncementEnabled = p[Keys.REMOTE_ANNOUNCEMENT_ENABLED] ?: true,
        remotePopupEnabled = p[Keys.REMOTE_POPUP_ENABLED] ?: true,
        remoteMinimumSupportedVersion = (p[Keys.REMOTE_MIN_SUPPORTED_VERSION] ?: 1).coerceAtLeast(1),
        lastRemoteSyncAtMs = p[Keys.LAST_REMOTE_SYNC_AT_MS] ?: 0L,
        lastPopupShownAtMs = p[Keys.LAST_POPUP_SHOWN_AT_MS] ?: 0L,
        lastPopupAnnouncementId = p[Keys.LAST_POPUP_ANNOUNCEMENT_ID] ?: "",
        autoFpsBoosterEnabled = p[Keys.AUTO_FPS_BOOSTER_ENABLED] ?: true,
        hudFollowAppTheme = p[Keys.HUD_FOLLOW_APP_THEME] ?: true,
        fpsStabilityMode = FpsStabilityMode.fromId(p[Keys.FPS_STABILITY_MODE] ?: ""),
        adaptiveDeviceMode = AdaptiveDeviceMode.fromId(p[Keys.ADAPTIVE_DEVICE_MODE] ?: ""),
        floatingTriggerStyle = FloatingTriggerStyle.fromId(p[Keys.FLOATING_TRIGGER_STYLE] ?: ""),
        aiPromptUsageCount = (p[Keys.AI_PROMPT_USAGE_COUNT] ?: 0).coerceAtLeast(0),
        streakPetEnabled = p[Keys.STREAK_PET_ENABLED] ?: true,
        streakPetPosX = p[Keys.STREAK_PET_POS_X] ?: -1,
        streakPetPosY = p[Keys.STREAK_PET_POS_Y] ?: -1,
        streakPetSizeScale = (p[Keys.STREAK_PET_SIZE_SCALE] ?: 1.0f).coerceIn(0.65f, 1.45f),
        streakPetAlpha = (p[Keys.STREAK_PET_ALPHA] ?: 1.0f).coerceIn(0.35f, 1.0f),
        streakPetWardrobeBgId = p[Keys.STREAK_PET_WARDROBE_BG] ?: "drx_neon",
        streakPetDailyMinMinutes = (p[Keys.STREAK_PET_DAILY_MIN_MINUTES] ?: 10).coerceIn(1, 60),
        streakPetAnimationsEnabled = p[Keys.STREAK_PET_ANIMATIONS_ENABLED] ?: true,
        streakPetAutoHideInGames = p[Keys.STREAK_PET_AUTO_HIDE_IN_GAMES] ?: true,
        streakPetSpeechBubblesEnabled = p[Keys.STREAK_PET_SPEECH_BUBBLES] ?: true,
        streakPetLastNotifiedAtMs = p[Keys.STREAK_PET_LAST_NOTIFIED_MS] ?: 0L,
      )
    }

  suspend fun setDarkMode(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.DARK_MODE] = enabled }
  }

  suspend fun setLanguage(mode: LanguageMode) {
    context.drxDataStore.edit { it[Keys.LANGUAGE] = mode.code }
  }

  suspend fun setAnimationsEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.ANIMATIONS] = enabled }
  }

  suspend fun setLaunchAnimationEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.LAUNCH_ANIM] = enabled }
  }

  suspend fun setLaunchAnimationQuality(quality: LaunchAnimationQuality) {
    context.drxDataStore.edit { it[Keys.LAUNCH_QUALITY] = quality.id }
  }

  suspend fun setLaunchSoundEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.LAUNCH_SOUND] = enabled }
  }

  suspend fun setGamesGridView(grid: Boolean) {
    context.drxDataStore.edit { it[Keys.GAMES_GRID_VIEW] = grid }
  }

  suspend fun setActiveProfile(profile: GamingProfile) {
    context.drxDataStore.edit { it[Keys.ACTIVE_PROFILE] = profile.id }
  }

  suspend fun updateCustomConfig(config: ProfileConfig) {
    context.drxDataStore.edit {
      it[Keys.CUSTOM_BRIGHTNESS] = config.brightnessPercent
      it[Keys.CUSTOM_AUTO_BRIGHTNESS] = config.autoBrightness
      it[Keys.CUSTOM_DND] = config.enableDnd
      it[Keys.CUSTOM_ORIENTATION] = config.orientationMode
      it[Keys.CUSTOM_IMMERSIVE] = config.immersiveMode
      it[Keys.CUSTOM_SOUND_PRESET] = config.soundPreset.id
      it[Keys.CUSTOM_AUTO_SIDEBAR] = config.autoFloatingSidebar
    }
  }

  suspend fun setFloatingEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.FLOATING_ENABLED] = enabled }
  }

  suspend fun setFloatingAutoCloseOnExit(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.FLOATING_AUTO_CLOSE_ON_EXIT] = enabled }
  }

  suspend fun setFloatingAutoGameControl(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.FLOATING_AUTO_GAME_CONTROL] = enabled }
  }

  suspend fun setFloatingAppearance(alpha: Float, scale: Float) {
    context.drxDataStore.edit {
      it[Keys.FLOATING_ALPHA] = alpha.coerceIn(0.35f, 1.0f)
      it[Keys.FLOATING_SCALE] = scale.coerceIn(0.8f, 1.3f)
    }
  }

  suspend fun setFloatingPosition(x: Int, y: Int) {
    context.drxDataStore.edit {
      it[Keys.FLOATING_X] = x
      it[Keys.FLOATING_Y] = y
    }
  }

  suspend fun setFloatingEdgeConfig(
    edgeSide: Int,
    handleThicknessDp: Int,
    handleAlpha: Float,
    autoHide: Boolean,
    haptics: Boolean,
    swipeSensitivity: Float,
  ) {
    context.drxDataStore.edit {
      it[Keys.FLOATING_EDGE_SIDE] = edgeSide.coerceIn(0, 1)
      it[Keys.FLOATING_HANDLE_THICKNESS] = handleThicknessDp.coerceIn(8, 24)
      it[Keys.FLOATING_HANDLE_ALPHA] = handleAlpha.coerceIn(0.25f, 1.0f)
      it[Keys.FLOATING_AUTO_HIDE] = autoHide
      it[Keys.FLOATING_HAPTICS] = haptics
      it[Keys.FLOATING_SWIPE_SENS] = swipeSensitivity.coerceIn(0.6f, 1.5f)
    }
  }

  suspend fun togglePinnedFloatingApp(packageName: String) {
    context.drxDataStore.edit { prefs ->
      val current = prefs[Keys.FLOATING_PINNED_APPS]?.toMutableSet() ?: mutableSetOf()
      if (!current.add(packageName)) {
        current.remove(packageName)
      }
      prefs[Keys.FLOATING_PINNED_APPS] = current
    }
  }

  suspend fun setFloatingLastTab(tabName: String) {
    context.drxDataStore.edit { it[Keys.FLOATING_LAST_TAB] = tabName }
  }

  suspend fun setFloatingVisibleStats(stats: Set<String>) {
    if (stats.isEmpty()) return
    context.drxDataStore.edit { it[Keys.FLOATING_VISIBLE_STATS] = stats }
  }

  suspend fun setFloatingGestureAndAnimConfig(
    dragEnabled: Boolean? = null,
    swipeExpandEnabled: Boolean? = null,
    animationSpeed: Float? = null,
  ) {
    context.drxDataStore.edit { p ->
      dragEnabled?.let { p[Keys.FLOATING_GESTURE_DRAG] = it }
      swipeExpandEnabled?.let { p[Keys.FLOATING_GESTURE_SWIPE] = it }
      animationSpeed?.let { p[Keys.FLOATING_ANIM_SPEED] = it.coerceIn(0.5f, 1.5f) }
    }
  }

  suspend fun setMiniWindowBounds(x: Int, y: Int, w: Int, h: Int, alpha: Float) {
    context.drxDataStore.edit {
      it[Keys.MINI_WIN_X] = x
      it[Keys.MINI_WIN_Y] = y
      it[Keys.MINI_WIN_W] = w.coerceIn(220, 420)
      it[Keys.MINI_WIN_H] = h.coerceIn(210, 480)
      it[Keys.MINI_WIN_ALPHA] = alpha.coerceIn(0.45f, 1.0f)
    }
  }

  suspend fun saveCustomVoicePreset(
    pitch: Float,
    bass: Float,
    treble: Float,
    echo: Float,
    reverb: Float,
    robot: Float,
  ) {
    context.drxDataStore.edit {
      it[Keys.CUSTOM_VOICE_PITCH] = pitch
      it[Keys.CUSTOM_VOICE_BASS] = bass
      it[Keys.CUSTOM_VOICE_TREBLE] = treble
      it[Keys.CUSTOM_VOICE_ECHO] = echo
      it[Keys.CUSTOM_VOICE_REVERB] = reverb
      it[Keys.CUSTOM_VOICE_ROBOT] = robot
    }
  }

  suspend fun setBoostNotifications(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.BOOST_NOTIFS] = enabled }
  }

  suspend fun setTimerNotifications(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.TIMER_NOTIFS] = enabled }
  }

  suspend fun recordBoost(timestampMs: Long) {
    context.drxDataStore.edit {
      it[Keys.TOTAL_BOOSTS] = (it[Keys.TOTAL_BOOSTS] ?: 0) + 1
      it[Keys.LAST_BOOST_TS] = timestampMs
      it[Keys.GAMING_MODE_ACTIVE] = true
    }
  }

  suspend fun setGamingModeActive(active: Boolean) {
    context.drxDataStore.edit { it[Keys.GAMING_MODE_ACTIVE] = active }
  }

  suspend fun setSupporterAvatarPath(path: String) {
    context.drxDataStore.edit { it[Keys.SUPPORTER_AVATAR_PATH] = path }
  }

  suspend fun markUpdateVersionRead(version: String) {
    context.drxDataStore.edit { prefs ->
      val current = prefs[Keys.READ_UPDATE_VERSIONS]?.toMutableSet() ?: mutableSetOf()
      current.add(version)
      prefs[Keys.READ_UPDATE_VERSIONS] = current
    }
  }

  suspend fun markAllUpdatesRead(versions: List<String>) {
    context.drxDataStore.edit { prefs ->
      val current = prefs[Keys.READ_UPDATE_VERSIONS]?.toMutableSet() ?: mutableSetOf()
      current.addAll(versions)
      prefs[Keys.READ_UPDATE_VERSIONS] = current
    }
  }

  suspend fun setAnnouncementsEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.ANNOUNCEMENTS_ENABLED] = enabled }
  }

  suspend fun setAnnouncementFrequency(minPerDay: Int, maxPerDay: Int) {
    val safeMin = minPerDay.coerceIn(1, 4)
    val safeMax = maxPerDay.coerceIn(safeMin, 4)
    context.drxDataStore.edit {
      it[Keys.ANNOUNCEMENT_MIN_PER_DAY] = safeMin
      it[Keys.ANNOUNCEMENT_MAX_PER_DAY] = safeMax
    }
  }

  suspend fun setQuietHours(startHour: Int, endHour: Int) {
    context.drxDataStore.edit {
      it[Keys.QUIET_START_HOUR] = startHour.coerceIn(0, 23)
      it[Keys.QUIET_END_HOUR] = endHour.coerceIn(0, 23)
    }
  }

  suspend fun setAnnouncementSound(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.ANNOUNCEMENT_SOUND] = enabled }
  }

  suspend fun setAnnouncementVibration(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.ANNOUNCEMENT_VIBRATION] = enabled }
  }

  suspend fun toggleAnnouncementCategory(categoryId: String) {
    context.drxDataStore.edit { prefs ->
      val allIds =
        setOf(
          "gaming_tips",
          "feature_discovery",
          "news",
          "motivation",
          "premium_vibes",
          "community",
          "fun",
        )
      val current = (prefs[Keys.ENABLED_ANNOUNCEMENT_CATS]?.takeIf { it.isNotEmpty() } ?: allIds).toMutableSet()
      if (current.contains(categoryId)) {
        if (current.size > 1) {
          current.remove(categoryId)
        }
      } else {
        current.add(categoryId)
      }
      prefs[Keys.ENABLED_ANNOUNCEMENT_CATS] = current
    }
  }

  suspend fun recordSentAnnouncement(
    messageId: String,
    categoryId: String,
    timestampMs: Long = System.currentTimeMillis(),
    localDateKey: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMs)),
  ) {
    context.drxDataStore.edit { prefs ->
      val list =
        (prefs[Keys.RECENT_ANNOUNCEMENT_IDS] ?: "")
          .split(",")
          .map { it.trim() }
          .filter { it.isNotEmpty() }
          .toMutableList()
      list.remove(messageId)
      list.add(0, messageId)
      prefs[Keys.RECENT_ANNOUNCEMENT_IDS] = list.take(40).joinToString(",")
      prefs[Keys.LAST_ANNOUNCEMENT_CAT] = categoryId
      val prevDate = prefs[Keys.LAST_NOTIFICATION_DATE] ?: ""
      val prevCount = prefs[Keys.DAILY_NOTIFICATION_COUNT] ?: 0
      prefs[Keys.LAST_NOTIFICATION_DATE] = localDateKey
      prefs[Keys.DAILY_NOTIFICATION_COUNT] = if (prevDate == localDateKey) prevCount + 1 else 1
      prefs[Keys.LAST_NOTIFICATION_ID] = messageId
      prefs[Keys.LAST_NOTIFICATION_TIMESTAMP] = timestampMs
    }
  }

  suspend fun resetAnnouncementRotation() {
    context.drxDataStore.edit { prefs ->
      prefs[Keys.RECENT_ANNOUNCEMENT_IDS] = ""
      prefs[Keys.LAST_ANNOUNCEMENT_CAT] = ""
    }
  }

  suspend fun saveScheduleMetadata(dateKey: String, summary: String) {
    context.drxDataStore.edit {
      it[Keys.LAST_SCHEDULE_DATE_KEY] = dateKey
      it[Keys.SCHEDULED_SLOTS_SUMMARY] = summary
    }
  }

  suspend fun setThemePreset(preset: DrxThemePreset) {
    context.drxDataStore.edit { it[Keys.THEME_PRESET] = preset.id }
  }

  suspend fun setCustomAccentArgb(argb: Long) {
    context.drxDataStore.edit { it[Keys.CUSTOM_ACCENT_ARGB] = argb }
  }

  suspend fun setCustomWallpaperPath(path: String) {
    context.drxDataStore.edit { it[Keys.CUSTOM_WALLPAPER_PATH] = path }
  }

  suspend fun setUiSoundsEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.UI_SOUNDS_ENABLED] = enabled }
  }

  suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.HAPTIC_FEEDBACK_ENABLED] = enabled }
  }

  suspend fun setManualSocialCounters(ytSubs: String, ttFollowers: String) {
    context.drxDataStore.edit {
      it[Keys.MANUAL_YT_SUBS] = ytSubs.trim()
      it[Keys.MANUAL_TT_FOLLOWERS] = ttFollowers.trim()
    }
  }

  suspend fun saveSocialMetricsCache(
    ytMetric: String,
    ttMetric: String,
    timestampMs: Long,
    supporterTtMetric: String = "",
    ytViewCount: String = "",
    ytVideoCount: String = "",
  ) {
    context.drxDataStore.edit {
      if (ytMetric.isNotBlank()) it[Keys.CACHED_YT_METRIC] = ytMetric.trim()
      if (ttMetric.isNotBlank()) it[Keys.CACHED_TT_METRIC] = ttMetric.trim()
      if (supporterTtMetric.isNotBlank()) it[Keys.CACHED_SUPPORTER_TT_METRIC] = supporterTtMetric.trim()
      if (ytViewCount.isNotBlank()) it[Keys.CACHED_YT_VIEW_COUNT] = ytViewCount.trim()
      if (ytVideoCount.isNotBlank()) it[Keys.CACHED_YT_VIDEO_COUNT] = ytVideoCount.trim()
      it[Keys.CACHED_SOCIAL_TS_MS] = timestampMs
    }
  }

  suspend fun setHudOverlayConfig(
    enabled: Boolean? = null,
    mode: HudDisplayMode? = null,
    opacity: Float? = null,
    autoHide: Boolean? = null,
    posX: Int? = null,
    posY: Int? = null,
  ) {
    context.drxDataStore.edit { p ->
      enabled?.let { p[Keys.HUD_OVERLAY_ENABLED] = it }
      mode?.let { p[Keys.HUD_MODE] = it.id }
      opacity?.let { p[Keys.HUD_OPACITY] = it.coerceIn(0.35f, 1.0f) }
      autoHide?.let { p[Keys.HUD_AUTO_HIDE] = it }
      posX?.let { p[Keys.HUD_POS_X] = it }
      posY?.let { p[Keys.HUD_POS_Y] = it }
    }
  }

  suspend fun setSafRootTreeUri(uriString: String) {
    context.drxDataStore.edit { it[Keys.SAF_ROOT_TREE_URI] = uriString }
  }

  suspend fun setLagThresholds(
    ramWarningMb: Int,
    thermalWarningC: Float,
    pingWarningMs: Int,
    storageWarningMb: Int,
  ) {
    context.drxDataStore.edit {
      it[Keys.LAG_RAM_WARNING_MB] = ramWarningMb.coerceIn(0, 8192)
      it[Keys.LAG_THERMAL_WARNING_C] = thermalWarningC.coerceIn(34f, 52f)
      it[Keys.LAG_PING_WARNING_MS] = pingWarningMs.coerceIn(20, 400)
      it[Keys.LAG_STORAGE_WARNING_MB] = storageWarningMb.coerceIn(200, 16384)
    }
  }

  suspend fun setGameNotificationViewerEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.GAME_NOTIF_VIEWER_ENABLED] = enabled }
  }

  suspend fun setPackageExcludedFromNotifications(packageName: String, excluded: Boolean) {
    context.drxDataStore.edit { p ->
      val current = p[Keys.EXCLUDED_NOTIF_PACKAGES]?.toMutableSet() ?: mutableSetOf()
      val custom = p[Keys.CUSTOM_NOTIF_GAME_PACKAGES]?.toMutableSet() ?: mutableSetOf()
      if (excluded) {
        current.add(packageName)
        custom.remove(packageName)
      } else {
        current.remove(packageName)
      }
      p[Keys.EXCLUDED_NOTIF_PACKAGES] = current
      p[Keys.CUSTOM_NOTIF_GAME_PACKAGES] = custom
    }
  }

  suspend fun setCustomNotificationGamePackage(packageName: String, included: Boolean) {
    context.drxDataStore.edit { p ->
      val custom = p[Keys.CUSTOM_NOTIF_GAME_PACKAGES]?.toMutableSet() ?: mutableSetOf()
      val excluded = p[Keys.EXCLUDED_NOTIF_PACKAGES]?.toMutableSet() ?: mutableSetOf()
      if (included) {
        custom.add(packageName)
        excluded.remove(packageName)
      } else {
        custom.remove(packageName)
      }
      p[Keys.CUSTOM_NOTIF_GAME_PACKAGES] = custom
      p[Keys.EXCLUDED_NOTIF_PACKAGES] = excluded
    }
  }

  suspend fun recordUpdateSkip(targetVersionCode: Int) {
    if (targetVersionCode <= 0) return
    context.drxDataStore.edit { p ->
      val prevTarget = p[Keys.SKIPPED_UPDATE_VERSION_CODE] ?: 0
      val nextCount =
        if (prevTarget == targetVersionCode) {
          (p[Keys.UPDATE_SKIP_COUNT] ?: 0) + 1
        } else {
          1
        }
      p[Keys.SKIPPED_UPDATE_VERSION_CODE] = targetVersionCode
      p[Keys.LAST_OFFERED_UPDATE_VC] = targetVersionCode
      p[Keys.UPDATE_SKIP_COUNT] = nextCount
    }
  }

  suspend fun clearStaleUpdateStateIfMatched(
    currentVersionCode: Int,
    clearCachedManifest: Boolean = false,
  ) {
    context.drxDataStore.edit { p ->
      val lastOffered = p[Keys.LAST_OFFERED_UPDATE_VC] ?: 0
      val skipped = p[Keys.SKIPPED_UPDATE_VERSION_CODE] ?: 0
      val remoteMin = p[Keys.REMOTE_MIN_SUPPORTED_VERSION] ?: 1
      if (lastOffered <= currentVersionCode || skipped <= currentVersionCode) {
        p[Keys.SKIPPED_UPDATE_VERSION_CODE] = 0
        p[Keys.UPDATE_SKIP_COUNT] = 0
        p[Keys.LAST_OFFERED_UPDATE_VC] = 0
      }
      if (remoteMin <= currentVersionCode) {
        p[Keys.REMOTE_MIN_SUPPORTED_VERSION] = 1
      }
      if (clearCachedManifest) {
        p[Keys.CACHED_UPDATE_MANIFEST_JSON] = ""
        p[Keys.LAST_UPDATE_CHECK_AT_MS] = 0L
      }
    }
  }

  suspend fun syncOfferedUpdateVersion(targetVersionCode: Int, currentVersionCode: Int) {
    context.drxDataStore.edit { p ->
      if (currentVersionCode >= targetVersionCode || targetVersionCode <= 0) {
        p[Keys.SKIPPED_UPDATE_VERSION_CODE] = 0
        p[Keys.UPDATE_SKIP_COUNT] = 0
        p[Keys.LAST_OFFERED_UPDATE_VC] = 0
      } else {
        val lastOffered = p[Keys.LAST_OFFERED_UPDATE_VC] ?: 0
        if (lastOffered != targetVersionCode) {
          p[Keys.SKIPPED_UPDATE_VERSION_CODE] = targetVersionCode
          p[Keys.LAST_OFFERED_UPDATE_VC] = targetVersionCode
          p[Keys.UPDATE_SKIP_COUNT] = 0
        }
      }
    }
  }

  suspend fun resetUpdateSkipPolicy() {
    context.drxDataStore.edit { p ->
      p[Keys.SKIPPED_UPDATE_VERSION_CODE] = 0
      p[Keys.UPDATE_SKIP_COUNT] = 0
      p[Keys.LAST_OFFERED_UPDATE_VC] = 0
    }
  }

  suspend fun setCustomUpdateManifestUrl(url: String) {
    context.drxDataStore.edit { it[Keys.CUSTOM_UPDATE_MANIFEST_URL] = url.trim() }
  }

  suspend fun saveCachedUpdateManifest(rawJson: String, checkedAtMs: Long) {
    context.drxDataStore.edit { p ->
      p[Keys.CACHED_UPDATE_MANIFEST_JSON] = rawJson
      p[Keys.LAST_UPDATE_CHECK_AT_MS] = checkedAtMs
    }
  }

  suspend fun touchUpdateCheckTimestamp(checkedAtMs: Long) {
    context.drxDataStore.edit { it[Keys.LAST_UPDATE_CHECK_AT_MS] = checkedAtMs }
  }

  suspend fun markUpdateVersionNotified(versionCode: Int) {
    context.drxDataStore.edit { it[Keys.LAST_NOTIFIED_UPDATE_VC] = versionCode }
  }

  suspend fun setQuickOverlayProfile(profile: QuickOverlayProfile) {
    context.drxDataStore.edit { p ->
      p[Keys.QUICK_OVERLAY_PROFILE] = profile.id
      p[Keys.HUD_MODE] = profile.hudMode.id
      p[Keys.HUD_OPACITY] = profile.hudOpacity
      p[Keys.HUD_AUTO_HIDE] = profile.compactHud
      p[Keys.ANIMATIONS] = profile.preferAnimations
      p[Keys.BOOST_NOTIFS] = profile.alertBannersEnabled
    }
  }

  suspend fun toggleFavoriteMediaUri(uriString: String): Boolean {
    var added = false
    context.drxDataStore.edit { p ->
      val current = p[Keys.FAVORITE_MEDIA_URIS]?.toMutableSet() ?: mutableSetOf()
      if (uriString in current) {
        current.remove(uriString)
        added = false
      } else {
        current.add(uriString)
        added = true
      }
      p[Keys.FAVORITE_MEDIA_URIS] = current
    }
    return added
  }

  suspend fun setRecorderCountdownSec(seconds: Int) {
    context.drxDataStore.edit { it[Keys.RECORDER_COUNTDOWN_SEC] = seconds.coerceIn(0, 10) }
  }

  suspend fun setPreferredDisplayModeId(modeId: Int) {
    context.drxDataStore.edit { it[Keys.PREFERRED_DISPLAY_MODE_ID] = modeId.coerceAtLeast(0) }
  }

  suspend fun setPreGameCheckBeforeLaunch(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.PRE_GAME_CHECK_BEFORE_LAUNCH] = enabled }
  }

  suspend fun setFocusSessionTargetMinutes(minutes: Int) {
    context.drxDataStore.edit { it[Keys.FOCUS_SESSION_TARGET_MIN] = minutes.coerceIn(5, 240) }
  }

  suspend fun setLastFocusSummaryText(summary: String) {
    context.drxDataStore.edit { it[Keys.LAST_FOCUS_SUMMARY_TEXT] = summary }
  }

  suspend fun setSessionGuardConfig(
    enabled: Boolean? = null,
    breakEnabled: Boolean? = null,
    breakMinutes: Int? = null,
    batteryEnabled: Boolean? = null,
    batteryLowPct: Int? = null,
    thermalEnabled: Boolean? = null,
    thermalC: Float? = null,
  ) {
    context.drxDataStore.edit { p ->
      enabled?.let { p[Keys.SESSION_GUARD_ENABLED] = it }
      breakEnabled?.let { p[Keys.SESSION_GUARD_BREAK_ENABLED] = it }
      breakMinutes?.let { p[Keys.SESSION_GUARD_BREAK_MIN] = it.coerceIn(15, 180) }
      batteryEnabled?.let { p[Keys.SESSION_GUARD_BATTERY_ENABLED] = it }
      batteryLowPct?.let { p[Keys.SESSION_GUARD_BATTERY_LOW_PCT] = it.coerceIn(10, 45) }
      thermalEnabled?.let { p[Keys.SESSION_GUARD_THERMAL_ENABLED] = it }
      thermalC?.let { p[Keys.SESSION_GUARD_THERMAL_C] = it.coerceIn(36.0f, 47.0f) }
    }
  }

  suspend fun setDeviceMonitoringActive(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.DEVICE_MONITORING_ACTIVE] = enabled }
  }

  suspend fun setCustomizationStudioConfig(
    floatingPanelStyle: FloatingPanelStyle? = null,
    animationIntensity: AnimationIntensity? = null,
    statDisplayDensity: StatDisplayDensity? = null,
    textScalePreset: TextScalePreset? = null,
    hudIconStyle: HudIconStyle? = null,
  ) {
    context.drxDataStore.edit { p ->
      floatingPanelStyle?.let { p[Keys.FLOATING_PANEL_STYLE] = it.id }
      animationIntensity?.let {
        p[Keys.ANIMATION_INTENSITY] = it.id
        p[Keys.ANIMATIONS] = (it != AnimationIntensity.OFF)
      }
      statDisplayDensity?.let { p[Keys.STAT_DISPLAY_DENSITY] = it.id }
      textScalePreset?.let { p[Keys.TEXT_SCALE_PRESET] = it.id }
      hudIconStyle?.let { p[Keys.HUD_ICON_STYLE] = it.id }
    }
  }

  suspend fun setSmartAutomationConfig(
    autoRestoreProfileOnExit: Boolean? = null,
    autoStopHudOnSessionEnd: Boolean? = null,
    autoLowBatterySaverPrompt: Boolean? = null,
    autoThermalWarningEnabled: Boolean? = null,
    autoPostSessionReportEnabled: Boolean? = null,
    autoLowStorageAlertEnabled: Boolean? = null,
  ) {
    context.drxDataStore.edit { p ->
      autoRestoreProfileOnExit?.let { p[Keys.AUTO_RESTORE_PROFILE_ON_EXIT] = it }
      autoStopHudOnSessionEnd?.let { p[Keys.AUTO_STOP_HUD_ON_SESSION_END] = it }
      autoLowBatterySaverPrompt?.let { p[Keys.AUTO_LOW_BATTERY_SAVER_PROMPT] = it }
      autoThermalWarningEnabled?.let { p[Keys.AUTO_THERMAL_WARNING_ENABLED] = it }
      autoPostSessionReportEnabled?.let { p[Keys.AUTO_POST_SESSION_REPORT_ENABLED] = it }
      autoLowStorageAlertEnabled?.let { p[Keys.AUTO_LOW_STORAGE_ALERT_ENABLED] = it }
    }
  }

  suspend fun setSavedPreGameProfileId(profileId: String) {
    context.drxDataStore.edit { it[Keys.SAVED_PRE_GAME_PROFILE_ID] = profileId }
  }

  suspend fun ensureInstallationId(): String {
    val rawStored = context.drxDataStore.data.first()[Keys.DEVICE_INSTALLATION_ID].orEmpty()
    val decrypted = DrxKeystoreCryptoManager.decrypt(context, rawStored)
    if (decrypted.isNotBlank()) {
      if (!DrxKeystoreCryptoManager.isEncryptedValue(rawStored)) {
        val migrated = DrxKeystoreCryptoManager.encrypt(context, decrypted)
        context.drxDataStore.edit { p -> p[Keys.DEVICE_INSTALLATION_ID] = migrated }
      }
      return decrypted
    }
    val generated = "drx-${UUID.randomUUID()}"
    val encrypted = DrxKeystoreCryptoManager.encrypt(context, generated)
    context.drxDataStore.edit { p ->
      if (p[Keys.DEVICE_INSTALLATION_ID].isNullOrBlank()) {
        p[Keys.DEVICE_INSTALLATION_ID] = encrypted
      }
    }
    val finalRaw = context.drxDataStore.data.first()[Keys.DEVICE_INSTALLATION_ID].orEmpty()
    return DrxKeystoreCryptoManager.decrypt(context, finalRaw).ifBlank { generated }
  }

  suspend fun setControlApiBaseUrl(url: String) {
    val cleaned = url.trim().trimEnd('/')
    val stored = if (cleaned.isBlank()) "" else DrxKeystoreCryptoManager.encrypt(context, cleaned)
    context.drxDataStore.edit { it[Keys.CONTROL_API_BASE_URL] = stored }
  }

  suspend fun saveRemoteControlConfig(
    maintenanceEnabled: Boolean,
    maintenanceTitle: String,
    maintenanceDesc: String,
    maintenanceEta: String,
    announcementEnabled: Boolean,
    popupEnabled: Boolean,
    minimumSupportedVersion: Int,
    syncedAtMs: Long,
  ) {
    context.drxDataStore.edit { p ->
      p[Keys.REMOTE_MAINTENANCE_ENABLED] = maintenanceEnabled
      p[Keys.REMOTE_MAINTENANCE_TITLE] = maintenanceTitle
      p[Keys.REMOTE_MAINTENANCE_DESC] = maintenanceDesc
      p[Keys.REMOTE_MAINTENANCE_ETA] = maintenanceEta
      p[Keys.REMOTE_ANNOUNCEMENT_ENABLED] = announcementEnabled
      p[Keys.REMOTE_POPUP_ENABLED] = popupEnabled
      p[Keys.REMOTE_MIN_SUPPORTED_VERSION] = minimumSupportedVersion.coerceAtLeast(1)
      p[Keys.LAST_REMOTE_SYNC_AT_MS] = syncedAtMs
    }
  }

  suspend fun recordPopupShown(announcementId: String, shownAtMs: Long = System.currentTimeMillis()) {
    context.drxDataStore.edit { p ->
      p[Keys.LAST_POPUP_ANNOUNCEMENT_ID] = announcementId
      p[Keys.LAST_POPUP_SHOWN_AT_MS] = shownAtMs
    }
  }

  suspend fun setAutoFpsBoosterEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.AUTO_FPS_BOOSTER_ENABLED] = enabled }
  }

  suspend fun setHudFollowAppTheme(follow: Boolean) {
    context.drxDataStore.edit { it[Keys.HUD_FOLLOW_APP_THEME] = follow }
  }

  suspend fun setFpsStabilityMode(mode: FpsStabilityMode) {
    context.drxDataStore.edit { it[Keys.FPS_STABILITY_MODE] = mode.id }
  }

  suspend fun setAdaptiveDeviceMode(mode: AdaptiveDeviceMode) {
    context.drxDataStore.edit { it[Keys.ADAPTIVE_DEVICE_MODE] = mode.id }
  }

  suspend fun setFloatingTriggerStyle(style: FloatingTriggerStyle) {
    context.drxDataStore.edit { it[Keys.FLOATING_TRIGGER_STYLE] = style.id }
  }

  suspend fun incrementAiPromptUsage(): Int {
    var updated = 0
    context.drxDataStore.edit { p ->
      updated = ((p[Keys.AI_PROMPT_USAGE_COUNT] ?: 0) + 1).coerceAtLeast(1)
      p[Keys.AI_PROMPT_USAGE_COUNT] = updated
    }
    return updated
  }

  suspend fun setStreakPetEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.STREAK_PET_ENABLED] = enabled }
  }

  suspend fun setStreakPetPosition(x: Int, y: Int) {
    context.drxDataStore.edit { p ->
      p[Keys.STREAK_PET_POS_X] = x
      p[Keys.STREAK_PET_POS_Y] = y
    }
  }

  suspend fun resetStreakPetPosition() {
    context.drxDataStore.edit { p ->
      p[Keys.STREAK_PET_POS_X] = -1
      p[Keys.STREAK_PET_POS_Y] = -1
    }
  }

  suspend fun setStreakPetSizeScale(scale: Float) {
    context.drxDataStore.edit { it[Keys.STREAK_PET_SIZE_SCALE] = scale.coerceIn(0.65f, 1.45f) }
  }

  suspend fun setStreakPetAlpha(alpha: Float) {
    context.drxDataStore.edit { it[Keys.STREAK_PET_ALPHA] = alpha.coerceIn(0.35f, 1.0f) }
  }

  suspend fun setStreakPetWardrobeBgId(themeId: String) {
    context.drxDataStore.edit { it[Keys.STREAK_PET_WARDROBE_BG] = themeId }
  }

  suspend fun setStreakPetDailyMinMinutes(minutes: Int) {
    context.drxDataStore.edit { it[Keys.STREAK_PET_DAILY_MIN_MINUTES] = minutes.coerceIn(1, 60) }
  }

  suspend fun setStreakPetAnimationsEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.STREAK_PET_ANIMATIONS_ENABLED] = enabled }
  }

  suspend fun setStreakPetAutoHideInGames(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.STREAK_PET_AUTO_HIDE_IN_GAMES] = enabled }
  }

  suspend fun setStreakPetSpeechBubblesEnabled(enabled: Boolean) {
    context.drxDataStore.edit { it[Keys.STREAK_PET_SPEECH_BUBBLES] = enabled }
  }

  suspend fun setStreakPetLastNotifiedAtMs(timestampMs: Long) {
    context.drxDataStore.edit { it[Keys.STREAK_PET_LAST_NOTIFIED_MS] = timestampMs }
  }

  suspend fun resetAll() {
    context.drxDataStore.edit { it.clear() }
  }
}
