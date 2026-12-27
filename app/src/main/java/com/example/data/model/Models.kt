package com.example.data.model

enum class LanguageMode(val code: String, val displayName: String) {
  INDONESIAN("id", "Bahasa Indonesia"),
  ENGLISH("en", "English"),
}

enum class LaunchAnimationQuality(val id: String) {
  HIGH("high"),
  BALANCED("balanced"),
  MINIMAL("minimal"),
}

enum class GamingProfile(val id: String) {
  PERFORMANCE("performance"),
  BALANCED("balanced"),
  BATTERY_SAVER("battery_saver"),
  CUSTOM("custom"),
}

enum class GameCategory(val id: String) {
  ALL("all"),
  FPS("fps"),
  MOBA("moba"),
  BATTLE_ROYALE("battle_royale"),
  RPG("rpg"),
  RACING("racing"),
  STRATEGY("strategy"),
  CASUAL("casual"),
  CUSTOM("custom"),
}

enum class SoundPreset(val id: String) {
  BALANCED("balanced"),
  FPS_FOOTSTEPS("fps_footsteps"),
  MOBA_VOICE("moba_voice"),
  BASS_IMPACT("bass_impact"),
  TREBLE_CLARITY("treble_clarity"),
  CUSTOM("custom"),
}

enum class VoicePreset(val id: String) {
  NORMAL("normal"),
  DEEP_VOICE("deep_voice"),
  HIGH_PITCH("high_pitch"),
  ROBOT("robot"),
  ELECTRONIC("electronic"),
  RADIO("radio"),
  ALIEN("alien"),
  ECHO("echo"),
  REVERB("reverb"),
  CUSTOM("custom"),
}

data class ProfileConfig(
  val profile: GamingProfile,
  val brightnessPercent: Int,
  val autoBrightness: Boolean,
  val enableDnd: Boolean,
  val orientationMode: Int, // 0 = Auto, 1 = Portrait, 2 = Landscape
  val immersiveMode: Boolean,
  val soundPreset: SoundPreset,
  val autoFloatingSidebar: Boolean,
)

data class CpuInfo(
  val cores: Int = Runtime.getRuntime().availableProcessors(),
  val abi: String = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "ARM64",
  val usagePercent: Float? = null,
  val currentFreqMhz: Int? = null,
  val maxFreqMhz: Int? = null,
  val isUsageRestricted: Boolean = true,
)

data class MemoryInfoData(
  val totalBytes: Long = 0L,
  val availBytes: Long = 0L,
  val usedBytes: Long = 0L,
  val usedPercent: Float = 0f,
  val lowMemory: Boolean = false,
  val thresholdBytes: Long = 0L,
  val appHeapUsedMb: Float = 0f,
  val appHeapMaxMb: Float = 0f,
)

data class StorageInfoData(
  val totalBytes: Long = 0L,
  val freeBytes: Long = 0L,
  val usedBytes: Long = 0L,
  val usedPercent: Float = 0f,
)

data class BatteryInfoData(
  val levelPercent: Int = 0,
  val temperatureC: Float = 0f,
  val voltageMv: Int = 0,
  val currentMa: Int? = null,
  val isCharging: Boolean = false,
  val chargeSource: String = "Battery",
  val healthCode: Int = android.os.BatteryManager.BATTERY_HEALTH_GOOD,
)

data class NetworkSnapshot(
  val isConnected: Boolean = false,
  val transportType: String = "Offline",
  val networkSubType: String = "-",
  val linkSpeedMbps: Int? = null,
  val frequencyMhz: Int? = null,
  val rssiDbm: Int? = null,
  val isMetered: Boolean = false,
  val qualityLevel: Int = 0, // 0 = Offline, 1 = Poor, 2 = Fair, 3 = Good, 4 = Excellent
)

data class DisplayModeOption(
  val modeId: Int,
  val widthPx: Int,
  val heightPx: Int,
  val refreshRateHz: Float,
)

data class DisplayInfoData(
  val widthPx: Int = 1080,
  val heightPx: Int = 2400,
  val densityDpi: Int = 420,
  val refreshRateHz: Float = 60f,
  val supportedRefreshRates: List<Float> = listOf(60f),
  val isHdr: Boolean = false,
  val brightnessPercent: Int = 50,
  val screenTimeoutMs: Int = 60_000,
  val physicalSizeInches: String = "-",
  val orientationLabel: String = "Portrait",
  val activeDisplayModeId: Int? = null,
  val supportedModes: List<DisplayModeOption> = emptyList(),
)

data class SystemTelemetry(
  val cpuInfo: CpuInfo = CpuInfo(),
  val memoryInfo: MemoryInfoData = MemoryInfoData(),
  val storageInfo: StorageInfoData = StorageInfoData(),
  val batteryInfo: BatteryInfoData = BatteryInfoData(),
  val networkSnapshot: NetworkSnapshot = NetworkSnapshot(),
  val displayInfo: DisplayInfoData = DisplayInfoData(),
  val thermalStatusCode: Int = 0,
  val uiFps: Float = 60f,
  val frameTimeMs: Float = 16.6f,
  val timestampMs: Long = System.currentTimeMillis(),
)

data class InstalledAppItem(
  val packageName: String,
  val appName: String,
  val isLikelyGame: Boolean,
  val suggestedCategory: GameCategory,
)

data class FloatingAppShortcut(
  val key: String,
  val defaultLabel: String,
  val packageName: String?,
  val isBuiltInMiniWindow: Boolean = false,
  val supportsFreeform: Boolean = false,
)

data class BoostReport(
  val timestampMs: Long,
  val ramBeforeAvailMb: Long,
  val ramAfterAvailMb: Long,
  val totalRamMb: Long,
  val batteryTempC: Float,
  val profileApplied: GamingProfile,
  val actionsApplied: List<String>,
)

data class AppUsageSummary(
  val packageName: String,
  val appName: String,
  val totalForegroundMs: Long,
  val lastTimeUsedMs: Long,
)

data class NetworkDiagnosticResult(
  val host: String,
  val pingMs: Float,
  val jitterMs: Float,
  val packetLossPercent: Float,
  val downloadMbps: Float,
  val stabilityScore: Int,
  val samplesMs: List<Float>,
  val networkType: String,
  val uploadMbps: Float = 0f,
  val uploadNote: String = "",
  val qualitySummary: String = "",
)

data class PermissionStateItem(
  val key: String,
  val granted: Boolean,
  val isSpecialSystemSetting: Boolean,
)

enum class DrxThemePreset(
  val id: String,
  val displayName: String,
  val primaryHex: Long,
  val secondaryHex: Long,
  val bgHex: Long,
  val cardHex: Long,
  val isLightPaperStyle: Boolean = false,
  val isSketchOutline: Boolean = false,
  val subtitleEn: String = "",
  val subtitleId: String = "",
) {
  DRX_DEFAULT(
    "drx_default",
    "DRX Classic",
    0xFF087BFFL,
    0xFF12D9FFL,
    0xFF05060AL,
    0xFF101722L,
    isLightPaperStyle = false,
    isSketchOutline = false,
    subtitleEn = "Signature dark glass & cyan-blue cockpit",
    subtitleId = "Tema khas kaca gelap & kokpit biru-sian",
  ),
  ANIME_SKETCH(
    "anime_sketch",
    "Anime Sketch",
    0xFF335CFFL,
    0xFFE63962L,
    0xFFF7F3E9L,
    0xFFFFFCF5L,
    isLightPaperStyle = true,
    isSketchOutline = true,
    subtitleEn = "Warm sketchbook paper, ink lines & halftone accents",
    subtitleId = "Kertas sketsa hangat, garis tinta & aksen halftone",
  ),
  HAND_DRAWN_CARTOON(
    "hand_drawn_cartoon",
    "Hand-Drawn Cartoon",
    0xFFFF6B2CL,
    0xFF00B4D8L,
    0xFFFFF8E8L,
    0xFFFFFFFFL,
    isLightPaperStyle = true,
    isSketchOutline = true,
    subtitleEn = "Bold comic ink outlines & playful cartoon spark",
    subtitleId = "Garis komik tebal & aksen kartun gambar tangan",
  ),
  MANGA_DARK(
    "manga_dark",
    "Manga Dark",
    0xFFE5E7EBL,
    0xFFEF4444L,
    0xFF0A0B0FL,
    0xFF171922L,
    isLightPaperStyle = false,
    isSketchOutline = true,
    subtitleEn = "Monochrome ink contrast, crimson highlights & speed lines",
    subtitleId = "Kontras tinta monokrom, aksen merah & garis aksi",
  ),
  ANIME_NEON(
    "anime_neon",
    "Anime Neon",
    0xFFFF2E93L,
    0xFF00F0FFL,
    0xFF070514L,
    0xFF15102DL,
    isLightPaperStyle = false,
    isSketchOutline = true,
    subtitleEn = "Electric cyber-anime glow & kinetic dashed framing",
    subtitleId = "Kilau cyber-anime neon & bingkai putus-putus",
  ),
  MINIMAL_PAPER(
    "minimal_paper",
    "Minimal Paper",
    0xFF2D5BFFL,
    0xFF0EA5E9L,
    0xFFF2F4F0L,
    0xFFFAFCF8L,
    isLightPaperStyle = true,
    isSketchOutline = false,
    subtitleEn = "Clean editorial notebook grid & soft matte paper",
    subtitleId = "Grid buku catatan bersih & kertas matte lembut",
  ),
  AMOLED_BLACK(
    "amoled_black",
    "AMOLED Black",
    0xFF2563EBL,
    0xFF38BDF8L,
    0xFF000000L,
    0xFF0B0D13L,
    isLightPaperStyle = false,
    isSketchOutline = false,
    subtitleEn = "True pitch-black OLED battery-friendly dark UI",
    subtitleId = "Hitam pekat ramah layar OLED & hemat daya",
  ),
  CYBERPUNK_BLUE(
    "cyberpunk_blue",
    "Cyberpunk Blue",
    0xFF00A3FFL,
    0xFF00F5D4L,
    0xFF050B16L,
    0xFF0D1B2EL,
    isLightPaperStyle = false,
    isSketchOutline = false,
    subtitleEn = "Deep midnight grid with cyan-aqua highlights",
    subtitleId = "Grid malam biru dengan aksen aqua-sian",
  ),
  RGB_GAMING(
    "rgb_gaming",
    "RGB Gaming",
    0xFF3B82F6L,
    0xFF10B981L,
    0xFF080912L,
    0xFF131626L,
    isLightPaperStyle = false,
    isSketchOutline = false,
    subtitleEn = "Cobalt blue & emerald esports contrast",
    subtitleId = "Kontras biru kobalt & zamrud esports",
  ),
  PURPLE_NEON(
    "purple_neon",
    "Purple Neon",
    0xFF8B5CF6L,
    0xFFC084FCL,
    0xFF080612L,
    0xFF151029L,
    isLightPaperStyle = false,
    isSketchOutline = false,
    subtitleEn = "Violet neon synth-wave cockpit aesthetic",
    subtitleId = "Estetika kokpit neon ungu synth-wave",
  ),
  RED_INFERNO(
    "red_inferno",
    "Red Inferno",
    0xFFEF4444L,
    0xFFF97316L,
    0xFF100608L,
    0xFF1D0E12L,
    isLightPaperStyle = false,
    isSketchOutline = false,
    subtitleEn = "Crimson & ember high-contrast dark mode",
    subtitleId = "Mode gelap kontras merah & bara api",
  ),
  MINIMAL_DARK(
    "minimal_dark",
    "Minimal Dark",
    0xFF64748BL,
    0xFF94A3B8L,
    0xFF0B0D11L,
    0xFF151921L,
    isLightPaperStyle = false,
    isSketchOutline = false,
    subtitleEn = "Muted slate minimalism without visual clutter",
    subtitleId = "Minimalis abu-slate tenang tanpa distraksi",
  ),
}

enum class DrxEdition(val id: String, val badge: String) {
  FREE("free", "DRX FREE"),
  PRO("pro", "DRX PRO"),
  CREATOR("creator", "DRX CREATOR"),
}

enum class GameSortOption(val id: String) {
  NAME_ASC("name"),
  PLAYTIME_DESC("playtime"),
  LAST_PLAYED_DESC("last_played"),
}

enum class StatsTimeFilter(val id: String) {
  TODAY("today"),
  DAYS_7("7d"),
  DAYS_30("30d"),
  ALL("all"),
}

data class GameDetailInfo(
  val packageName: String,
  val appName: String,
  val developerName: String?,
  val versionName: String,
  val versionCode: Long,
  val isInstalled: Boolean,
  val firstInstallTimeMs: Long?,
  val lastUpdateTimeMs: Long?,
  val installSourceLabel: String?,
  val apkSizeBytes: Long?,
  val appSizeBytes: Long?,
  val dataSizeBytes: Long?,
  val cacheSizeBytes: Long?,
  val totalStorageBytes: Long?,
  val storageAccessRestricted: Boolean,
)

data class DayActivityBucket(
  val dayLabel: String,
  val dayEpochStartMs: Long,
  val durationMs: Long,
)

data class SystemGameUsageSummary(
  val packageName: String,
  val hasPermission: Boolean = false,
  val todayMs: Long = 0L,
  val yesterdayMs: Long = 0L,
  val last7DaysMs: Long = 0L,
  val last30DaysMs: Long = 0L,
  val lastTimeUsedMs: Long = 0L,
  val launchCountEstimate: Int = 0,
  val isCurrentlyForeground: Boolean = false,
  val dailyBucketsByEpochStart: Map<Long, Long> = emptyMap(),
)

data class CombinedGameStatistics(
  val gameInfo: GameDetailInfo,
  val systemUsage: SystemGameUsageSummary,
  val totalPlaytimeMs: Long,
  val drxTrackedPlaytimeMs: Long,
  val todayMs: Long,
  val yesterdayMs: Long,
  val last7DaysMs: Long,
  val last30DaysMs: Long,
  val dailyAverageMs: Long,
  val sessionCount: Int,
  val launchCountEstimate: Int,
  val lastSessionDurationMs: Long,
  val longestSessionMs: Long,
  val peakDayLabel: String,
  val peakDayDurationMs: Long,
  val lastPlayedTimestampMs: Long?,
  val lastSessionStartMs: Long?,
  val lastSessionEndMs: Long?,
  val usesEstimatedSystemUsage: Boolean,
  val chart7Days: List<DayActivityBucket>,
  val chart30Days: List<DayActivityBucket>,
)

data class GamePlaytimeRank(
  val packageName: String,
  val appName: String,
  val totalPlaytimeMs: Long,
  val sessionOrLaunchCount: Int,
  val lastPlayedAtMs: Long?,
  val isEstimated: Boolean,
)

data class GlobalGamingStatistics(
  val totalTrackedGames: Int,
  val installedTrackedGames: Int,
  val totalPlaytimeMs: Long,
  val mostPlayedByTimeName: String?,
  val mostPlayedByTimePkg: String?,
  val mostPlayedByTimeMs: Long,
  val mostOpenedGameName: String?,
  val mostOpenedPkg: String?,
  val mostOpenedCount: Int,
  val lastPlayedGameName: String?,
  val lastPlayedPkg: String?,
  val lastPlayedAtMs: Long?,
  val totalSessionsCount: Int,
  val averageSessionDurationMs: Long,
  val hasUsagePermission: Boolean,
  val usesEstimatedSystemUsage: Boolean,
  val weeklyChart: List<DayActivityBucket>,
  val monthlyChart: List<DayActivityBucket>,
  val rankedGames: List<GamePlaytimeRank>,
)

enum class QuickOverlayProfile(
  val id: String,
  val labelEn: String,
  val labelId: String,
  val pollingIntervalMs: Long,
  val hudMode: HudDisplayMode,
  val hudOpacity: Float,
  val compactHud: Boolean,
  val preferAnimations: Boolean,
  val alertBannersEnabled: Boolean,
) {
  BALANCED(
    id = "balanced",
    labelEn = "Balanced",
    labelId = "Seimbang",
    pollingIntervalMs = 1500L,
    hudMode = HudDisplayMode.STANDARD,
    hudOpacity = 0.90f,
    compactHud = false,
    preferAnimations = true,
    alertBannersEnabled = true,
  ),
  PERFORMANCE_MONITORING(
    id = "performance_monitoring",
    labelEn = "Performance Monitoring",
    labelId = "Monitor Performa",
    pollingIntervalMs = 750L,
    hudMode = HudDisplayMode.FULL,
    hudOpacity = 0.95f,
    compactHud = false,
    preferAnimations = true,
    alertBannersEnabled = true,
  ),
  BATTERY_SAVER(
    id = "battery_saver",
    labelEn = "Battery Saver",
    labelId = "Hemat Baterai",
    pollingIntervalMs = 3000L,
    hudMode = HudDisplayMode.MINI,
    hudOpacity = 0.78f,
    compactHud = true,
    preferAnimations = false,
    alertBannersEnabled = false,
  ),
  MINIMAL_OVERLAY(
    id = "minimal_overlay",
    labelEn = "Minimal Overlay",
    labelId = "Overlay Minimal",
    pollingIntervalMs = 2000L,
    hudMode = HudDisplayMode.MINI,
    hudOpacity = 0.68f,
    compactHud = true,
    preferAnimations = true,
    alertBannersEnabled = false,
  );

  companion object {
    fun fromId(raw: String): QuickOverlayProfile =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: BALANCED
  }
}

data class SessionComparisonMetric(
  val label: String,
  val leftValue: String,
  val rightValue: String,
  val deltaText: String,
)

data class SessionIntelligenceSummary(
  val totalGamingTimeMs: Long = 0L,
  val averageSessionDurationMs: Long = 0L,
  val longestSessionDurationMs: Long = 0L,
  val longestSessionGameName: String? = null,
  val mostPlayedGameName: String? = null,
  val mostPlayedGamePkg: String? = null,
  val mostPlayedTimeMs: Long = 0L,
  val lastPlayedGameName: String? = null,
  val lastPlayedGamePkg: String? = null,
  val lastPlayedAtMs: Long? = null,
  val totalSessionsCount: Int = 0,
  val thisWeekTimeMs: Long = 0L,
  val previousWeekTimeMs: Long = 0L,
  val weekDeltaPercent: Int? = null,
  val averageDailyPlaytimeMs: Long = 0L,
  val peakHourWindow: String? = null,
  val favoriteProfileUsed: String? = null,
  val dailyChart7d: List<DayActivityBucket> = emptyList(),
  val weeklyChart4w: List<DayActivityBucket> = emptyList(),
  val usesSystemUsageEstimate: Boolean = false,
)

enum class DevicePerformanceState {
  READY,
  MONITORING,
  THERMAL_WARNING,
  LIMITED_MONITORING,
  DEVICE_IDLE,
}

enum class SessionTimelineEventType(val code: String) {
  LAUNCHED("launched"),
  MONITORING_STARTED("monitoring_started"),
  TEMP_INCREASED("temp_increased"),
  THERMAL_WARNING("thermal_warning"),
  BATTERY_DROP("battery_drop"),
  NETWORK_CHANGED("network_changed"),
  MEMORY_PRESSURE("memory_pressure"),
  RECORDING_STARTED("recording_started"),
  FPS_DROP("fps_drop"),
  SESSION_ENDED("session_ended"),
}

data class GameResourceReport(
  val packageName: String,
  val gameName: String,
  val sessionCount: Int,
  val totalPlaytimeMs: Long,
  val averageSessionDurationMs: Long,
  val estimatedTotalBatteryDrainPercent: Int,
  val avgRamUsedPercent: Float?,
  val avgRamFreeMb: Long?,
  val avgCpuPercentOrNull: Float?,
  val thermalWarningCount: Int,
  val peakTempC: Float,
  val monitoringAvailabilityLabel: String,
  val hasRestrictedCpu: Boolean,
)

enum class PreGameCheckStatus {
  READY,
  WARNING,
  UNAVAILABLE,
}

data class PreGameCheckItem(
  val id: String,
  val title: String,
  val valueText: String,
  val status: PreGameCheckStatus,
  val detailNote: String,
  val tipText: String? = null,
)

data class PreGameCheckReport(
  val targetGameName: String?,
  val targetPackageName: String?,
  val overallStatus: PreGameCheckStatus,
  val checkedAtMs: Long,
  val items: List<PreGameCheckItem>,
  val summaryTip: String,
)

enum class TouchTestMode(val id: String, val labelEn: String, val labelId: String) {
  TAP("tap", "Tap Test", "Uji Tap"),
  MULTI_TOUCH("multi_touch", "Multi-Touch", "Multi-Touch"),
  TRACKING("tracking", "Drag & Tracking", "Tracking & Geser"),
  GESTURE("gesture", "Swipe & Gesture", "Swipe & Gestur"),
  ACCURACY("accuracy", "Accuracy Target", "Target Akurasi"),
}

data class FocusModeSessionSummary(
  val startedAtMs: Long,
  val endedAtMs: Long,
  val durationMs: Long,
  val targetMinutes: Int,
  val dndActivated: Boolean,
  val screenTimeoutAppliedMs: Int?,
  val completedTarget: Boolean,
)

enum class ScreenshotFormat(val ext: String, val mimeType: String, val label: String) {
  PNG("png", "image/png", "PNG"),
  JPEG("jpg", "image/jpeg", "JPEG"),
}

enum class ScreenshotCaptureMode {
  APP_WINDOW,
  FULL_SCREEN,
}

enum class ThermalTier(val labelEn: String, val labelId: String) {
  NORMAL("Normal", "Normal"),
  WARM("Warm", "Hangat"),
  ELEVATED("Elevated", "Tinggi"),
  CRITICAL("Critical", "Kritis"),
}

data class ThermalGuardSnapshot(
  val batteryTempC: Float,
  val thermalStatusCode: Int,
  val thermalStatusLabel: String,
  val tier: ThermalTier,
  val isCharging: Boolean,
  val sessionPeakTempC: Float,
  val adviceList: List<String>,
  val timestampMs: Long = System.currentTimeMillis(),
)

data class NetworkStabilityEvent(
  val timestampMs: Long,
  val transportLabel: String,
  val subType: String,
  val isConnected: Boolean,
  val qualityLevel: Int,
  val note: String,
)

data class NetworkStabilitySummary(
  val isConnected: Boolean = false,
  val currentTransport: String = "Offline",
  val currentSubType: String = "-",
  val interruptionCount: Int = 0,
  val transitionCount: Int = 0,
  val recentQualitySamples: List<Int> = emptyList(),
  val events: List<NetworkStabilityEvent> = emptyList(),
)

data class SessionRecapSummary(
  val sessionId: String,
  val gameName: String,
  val packageName: String,
  val startedAtMs: Long,
  val endedAtMs: Long,
  val durationMs: Long,
  val profileUsed: GamingProfile,
  val avgUiFps: Float?,
  val performanceWarningsCount: Int,
  val networkEventsCount: Int,
  val batteryStartPercent: Int,
  val batteryEndPercent: Int,
  val peakTempC: Float,
  val recordingCount: Int,
  val screenshotCount: Int,
)

data class GameAppStorageEntry(
  val packageName: String,
  val appName: String,
  val totalBytes: Long,
)

data class SmartStorageSnapshot(
  val deviceTotalBytes: Long,
  val deviceUsedBytes: Long,
  val deviceFreeBytes: Long,
  val drxCacheBytes: Long,
  val screenshotsCount: Int,
  val screenshotsBytes: Long,
  val recordingsCount: Int,
  val recordingsBytes: Long,
  val gameAppsTotalBytes: Long?,
  val gameAppsCount: Int,
  val topGamesStorage: List<GameAppStorageEntry>,
  val hasUsageAccessForApps: Boolean,
  val timestampMs: Long = System.currentTimeMillis(),
)

enum class CompatibilityStatus {
  SUPPORTED,
  LIMITED,
  UNSUPPORTED,
}

data class CompatibilityCheckItem(
  val id: String,
  val title: String,
  val valueText: String,
  val status: CompatibilityStatus,
  val detailNote: String,
)

data class GameLaunchCompatibilityItem(
  val packageName: String,
  val appName: String,
  val versionName: String,
  val isLaunchable: Boolean,
  val statusNote: String,
)

data class GameCompatibilityReport(
  val androidVersionLabel: String,
  val drxVersionLabel: String,
  val overallStatus: CompatibilityStatus,
  val systemChecks: List<CompatibilityCheckItem>,
  val gameChecks: List<GameLaunchCompatibilityItem>,
  val checkedAtMs: Long = System.currentTimeMillis(),
)

enum class SessionGuardAlertType {
  BREAK_REMINDER,
  BATTERY_LOW,
  THERMAL_HIGH,
}

data class SessionGuardAlert(
  val type: SessionGuardAlertType,
  val title: String,
  val message: String,
  val metricText: String,
  val triggeredAtMs: Long,
  val isCritical: Boolean = false,
)

data class SessionGuardStatus(
  val enabled: Boolean,
  val sessionActive: Boolean,
  val sessionDurationMs: Long,
  val breakReminderMinutes: Int,
  val batteryLowThresholdPct: Int,
  val thermalThresholdC: Float,
  val currentBatteryPct: Int,
  val currentTempC: Float,
  val breakSnoozedUntilMs: Long?,
  val activeAlert: SessionGuardAlert?,
  val statusLabel: String,
)

enum class FloatingPanelStyle(val id: String, val labelEn: String, val labelId: String) {
  DRX_GLASS("drx_glass", "DRX Glass", "DRX Kaca"),
  CYBER_GRID("cyber_grid", "Cyber Grid", "Grid Siber"),
  MINIMAL_HUD("minimal_hud", "Minimal HUD", "HUD Minimal"),
  ;

  companion object {
    fun fromId(raw: String): FloatingPanelStyle =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: DRX_GLASS
  }
}

enum class AnimationIntensity(val id: String, val labelEn: String, val labelId: String) {
  FULL("full", "Full", "Penuh"),
  REDUCED("reduced", "Reduced", "Ringan"),
  OFF("off", "Off", "Mati"),
  ;

  companion object {
    fun fromId(raw: String): AnimationIntensity =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: FULL
  }
}

enum class StatDisplayDensity(val id: String, val labelEn: String, val labelId: String) {
  COMPACT("compact", "Compact", "Ringkas"),
  DETAILED("detailed", "Detailed", "Detail"),
  ;

  companion object {
    fun fromId(raw: String): StatDisplayDensity =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: DETAILED
  }
}

enum class TextScalePreset(
  val id: String,
  val scale: Float,
  val labelEn: String,
  val labelId: String,
) {
  SMALL("small", 0.92f, "Small", "Kecil"),
  DEFAULT("default", 1.0f, "Default", "Standar"),
  LARGE("large", 1.12f, "Large", "Besar"),
  ;

  companion object {
    fun fromId(raw: String): TextScalePreset =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: DEFAULT
  }
}

enum class HudIconStyle(val id: String, val labelEn: String, val labelId: String) {
  NEON_VECTOR("neon_vector", "Neon Vector", "Vektor Neon"),
  SHARP_MONO("sharp_mono", "Sharp Mono", "Mono Tegas"),
  ;

  companion object {
    fun fromId(raw: String): HudIconStyle =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: NEON_VECTOR
  }
}

enum class GameHealthBadge(val id: String, val labelEn: String, val labelId: String) {
  EXCELLENT("excellent", "Excellent", "Sangat Baik"),
  GOOD("good", "Good", "Baik"),
  NORMAL("normal", "Normal", "Normal"),
  NEEDS_ATTENTION("needs_attention", "Needs Attention", "Perlu Perhatian"),
}

data class GameHealthScoreSummary(
  val score: Int,
  val badge: GameHealthBadge,
  val breakdownSummary: String,
)

data class BackgroundActivityCandidate(
  val packageName: String,
  val appName: String,
  val totalForegroundMs: Long,
  val lastTimeUsedMs: Long,
)

data class GameLibraryDetailEntry(
  val packageName: String,
  val appName: String,
  val versionName: String,
  val versionCode: Long,
  val firstInstallTimeMs: Long?,
  val lastOpenedAtMs: Long?,
  val totalPlaytimeMs: Long,
  val appBytes: Long?,
  val dataBytes: Long?,
  val cacheBytes: Long?,
  val totalBytes: Long?,
  val deltaBytes: Long?,
  val storageAccessRestricted: Boolean,
)

data class GamingAssistantTip(
  val id: String,
  val title: String,
  val body: String,
  val actionRoute: String? = null,
  val actionLabel: String? = null,
)

data class GamingAssistantDigest(
  val targetGameName: String?,
  val targetCategory: GameCategory,
  val recommendedProfile: GamingProfile,
  val profileReason: String,
  val contextTips: List<GamingAssistantTip>,
  val liveAlerts: List<String>,
  val networkSummary: String,
  val lastSessionSummary: String,
  val troubleshootingItems: List<Pair<String, String>>,
  val generatedAtMs: Long = System.currentTimeMillis(),
)

data class PermissionAuditEntry(
  val key: String,
  val title: String,
  val purpose: String,
  val isGranted: Boolean,
  val isSpecialSetting: Boolean,
)

data class SecurityAuditSnapshot(
  val packageName: String,
  val versionName: String,
  val versionCode: Long,
  val isDebugBuild: Boolean,
  val signingSha256Short: String,
  val noRootVerified: Boolean,
  val noAccessibilityServiceVerified: Boolean,
  val activeScreenCaptureOrMicNote: String,
  val dbFootprintBytes: Long,
  val cacheFootprintBytes: Long,
  val mediaFootprintBytes: Long,
  val permissions: List<PermissionAuditEntry>,
  val checkedAtMs: Long = System.currentTimeMillis(),
)

enum class FpsStabilityMode(
  val id: String,
  val labelEn: String,
  val labelId: String,
  val descriptionEn: String,
  val descriptionId: String,
  val samplingIntervalMs: Long,
  val preferHighRefresh: Boolean,
  val engageAdpf: Boolean,
) {
  PERFORMANCE(
    id = "performance",
    labelEn = "Performance",
    labelId = "Performa",
    descriptionEn = "Maximum permitted display mode preference, ADPF hint session for DRX & fast 750ms telemetry.",
    descriptionId = "Prioritas refresh rate tertinggi yang didukung, sesi ADPF untuk DRX & telemetri cepat 750md.",
    samplingIntervalMs = 750L,
    preferHighRefresh = true,
    engageAdpf = true,
  ),
  BALANCED(
    id = "balanced",
    labelEn = "Balanced",
    labelId = "Seimbang",
    descriptionEn = "Balanced thermal & frame cadence monitoring at 1500ms with smart adaptive refresh hints.",
    descriptionId = "Keseimbangan suhu & pemantauan frame 1500md dengan saran refresh adaptif.",
    samplingIntervalMs = 1500L,
    preferHighRefresh = true,
    engageAdpf = true,
  ),
  BATTERY_SAVER(
    id = "battery_saver",
    labelEn = "Battery Saver",
    labelId = "Hemat Baterai",
    descriptionEn = "Lower DRX polling overhead (3000ms), reduced motion effects & thermal conservation.",
    descriptionId = "Mengurangi beban polling DRX (3000md), efek gerak minimal & penghematan termal.",
    samplingIntervalMs = 3000L,
    preferHighRefresh = false,
    engageAdpf = false,
  );

  companion object {
    fun fromId(raw: String): FpsStabilityMode =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: BALANCED
  }
}

data class HonestFpsSnapshot(
  val drxUiFps: Float?,
  val displayRefreshRateHz: Float,
  val frameTimeMs: Float?,
  val frameStabilityPercent: Int?,
  val externalGameFpsText: String,
  val externalGameFpsNote: String,
  val telemetrySourceLabel: String,
  val isUiMeasurementActive: Boolean,
)

data class BackgroundAppAdvisoryItem(
  val packageName: String,
  val appName: String,
  val lastUsedLabel: String,
  val foregroundMinutesRecent: Int,
)

data class SmartPerformanceScanReport(
  val timestampMs: Long = System.currentTimeMillis(),
  val ramFreeMb: Long,
  val ramTotalMb: Long,
  val ramUsedPercent: Float,
  val drxHeapUsedMb: Float,
  val drxHeapMaxMb: Float,
  val drxCacheBytes: Long,
  val storageFreeBytes: Long,
  val storageTotalBytes: Long,
  val batteryLevelPercent: Int,
  val isCharging: Boolean,
  val batteryTempC: Float,
  val batteryHealthLabel: String,
  val thermalStatusCode: Int,
  val thermalStatusLabel: String,
  val displayRefreshRateHz: Float,
  val supportedRefreshRates: List<Float>,
  val isPowerSaveMode: Boolean,
  val networkSummary: String,
  val networkConnected: Boolean,
  val activeDrxServicesCount: Int,
  val hasUsageAccess: Boolean,
  val backgroundAdvisories: List<BackgroundAppAdvisoryItem>,
  val readinessScore: Int,
  val recommendations: List<String>,
)

data class OptimizationBeforeAfterReport(
  val timestampMs: Long = System.currentTimeMillis(),
  val mode: FpsStabilityMode,
  val ramBeforeFreeMb: Long,
  val ramAfterFreeMb: Long,
  val drxCacheBeforeKb: Long,
  val drxCacheAfterKb: Long,
  val drxHeapBeforeMb: Float,
  val drxHeapAfterMb: Float,
  val displayRefreshRateHz: Float,
  val adpfEngaged: Boolean,
  val actionsApplied: List<String>,
  val userGuidanceSteps: List<String>,
  val honestOutcomeSummary: String,
  val telemetryMeasured: Boolean = true,
)

data class GameModeCompatibilityInfo(
  val apiSupported: Boolean,
  val interventionsApiSupported: Boolean,
  val androidReleaseLabel: String,
  val osGameModeCode: Int,
  val osGameModeLabel: String,
  val targetPackageName: String?,
  val targetIsCategoryGame: Boolean,
  val supportBadgeLabel: String,
  val explanation: String,
)

enum class GameHealthCategory(
  val id: String,
  val labelEn: String,
  val labelId: String,
) {
  STABLE("stable", "Stable", "Stabil"),
  NEEDS_ATTENTION("needs_attention", "Needs Attention", "Perlu Perhatian"),
  HIGH_THERMAL_LOAD("high_thermal_load", "High Thermal Load", "Beban Termal Tinggi"),
  NETWORK_ISSUE("network_issue", "Network Issue", "Kendala Jaringan"),
  INSUFFICIENT_DATA("insufficient_data", "Insufficient Data", "Data Belum Cukup"),
}

data class GameHealthReportV2(
  val packageName: String,
  val gameName: String,
  val category: GameHealthCategory,
  val healthScoreOrNull: Int?,
  val sessionCount: Int,
  val totalPlaytimeMs: Long,
  val peakTempC: Float,
  val avgTempC: Float,
  val batteryDrainPerHourPct: Float?,
  val lastNetworkScore: Int?,
  val evidenceItems: List<String>,
  val honestExplanation: String,
  val recommendations: List<String>,
)

data class SmartAlertItem(
  val id: String,
  val title: String,
  val message: String,
  val severity: String, // INFO, WARNING, CRITICAL
  val actionRoute: String,
  val actionLabel: String,
)

enum class AdaptiveDeviceMode(
  val id: String,
  val labelEn: String,
  val labelId: String,
  val descEn: String,
  val descId: String,
) {
  AUTO(
    id = "auto",
    labelEn = "Auto Adaptive",
    labelId = "Adaptif Otomatis",
    descEn = "Automatically detects device RAM/cores to scale effects and polling.",
    descId = "Otomatis mendeteksi RAM/inti perangkat untuk menyesuaikan efek dan polling.",
  ),
  LOW_END(
    id = "low_end",
    labelEn = "Low-End Optimizer",
    labelId = "Optimasi HP Ringan",
    descEn = "Reduced animations, 4 MB bitmap cache, and lower background polling.",
    descId = "Animasi ringan, cache bitmap 4 MB, dan polling latar lebih hemat.",
  ),
  BALANCED(
    id = "balanced",
    labelEn = "Balanced",
    labelId = "Seimbang",
    descEn = "Smooth UI glass motion with moderate telemetry cadence.",
    descId = "Efek kaca UI halus dengan frekuensi telemetri seimbang.",
  ),
  HIGH_PERFORMANCE(
    id = "high_performance",
    labelEn = "High Performance",
    labelId = "Performa Maksimal",
    descEn = "Full visual effects, 16 MB cache, and fast cockpit telemetry.",
    descId = "Efek visual penuh, cache 16 MB, dan telemetri kokpit cepat.",
  );

  companion object {
    fun fromId(raw: String): AdaptiveDeviceMode =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: AUTO
  }
}

enum class FloatingTriggerStyle(
  val id: String,
  val labelEn: String,
  val labelId: String,
) {
  GAMING_ORB("gaming_orb", "DRX Gaming Orb", "Orb Gaming DRX"),
  EDGE_BAR("edge_bar", "Edge Bar", "Bilah Tepi");

  companion object {
    fun fromId(raw: String): FloatingTriggerStyle =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: GAMING_ORB
  }
}

enum class AiStudioAspectRatio(
  val apiValue: String,
  val label: String,
  val ratioFloat: Float,
) {
  SQUARE_1_1("1:1", "1:1", 1f),
  LANDSCAPE_16_9("16:9", "16:9", 16f / 9f),
  PORTRAIT_9_16("9:16", "9:16", 9f / 16f),
  CLASSIC_4_3("4:3", "4:3", 4f / 3f);

  companion object {
    fun fromApiValue(raw: String): AiStudioAspectRatio =
      entries.firstOrNull { it.apiValue == raw } ?: SQUARE_1_1
  }
}

enum class AiStudioResolution(
  val apiValue: String,
  val label: String,
  val requiresPremium: Boolean,
) {
  RES_1K("1K", "1K Standard", false),
  RES_2K("2K", "2K HD (Pro)", true);

  companion object {
    fun fromApiValue(raw: String): AiStudioResolution =
      entries.firstOrNull { it.apiValue.equals(raw, ignoreCase = true) } ?: RES_1K
  }
}

enum class AiStudioStyle(
  val id: String,
  val labelEn: String,
  val labelId: String,
  val promptModifier: String,
) {
  GAMING_ARTWORK("gaming_artwork", "Gaming Artwork", "Artwork Gaming", "high-detail competitive gaming key art"),
  ANIME("anime", "Anime", "Anime", "crisp modern anime illustration style"),
  CARTOON("cartoon", "Cartoon", "Kartun", "vibrant stylized 2D/3D cartoon style"),
  HAND_DRAWN("hand_drawn", "Hand-Drawn", "Gambar Tangan", "expressive hand-drawn ink sketch illustration"),
  DIGITAL_ILLUSTRATION("digital_illustration", "Digital Art", "Ilustrasi Digital", "clean polished digital concept art"),
  CINEMATIC("cinematic", "Cinematic", "Sinematik", "cinematic atmospheric lighting and depth"),
  MINIMALIST("minimalist", "Minimalist", "Minimalis", "clean geometric minimalist vector aesthetic"),
  FANTASY("fantasy", "Fantasy", "Fantasi", "epic dark fantasy illustration style");
}





