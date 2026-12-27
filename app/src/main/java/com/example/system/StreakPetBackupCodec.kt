package com.example.system

import com.example.data.db.DrxRepository
import com.example.data.db.StreakPetAchievementEntity
import com.example.data.db.StreakPetLoadoutEntity
import com.example.data.db.StreakPetMissionEntity
import com.example.data.db.StreakPetProfileEntity
import com.example.data.db.StreakPetSessionLedgerEntity
import com.example.data.db.StreakPetWardrobeEntity
import com.example.data.model.StreakPetCatalog
import com.example.data.model.UnlockConditionType
import org.json.JSONArray
import org.json.JSONObject

object StreakPetBackupCodec {
  private const val SCHEMA_VERSION = 1

  suspend fun exportJson(repository: DrxRepository): String {
    val profile = repository.getStreakPetProfileSnapshot() ?: StreakPetEngine.ensureSeeded(repository)
    val wardrobe = repository.getStreakPetWardrobeSnapshot().filter { it.unlocked }
    val loadouts = repository.getStreakPetLoadoutsSnapshot()
    val missions = repository.getStreakPetMissionsSnapshot()
    val achievements = repository.getStreakPetAchievementsSnapshot()
    val ledger = repository.getStreakPetSessionLedgerSnapshot().take(100)

    val root = JSONObject()
    root.put("schemaVersion", SCHEMA_VERSION)
    root.put("exportedAtMs", System.currentTimeMillis())

    val pJson = JSONObject().apply {
      put("activeCharacterId", profile.activeCharacterId)
      put("level", profile.level)
      put("totalXp", profile.totalXp)
      put("currentDailyStreak", profile.currentDailyStreak)
      put("longestDailyStreak", profile.longestDailyStreak)
      put("currentWeeklyStreak", profile.currentWeeklyStreak)
      put("longestWeeklyStreak", profile.longestWeeklyStreak)
      put("lastStreakDateKey", profile.lastStreakDateKey)
      put("lastWeeklyStreakKey", profile.lastWeeklyStreakKey)
      put("dailyPlayedMinutesToday", profile.dailyPlayedMinutesToday)
      put("dailyDateKey", profile.dailyDateKey)
      put("dailyTargetBonusClaimedDateKey", profile.dailyTargetBonusClaimedDateKey)
      put("weeklyPlayedMinutesThisWeek", profile.weeklyPlayedMinutesThisWeek)
      put("weeklySessionsCountThisWeek", profile.weeklySessionsCountThisWeek)
      put("weeklyKey", profile.weeklyKey)
      put("totalActivePlaytimeMs", profile.totalActivePlaytimeMs)
      put("totalLauncherSessions", profile.totalLauncherSessions)
      put("lastActivePlayAtMs", profile.lastActivePlayAtMs)
      put("customCharacterNamesJson", profile.customCharacterNamesJson)
      put("lastBehaviorState", profile.lastBehaviorState)
      put("totalDaysPlayed", profile.totalDaysPlayed)
    }
    root.put("profile", pJson)

    val wArr = JSONArray()
    wardrobe.forEach { w ->
      wArr.put(
        JSONObject().apply {
          put("itemId", w.itemId)
          put("unlocked", w.unlocked)
          put("unlockedAtMs", w.unlockedAtMs)
          put("unlockSource", w.unlockSource)
        }
      )
    }
    root.put("wardrobe", wArr)

    val lArr = JSONArray()
    loadouts.forEach { l ->
      lArr.put(
        JSONObject().apply {
          put("characterId", l.characterId)
          put("outfitId", l.outfitId)
          put("shirtId", l.shirtId)
          put("pantsSkirtId", l.pantsSkirtId)
          put("shoesId", l.shoesId)
          put("hairId", l.hairId)
          put("hatId", l.hatId)
          put("glassesId", l.glassesId)
          put("accessoryId", l.accessoryId)
          put("visualEffectId", l.visualEffectId)
          put("backgroundAuraId", l.backgroundAuraId)
          put("updatedAtMs", l.updatedAtMs)
        }
      )
    }
    root.put("loadouts", lArr)

    val mArr = JSONArray()
    missions.forEach { m ->
      mArr.put(
        JSONObject().apply {
          put("missionId", m.missionId)
          put("weekKey", m.weekKey)
          put("progressValue", m.progressValue)
          put("targetValue", m.targetValue)
          put("completed", m.completed)
          put("rewardClaimed", m.rewardClaimed)
          put("updatedAtMs", m.updatedAtMs)
        }
      )
    }
    root.put("missions", mArr)

    val aArr = JSONArray()
    achievements.forEach { a ->
      aArr.put(
        JSONObject().apply {
          put("achievementId", a.achievementId)
          put("unlocked", a.unlocked)
          put("unlockedAtMs", a.unlockedAtMs)
          put("progressValue", a.progressValue)
          put("targetValue", a.targetValue)
        }
      )
    }
    root.put("achievements", aArr)

    val sArr = JSONArray()
    ledger.forEach { s ->
      sArr.put(
        JSONObject().apply {
          put("sessionId", s.sessionId)
          put("gamePackageName", s.gamePackageName)
          put("gameName", s.gameName)
          put("launchedViaDrx", s.launchedViaDrx)
          put("startedAtMs", s.startedAtMs)
          put("endedAtMs", s.endedAtMs)
          put("activePlayMs", s.activePlayMs)
          put("xpAwarded", s.xpAwarded)
          put("bonusXpAwarded", s.bonusXpAwarded)
          put("claimedAtMs", s.claimedAtMs)
        }
      )
    }
    root.put("sessionLedger", sArr)

    return root.toString(2)
  }

  suspend fun importJson(
    repository: DrxRepository,
    rawJson: String,
    nowMs: Long = System.currentTimeMillis(),
  ): Result<Int> =
    runCatching {
      val root = JSONObject(rawJson)
      val schema = root.optInt("schemaVersion", 0)
      require(schema in 1..SCHEMA_VERSION) { "Unsupported backup schema version" }
      val pJson = root.getJSONObject("profile")
      val existing = repository.getStreakPetProfileSnapshot() ?: StreakPetProfileEntity()

      val totalXp = pJson.optInt("totalXp", 0).coerceAtLeast(0)
      val computedLevel = StreakPetCatalog.computeLevelProgress(totalXp).first
      val restoredProfile =
        StreakPetProfileEntity(
          id = 1,
          activeCharacterId = pJson.optString("activeCharacterId", "kaelen"),
          level = computedLevel,
          totalXp = totalXp,
          currentDailyStreak = pJson.optInt("currentDailyStreak", 0).coerceAtLeast(0),
          longestDailyStreak = pJson.optInt("longestDailyStreak", 0).coerceAtLeast(0),
          currentWeeklyStreak = pJson.optInt("currentWeeklyStreak", 0).coerceAtLeast(0),
          longestWeeklyStreak = pJson.optInt("longestWeeklyStreak", 0).coerceAtLeast(0),
          lastStreakDateKey = pJson.optString("lastStreakDateKey", ""),
          lastWeeklyStreakKey = pJson.optString("lastWeeklyStreakKey", ""),
          dailyPlayedMinutesToday = pJson.optInt("dailyPlayedMinutesToday", 0).coerceAtLeast(0),
          dailyDateKey = pJson.optString("dailyDateKey", StreakPetEngine.formatDateKey(nowMs)),
          dailyTargetBonusClaimedDateKey = pJson.optString("dailyTargetBonusClaimedDateKey", ""),
          weeklyPlayedMinutesThisWeek = pJson.optInt("weeklyPlayedMinutesThisWeek", 0).coerceAtLeast(0),
          weeklySessionsCountThisWeek = pJson.optInt("weeklySessionsCountThisWeek", 0).coerceAtLeast(0),
          weeklyKey = pJson.optString("weeklyKey", StreakPetEngine.formatWeekKey(nowMs)),
          totalActivePlaytimeMs = pJson.optLong("totalActivePlaytimeMs", 0L).coerceAtLeast(0L),
          totalLauncherSessions = pJson.optInt("totalLauncherSessions", 0).coerceAtLeast(0),
          lastActivePlayAtMs = pJson.optLong("lastActivePlayAtMs", 0L).coerceAtLeast(0L),
          customPortraitUrisJson = existing.customPortraitUrisJson,
          customCharacterNamesJson = pJson.optString("customCharacterNamesJson", ""),
          lastBehaviorState = pJson.optString("lastBehaviorState", "idle"),
          totalDaysPlayed = pJson.optInt("totalDaysPlayed", 0).coerceAtLeast(0),
          lastClockSanityMs = nowMs,
        )
      repository.upsertStreakPetProfile(restoredProfile)

      val unlockedIdsFromBackup = mutableMapOf<String, StreakPetWardrobeEntity>()
      val wArr = root.optJSONArray("wardrobe")
      if (wArr != null) {
        for (i in 0 until wArr.length()) {
          val obj = wArr.getJSONObject(i)
          val id = obj.optString("itemId", "")
          if (id.isNotBlank() && StreakPetCatalog.findItem(id) != null && obj.optBoolean("unlocked", false)) {
            unlockedIdsFromBackup[id] =
              StreakPetWardrobeEntity(
                itemId = id,
                unlocked = true,
                unlockedAtMs = obj.optLong("unlockedAtMs", nowMs),
                unlockSource = obj.optString("unlockSource", "BACKUP_RESTORE"),
              )
          }
        }
      }
      val allWardrobe =
        StreakPetCatalog.wardrobeItems.map { def ->
          unlockedIdsFromBackup[def.id]
            ?: StreakPetWardrobeEntity(
              itemId = def.id,
              unlocked = def.unlockConditionType == UnlockConditionType.STARTER,
              unlockedAtMs = if (def.unlockConditionType == UnlockConditionType.STARTER) nowMs else 0L,
              unlockSource = if (def.unlockConditionType == UnlockConditionType.STARTER) "STARTER" else "",
            )
        }
      repository.upsertStreakPetWardrobeItems(allWardrobe)

      val lArr = root.optJSONArray("loadouts")
      if (lArr != null) {
        val restoredLoadouts = mutableListOf<StreakPetLoadoutEntity>()
        for (i in 0 until lArr.length()) {
          val obj = lArr.getJSONObject(i)
          val charId = obj.optString("characterId", "")
          if (charId.isNotBlank()) {
            fun optNull(k: String): String? =
              if (obj.isNull(k)) null else obj.optString(k, "").takeIf { it.isNotBlank() }
            restoredLoadouts.add(
              StreakPetLoadoutEntity(
                characterId = charId,
                outfitId = optNull("outfitId"),
                shirtId = optNull("shirtId"),
                pantsSkirtId = optNull("pantsSkirtId"),
                shoesId = optNull("shoesId"),
                hairId = optNull("hairId"),
                hatId = optNull("hatId"),
                glassesId = optNull("glassesId"),
                accessoryId = optNull("accessoryId"),
                visualEffectId = optNull("visualEffectId"),
                backgroundAuraId = optNull("backgroundAuraId"),
                updatedAtMs = obj.optLong("updatedAtMs", nowMs),
              )
            )
          }
        }
        if (restoredLoadouts.isNotEmpty()) {
          repository.upsertStreakPetLoadouts(restoredLoadouts)
        }
      }

      val mArr = root.optJSONArray("missions")
      if (mArr != null) {
        val restoredMissions = mutableListOf<StreakPetMissionEntity>()
        for (i in 0 until mArr.length()) {
          val obj = mArr.getJSONObject(i)
          val id = obj.optString("missionId", "")
          if (id.isNotBlank()) {
            restoredMissions.add(
              StreakPetMissionEntity(
                missionId = id,
                weekKey = obj.optString("weekKey", restoredProfile.weeklyKey),
                progressValue = obj.optInt("progressValue", 0),
                targetValue = obj.optInt("targetValue", 1),
                completed = obj.optBoolean("completed", false),
                rewardClaimed = obj.optBoolean("rewardClaimed", false),
                updatedAtMs = obj.optLong("updatedAtMs", nowMs),
              )
            )
          }
        }
        if (restoredMissions.isNotEmpty()) {
          repository.upsertStreakPetMissions(restoredMissions)
        }
      }

      val aArr = root.optJSONArray("achievements")
      if (aArr != null) {
        val restoredAch = mutableListOf<StreakPetAchievementEntity>()
        for (i in 0 until aArr.length()) {
          val obj = aArr.getJSONObject(i)
          val id = obj.optString("achievementId", "")
          if (id.isNotBlank()) {
            restoredAch.add(
              StreakPetAchievementEntity(
                achievementId = id,
                unlocked = obj.optBoolean("unlocked", false),
                unlockedAtMs = obj.optLong("unlockedAtMs", 0L),
                progressValue = obj.optInt("progressValue", 0),
                targetValue = obj.optInt("targetValue", 1),
              )
            )
          }
        }
        if (restoredAch.isNotEmpty()) {
          repository.upsertStreakPetAchievements(restoredAch)
        }
      }

      val sArr = root.optJSONArray("sessionLedger")
      if (sArr != null) {
        val restoredLedger = mutableListOf<StreakPetSessionLedgerEntity>()
        for (i in 0 until sArr.length()) {
          val obj = sArr.getJSONObject(i)
          val sid = obj.optString("sessionId", "")
          if (sid.isNotBlank()) {
            restoredLedger.add(
              StreakPetSessionLedgerEntity(
                sessionId = sid,
                gamePackageName = obj.optString("gamePackageName", ""),
                gameName = obj.optString("gameName", ""),
                launchedViaDrx = obj.optBoolean("launchedViaDrx", true),
                startedAtMs = obj.optLong("startedAtMs", nowMs),
                endedAtMs = obj.optLong("endedAtMs", nowMs),
                activePlayMs = obj.optLong("activePlayMs", 0L),
                xpAwarded = obj.optInt("xpAwarded", 0),
                bonusXpAwarded = obj.optInt("bonusXpAwarded", 0),
                claimedAtMs = obj.optLong("claimedAtMs", nowMs),
              )
            )
          }
        }
        if (restoredLedger.isNotEmpty()) {
          repository.upsertStreakPetSessionLedgerList(restoredLedger)
        }
      }

      StreakPetEngine.ensureSeeded(repository, nowMs)
      unlockedIdsFromBackup.size
    }
}
