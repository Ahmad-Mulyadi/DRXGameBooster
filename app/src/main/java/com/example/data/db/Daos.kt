package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
  @Query("SELECT * FROM games ORDER BY isFavorite DESC, lastPlayedAt DESC, appName ASC")
  fun observeAllGames(): Flow<List<GameEntity>>

  @Query("SELECT * FROM games WHERE isInstalled = 1 AND isArchived = 0 ORDER BY isFavorite DESC, lastPlayedAt DESC, appName ASC")
  fun observeInstalledGames(): Flow<List<GameEntity>>

  @Query("SELECT * FROM games WHERE isArchived = 1 OR isInstalled = 0 ORDER BY uninstalledAtMs DESC, lastPlayedAt DESC, appName ASC")
  fun observeArchivedGames(): Flow<List<GameEntity>>

  @Query("SELECT * FROM games")
  suspend fun getAllSnapshot(): List<GameEntity>

  @Query("SELECT * FROM games WHERE packageName = :pkg LIMIT 1")
  suspend fun getGame(pkg: String): GameEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertGame(game: GameEntity)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertAllIgnore(games: List<GameEntity>)

  @Update
  suspend fun updateGame(game: GameEntity)

  @Query("UPDATE games SET isInstalled = 0, isArchived = 1, uninstalledAtMs = :uninstalledAtMs WHERE packageName = :pkg")
  suspend fun markUninstalled(pkg: String, uninstalledAtMs: Long)

  @Query("UPDATE games SET isInstalled = 1, isArchived = 0, uninstalledAtMs = 0, appName = :appName, lastKnownVersionName = :versionName, lastKnownVersionCode = :versionCode WHERE packageName = :pkg")
  suspend fun restoreReinstalled(pkg: String, appName: String, versionName: String, versionCode: Long)

  @Query("UPDATE games SET lastKnownVersionName = :versionName, lastKnownVersionCode = :versionCode, firstDetectedAtMs = CASE WHEN firstDetectedAtMs = 0 THEN :firstDetectedAtMs ELSE firstDetectedAtMs END WHERE packageName = :pkg")
  suspend fun updateVersionMeta(pkg: String, versionName: String, versionCode: Long, firstDetectedAtMs: Long)

  @Query("UPDATE games SET previousNotes = :notes WHERE packageName = :pkg")
  suspend fun updateNotes(pkg: String, notes: String)

  @Query(
    """
    UPDATE games SET
      profileName = :profileName,
      targetFpsOverride = :targetFpsOverride,
      autoFpsBoostEnabled = :autoFpsBoostEnabled,
      customBoostTier = :customBoostTier,
      customBrightnessPercent = :customBrightnessPercent,
      customDndEnabled = :customDndEnabled,
      customImmersiveMode = :customImmersiveMode,
      customPreferHighRefresh = :customPreferHighRefresh
    WHERE packageName = :pkg
    """
  )
  suspend fun updateCustomPerformanceProfile(
    pkg: String,
    profileName: String,
    targetFpsOverride: Int,
    autoFpsBoostEnabled: Boolean,
    customBoostTier: String,
    customBrightnessPercent: Int,
    customDndEnabled: Boolean,
    customImmersiveMode: Boolean,
    customPreferHighRefresh: Boolean,
  )

  @Query(
    """
    UPDATE games SET
      profileName = :profileName,
      targetFpsOverride = :targetFpsOverride,
      autoFpsBoostEnabled = :autoFpsBoostEnabled,
      customBoostTier = :customBoostTier,
      customBrightnessPercent = :customBrightnessPercent,
      customDndEnabled = :customDndEnabled,
      customImmersiveMode = :customImmersiveMode,
      customPreferHighRefresh = :customPreferHighRefresh,
      customHudStyle = :customHudStyle,
      customVisibleStatsCsv = :customVisibleStatsCsv,
      customHudAlpha = :customHudAlpha,
      customMonitoringIntensity = :customMonitoringIntensity,
      customNotificationsEnabled = :customNotificationsEnabled,
      customShortcutPackagesCsv = :customShortcutPackagesCsv
    WHERE packageName = :pkg
    """
  )
  suspend fun updateFullCustomProfile(
    pkg: String,
    profileName: String,
    targetFpsOverride: Int,
    autoFpsBoostEnabled: Boolean,
    customBoostTier: String,
    customBrightnessPercent: Int,
    customDndEnabled: Boolean,
    customImmersiveMode: Boolean,
    customPreferHighRefresh: Boolean,
    customHudStyle: String,
    customVisibleStatsCsv: String,
    customHudAlpha: Float,
    customMonitoringIntensity: String,
    customNotificationsEnabled: Boolean,
    customShortcutPackagesCsv: String,
  )

  @Query("DELETE FROM games WHERE packageName = :pkg")
  suspend fun deleteGame(pkg: String)

  @Query("DELETE FROM games")
  suspend fun clearAll()
}

@Dao
interface SessionDao {
  @Query("SELECT * FROM game_sessions ORDER BY startedAt DESC")
  fun observeAllSessions(): Flow<List<GameSessionEntity>>

  @Query("SELECT * FROM game_sessions ORDER BY startedAt DESC LIMIT :limit")
  fun observeRecentSessions(limit: Int): Flow<List<GameSessionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSession(session: GameSessionEntity): Long

  @Query("DELETE FROM game_sessions")
  suspend fun clearAll()
}

@Dao
interface NetworkTestDao {
  @Query("SELECT * FROM network_tests ORDER BY timestamp DESC LIMIT 50")
  fun observeRecentTests(): Flow<List<NetworkTestEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTest(test: NetworkTestEntity): Long

  @Query("DELETE FROM network_tests")
  suspend fun clearAll()
}

@Dao
interface NoteDao {
  @Query("SELECT * FROM gaming_notes ORDER BY updatedAt DESC")
  fun observeAllNotes(): Flow<List<GamingNoteEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertNote(note: GamingNoteEntity): Long

  @Query("DELETE FROM gaming_notes WHERE id = :id")
  suspend fun deleteNote(id: Long)

  @Query("DELETE FROM gaming_notes")
  suspend fun clearAll()
}

@Dao
interface AnnouncementHistoryDao {
  @Query("SELECT * FROM announcement_history WHERE isDeleted = 0 ORDER BY deliveredAt DESC LIMIT 50")
  fun observeRecentAnnouncements(): Flow<List<AnnouncementHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAnnouncement(item: AnnouncementHistoryEntity): Long

  @Query("UPDATE announcement_history SET isRead = 1 WHERE id = :id")
  suspend fun markRead(id: Long)

  @Query("UPDATE announcement_history SET isRead = 1 WHERE isRead = 0")
  suspend fun markAllRead()

  @Query("UPDATE announcement_history SET isDeleted = 1 WHERE id = :id")
  suspend fun softDeleteById(id: Long)

  @Query("DELETE FROM announcement_history")
  suspend fun clearAll()
}

@Dao
interface LagReportDao {
  @Query("SELECT * FROM lag_reports ORDER BY timestampMs DESC LIMIT 100")
  fun observeAll(): Flow<List<LagReportEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: LagReportEntity): Long

  @Query("DELETE FROM lag_reports WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM lag_reports")
  suspend fun clearAll()
}

@Dao
interface CrashReportDao {
  @Query("SELECT * FROM crash_reports ORDER BY timestampMs DESC LIMIT 100")
  fun observeAll(): Flow<List<CrashReportEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: CrashReportEntity): Long

  @Query("DELETE FROM crash_reports WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM crash_reports")
  suspend fun clearAll()
}

@Dao
interface HealthCheckDao {
  @Query("SELECT * FROM health_checks ORDER BY timestampMs DESC LIMIT 100")
  fun observeAll(): Flow<List<HealthCheckEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: HealthCheckEntity): Long

  @Query("DELETE FROM health_checks WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM health_checks")
  suspend fun clearAll()
}

@Dao
interface SessionReportDao {
  @Query("SELECT * FROM session_reports ORDER BY endedAtMs DESC LIMIT 100")
  fun observeAll(): Flow<List<SessionReportEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: SessionReportEntity): Long

  @Query("DELETE FROM session_reports WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM session_reports")
  suspend fun clearAll()
}

@Dao
interface GameNotificationDao {
  @Query("SELECT * FROM game_notifications ORDER BY timestampMs DESC LIMIT 500")
  fun observeAll(): Flow<List<GameNotificationEntity>>

  @Query("SELECT * FROM game_notifications WHERE notificationKey = :key LIMIT 1")
  suspend fun getByNotificationKey(key: String): GameNotificationEntity?

  @Query("SELECT * FROM game_notifications WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): GameNotificationEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertOrReplace(item: GameNotificationEntity): Long

  @Query("UPDATE game_notifications SET isRead = :isRead WHERE id = :id")
  suspend fun setRead(id: Long, isRead: Boolean)

  @Query("UPDATE game_notifications SET isRead = 1 WHERE isRead = 0")
  suspend fun markAllRead()

  @Query("UPDATE game_notifications SET isFavorite = :isFavorite WHERE id = :id")
  suspend fun setFavorite(id: Long, isFavorite: Boolean)

  @Query("UPDATE game_notifications SET isImportant = :isImportant WHERE id = :id")
  suspend fun setImportant(id: Long, isImportant: Boolean)

  @Query("UPDATE game_notifications SET isActiveInShade = 0 WHERE notificationKey = :key")
  suspend fun markRemovedFromShade(key: String)

  @Query("DELETE FROM game_notifications WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM game_notifications WHERE packageName = :packageName")
  suspend fun deleteByPackage(packageName: String)

  @Query("DELETE FROM game_notifications")
  suspend fun clearAll()
}

@Dao
interface GameEventReminderDao {
  @Query("SELECT * FROM game_event_reminders ORDER BY remindAtMs ASC")
  fun observeAll(): Flow<List<GameEventReminderEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: GameEventReminderEntity): Long

  @Query("UPDATE game_event_reminders SET isCompleted = 1 WHERE id = :id")
  suspend fun markCompleted(id: Long)

  @Query("DELETE FROM game_event_reminders WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM game_event_reminders")
  suspend fun clearAll()
}

@Dao
interface StabilityWarningDao {
  @Query("SELECT * FROM stability_warnings ORDER BY timestampMs DESC LIMIT 200")
  fun observeAll(): Flow<List<StabilityWarningEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: StabilityWarningEntity): Long

  @Query("DELETE FROM stability_warnings WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM stability_warnings")
  suspend fun clearAll()
}

@Dao
interface SessionTimelineEventDao {
  @Query("SELECT * FROM session_timeline_events ORDER BY timestampMs DESC LIMIT 500")
  fun observeAll(): Flow<List<SessionTimelineEventEntity>>

  @Query("SELECT * FROM session_timeline_events WHERE sessionId = :sessionId ORDER BY timestampMs ASC")
  suspend fun getBySessionId(sessionId: String): List<SessionTimelineEventEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: SessionTimelineEventEntity): Long

  @Query("DELETE FROM session_timeline_events WHERE sessionId = :sessionId")
  suspend fun deleteBySessionId(sessionId: String)

  @Query("DELETE FROM session_timeline_events")
  suspend fun clearAll()
}

@Dao
interface GameProfileAutomationDao {
  @Query("SELECT * FROM game_profile_automations ORDER BY updatedAtMs DESC")
  fun observeAll(): Flow<List<GameProfileAutomationEntity>>

  @Query("SELECT * FROM game_profile_automations ORDER BY updatedAtMs DESC")
  suspend fun getAllSnapshot(): List<GameProfileAutomationEntity>

  @Query("SELECT * FROM game_profile_automations WHERE packageName = :packageName LIMIT 1")
  suspend fun getByPackage(packageName: String): GameProfileAutomationEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: GameProfileAutomationEntity)

  @Query("DELETE FROM game_profile_automations WHERE packageName = :packageName")
  suspend fun deleteByPackage(packageName: String)

  @Query("DELETE FROM game_profile_automations")
  suspend fun clearAll()
}

@Dao
interface GameStorageHistoryDao {
  @Query("SELECT * FROM game_storage_history ORDER BY recordedAtMs DESC LIMIT 300")
  fun observeAll(): Flow<List<GameStorageHistoryEntity>>

  @Query("SELECT * FROM game_storage_history WHERE packageName = :packageName ORDER BY recordedAtMs DESC LIMIT 2")
  suspend fun getLatestTwoForPackage(packageName: String): List<GameStorageHistoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: GameStorageHistoryEntity): Long

  @Query("DELETE FROM game_storage_history")
  suspend fun clearAll()
}

@Dao
interface PermissionAuditDao {
  @Query("SELECT * FROM permission_audit_logs ORDER BY timestampMs DESC LIMIT 120")
  fun observeAll(): Flow<List<PermissionAuditEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: PermissionAuditEntity): Long

  @Query("DELETE FROM permission_audit_logs")
  suspend fun clearAll()
}

@Dao
interface RemoteAnnouncementDao {
  @Query("SELECT * FROM remote_announcements ORDER BY publishedAt DESC, cachedAtMs DESC LIMIT 120")
  fun observeAll(): Flow<List<RemoteAnnouncementEntity>>

  @Query("SELECT * FROM remote_announcements ORDER BY publishedAt DESC, cachedAtMs DESC LIMIT 120")
  suspend fun getAllSnapshot(): List<RemoteAnnouncementEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<RemoteAnnouncementEntity>)

  @Query("UPDATE remote_announcements SET isRead = 1 WHERE id = :id")
  suspend fun markRead(id: String)

  @Query("UPDATE remote_announcements SET isRead = 1 WHERE isRead = 0")
  suspend fun markAllRead()

  @Query("UPDATE remote_announcements SET isDismissed = 1, isRead = 1 WHERE id = :id")
  suspend fun markDismissed(id: String)

  @Query("DELETE FROM remote_announcements WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM remote_announcements")
  suspend fun clearAll()
}

@Dao
interface InfoLiveStateDao {
  @Query("SELECT * FROM info_live_state")
  fun observeAll(): Flow<List<InfoLiveItemStateEntity>>

  @Query("SELECT * FROM info_live_state")
  suspend fun getAllSnapshot(): List<InfoLiveItemStateEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: InfoLiveItemStateEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<InfoLiveItemStateEntity>)

  @Query("DELETE FROM info_live_state")
  suspend fun clearAll()
}

@Dao
interface PerformanceScanDao {
  @Query("SELECT * FROM performance_scans ORDER BY timestampMs DESC LIMIT 100")
  fun observeAll(): Flow<List<PerformanceScanEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: PerformanceScanEntity): Long

  @Query("DELETE FROM performance_scans WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM performance_scans")
  suspend fun clearAll()
}

@Dao
interface UninstallHistoryDao {
  @Query("SELECT * FROM uninstall_history ORDER BY uninstalledAtMs DESC LIMIT 200")
  fun observeAll(): Flow<List<UninstallHistoryEntity>>

  @Query("SELECT * FROM uninstall_history ORDER BY uninstalledAtMs DESC LIMIT 200")
  suspend fun getAllSnapshot(): List<UninstallHistoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: UninstallHistoryEntity): Long

  @Query("DELETE FROM uninstall_history WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM uninstall_history")
  suspend fun clearAll()
}

@Dao
interface AiChatMessageDao {
  @Query("SELECT * FROM ai_chat_messages ORDER BY createdAtMs ASC")
  fun observeAll(): Flow<List<AiChatMessageEntity>>

  @Query("SELECT * FROM ai_chat_messages WHERE conversationId = :conversationId ORDER BY createdAtMs ASC")
  suspend fun getByConversation(conversationId: String): List<AiChatMessageEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: AiChatMessageEntity)

  @Query("DELETE FROM ai_chat_messages WHERE conversationId = :conversationId")
  suspend fun deleteConversation(conversationId: String)

  @Query("DELETE FROM ai_chat_messages")
  suspend fun clearAll()
}

@Dao
interface AiGeneratedImageDao {
  @Query("SELECT * FROM ai_generated_images ORDER BY createdAtMs DESC LIMIT 120")
  fun observeAll(): Flow<List<AiGeneratedImageEntity>>

  @Query("SELECT * FROM ai_generated_images ORDER BY createdAtMs DESC LIMIT 120")
  suspend fun getAllSnapshot(): List<AiGeneratedImageEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: AiGeneratedImageEntity): Long

  @Query("UPDATE ai_generated_images SET galleryUri = :galleryUri WHERE id = :id")
  suspend fun updateGalleryUri(id: Long, galleryUri: String)

  @Query("DELETE FROM ai_generated_images WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM ai_generated_images")
  suspend fun clearAll()
}

@Dao
interface StreakPetDao {
  @Query("SELECT * FROM streak_pet_profile WHERE id = 1 LIMIT 1")
  fun observeProfile(): Flow<StreakPetProfileEntity?>

  @Query("SELECT * FROM streak_pet_profile WHERE id = 1 LIMIT 1")
  suspend fun getProfileSnapshot(): StreakPetProfileEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProfile(profile: StreakPetProfileEntity)

  @Query("SELECT * FROM streak_pet_wardrobe")
  fun observeWardrobe(): Flow<List<StreakPetWardrobeEntity>>

  @Query("SELECT * FROM streak_pet_wardrobe")
  suspend fun getWardrobeSnapshot(): List<StreakPetWardrobeEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertWardrobeItem(item: StreakPetWardrobeEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertWardrobeItems(items: List<StreakPetWardrobeEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertWardrobeIgnore(items: List<StreakPetWardrobeEntity>)

  @Query("SELECT * FROM streak_pet_loadouts")
  fun observeLoadouts(): Flow<List<StreakPetLoadoutEntity>>

  @Query("SELECT * FROM streak_pet_loadouts")
  suspend fun getLoadoutsSnapshot(): List<StreakPetLoadoutEntity>

  @Query("SELECT * FROM streak_pet_loadouts WHERE characterId = :characterId LIMIT 1")
  suspend fun getLoadoutForCharacter(characterId: String): StreakPetLoadoutEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLoadout(loadout: StreakPetLoadoutEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLoadouts(items: List<StreakPetLoadoutEntity>)

  @Query("SELECT * FROM streak_pet_session_ledger ORDER BY claimedAtMs DESC LIMIT 100")
  fun observeSessionLedger(): Flow<List<StreakPetSessionLedgerEntity>>

  @Query("SELECT * FROM streak_pet_session_ledger ORDER BY claimedAtMs DESC LIMIT 200")
  suspend fun getSessionLedgerSnapshot(): List<StreakPetSessionLedgerEntity>

  @Query("SELECT * FROM streak_pet_session_ledger WHERE sessionId = :sessionId LIMIT 1")
  suspend fun getLedgerBySessionId(sessionId: String): StreakPetSessionLedgerEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertSessionLedgerIgnore(entry: StreakPetSessionLedgerEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSessionLedgerList(entries: List<StreakPetSessionLedgerEntity>)

  @Query("SELECT * FROM streak_pet_missions ORDER BY missionId ASC")
  fun observeMissions(): Flow<List<StreakPetMissionEntity>>

  @Query("SELECT * FROM streak_pet_missions")
  suspend fun getMissionsSnapshot(): List<StreakPetMissionEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMissions(items: List<StreakPetMissionEntity>)

  @Query("SELECT * FROM streak_pet_achievements ORDER BY achievementId ASC")
  fun observeAchievements(): Flow<List<StreakPetAchievementEntity>>

  @Query("SELECT * FROM streak_pet_achievements")
  suspend fun getAchievementsSnapshot(): List<StreakPetAchievementEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAchievements(items: List<StreakPetAchievementEntity>)

  @Query("DELETE FROM streak_pet_session_ledger")
  suspend fun clearSessionLedger()
}


