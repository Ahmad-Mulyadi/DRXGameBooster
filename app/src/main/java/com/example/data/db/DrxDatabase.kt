package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    GameEntity::class,
    GameSessionEntity::class,
    NetworkTestEntity::class,
    GamingNoteEntity::class,
    AnnouncementHistoryEntity::class,
    LagReportEntity::class,
    CrashReportEntity::class,
    HealthCheckEntity::class,
    SessionReportEntity::class,
    GameNotificationEntity::class,
    GameEventReminderEntity::class,
    StabilityWarningEntity::class,
    SessionTimelineEventEntity::class,
    GameProfileAutomationEntity::class,
    GameStorageHistoryEntity::class,
    PermissionAuditEntity::class,
    RemoteAnnouncementEntity::class,
    InfoLiveItemStateEntity::class,
    PerformanceScanEntity::class,
    UninstallHistoryEntity::class,
    AiChatMessageEntity::class,
    AiGeneratedImageEntity::class,
    StreakPetProfileEntity::class,
    StreakPetWardrobeEntity::class,
    StreakPetLoadoutEntity::class,
    StreakPetSessionLedgerEntity::class,
    StreakPetMissionEntity::class,
    StreakPetAchievementEntity::class,
  ],
  version = 15,
  exportSchema = false,
)
abstract class DrxDatabase : RoomDatabase() {
  abstract fun gameDao(): GameDao

  abstract fun sessionDao(): SessionDao

  abstract fun networkTestDao(): NetworkTestDao

  abstract fun noteDao(): NoteDao

  abstract fun announcementHistoryDao(): AnnouncementHistoryDao

  abstract fun lagReportDao(): LagReportDao

  abstract fun crashReportDao(): CrashReportDao

  abstract fun healthCheckDao(): HealthCheckDao

  abstract fun sessionReportDao(): SessionReportDao

  abstract fun gameNotificationDao(): GameNotificationDao

  abstract fun gameEventReminderDao(): GameEventReminderDao

  abstract fun stabilityWarningDao(): StabilityWarningDao

  abstract fun sessionTimelineEventDao(): SessionTimelineEventDao

  abstract fun gameProfileAutomationDao(): GameProfileAutomationDao

  abstract fun gameStorageHistoryDao(): GameStorageHistoryDao

  abstract fun permissionAuditDao(): PermissionAuditDao

  abstract fun remoteAnnouncementDao(): RemoteAnnouncementDao

  abstract fun infoLiveStateDao(): InfoLiveStateDao

  abstract fun performanceScanDao(): PerformanceScanDao

  abstract fun uninstallHistoryDao(): UninstallHistoryDao

  abstract fun aiChatMessageDao(): AiChatMessageDao

  abstract fun aiGeneratedImageDao(): AiGeneratedImageDao

  abstract fun streakPetDao(): StreakPetDao

  companion object {
    @Volatile private var INSTANCE: DrxDatabase? = null

    private val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `announcement_history` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `messageId` TEXT NOT NULL,
              `categoryId` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `body` TEXT NOT NULL,
              `targetRoute` TEXT NOT NULL,
              `deliveredAt` INTEGER NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    private val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `lag_reports` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `timestampMs` INTEGER NOT NULL,
              `overallStatus` TEXT NOT NULL,
              `suspectedIssue` TEXT NOT NULL,
              `severityLabel` TEXT NOT NULL,
              `confidencePercent` INTEGER NOT NULL,
              `evidenceSummary` TEXT NOT NULL,
              `recommendation` TEXT NOT NULL,
              `gamePackageName` TEXT NOT NULL,
              `ramFreeMb` INTEGER NOT NULL,
              `batteryTempC` REAL NOT NULL,
              `thermalStatus` INTEGER NOT NULL,
              `storageFreeBytes` INTEGER NOT NULL,
              `networkLatencyMs` REAL,
              `networkType` TEXT NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `crash_reports` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `gamePackageName` TEXT NOT NULL,
              `gameName` TEXT NOT NULL,
              `gameVersion` TEXT NOT NULL,
              `exitClassification` TEXT NOT NULL,
              `sessionStartMs` INTEGER NOT NULL,
              `sessionEndMs` INTEGER NOT NULL,
              `ramFreeMb` INTEGER NOT NULL,
              `ramTotalMb` INTEGER NOT NULL,
              `storageFreeBytes` INTEGER NOT NULL,
              `batteryLevelPercent` INTEGER NOT NULL,
              `batteryTempC` REAL NOT NULL,
              `networkStatus` TEXT NOT NULL,
              `lastPerformanceSummary` TEXT NOT NULL,
              `diagnosticResult` TEXT NOT NULL,
              `preventionTips` TEXT NOT NULL,
              `importedLogSummary` TEXT NOT NULL,
              `timestampMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `health_checks` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `timestampMs` INTEGER NOT NULL,
              `isFullDiagnostic` INTEGER NOT NULL,
              `overallScoreOrNull` INTEGER,
              `readinessTitle` TEXT NOT NULL,
              `categorySummary` TEXT NOT NULL,
              `recommendations` TEXT NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `session_reports` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `gamePackageName` TEXT NOT NULL,
              `gameName` TEXT NOT NULL,
              `startedAtMs` INTEGER NOT NULL,
              `endedAtMs` INTEGER NOT NULL,
              `durationMs` INTEGER NOT NULL,
              `avgUiFpsOrNull` REAL,
              `batteryStartPercent` INTEGER NOT NULL,
              `batteryEndPercent` INTEGER NOT NULL,
              `peakTempC` REAL NOT NULL,
              `ramAvailEndMb` INTEGER NOT NULL,
              `networkSummary` TEXT NOT NULL,
              `detectedConditions` TEXT NOT NULL,
              `recommendations` TEXT NOT NULL,
              `timestampMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `game_notifications` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `notificationKey` TEXT NOT NULL,
              `packageName` TEXT NOT NULL,
              `gameName` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `text` TEXT NOT NULL,
              `bigText` TEXT NOT NULL,
              `subText` TEXT NOT NULL,
              `channelId` TEXT NOT NULL,
              `groupKey` TEXT NOT NULL,
              `timestampMs` INTEGER NOT NULL,
              `dateKey` TEXT NOT NULL,
              `isRead` INTEGER NOT NULL,
              `isImportant` INTEGER NOT NULL,
              `isFavorite` INTEGER NOT NULL,
              `eventCategory` TEXT NOT NULL,
              `thumbnailPath` TEXT NOT NULL,
              `hasActionableIntent` INTEGER NOT NULL,
              `isActiveInShade` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `game_event_reminders` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `notificationId` INTEGER NOT NULL,
              `packageName` TEXT NOT NULL,
              `gameName` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `eventCategory` TEXT NOT NULL,
              `remindAtMs` INTEGER NOT NULL,
              `workRequestId` TEXT NOT NULL,
              `createdAtMs` INTEGER NOT NULL,
              `isCompleted` INTEGER NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `stability_warnings` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `timestampMs` INTEGER NOT NULL,
              `categoryId` TEXT NOT NULL,
              `severity` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `subtitle` TEXT NOT NULL,
              `explanation` TEXT NOT NULL,
              `recommendation` TEXT NOT NULL,
              `metricEvidence` TEXT NOT NULL,
              `ramAvailMb` INTEGER NOT NULL,
              `batteryTempC` REAL NOT NULL,
              `thermalStatusCode` INTEGER NOT NULL,
              `networkSummary` TEXT NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_5_6 =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `session_timeline_events` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `sessionId` TEXT NOT NULL,
              `gamePackageName` TEXT NOT NULL,
              `gameName` TEXT NOT NULL,
              `eventType` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `detail` TEXT NOT NULL,
              `timestampMs` INTEGER NOT NULL,
              `batteryPercent` INTEGER NOT NULL,
              `batteryTempC` REAL NOT NULL,
              `ramFreeMb` INTEGER NOT NULL,
              `ramUsedPercent` REAL NOT NULL,
              `networkStatus` TEXT NOT NULL,
              `thermalStatusCode` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `game_profile_automations` (
              `packageName` TEXT NOT NULL PRIMARY KEY,
              `appName` TEXT NOT NULL,
              `enabled` INTEGER NOT NULL,
              `gamingProfileId` TEXT NOT NULL,
              `hudLayoutId` TEXT NOT NULL,
              `fpsMonitorEnabled` INTEGER NOT NULL,
              `floatingSidebarEnabled` INTEGER NOT NULL,
              `networkMonitorEnabled` INTEGER NOT NULL,
              `quickToolsEnabled` INTEGER NOT NULL,
              `recorderShortcutEnabled` INTEGER NOT NULL,
              `screenshotShortcutEnabled` INTEGER NOT NULL,
              `sessionTimerEnabled` INTEGER NOT NULL,
              `performanceDisplayModeId` INTEGER NOT NULL,
              `autoApplyOnForeground` INTEGER NOT NULL,
              `updatedAtMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_6_7 =
      object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE `game_profile_automations` ADD COLUMN `muteNotificationsDuringGame` INTEGER NOT NULL DEFAULT 0"
          )
          db.execSQL(
            "ALTER TABLE `game_profile_automations` ADD COLUMN `shortcutToolsCsv` TEXT NOT NULL DEFAULT 'screenshot,recorder,notes,calculator'"
          )
          db.execSQL(
            "ALTER TABLE `game_profile_automations` ADD COLUMN `autoRestoreOnExit` INTEGER NOT NULL DEFAULT 1"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `game_storage_history` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `packageName` TEXT NOT NULL,
              `appName` TEXT NOT NULL,
              `totalBytes` INTEGER NOT NULL,
              `appBytes` INTEGER NOT NULL,
              `dataBytes` INTEGER NOT NULL,
              `cacheBytes` INTEGER NOT NULL,
              `recordedAtMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `permission_audit_logs` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `permissionKey` TEXT NOT NULL,
              `actionLabel` TEXT NOT NULL,
              `granted` INTEGER NOT NULL,
              `timestampMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_7_8 =
      object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `remote_announcements` (
              `id` TEXT NOT NULL PRIMARY KEY,
              `title` TEXT NOT NULL,
              `description` TEXT NOT NULL,
              `category` TEXT NOT NULL,
              `imageUrl` TEXT NOT NULL,
              `buttonText` TEXT NOT NULL,
              `buttonUrl` TEXT NOT NULL,
              `priority` TEXT NOT NULL,
              `targetVersion` TEXT NOT NULL,
              `targetAudience` TEXT NOT NULL,
              `showOnce` INTEGER NOT NULL,
              `soundEnabled` INTEGER NOT NULL,
              `enabled` INTEGER NOT NULL,
              `isPopup` INTEGER NOT NULL,
              `publishDate` INTEGER NOT NULL,
              `expirationDate` INTEGER NOT NULL,
              `publishedAt` INTEGER NOT NULL,
              `isRead` INTEGER NOT NULL,
              `isDismissed` INTEGER NOT NULL,
              `cachedAtMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_8_9 =
      object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE `games` ADD COLUMN `isInstalled` INTEGER NOT NULL DEFAULT 1")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `isArchived` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `uninstalledAtMs` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `firstDetectedAtMs` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `lastKnownVersionName` TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `lastKnownVersionCode` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `previousNotes` TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE `announcement_history` ADD COLUMN `isRead` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE `announcement_history` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `info_live_state` (
              `itemKey` TEXT NOT NULL PRIMARY KEY,
              `isRead` INTEGER NOT NULL DEFAULT 0,
              `isDeleted` INTEGER NOT NULL DEFAULT 0,
              `updatedAtMs` INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_9_10 =
      object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE `games` ADD COLUMN `targetFpsOverride` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `autoFpsBoostEnabled` INTEGER NOT NULL DEFAULT 1")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `customBoostTier` TEXT NOT NULL DEFAULT 'balanced'")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `customBrightnessPercent` INTEGER NOT NULL DEFAULT -1")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `customDndEnabled` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `customImmersiveMode` INTEGER NOT NULL DEFAULT 1")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `customPreferHighRefresh` INTEGER NOT NULL DEFAULT 1")
        }
      }

    val MIGRATION_10_11 =
      object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE `games` ADD COLUMN `customHudStyle` TEXT NOT NULL DEFAULT 'follow_theme'")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `customVisibleStatsCsv` TEXT NOT NULL DEFAULT 'FPS,CPU,RAM,BATTERY,TEMP,NETWORK'")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `customHudAlpha` REAL NOT NULL DEFAULT -1.0")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `customMonitoringIntensity` TEXT NOT NULL DEFAULT 'balanced'")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `customNotificationsEnabled` INTEGER NOT NULL DEFAULT 1")
          db.execSQL("ALTER TABLE `games` ADD COLUMN `customShortcutPackagesCsv` TEXT NOT NULL DEFAULT ''")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `performance_scans` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `timestampMs` INTEGER NOT NULL,
              `kind` TEXT NOT NULL,
              `modeId` TEXT NOT NULL,
              `readinessScore` INTEGER NOT NULL,
              `ramBeforeFreeMb` INTEGER NOT NULL,
              `ramAfterFreeMb` INTEGER NOT NULL,
              `drxCacheBeforeKb` INTEGER NOT NULL,
              `drxCacheAfterKb` INTEGER NOT NULL,
              `batteryTempC` REAL NOT NULL,
              `refreshRateHz` REAL NOT NULL,
              `adpfEngaged` INTEGER NOT NULL,
              `actionsSummary` TEXT NOT NULL,
              `honestOutcomeSummary` TEXT NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_11_12 =
      object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE `game_profile_automations` ADD COLUMN `brightnessPercent` INTEGER NOT NULL DEFAULT -1"
          )
          db.execSQL(
            "ALTER TABLE `game_profile_automations` ADD COLUMN `mediaVolumePercent` INTEGER NOT NULL DEFAULT -1"
          )
          db.execSQL(
            "ALTER TABLE `game_profile_automations` ADD COLUMN `ringVolumePercent` INTEGER NOT NULL DEFAULT -1"
          )
          db.execSQL(
            "ALTER TABLE `game_profile_automations` ADD COLUMN `enableDnd` INTEGER NOT NULL DEFAULT 0"
          )
        }
      }

    val MIGRATION_12_13 =
      object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `uninstall_history` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `packageName` TEXT NOT NULL,
              `appName` TEXT NOT NULL,
              `versionName` TEXT NOT NULL,
              `versionCode` INTEGER NOT NULL,
              `totalPlayTimeMs` INTEGER NOT NULL,
              `sessionCount` INTEGER NOT NULL,
              `notesSnapshot` TEXT NOT NULL,
              `uninstalledAtMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `ai_chat_messages` (
              `id` TEXT NOT NULL PRIMARY KEY,
              `conversationId` TEXT NOT NULL,
              `conversationTitle` TEXT NOT NULL,
              `role` TEXT NOT NULL,
              `text` TEXT NOT NULL,
              `modelUsed` TEXT NOT NULL,
              `createdAtMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `ai_generated_images` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `prompt` TEXT NOT NULL,
              `aspectRatio` TEXT NOT NULL,
              `resolution` TEXT NOT NULL,
              `localPath` TEXT NOT NULL,
              `galleryUri` TEXT NOT NULL,
              `modelUsed` TEXT NOT NULL,
              `createdAtMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_13_14 =
      object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `streak_pet_profile` (
              `id` INTEGER NOT NULL PRIMARY KEY,
              `activeCharacterId` TEXT NOT NULL,
              `level` INTEGER NOT NULL,
              `totalXp` INTEGER NOT NULL,
              `currentDailyStreak` INTEGER NOT NULL,
              `longestDailyStreak` INTEGER NOT NULL,
              `currentWeeklyStreak` INTEGER NOT NULL,
              `longestWeeklyStreak` INTEGER NOT NULL,
              `lastStreakDateKey` TEXT NOT NULL,
              `lastWeeklyStreakKey` TEXT NOT NULL,
              `dailyPlayedMinutesToday` INTEGER NOT NULL,
              `dailyDateKey` TEXT NOT NULL,
              `dailyTargetBonusClaimedDateKey` TEXT NOT NULL,
              `weeklyPlayedMinutesThisWeek` INTEGER NOT NULL,
              `weeklySessionsCountThisWeek` INTEGER NOT NULL,
              `weeklyKey` TEXT NOT NULL,
              `totalActivePlaytimeMs` INTEGER NOT NULL,
              `totalLauncherSessions` INTEGER NOT NULL,
              `lastActivePlayAtMs` INTEGER NOT NULL,
              `customPortraitUrisJson` TEXT NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `streak_pet_wardrobe` (
              `itemId` TEXT NOT NULL PRIMARY KEY,
              `unlocked` INTEGER NOT NULL,
              `unlockedAtMs` INTEGER NOT NULL,
              `unlockSource` TEXT NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `streak_pet_loadouts` (
              `characterId` TEXT NOT NULL PRIMARY KEY,
              `outfitId` TEXT,
              `shirtId` TEXT,
              `pantsSkirtId` TEXT,
              `shoesId` TEXT,
              `hairId` TEXT,
              `hatId` TEXT,
              `glassesId` TEXT,
              `accessoryId` TEXT,
              `visualEffectId` TEXT,
              `backgroundAuraId` TEXT,
              `updatedAtMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `streak_pet_session_ledger` (
              `sessionId` TEXT NOT NULL PRIMARY KEY,
              `gamePackageName` TEXT NOT NULL,
              `gameName` TEXT NOT NULL,
              `launchedViaDrx` INTEGER NOT NULL,
              `startedAtMs` INTEGER NOT NULL,
              `endedAtMs` INTEGER NOT NULL,
              `activePlayMs` INTEGER NOT NULL,
              `xpAwarded` INTEGER NOT NULL,
              `bonusXpAwarded` INTEGER NOT NULL,
              `claimedAtMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `streak_pet_missions` (
              `missionId` TEXT NOT NULL PRIMARY KEY,
              `weekKey` TEXT NOT NULL,
              `progressValue` INTEGER NOT NULL,
              `targetValue` INTEGER NOT NULL,
              `completed` INTEGER NOT NULL,
              `rewardClaimed` INTEGER NOT NULL,
              `updatedAtMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `streak_pet_achievements` (
              `achievementId` TEXT NOT NULL PRIMARY KEY,
              `unlocked` INTEGER NOT NULL,
              `unlockedAtMs` INTEGER NOT NULL,
              `progressValue` INTEGER NOT NULL,
              `targetValue` INTEGER NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_14_15 =
      object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE `streak_pet_profile` ADD COLUMN `customCharacterNamesJson` TEXT NOT NULL DEFAULT ''"
          )
          db.execSQL(
            "ALTER TABLE `streak_pet_profile` ADD COLUMN `lastBehaviorState` TEXT NOT NULL DEFAULT 'idle'"
          )
          db.execSQL(
            "ALTER TABLE `streak_pet_profile` ADD COLUMN `totalDaysPlayed` INTEGER NOT NULL DEFAULT 0"
          )
          db.execSQL(
            "ALTER TABLE `streak_pet_profile` ADD COLUMN `lastClockSanityMs` INTEGER NOT NULL DEFAULT 0"
          )
        }
      }

    fun getInstance(context: Context): DrxDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                DrxDatabase::class.java,
                "drx_game_turbo_pro.db",
              )
              .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
                MIGRATION_11_12,
                MIGRATION_12_13,
                MIGRATION_13_14,
                MIGRATION_14_15,
              )
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}
