package com.example.data.db

import com.example.data.model.GamingProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class DrxRepository(private val database: DrxDatabase) {
  private val gameDao = database.gameDao()
  private val sessionDao = database.sessionDao()
  private val networkTestDao = database.networkTestDao()
  private val noteDao = database.noteDao()
  private val announcementHistoryDao = database.announcementHistoryDao()
  private val lagReportDao = database.lagReportDao()
  private val crashReportDao = database.crashReportDao()
  private val healthCheckDao = database.healthCheckDao()
  private val sessionReportDao = database.sessionReportDao()
  private val gameNotificationDao = database.gameNotificationDao()
  private val gameEventReminderDao = database.gameEventReminderDao()
  private val stabilityWarningDao = database.stabilityWarningDao()
  private val sessionTimelineEventDao = database.sessionTimelineEventDao()
  private val gameProfileAutomationDao = database.gameProfileAutomationDao()
  private val gameStorageHistoryDao = database.gameStorageHistoryDao()
  private val permissionAuditDao = database.permissionAuditDao()
  private val remoteAnnouncementDao = database.remoteAnnouncementDao()
  private val infoLiveStateDao = database.infoLiveStateDao()
  private val performanceScanDao = database.performanceScanDao()
  private val uninstallHistoryDao = database.uninstallHistoryDao()
  private val aiChatMessageDao = database.aiChatMessageDao()
  private val aiGeneratedImageDao = database.aiGeneratedImageDao()
  private val streakPetDao = database.streakPetDao()

  val allGames: Flow<List<GameEntity>> = gameDao.observeAllGames()
  val installedGames: Flow<List<GameEntity>> = gameDao.observeInstalledGames()
  val archivedGames: Flow<List<GameEntity>> = gameDao.observeArchivedGames()
  val allSessions: Flow<List<GameSessionEntity>> = sessionDao.observeAllSessions()
  val recentSessions: Flow<List<GameSessionEntity>> = sessionDao.observeRecentSessions(10)
  val recentNetworkTests: Flow<List<NetworkTestEntity>> = networkTestDao.observeRecentTests()
  val allNotes: Flow<List<GamingNoteEntity>> = noteDao.observeAllNotes()
  val announcementHistory: Flow<List<AnnouncementHistoryEntity>> =
    announcementHistoryDao.observeRecentAnnouncements()
  val lagReports: Flow<List<LagReportEntity>> = lagReportDao.observeAll()
  val crashReports: Flow<List<CrashReportEntity>> = crashReportDao.observeAll()
  val healthChecks: Flow<List<HealthCheckEntity>> = healthCheckDao.observeAll()
  val sessionReports: Flow<List<SessionReportEntity>> = sessionReportDao.observeAll()
  val gameNotifications: Flow<List<GameNotificationEntity>> = gameNotificationDao.observeAll()
  val gameEventReminders: Flow<List<GameEventReminderEntity>> = gameEventReminderDao.observeAll()
  val stabilityWarnings: Flow<List<StabilityWarningEntity>> = stabilityWarningDao.observeAll()
  val sessionTimelineEvents: Flow<List<SessionTimelineEventEntity>> = sessionTimelineEventDao.observeAll()
  val gameProfileAutomations: Flow<List<GameProfileAutomationEntity>> = gameProfileAutomationDao.observeAll()
  val gameStorageHistory: Flow<List<GameStorageHistoryEntity>> = gameStorageHistoryDao.observeAll()
  val permissionAuditLogs: Flow<List<PermissionAuditEntity>> = permissionAuditDao.observeAll()
  val remoteAnnouncements: Flow<List<RemoteAnnouncementEntity>> = remoteAnnouncementDao.observeAll()
  val infoLiveStates: Flow<List<InfoLiveItemStateEntity>> = infoLiveStateDao.observeAll()
  val performanceScans: Flow<List<PerformanceScanEntity>> = performanceScanDao.observeAll()
  val uninstallHistory: Flow<List<UninstallHistoryEntity>> = uninstallHistoryDao.observeAll()
  val aiChatMessages: Flow<List<AiChatMessageEntity>> = aiChatMessageDao.observeAll()
  val aiGeneratedImages: Flow<List<AiGeneratedImageEntity>> = aiGeneratedImageDao.observeAll()
  val streakPetProfile: Flow<StreakPetProfileEntity?> = streakPetDao.observeProfile()
  val streakPetWardrobe: Flow<List<StreakPetWardrobeEntity>> = streakPetDao.observeWardrobe()
  val streakPetLoadouts: Flow<List<StreakPetLoadoutEntity>> = streakPetDao.observeLoadouts()
  val streakPetSessionLedger: Flow<List<StreakPetSessionLedgerEntity>> = streakPetDao.observeSessionLedger()
  val streakPetMissions: Flow<List<StreakPetMissionEntity>> = streakPetDao.observeMissions()
  val streakPetAchievements: Flow<List<StreakPetAchievementEntity>> = streakPetDao.observeAchievements()

  suspend fun getNotesSnapshot(): List<GamingNoteEntity> = allNotes.first()

  suspend fun getAllGamesSnapshot(): List<GameEntity> = gameDao.getAllSnapshot()

  suspend fun seedGamesIfAbsent(games: List<GameEntity>) {
    gameDao.insertAllIgnore(games)
  }

  suspend fun upsertGame(game: GameEntity) {
    gameDao.upsertGame(game)
  }

  suspend fun toggleFavorite(packageName: String) {
    val existing = gameDao.getGame(packageName) ?: return
    gameDao.updateGame(existing.copy(isFavorite = !existing.isFavorite))
  }

  suspend fun updateGameProfile(packageName: String, profile: GamingProfile) {
    val existing = gameDao.getGame(packageName) ?: return
    gameDao.updateGame(existing.copy(profileName = profile.id))
  }

  suspend fun updateGameCustomPerformanceProfile(
    packageName: String,
    profileName: String,
    targetFpsOverride: Int,
    autoFpsBoostEnabled: Boolean,
    customBoostTier: String,
    customBrightnessPercent: Int,
    customDndEnabled: Boolean,
    customImmersiveMode: Boolean,
    customPreferHighRefresh: Boolean,
  ) {
    gameDao.updateCustomPerformanceProfile(
      pkg = packageName,
      profileName = profileName,
      targetFpsOverride = targetFpsOverride,
      autoFpsBoostEnabled = autoFpsBoostEnabled,
      customBoostTier = customBoostTier,
      customBrightnessPercent = customBrightnessPercent,
      customDndEnabled = customDndEnabled,
      customImmersiveMode = customImmersiveMode,
      customPreferHighRefresh = customPreferHighRefresh,
    )
  }

  suspend fun updateGameFullCustomProfile(
    packageName: String,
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
  ) {
    gameDao.updateFullCustomProfile(
      pkg = packageName,
      profileName = profileName,
      targetFpsOverride = targetFpsOverride,
      autoFpsBoostEnabled = autoFpsBoostEnabled,
      customBoostTier = customBoostTier,
      customBrightnessPercent = customBrightnessPercent,
      customDndEnabled = customDndEnabled,
      customImmersiveMode = customImmersiveMode,
      customPreferHighRefresh = customPreferHighRefresh,
      customHudStyle = customHudStyle,
      customVisibleStatsCsv = customVisibleStatsCsv,
      customHudAlpha = customHudAlpha,
      customMonitoringIntensity = customMonitoringIntensity,
      customNotificationsEnabled = customNotificationsEnabled,
      customShortcutPackagesCsv = customShortcutPackagesCsv,
    )
  }

  suspend fun updateGameCategory(packageName: String, categoryId: String) {
    val existing = gameDao.getGame(packageName) ?: return
    gameDao.updateGame(existing.copy(category = categoryId))
  }

  suspend fun deleteGame(packageName: String) {
    gameDao.deleteGame(packageName)
  }

  suspend fun markGameUninstalled(packageName: String, uninstalledAtMs: Long = System.currentTimeMillis()) {
    gameDao.markUninstalled(packageName, uninstalledAtMs)
  }

  suspend fun restoreReinstalledGame(
    packageName: String,
    appName: String,
    versionName: String = "",
    versionCode: Long = 0L,
  ) {
    gameDao.restoreReinstalled(packageName, appName, versionName, versionCode)
  }

  suspend fun updateGameVersionMeta(
    packageName: String,
    versionName: String,
    versionCode: Long,
    firstDetectedAtMs: Long,
  ) {
    gameDao.updateVersionMeta(packageName, versionName, versionCode, firstDetectedAtMs)
  }

  suspend fun updateGameNotes(packageName: String, notes: String) {
    gameDao.updateNotes(packageName, notes)
  }

  suspend fun recordSession(session: GameSessionEntity) {
    sessionDao.insertSession(session)
    val game = gameDao.getGame(session.gamePackageName)
    if (game != null) {
      gameDao.updateGame(
        game.copy(
          lastPlayedAt = session.endedAt,
          playCount = game.playCount + 1,
          totalPlayTimeMs = game.totalPlayTimeMs + session.durationMs,
        )
      )
    }
  }

  suspend fun insertNetworkTest(test: NetworkTestEntity) {
    networkTestDao.insertTest(test)
  }

  suspend fun upsertNote(note: GamingNoteEntity) {
    noteDao.upsertNote(note)
  }

  suspend fun deleteNote(id: Long) {
    noteDao.deleteNote(id)
  }

  suspend fun clearHistoryAndStats() {
    sessionDao.clearAll()
    networkTestDao.clearAll()
    lagReportDao.clearAll()
    crashReportDao.clearAll()
    healthCheckDao.clearAll()
    sessionReportDao.clearAll()
    stabilityWarningDao.clearAll()
    sessionTimelineEventDao.clearAll()
    gameStorageHistoryDao.clearAll()
    permissionAuditDao.clearAll()
    performanceScanDao.clearAll()
  }

  suspend fun insertAnnouncement(item: AnnouncementHistoryEntity) {
    announcementHistoryDao.insertAnnouncement(item)
  }

  suspend fun markAnnouncementRead(id: Long) {
    announcementHistoryDao.markRead(id)
  }

  suspend fun markAllAnnouncementsRead() {
    announcementHistoryDao.markAllRead()
  }

  suspend fun softDeleteAnnouncement(id: Long) {
    announcementHistoryDao.softDeleteById(id)
  }

  suspend fun clearAnnouncements() {
    announcementHistoryDao.clearAll()
  }

  suspend fun insertLagReport(item: LagReportEntity): Long = lagReportDao.insert(item)

  suspend fun deleteLagReport(id: Long) {
    lagReportDao.deleteById(id)
  }

  suspend fun insertCrashReport(item: CrashReportEntity): Long = crashReportDao.insert(item)

  suspend fun deleteCrashReport(id: Long) {
    crashReportDao.deleteById(id)
  }

  suspend fun insertHealthCheck(item: HealthCheckEntity): Long = healthCheckDao.insert(item)

  suspend fun deleteHealthCheck(id: Long) {
    healthCheckDao.deleteById(id)
  }

  suspend fun insertSessionReport(item: SessionReportEntity): Long = sessionReportDao.insert(item)

  suspend fun deleteSessionReport(id: Long) {
    sessionReportDao.deleteById(id)
  }

  suspend fun upsertGameNotification(item: GameNotificationEntity): Long {
    val existing = gameNotificationDao.getByNotificationKey(item.notificationKey)
    val merged =
      if (existing != null) {
        item.copy(
          id = existing.id,
          isRead = existing.isRead,
          isImportant = existing.isImportant,
          isFavorite = existing.isFavorite,
        )
      } else {
        item
      }
    return gameNotificationDao.insertOrReplace(merged)
  }

  suspend fun getGameNotificationById(id: Long): GameNotificationEntity? =
    gameNotificationDao.getById(id)

  suspend fun setGameNotificationRead(id: Long, isRead: Boolean) {
    gameNotificationDao.setRead(id, isRead)
  }

  suspend fun markAllGameNotificationsRead() {
    gameNotificationDao.markAllRead()
  }

  suspend fun setGameNotificationFavorite(id: Long, isFavorite: Boolean) {
    gameNotificationDao.setFavorite(id, isFavorite)
  }

  suspend fun setGameNotificationImportant(id: Long, isImportant: Boolean) {
    gameNotificationDao.setImportant(id, isImportant)
  }

  suspend fun markGameNotificationRemovedFromShade(key: String) {
    gameNotificationDao.markRemovedFromShade(key)
  }

  suspend fun deleteGameNotification(id: Long) {
    gameNotificationDao.deleteById(id)
  }

  suspend fun deleteGameNotificationsByPackage(packageName: String) {
    gameNotificationDao.deleteByPackage(packageName)
  }

  suspend fun clearGameNotifications() {
    gameNotificationDao.clearAll()
  }

  suspend fun insertEventReminder(item: GameEventReminderEntity): Long =
    gameEventReminderDao.insert(item)

  suspend fun markEventReminderCompleted(id: Long) {
    gameEventReminderDao.markCompleted(id)
  }

  suspend fun deleteEventReminder(id: Long) {
    gameEventReminderDao.deleteById(id)
  }

  suspend fun clearEventReminders() {
    gameEventReminderDao.clearAll()
  }

  suspend fun insertStabilityWarning(item: StabilityWarningEntity): Long =
    stabilityWarningDao.insert(item)

  suspend fun deleteStabilityWarning(id: Long) {
    stabilityWarningDao.deleteById(id)
  }

  suspend fun clearStabilityWarnings() {
    stabilityWarningDao.clearAll()
  }

  suspend fun insertSessionTimelineEvent(item: SessionTimelineEventEntity): Long =
    sessionTimelineEventDao.insert(item)

  suspend fun getSessionTimelineBySessionId(sessionId: String): List<SessionTimelineEventEntity> =
    sessionTimelineEventDao.getBySessionId(sessionId)

  suspend fun deleteSessionTimelineSession(sessionId: String) {
    sessionTimelineEventDao.deleteBySessionId(sessionId)
  }

  suspend fun clearSessionTimelineEvents() {
    sessionTimelineEventDao.clearAll()
  }

  suspend fun getAllGameProfileAutomationsSnapshot(): List<GameProfileAutomationEntity> =
    gameProfileAutomationDao.getAllSnapshot()

  suspend fun getGameProfileAutomation(packageName: String): GameProfileAutomationEntity? =
    gameProfileAutomationDao.getByPackage(packageName)

  suspend fun upsertGameProfileAutomation(item: GameProfileAutomationEntity) {
    gameProfileAutomationDao.upsert(item)
  }

  suspend fun importGameProfileAutomations(items: List<GameProfileAutomationEntity>) {
    items.forEach { gameProfileAutomationDao.upsert(it) }
  }

  suspend fun deleteGameProfileAutomation(packageName: String) {
    gameProfileAutomationDao.deleteByPackage(packageName)
  }

  suspend fun clearGameProfileAutomations() {
    gameProfileAutomationDao.clearAll()
  }

  suspend fun recordGameStorageSnapshots(items: List<GameStorageHistoryEntity>) {
    items.forEach { gameStorageHistoryDao.insert(it) }
  }

  suspend fun getLatestStorageDeltaForPackage(packageName: String, currentTotalBytes: Long): Long? {
    val latest = gameStorageHistoryDao.getLatestTwoForPackage(packageName)
    val baseline = latest.firstOrNull() ?: return null
    return currentTotalBytes - baseline.totalBytes
  }

  suspend fun logPermissionAudit(permissionKey: String, actionLabel: String, granted: Boolean) {
    permissionAuditDao.insert(
      PermissionAuditEntity(
        permissionKey = permissionKey,
        actionLabel = actionLabel,
        granted = granted,
      )
    )
  }

  suspend fun clearPermissionAuditLogs() {
    permissionAuditDao.clearAll()
  }

  suspend fun getRemoteAnnouncementsSnapshot(): List<RemoteAnnouncementEntity> =
    remoteAnnouncementDao.getAllSnapshot()

  suspend fun syncRemoteAnnouncementsPreservingFlags(incoming: List<RemoteAnnouncementEntity>) {
    val existingById = remoteAnnouncementDao.getAllSnapshot().associateBy { it.id }
    val merged =
      incoming.map { item ->
        val prev = existingById[item.id]
        if (prev != null) {
          item.copy(isRead = prev.isRead, isDismissed = prev.isDismissed)
        } else {
          item
        }
      }
    if (merged.isNotEmpty()) {
      remoteAnnouncementDao.upsertAll(merged)
    }
    // Remove announcements deleted/unpublished on server from active cache
    val incomingIds = incoming.mapTo(HashSet()) { it.id }
    existingById.keys.filterNot { it in incomingIds }.forEach { staleId ->
      remoteAnnouncementDao.deleteById(staleId)
    }
  }

  suspend fun markRemoteAnnouncementRead(id: String) {
    remoteAnnouncementDao.markRead(id)
  }

  suspend fun markAllRemoteAnnouncementsRead() {
    remoteAnnouncementDao.markAllRead()
  }

  suspend fun markRemoteAnnouncementDismissed(id: String) {
    remoteAnnouncementDao.markDismissed(id)
  }

  suspend fun clearRemoteAnnouncements() {
    remoteAnnouncementDao.clearAll()
  }

  suspend fun markInfoLiveItemsRead(keys: List<String>, read: Boolean = true) {
    if (keys.isEmpty()) return
    val existing = infoLiveStateDao.getAllSnapshot().associateBy { it.itemKey }
    val now = System.currentTimeMillis()
    val updated =
      keys.distinct().map { key ->
        val prev = existing[key]
        if (prev != null) prev.copy(isRead = read, updatedAtMs = now)
        else InfoLiveItemStateEntity(itemKey = key, isRead = read, isDeleted = false, updatedAtMs = now)
      }
    infoLiveStateDao.upsertAll(updated)
  }

  suspend fun markInfoLiveItemsDeleted(keys: List<String>) {
    if (keys.isEmpty()) return
    val existing = infoLiveStateDao.getAllSnapshot().associateBy { it.itemKey }
    val now = System.currentTimeMillis()
    val updated =
      keys.distinct().map { key ->
        val prev = existing[key]
        if (prev != null) prev.copy(isDeleted = true, isRead = true, updatedAtMs = now)
        else InfoLiveItemStateEntity(itemKey = key, isRead = true, isDeleted = true, updatedAtMs = now)
      }
    infoLiveStateDao.upsertAll(updated)
  }

  suspend fun insertPerformanceScan(item: PerformanceScanEntity): Long =
    performanceScanDao.insert(item)

  suspend fun deletePerformanceScan(id: Long) {
    performanceScanDao.deleteById(id)
  }

  suspend fun clearPerformanceScans() {
    performanceScanDao.clearAll()
  }

  suspend fun insertUninstallHistory(item: UninstallHistoryEntity): Long =
    uninstallHistoryDao.insert(item)

  suspend fun deleteUninstallHistory(id: Long) {
    uninstallHistoryDao.deleteById(id)
  }

  suspend fun getAiChatConversation(conversationId: String): List<AiChatMessageEntity> =
    aiChatMessageDao.getByConversation(conversationId)

  suspend fun upsertAiChatMessage(item: AiChatMessageEntity) {
    aiChatMessageDao.upsert(item)
  }

  suspend fun deleteAiChatConversation(conversationId: String) {
    aiChatMessageDao.deleteConversation(conversationId)
  }

  suspend fun insertAiGeneratedImage(item: AiGeneratedImageEntity): Long =
    aiGeneratedImageDao.insert(item)

  suspend fun updateAiImageGalleryUri(id: Long, galleryUri: String) {
    aiGeneratedImageDao.updateGalleryUri(id, galleryUri)
  }

  suspend fun deleteAiGeneratedImage(id: Long) {
    aiGeneratedImageDao.deleteById(id)
  }

  suspend fun getStreakPetProfileSnapshot(): StreakPetProfileEntity? =
    streakPetDao.getProfileSnapshot()

  suspend fun upsertStreakPetProfile(profile: StreakPetProfileEntity) {
    streakPetDao.upsertProfile(profile)
  }

  suspend fun getStreakPetWardrobeSnapshot(): List<StreakPetWardrobeEntity> =
    streakPetDao.getWardrobeSnapshot()

  suspend fun insertStreakPetWardrobeIgnore(items: List<StreakPetWardrobeEntity>) {
    streakPetDao.insertWardrobeIgnore(items)
  }

  suspend fun upsertStreakPetWardrobeItem(item: StreakPetWardrobeEntity) {
    streakPetDao.upsertWardrobeItem(item)
  }

  suspend fun upsertStreakPetWardrobeItems(items: List<StreakPetWardrobeEntity>) {
    streakPetDao.upsertWardrobeItems(items)
  }

  suspend fun getStreakPetLoadoutsSnapshot(): List<StreakPetLoadoutEntity> =
    streakPetDao.getLoadoutsSnapshot()

  suspend fun getStreakPetLoadout(characterId: String): StreakPetLoadoutEntity? =
    streakPetDao.getLoadoutForCharacter(characterId)

  suspend fun upsertStreakPetLoadout(loadout: StreakPetLoadoutEntity) {
    streakPetDao.upsertLoadout(loadout)
  }

  suspend fun upsertStreakPetLoadouts(items: List<StreakPetLoadoutEntity>) {
    streakPetDao.upsertLoadouts(items)
  }

  suspend fun getStreakPetSessionLedgerSnapshot(): List<StreakPetSessionLedgerEntity> =
    streakPetDao.getSessionLedgerSnapshot()

  suspend fun getStreakPetLedgerBySessionId(sessionId: String): StreakPetSessionLedgerEntity? =
    streakPetDao.getLedgerBySessionId(sessionId)

  suspend fun insertStreakPetSessionLedgerIgnore(entry: StreakPetSessionLedgerEntity): Boolean =
    streakPetDao.insertSessionLedgerIgnore(entry) != -1L

  suspend fun upsertStreakPetSessionLedgerList(entries: List<StreakPetSessionLedgerEntity>) {
    streakPetDao.upsertSessionLedgerList(entries)
  }

  suspend fun getStreakPetMissionsSnapshot(): List<StreakPetMissionEntity> =
    streakPetDao.getMissionsSnapshot()

  suspend fun upsertStreakPetMissions(items: List<StreakPetMissionEntity>) {
    streakPetDao.upsertMissions(items)
  }

  suspend fun getStreakPetAchievementsSnapshot(): List<StreakPetAchievementEntity> =
    streakPetDao.getAchievementsSnapshot()

  suspend fun upsertStreakPetAchievements(items: List<StreakPetAchievementEntity>) {
    streakPetDao.upsertAchievements(items)
  }

  suspend fun clearAllData() {
    gameDao.clearAll()
    sessionDao.clearAll()
    networkTestDao.clearAll()
    noteDao.clearAll()
    announcementHistoryDao.clearAll()
    lagReportDao.clearAll()
    crashReportDao.clearAll()
    healthCheckDao.clearAll()
    sessionReportDao.clearAll()
    gameNotificationDao.clearAll()
    gameEventReminderDao.clearAll()
    stabilityWarningDao.clearAll()
    sessionTimelineEventDao.clearAll()
    gameProfileAutomationDao.clearAll()
    gameStorageHistoryDao.clearAll()
    permissionAuditDao.clearAll()
    remoteAnnouncementDao.clearAll()
    infoLiveStateDao.clearAll()
    performanceScanDao.clearAll()
    uninstallHistoryDao.clearAll()
    aiChatMessageDao.clearAll()
    aiGeneratedImageDao.clearAll()
    streakPetDao.clearSessionLedger()
  }
}
