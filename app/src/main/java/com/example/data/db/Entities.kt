package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "games")
data class GameEntity(
  @PrimaryKey val packageName: String,
  val appName: String,
  val category: String,
  val isFavorite: Boolean = false,
  val profileName: String = "balanced",
  val lastPlayedAt: Long = 0L,
  val playCount: Int = 0,
  val totalPlayTimeMs: Long = 0L,
  val addedAt: Long = System.currentTimeMillis(),
  val isInstalled: Boolean = true,
  val isArchived: Boolean = false,
  val uninstalledAtMs: Long = 0L,
  val firstDetectedAtMs: Long = 0L,
  val lastKnownVersionName: String = "",
  val lastKnownVersionCode: Long = 0L,
  val previousNotes: String = "",
  val targetFpsOverride: Int = 0,
  val autoFpsBoostEnabled: Boolean = true,
  val customBoostTier: String = "balanced",
  val customBrightnessPercent: Int = -1,
  val customDndEnabled: Boolean = false,
  val customImmersiveMode: Boolean = true,
  val customPreferHighRefresh: Boolean = true,
  val customHudStyle: String = "follow_theme",
  val customVisibleStatsCsv: String = "FPS,CPU,RAM,BATTERY,TEMP,NETWORK",
  val customHudAlpha: Float = -1f,
  val customMonitoringIntensity: String = "balanced",
  val customNotificationsEnabled: Boolean = true,
  val customShortcutPackagesCsv: String = "",
)

@Entity(tableName = "game_sessions")
data class GameSessionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val gamePackageName: String,
  val gameName: String,
  val startedAt: Long,
  val endedAt: Long,
  val durationMs: Long,
  val profileUsed: String,
  val batteryStartPercent: Int,
  val batteryEndPercent: Int,
  val peakTempC: Float,
)

@Entity(tableName = "network_tests")
data class NetworkTestEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestamp: Long = System.currentTimeMillis(),
  val host: String,
  val pingMs: Float,
  val jitterMs: Float,
  val packetLossPercent: Float,
  val downloadMbps: Float,
  val stabilityScore: Int,
  val networkType: String,
)

@Entity(tableName = "gaming_notes")
data class GamingNoteEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val content: String,
  val gameTag: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "announcement_history")
data class AnnouncementHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val messageId: String,
  val categoryId: String,
  val title: String,
  val body: String,
  val targetRoute: String,
  val deliveredAt: Long = System.currentTimeMillis(),
  val isRead: Boolean = false,
  val isDeleted: Boolean = false,
)

@Entity(tableName = "lag_reports")
data class LagReportEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMs: Long = System.currentTimeMillis(),
  val overallStatus: String,
  val suspectedIssue: String,
  val severityLabel: String,
  val confidencePercent: Int,
  val evidenceSummary: String,
  val recommendation: String,
  val gamePackageName: String = "",
  val ramFreeMb: Long = 0L,
  val batteryTempC: Float = 0f,
  val thermalStatus: Int = 0,
  val storageFreeBytes: Long = 0L,
  val networkLatencyMs: Float? = null,
  val networkType: String = "",
)

@Entity(tableName = "crash_reports")
data class CrashReportEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val gamePackageName: String,
  val gameName: String,
  val gameVersion: String,
  val exitClassification: String,
  val sessionStartMs: Long,
  val sessionEndMs: Long,
  val ramFreeMb: Long,
  val ramTotalMb: Long,
  val storageFreeBytes: Long,
  val batteryLevelPercent: Int,
  val batteryTempC: Float,
  val networkStatus: String,
  val lastPerformanceSummary: String,
  val diagnosticResult: String,
  val preventionTips: String,
  val importedLogSummary: String = "",
  val timestampMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "health_checks")
data class HealthCheckEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMs: Long = System.currentTimeMillis(),
  val isFullDiagnostic: Boolean,
  val overallScoreOrNull: Int?,
  val readinessTitle: String,
  val categorySummary: String,
  val recommendations: String,
)

@Entity(tableName = "session_reports")
data class SessionReportEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val gamePackageName: String,
  val gameName: String,
  val startedAtMs: Long,
  val endedAtMs: Long,
  val durationMs: Long,
  val avgUiFpsOrNull: Float?,
  val batteryStartPercent: Int,
  val batteryEndPercent: Int,
  val peakTempC: Float,
  val ramAvailEndMb: Long,
  val networkSummary: String,
  val detectedConditions: String,
  val recommendations: String,
  val timestampMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "game_notifications")
data class GameNotificationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val notificationKey: String,
  val packageName: String,
  val gameName: String,
  val title: String,
  val text: String,
  val bigText: String = "",
  val subText: String = "",
  val channelId: String = "",
  val groupKey: String = "",
  val timestampMs: Long,
  val dateKey: String,
  val isRead: Boolean = false,
  val isImportant: Boolean = false,
  val isFavorite: Boolean = false,
  val eventCategory: String = "GENERAL",
  val thumbnailPath: String = "",
  val hasActionableIntent: Boolean = false,
  val isActiveInShade: Boolean = true,
)

@Entity(tableName = "game_event_reminders")
data class GameEventReminderEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val notificationId: Long,
  val packageName: String,
  val gameName: String,
  val title: String,
  val eventCategory: String,
  val remindAtMs: Long,
  val workRequestId: String = "",
  val createdAtMs: Long = System.currentTimeMillis(),
  val isCompleted: Boolean = false,
)

@Entity(tableName = "stability_warnings")
data class StabilityWarningEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMs: Long = System.currentTimeMillis(),
  val categoryId: String,
  val severity: String,
  val title: String,
  val subtitle: String,
  val explanation: String,
  val recommendation: String,
  val metricEvidence: String,
  val ramAvailMb: Long,
  val batteryTempC: Float,
  val thermalStatusCode: Int,
  val networkSummary: String,
)

@Entity(tableName = "session_timeline_events")
data class SessionTimelineEventEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val sessionId: String,
  val gamePackageName: String,
  val gameName: String,
  val eventType: String, // LAUNCHED, MONITORING_STARTED, TEMP_INCREASED, NETWORK_CHANGED, THERMAL_WARNING, BATTERY_DROP, SESSION_ENDED
  val title: String,
  val detail: String,
  val timestampMs: Long,
  val batteryPercent: Int,
  val batteryTempC: Float,
  val ramFreeMb: Long,
  val ramUsedPercent: Float,
  val networkStatus: String,
  val thermalStatusCode: Int,
)

@Entity(tableName = "game_profile_automations")
data class GameProfileAutomationEntity(
  @PrimaryKey val packageName: String,
  val appName: String,
  val enabled: Boolean = true,
  val gamingProfileId: String = "balanced",
  val hudLayoutId: String = "standard",
  val fpsMonitorEnabled: Boolean = true,
  val floatingSidebarEnabled: Boolean = true,
  val networkMonitorEnabled: Boolean = true,
  val quickToolsEnabled: Boolean = true,
  val recorderShortcutEnabled: Boolean = true,
  val screenshotShortcutEnabled: Boolean = true,
  val sessionTimerEnabled: Boolean = true,
  val performanceDisplayModeId: Int = 0,
  val autoApplyOnForeground: Boolean = true,
  val updatedAtMs: Long = System.currentTimeMillis(),
  val muteNotificationsDuringGame: Boolean = false,
  val shortcutToolsCsv: String = "screenshot,recorder,notes,calculator",
  val autoRestoreOnExit: Boolean = true,
  val brightnessPercent: Int = -1,
  val mediaVolumePercent: Int = -1,
  val ringVolumePercent: Int = -1,
  val enableDnd: Boolean = false,
)

@Entity(tableName = "game_storage_history")
data class GameStorageHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val packageName: String,
  val appName: String,
  val totalBytes: Long,
  val appBytes: Long,
  val dataBytes: Long,
  val cacheBytes: Long,
  val recordedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "permission_audit_logs")
data class PermissionAuditEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val permissionKey: String,
  val actionLabel: String,
  val granted: Boolean,
  val timestampMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "remote_announcements")
data class RemoteAnnouncementEntity(
  @PrimaryKey val id: String,
  val title: String,
  val description: String,
  val category: String,
  val imageUrl: String = "",
  val buttonText: String = "",
  val buttonUrl: String = "",
  val priority: String = "NORMAL",
  val targetVersion: String = "",
  val targetAudience: String = "ALL",
  val showOnce: Boolean = true,
  val soundEnabled: Boolean = false,
  val enabled: Boolean = true,
  val isPopup: Boolean = false,
  val publishDate: Long = 0L,
  val expirationDate: Long = 0L,
  val publishedAt: Long = 0L,
  val isRead: Boolean = false,
  val isDismissed: Boolean = false,
  val cachedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "info_live_state")
data class InfoLiveItemStateEntity(
  @PrimaryKey val itemKey: String,
  val isRead: Boolean = false,
  val isDeleted: Boolean = false,
  val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "performance_scans")
data class PerformanceScanEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMs: Long = System.currentTimeMillis(),
  val kind: String, // SCAN or OPTIMIZE
  val modeId: String,
  val readinessScore: Int,
  val ramBeforeFreeMb: Long,
  val ramAfterFreeMb: Long,
  val drxCacheBeforeKb: Long,
  val drxCacheAfterKb: Long,
  val batteryTempC: Float,
  val refreshRateHz: Float,
  val adpfEngaged: Boolean,
  val actionsSummary: String,
  val honestOutcomeSummary: String,
)

@Entity(tableName = "uninstall_history")
data class UninstallHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val packageName: String,
  val appName: String,
  val versionName: String,
  val versionCode: Long,
  val totalPlayTimeMs: Long,
  val sessionCount: Int,
  val notesSnapshot: String,
  val uninstalledAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "ai_chat_messages")
data class AiChatMessageEntity(
  @PrimaryKey val id: String,
  val conversationId: String,
  val conversationTitle: String,
  val role: String, // USER or ASSISTANT
  val text: String,
  val modelUsed: String = "",
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "ai_generated_images")
data class AiGeneratedImageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val prompt: String,
  val aspectRatio: String,
  val resolution: String,
  val localPath: String,
  val galleryUri: String = "",
  val modelUsed: String,
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "streak_pet_profile")
data class StreakPetProfileEntity(
  @PrimaryKey val id: Int = 1,
  val activeCharacterId: String = "kaelen",
  val level: Int = 1,
  val totalXp: Int = 0,
  val currentDailyStreak: Int = 0,
  val longestDailyStreak: Int = 0,
  val currentWeeklyStreak: Int = 0,
  val longestWeeklyStreak: Int = 0,
  val lastStreakDateKey: String = "",
  val lastWeeklyStreakKey: String = "",
  val dailyPlayedMinutesToday: Int = 0,
  val dailyDateKey: String = "",
  val dailyTargetBonusClaimedDateKey: String = "",
  val weeklyPlayedMinutesThisWeek: Int = 0,
  val weeklySessionsCountThisWeek: Int = 0,
  val weeklyKey: String = "",
  val totalActivePlaytimeMs: Long = 0L,
  val totalLauncherSessions: Int = 0,
  val lastActivePlayAtMs: Long = 0L,
  val customPortraitUrisJson: String = "",
  val customCharacterNamesJson: String = "",
  val lastBehaviorState: String = "idle",
  val totalDaysPlayed: Int = 0,
  val lastClockSanityMs: Long = 0L,
)

@Entity(tableName = "streak_pet_wardrobe")
data class StreakPetWardrobeEntity(
  @PrimaryKey val itemId: String,
  val unlocked: Boolean = false,
  val unlockedAtMs: Long = 0L,
  val unlockSource: String = "",
)

@Entity(tableName = "streak_pet_loadouts")
data class StreakPetLoadoutEntity(
  @PrimaryKey val characterId: String,
  val outfitId: String? = "outfit_beginner",
  val shirtId: String? = "shirt_starter_tee",
  val pantsSkirtId: String? = "pants_runner_shorts",
  val shoesId: String? = "shoes_classic_sneakers",
  val hairId: String? = "hair_signature",
  val hatId: String? = null,
  val glassesId: String? = null,
  val accessoryId: String? = "acc_drx_wristband",
  val visualEffectId: String? = null,
  val backgroundAuraId: String? = "aura_drx_core",
  val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "streak_pet_session_ledger")
data class StreakPetSessionLedgerEntity(
  @PrimaryKey val sessionId: String,
  val gamePackageName: String,
  val gameName: String,
  val launchedViaDrx: Boolean,
  val startedAtMs: Long,
  val endedAtMs: Long,
  val activePlayMs: Long,
  val xpAwarded: Int,
  val bonusXpAwarded: Int,
  val claimedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "streak_pet_missions")
data class StreakPetMissionEntity(
  @PrimaryKey val missionId: String,
  val weekKey: String,
  val progressValue: Int = 0,
  val targetValue: Int = 1,
  val completed: Boolean = false,
  val rewardClaimed: Boolean = false,
  val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "streak_pet_achievements")
data class StreakPetAchievementEntity(
  @PrimaryKey val achievementId: String,
  val unlocked: Boolean = false,
  val unlockedAtMs: Long = 0L,
  val progressValue: Int = 0,
  val targetValue: Int = 1,
)


