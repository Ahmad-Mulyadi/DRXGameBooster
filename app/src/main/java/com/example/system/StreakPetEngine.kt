package com.example.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.DrxRepository
import com.example.data.db.StreakPetAchievementEntity
import com.example.data.db.StreakPetLoadoutEntity
import com.example.data.db.StreakPetMissionEntity
import com.example.data.db.StreakPetProfileEntity
import com.example.data.db.StreakPetSessionLedgerEntity
import com.example.data.db.StreakPetWardrobeEntity
import com.example.data.model.CharacterEquippedLoadout
import com.example.data.model.CompanionRank
import com.example.data.model.LanguageMode
import com.example.data.model.PetLivingBehaviorState
import com.example.data.model.PetMood
import com.example.data.model.PetStatusIndicator
import com.example.data.model.StreakPetCatalog
import com.example.data.model.StreakPetCharacterId
import com.example.data.model.StreakPetStateSnapshot
import com.example.data.model.UnlockConditionType
import com.example.data.model.WardrobeCategory
import com.example.data.prefs.DrxPreferences
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

data class StreakPetRewardResult(
  val sessionId: String,
  val applied: Boolean,
  val ignoredReason: String = "",
  val activePlayMs: Long = 0L,
  val baseXpGained: Int = 0,
  val bonusXpGained: Int = 0,
  val totalXpGained: Int = 0,
  val previousLevel: Int = 1,
  val newLevel: Int = 1,
  val leveledUp: Boolean = false,
  val dailyStreakUpdated: Boolean = false,
  val newDailyStreak: Int = 0,
  val weeklyStreakUpdated: Boolean = false,
  val newWeeklyStreak: Int = 0,
  val newlyUnlockedItemIds: List<String> = emptyList(),
  val newlyUnlockedAchievementIds: List<String> = emptyList(),
  val speechBubbleText: String = "",
)

data class TrackedDrxGameSession(
  val sessionId: String,
  val gamePackageName: String,
  val gameName: String,
  val launchedViaDrx: Boolean,
  val startedAtWallMs: Long,
  val activeAccumulatedMs: Long = 0L,
  val activeSegmentStartElapsedMs: Long = 0L,
  val isGameForeground: Boolean = true,
  val isScreenOff: Boolean = false,
) {
  fun computeActivePlayMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
    val liveDelta =
      if (isGameForeground && !isScreenOff && activeSegmentStartElapsedMs > 0L) {
        (nowElapsedMs - activeSegmentStartElapsedMs).coerceAtLeast(0L)
      } else {
        0L
      }
    return (activeAccumulatedMs + liveDelta).coerceAtLeast(0L)
  }
}

/**
 * Tracks strictly foreground, screen-on duration for games launched via DRXGameBooster.
 * Background time and screen-off duration are excluded so XP/Streaks cannot be farmed idly.
 */
object StreakPetPlaySessionTracker {
  private val lock = Any()
  private var current: TrackedDrxGameSession? = null

  private val _latestRewardEvent = MutableStateFlow<StreakPetRewardResult?>(null)
  val latestRewardEvent: StateFlow<StreakPetRewardResult?> = _latestRewardEvent.asStateFlow()

  fun startDrxLaunchedSession(
    sessionId: String,
    gamePackageName: String,
    gameName: String,
    startedAtWallMs: Long = System.currentTimeMillis(),
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
  ) {
    synchronized(lock) {
      current =
        TrackedDrxGameSession(
          sessionId = sessionId,
          gamePackageName = gamePackageName,
          gameName = gameName,
          launchedViaDrx = true,
          startedAtWallMs = startedAtWallMs,
          activeAccumulatedMs = 0L,
          activeSegmentStartElapsedMs = nowElapsedMs,
          isGameForeground = true,
          isScreenOff = false,
        )
    }
  }

  fun onGameForegroundChanged(
    inGameForeground: Boolean,
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
  ) {
    synchronized(lock) {
      val s = current ?: return
      if (s.isGameForeground == inGameForeground) return
      current =
        if (inGameForeground) {
          s.copy(
            isGameForeground = true,
            activeSegmentStartElapsedMs = if (!s.isScreenOff) nowElapsedMs else 0L,
          )
        } else {
          val banked = s.computeActivePlayMs(nowElapsedMs)
          s.copy(
            activeAccumulatedMs = banked,
            activeSegmentStartElapsedMs = 0L,
            isGameForeground = false,
          )
        }
    }
  }

  fun onScreenStateChanged(
    screenOn: Boolean,
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
  ) {
    synchronized(lock) {
      val s = current ?: return
      if (screenOn && s.isScreenOff) {
        current =
          s.copy(
            isScreenOff = false,
            activeSegmentStartElapsedMs = if (s.isGameForeground) nowElapsedMs else 0L,
          )
      } else if (!screenOn && !s.isScreenOff) {
        val banked = s.computeActivePlayMs(nowElapsedMs)
        current =
          s.copy(
            activeAccumulatedMs = banked,
            activeSegmentStartElapsedMs = 0L,
            isScreenOff = true,
          )
      }
    }
  }

  fun currentSession(): TrackedDrxGameSession? = synchronized(lock) { current }

  fun stopAndSnapshot(
    expectedSessionId: String? = null,
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
  ): Pair<TrackedDrxGameSession?, Long> {
    synchronized(lock) {
      val s = current ?: return null to 0L
      if (!expectedSessionId.isNullOrBlank() && s.sessionId != expectedSessionId) {
        return null to 0L
      }
      val activeMs = s.computeActivePlayMs(nowElapsedMs)
      current = null
      return s to activeMs
    }
  }

  fun publishRewardEvent(result: StreakPetRewardResult) {
    if (result.applied && (result.totalXpGained > 0 || result.newlyUnlockedItemIds.isNotEmpty())) {
      _latestRewardEvent.value = result
    }
  }

  fun clearRewardEvent() {
    _latestRewardEvent.value = null
  }

  fun resetForTests() {
    synchronized(lock) {
      current = null
      _latestRewardEvent.value = null
    }
  }
}

object StreakPetEngine {
  private val engineMutex = Mutex()

  fun formatDateKey(wallMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fmt.timeZone = timeZone
    return fmt.format(Date(wallMs))
  }

  fun formatWeekKey(wallMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
    val cal = Calendar.getInstance(timeZone, Locale.US).apply {
      firstDayOfWeek = Calendar.MONDAY
      minimalDaysInFirstWeek = 4
      timeInMillis = wallMs
    }
    val year =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) cal.weekYear
      else cal.get(Calendar.YEAR)
    val week = cal.get(Calendar.WEEK_OF_YEAR)
    return String.format(Locale.US, "%04d-W%02d", year, week)
  }

  fun daysBetweenDateKeys(prevDateKey: String, currentDateKey: String): Int {
    if (prevDateKey.isBlank() || currentDateKey.isBlank()) return Int.MAX_VALUE
    return runCatching {
      val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
      val d1 = fmt.parse(prevDateKey)?.time ?: return Int.MAX_VALUE
      val d2 = fmt.parse(currentDateKey)?.time ?: return Int.MAX_VALUE
      ((d2 - d1) / 86_400_000L).toInt()
    }.getOrDefault(Int.MAX_VALUE)
  }

  fun isConsecutiveWeek(prevWeekKey: String, currentWeekKey: String, nowMs: Long = System.currentTimeMillis()): Boolean {
    if (prevWeekKey.isBlank() || currentWeekKey.isBlank()) return false
    if (prevWeekKey == currentWeekKey) return true
    val prevWeekFromNow = formatWeekKey(nowMs - 7L * 86_400_000L)
    return prevWeekKey == prevWeekFromNow
  }

  fun calculateSessionTierXp(activePlayMs: Long): Int {
    val minutes = (activePlayMs.coerceAtLeast(0L)) / 60_000L
    return when {
      minutes >= 60L -> 70
      minutes >= 30L -> 30
      minutes >= 10L -> 10
      else -> 0
    }
  }

  fun isAutoSleepDue(
    profile: StreakPetProfileEntity,
    nowMs: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
  ): Boolean {
    val todayKey = formatDateKey(nowMs, timeZone)
    val playedToday = profile.dailyDateKey == todayKey && profile.dailyPlayedMinutesToday > 0
    if (playedToday) return false
    val missedCalendarDays =
      if (profile.lastStreakDateKey.isNotBlank()) daysBetweenDateKeys(profile.lastStreakDateKey, todayKey)
      else if (profile.dailyDateKey.isNotBlank()) daysBetweenDateKeys(profile.dailyDateKey, todayKey)
      else 0
    if (missedCalendarDays >= 2) return true
    if (profile.lastActivePlayAtMs > 0L && (nowMs - profile.lastActivePlayAtMs) >= 86_400_000L) {
      return true
    }
    return false
  }

  fun isSleepyDue(
    profile: StreakPetProfileEntity,
    nowMs: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
  ): Boolean {
    if (isAutoSleepDue(profile, nowMs, timeZone)) return false
    val todayKey = formatDateKey(nowMs, timeZone)
    val playedToday = profile.dailyDateKey == todayKey && profile.dailyPlayedMinutesToday > 0
    if (playedToday) return false
    return profile.lastActivePlayAtMs > 0L && (nowMs - profile.lastActivePlayAtMs) >= 64_800_000L
  }

  fun resolveLivingBehavior(
    profile: StreakPetProfileEntity,
    nowMs: Long = System.currentTimeMillis(),
    appJustOpened: Boolean = false,
    isInWardrobe: Boolean = false,
    wakeUpUntilMs: Long = 0L,
    lastReward: StreakPetRewardResult? = null,
    celebratingUntilMs: Long = 0L,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): PetLivingBehaviorState {
    if (lastReward?.applied == true && lastReward.leveledUp && nowMs < celebratingUntilMs) {
      return PetLivingBehaviorState.LEVEL_UP
    }
    if (nowMs < wakeUpUntilMs) {
      return PetLivingBehaviorState.WAKE_UP
    }
    if (lastReward?.applied == true && (lastReward.dailyStreakUpdated || nowMs < celebratingUntilMs)) {
      return PetLivingBehaviorState.CELEBRATING
    }
    if (isInWardrobe) {
      return PetLivingBehaviorState.COSTUME_PREVIEW
    }
    if (isAutoSleepDue(profile, nowMs, timeZone)) {
      return PetLivingBehaviorState.SLEEPING
    }
    if (isSleepyDue(profile, nowMs, timeZone)) {
      return PetLivingBehaviorState.SLEEPY
    }
    if (appJustOpened) {
      return PetLivingBehaviorState.GREETING
    }
    val todayKey = formatDateKey(nowMs, timeZone)
    val minsToday = if (profile.dailyDateKey == todayKey) profile.dailyPlayedMinutesToday else 0
    if (minsToday >= StreakPetCatalog.DAILY_TARGET_MINUTES) {
      return PetLivingBehaviorState.HAPPY
    }
    if (minsToday > 0 || (profile.lastActivePlayAtMs > 0L && (nowMs - profile.lastActivePlayAtMs) <= 7_200_000L)) {
      return PetLivingBehaviorState.ACTIVE
    }
    return PetLivingBehaviorState.IDLE
  }

  fun computeMood(
    profile: StreakPetProfileEntity,
    nowMs: Long = System.currentTimeMillis(),
    isSleeping: Boolean = false,
  ): PetMood {
    if (isSleeping || isAutoSleepDue(profile, nowMs) || isSleepyDue(profile, nowMs)) {
      return PetMood.SLEEPY
    }
    if (profile.dailyPlayedMinutesToday >= StreakPetCatalog.DAILY_TARGET_MINUTES) {
      return PetMood.ENERGETIC
    }
    val recentlyPlayed = profile.lastActivePlayAtMs > 0L && (nowMs - profile.lastActivePlayAtMs) <= 7_200_000L
    if (profile.currentDailyStreak >= 3 || recentlyPlayed) {
      return PetMood.HAPPY
    }
    if (profile.dailyPlayedMinutesToday > 0) {
      return PetMood.FOCUSED
    }
    return PetMood.RESTING
  }

  fun resolveSpeechBubble(
    reward: StreakPetRewardResult? = null,
    profile: StreakPetProfileEntity? = null,
    isIndo: Boolean = true,
    behaviorState: PetLivingBehaviorState? = null,
  ): String {
    if (reward != null && reward.applied) {
      if (reward.leveledUp) {
        return if (isIndo) "Selamat, level kita naik!" else "Awesome, we leveled up!"
      }
      if (reward.newlyUnlockedItemIds.isNotEmpty()) {
        return if (isIndo) "Outfit baru berhasil dibuka!" else "New outfit unlocked!"
      }
      if (reward.totalXpGained > 0) {
        return if (isIndo) "Kita mendapatkan XP!" else "We earned XP!"
      }
    }
    when (behaviorState) {
      PetLivingBehaviorState.SLEEPING ->
        return if (isIndo) "Zzz... Lama tidak bermain lewat DRX. Ayo main lagi untuk membangunkanku!"
        else "Zzz... Missed a day without play. Launch a game via DRX to wake me!"
      PetLivingBehaviorState.SLEEPY ->
        return if (isIndo) "Sedikit mengantuk... Yuk main 10 menit biar streak aman!"
        else "Getting sleepy... Play 10 min via DRX to keep the streak alive!"
      PetLivingBehaviorState.WAKE_UP ->
        return if (isIndo) "Hoaaam~ Segar lagi! Senang melihatmu kembali bermain!"
        else "Good to be back! Ready for a fresh gaming streak!"
      PetLivingBehaviorState.GREETING ->
        return if (isIndo) "Halo! Siap menemani sesi gamingmu hari ini!"
        else "Hey there! Ready to boost your gaming session today!"
      PetLivingBehaviorState.COSTUME_PREVIEW ->
        return if (isIndo) "Bagaimana penampilanku dengan setelan ini?"
        else "How do I look in this style?"
      else -> Unit
    }
    if (profile != null) {
      if (profile.dailyPlayedMinutesToday == 0) {
        return if (isIndo) "Ayo mulai bermain!" else "Let's start playing!"
      }
      if (profile.dailyPlayedMinutesToday < StreakPetCatalog.DAILY_TARGET_MINUTES) {
        return if (isIndo) "Misi hari ini belum selesai." else "Today's mission isn't finished yet."
      }
    }
    return if (isIndo) "Target harian tercapai! Ayo jaga streak!" else "Daily target done! Keep the streak!"
  }

  suspend fun ensureSeeded(
    repository: DrxRepository,
    nowMs: Long = System.currentTimeMillis(),
  ): StreakPetProfileEntity {
    val todayKey = formatDateKey(nowMs)
    val weekKey = formatWeekKey(nowMs)

    val existingProfile = repository.getStreakPetProfileSnapshot()
    val profile =
      if (existingProfile == null) {
        val starter =
          StreakPetProfileEntity(
            id = 1,
            activeCharacterId = StreakPetCharacterId.KAELEN.id,
            level = 1,
            totalXp = 0,
            dailyDateKey = todayKey,
            weeklyKey = weekKey,
            lastClockSanityMs = nowMs,
          )
        repository.upsertStreakPetProfile(starter)
        starter
      } else {
        rolloverCalendarIfNeeded(existingProfile, todayKey, weekKey, nowMs).also { rolled ->
          if (rolled != existingProfile) {
            repository.upsertStreakPetProfile(rolled)
          }
        }
      }

    // Seed all wardrobe items (only STARTER unlocked initially; everything else strictly locked)
    val existingWardrobe = repository.getStreakPetWardrobeSnapshot().associateBy { it.itemId }
    val missingWardrobe =
      StreakPetCatalog.wardrobeItems
        .filter { !existingWardrobe.containsKey(it.id) }
        .map { item ->
          val starterUnlocked = item.unlockConditionType == UnlockConditionType.STARTER
          StreakPetWardrobeEntity(
            itemId = item.id,
            unlocked = starterUnlocked,
            unlockedAtMs = if (starterUnlocked) nowMs else 0L,
            unlockSource = if (starterUnlocked) "STARTER" else "",
          )
        }
    if (missingWardrobe.isNotEmpty()) {
      repository.insertStreakPetWardrobeIgnore(missingWardrobe)
    }

    // Seed per-character default loadouts if absent
    val existingLoadouts = repository.getStreakPetLoadoutsSnapshot().associateBy { it.characterId }
    StreakPetCharacterId.entries.forEach { charId ->
      if (!existingLoadouts.containsKey(charId.id)) {
        repository.upsertStreakPetLoadout(
          StreakPetLoadoutEntity(
            characterId = charId.id,
            updatedAtMs = nowMs,
          )
        )
      }
    }

    // Seed / rollover weekly missions
    val existingMissions = repository.getStreakPetMissionsSnapshot().associateBy { it.missionId }
    val updatedMissions =
      StreakPetCatalog.weeklyMissions.map { def ->
        val prev = existingMissions[def.id]
        if (prev == null || prev.weekKey != weekKey) {
          StreakPetMissionEntity(
            missionId = def.id,
            weekKey = weekKey,
            progressValue = 0,
            targetValue = def.targetValue,
            completed = false,
            rewardClaimed = false,
            updatedAtMs = nowMs,
          )
        } else {
          prev
        }
      }
    if (updatedMissions != existingMissions.values.toList()) {
      repository.upsertMissionsIfNeeded(updatedMissions)
    }

    // Seed achievements
    val existingAch = repository.getStreakPetAchievementsSnapshot().associateBy { it.achievementId }
    val missingAch =
      StreakPetCatalog.achievements.mapNotNull { def ->
        if (existingAch.containsKey(def.id)) null
        else StreakPetAchievementEntity(
          achievementId = def.id,
          unlocked = false,
          unlockedAtMs = 0L,
          progressValue = 0,
          targetValue = def.targetValue,
        )
      }
    if (missingAch.isNotEmpty()) {
      repository.upsertStreakPetAchievements(missingAch)
    }

    return profile
  }

  private fun rolloverCalendarIfNeeded(
    profile: StreakPetProfileEntity,
    todayKey: String,
    weekKey: String,
    nowMs: Long,
  ): StreakPetProfileEntity {
    var next = profile
    // Anti-date-manipulation: never roll backward on clock tampering
    if (next.lastClockSanityMs > 0L && nowMs < next.lastClockSanityMs - 3_600_000L) {
      return next
    }
    if (next.dailyDateKey != todayKey) {
      val missedDays = daysBetweenDateKeys(next.lastStreakDateKey, todayKey)
      val keepStreak = next.lastStreakDateKey.isNotBlank() && missedDays in 0..1
      next =
        next.copy(
          dailyDateKey = todayKey,
          dailyPlayedMinutesToday = 0,
          currentDailyStreak = if (keepStreak) next.currentDailyStreak else 0,
        )
    }
    if (next.weeklyKey != weekKey) {
      val keepWeekly =
        next.lastWeeklyStreakKey.isNotBlank() &&
          (next.lastWeeklyStreakKey == weekKey || isConsecutiveWeek(next.lastWeeklyStreakKey, weekKey, nowMs))
      next =
        next.copy(
          weeklyKey = weekKey,
          weeklyPlayedMinutesThisWeek = 0,
          weeklySessionsCountThisWeek = 0,
          currentWeeklyStreak = if (keepWeekly) next.currentWeeklyStreak else 0,
        )
    }
    val behavior = resolveLivingBehavior(next, nowMs)
    return next.copy(
      lastBehaviorState = behavior.id,
      lastClockSanityMs = maxOf(next.lastClockSanityMs, nowMs),
    )
  }

  suspend fun processLauncherSessionResult(
    context: Context,
    repository: DrxRepository,
    prefs: DrxPreferences,
    sessionId: String,
    gamePackageName: String,
    gameName: String,
    launchedViaDrx: Boolean,
    startedAtMs: Long,
    endedAtMs: Long,
    activePlayMs: Long,
    nowMs: Long = endedAtMs.coerceAtLeast(System.currentTimeMillis()),
  ): StreakPetRewardResult = engineMutex.withLock {
    val cleanSessionId = sessionId.trim().ifBlank { "${gamePackageName}_${startedAtMs}" }
    if (!launchedViaDrx) {
      return@withLock StreakPetRewardResult(
        sessionId = cleanSessionId,
        applied = false,
        ignoredReason = "NOT_LAUNCHED_VIA_DRX",
      )
    }

    val wallSpanMs = (endedAtMs - startedAtMs).coerceAtLeast(0L)
    val sanitizedActiveMs =
      if (wallSpanMs > 0L) activePlayMs.coerceIn(0L, wallSpanMs)
      else activePlayMs.coerceAtLeast(0L)

    if (sanitizedActiveMs < 1_000L) {
      return@withLock StreakPetRewardResult(
        sessionId = cleanSessionId,
        applied = false,
        ignoredReason = "INSUFFICIENT_ACTIVE_TIME",
        activePlayMs = sanitizedActiveMs,
      )
    }

    val baseProfile = ensureSeeded(repository, nowMs)
    if (baseProfile.lastClockSanityMs > 0L && nowMs < baseProfile.lastClockSanityMs - 3_600_000L) {
      return@withLock StreakPetRewardResult(
        sessionId = cleanSessionId,
        applied = false,
        ignoredReason = "CLOCK_ROLLBACK_DETECTED",
        activePlayMs = sanitizedActiveMs,
      )
    }
    val existingClaim = repository.getStreakPetLedgerBySessionId(cleanSessionId)
    if (existingClaim != null) {
      return@withLock StreakPetRewardResult(
        sessionId = cleanSessionId,
        applied = false,
        ignoredReason = "DUPLICATE_SESSION",
        activePlayMs = sanitizedActiveMs,
      )
    }

    val userPrefsSnapshot = runCatching { prefs.prefsFlow.first() }.getOrNull()
    val streakMinMinutes = (userPrefsSnapshot?.streakPetDailyMinMinutes ?: StreakPetCatalog.DAILY_STREAK_MIN_MINUTES).coerceIn(1, 60)

    val todayKey = formatDateKey(nowMs)
    val weekKey = formatWeekKey(nowMs)
    var profile = rolloverCalendarIfNeeded(baseProfile, todayKey, weekKey, nowMs)

    val addedMinutes = (sanitizedActiveMs / 60_000L).toInt().coerceAtLeast(0)
    val baseSessionXp = calculateSessionTierXp(sanitizedActiveMs)
    var bonusXp = 0

    val newDailyMinutes = profile.dailyPlayedMinutesToday + addedMinutes
    val newWeeklyMinutes = profile.weeklyPlayedMinutesThisWeek + addedMinutes
    val newWeeklySessions10m =
      profile.weeklySessionsCountThisWeek + if (sanitizedActiveMs >= 600_000L) 1 else 0
    val newTotalPlaytimeMs = profile.totalActivePlaytimeMs + sanitizedActiveMs
    val newTotalSessions = profile.totalLauncherSessions + 1
    val incrementDayCount = profile.dailyPlayedMinutesToday == 0 && addedMinutes > 0
    val newTotalDaysPlayed = profile.totalDaysPlayed + if (incrementDayCount) 1 else 0

    var dailyStreakUpdated = false
    var nextDailyStreak = profile.currentDailyStreak
    var nextLastStreakDateKey = profile.lastStreakDateKey
    if (newDailyMinutes >= streakMinMinutes && profile.lastStreakDateKey != todayKey) {
      val diff = daysBetweenDateKeys(profile.lastStreakDateKey, todayKey)
      nextDailyStreak = if (diff == 1) profile.currentDailyStreak + 1 else 1
      nextLastStreakDateKey = todayKey
      dailyStreakUpdated = true
    }

    var nextDailyBonusKey = profile.dailyTargetBonusClaimedDateKey
    if (newDailyMinutes >= StreakPetCatalog.DAILY_TARGET_MINUTES && profile.dailyTargetBonusClaimedDateKey != todayKey) {
      bonusXp += StreakPetCatalog.DAILY_TARGET_BONUS_XP
      nextDailyBonusKey = todayKey
    }

    var weeklyStreakUpdated = false
    var nextWeeklyStreak = profile.currentWeeklyStreak
    var nextLastWeeklyStreakKey = profile.lastWeeklyStreakKey
    if (newWeeklyMinutes >= StreakPetCatalog.WEEKLY_TARGET_MINUTES && profile.lastWeeklyStreakKey != weekKey) {
      val consecutive = isConsecutiveWeek(profile.lastWeeklyStreakKey, weekKey, nowMs)
      nextWeeklyStreak = if (consecutive) profile.currentWeeklyStreak + 1 else 1
      nextLastWeeklyStreakKey = weekKey
      bonusXp += StreakPetCatalog.WEEKLY_TARGET_BONUS_XP
      weeklyStreakUpdated = true
    }

    val unlockedItemIds = mutableListOf<String>()
    val unlockedAchievementIds = mutableListOf<String>()

    val currentWardrobe = repository.getStreakPetWardrobeSnapshot().associateBy { it.itemId }.toMutableMap()
    suspend fun grantWardrobeItem(itemId: String?, source: String) {
      val id = itemId?.takeIf { it.isNotBlank() } ?: return
      val existing = currentWardrobe[id]
      if (existing == null || !existing.unlocked) {
        val updated =
          StreakPetWardrobeEntity(
            itemId = id,
            unlocked = true,
            unlockedAtMs = nowMs,
            unlockSource = source,
          )
        currentWardrobe[id] = updated
        repository.upsertStreakPetWardrobeItem(updated)
        if (id !in unlockedItemIds) unlockedItemIds.add(id)
      }
    }

    // Update Weekly Missions & claim rewards once
    val missionRows = repository.getStreakPetMissionsSnapshot().associateBy { it.missionId }.toMutableMap()
    val updatedMissionsList =
      StreakPetCatalog.weeklyMissions.map { def ->
        val progress =
          when (def.metricType) {
            "LAUNCHER_SESSIONS_10M" -> newWeeklySessions10m
            "LAUNCHER_MINUTES" -> newWeeklyMinutes
            "DAILY_STREAK_DAYS" -> nextDailyStreak
            else -> 0
          }
        val completed = progress >= def.targetValue
        val prev = missionRows[def.id]
        val alreadyClaimed = prev?.rewardClaimed == true
        if (completed && !alreadyClaimed) {
          bonusXp += def.rewardXp
          grantWardrobeItem(def.rewardItemId, "WEEKLY_MISSION:${def.id}")
        }
        StreakPetMissionEntity(
          missionId = def.id,
          weekKey = weekKey,
          progressValue = progress.coerceAtMost(def.targetValue),
          targetValue = def.targetValue,
          completed = completed,
          rewardClaimed = alreadyClaimed || completed,
          updatedAtMs = nowMs,
        )
      }
    repository.upsertStreakPetMissions(updatedMissionsList)

    val prevLevel = profile.level
    var provisionalXp = profile.totalXp + baseSessionXp + bonusXp
    var provisionalLevel = StreakPetCatalog.computeLevelProgress(provisionalXp).first
    val totalMinutesPlayed = (newTotalPlaytimeMs / 60_000L).toInt()

    // Check condition-based wardrobe unlocks (playtime, streaks, level) before achievement collector count
    suspend fun evaluateWardrobeConditions(curLevel: Int) {
      for (item in StreakPetCatalog.wardrobeItems) {
        if (currentWardrobe[item.id]?.unlocked == true) continue
        val satisfied =
          when (item.unlockConditionType) {
            UnlockConditionType.STARTER -> true
            UnlockConditionType.PLAYTIME_MINUTES -> totalMinutesPlayed >= item.unlockTargetValue
            UnlockConditionType.DAILY_STREAK_DAYS -> maxOf(nextDailyStreak, profile.longestDailyStreak) >= item.unlockTargetValue
            UnlockConditionType.WEEKLY_STREAK_WEEKS -> maxOf(nextWeeklyStreak, profile.longestWeeklyStreak) >= item.unlockTargetValue
            UnlockConditionType.LEVEL_REACHED -> curLevel >= item.unlockTargetValue
            UnlockConditionType.DRX_EVENT -> item.unlockRuleId == "event_first_launcher_session" && newTotalSessions >= 1
            UnlockConditionType.WEEKLY_MISSION,
            UnlockConditionType.ACHIEVEMENT -> false
          }
        if (satisfied) {
          grantWardrobeItem(item.id, item.unlockConditionType.name)
        }
      }
    }

    evaluateWardrobeConditions(provisionalLevel)

    // Evaluate achievements (may award XP + exclusive items + cascade into another level!)
    val existingAchMap = repository.getStreakPetAchievementsSnapshot().associateBy { it.achievementId }
    val unlockedItemsCountNow = currentWardrobe.values.count { it.unlocked }
    val updatedAchList =
      StreakPetCatalog.achievements.map { def ->
        val prev = existingAchMap[def.id]
        val progress =
          when (def.metricType) {
            "LAUNCHER_SESSIONS" -> newTotalSessions
            "TOTAL_MINUTES" -> totalMinutesPlayed
            "DAILY_STREAK" -> maxOf(nextDailyStreak, profile.longestDailyStreak)
            "WEEKLY_STREAK" -> maxOf(nextWeeklyStreak, profile.longestWeeklyStreak)
            "LEVEL" -> provisionalLevel
            "WARDROBE_COUNT" -> unlockedItemsCountNow
            else -> 0
          }
        val wasUnlocked = prev?.unlocked == true
        val nowUnlocked = wasUnlocked || progress >= def.targetValue
        if (nowUnlocked && !wasUnlocked) {
          unlockedAchievementIds.add(def.id)
          bonusXp += def.rewardXp
          provisionalXp += def.rewardXp
          grantWardrobeItem(def.rewardItemId, "ACHIEVEMENT:${def.id}")
        }
        StreakPetAchievementEntity(
          achievementId = def.id,
          unlocked = nowUnlocked,
          unlockedAtMs = if (nowUnlocked) (prev?.unlockedAtMs?.takeIf { it > 0L } ?: nowMs) else 0L,
          progressValue = progress.coerceAtMost(def.targetValue),
          targetValue = def.targetValue,
        )
      }
    repository.upsertStreakPetAchievements(updatedAchList)

    val (finalLevel, _, _) = StreakPetCatalog.computeLevelProgress(provisionalXp)
    evaluateWardrobeConditions(finalLevel)

    val totalXpGained = baseSessionXp + bonusXp
    val ledgerInserted =
      repository.insertStreakPetSessionLedgerIgnore(
        StreakPetSessionLedgerEntity(
          sessionId = cleanSessionId,
          gamePackageName = gamePackageName,
          gameName = gameName,
          launchedViaDrx = true,
          startedAtMs = startedAtMs,
          endedAtMs = endedAtMs,
          activePlayMs = sanitizedActiveMs,
          xpAwarded = baseSessionXp,
          bonusXpAwarded = bonusXp,
          claimedAtMs = nowMs,
        )
      )
    if (!ledgerInserted) {
      return@withLock StreakPetRewardResult(
        sessionId = cleanSessionId,
        applied = false,
        ignoredReason = "DUPLICATE_SESSION",
        activePlayMs = sanitizedActiveMs,
      )
    }

    val wasSleepingBefore = isAutoSleepDue(baseProfile, nowMs)
    val postBehavior =
      when {
        finalLevel > prevLevel -> PetLivingBehaviorState.LEVEL_UP
        wasSleepingBefore -> PetLivingBehaviorState.WAKE_UP
        dailyStreakUpdated -> PetLivingBehaviorState.CELEBRATING
        else -> PetLivingBehaviorState.HAPPY
      }

    val updatedProfile =
      profile.copy(
        level = finalLevel,
        totalXp = provisionalXp,
        currentDailyStreak = nextDailyStreak,
        longestDailyStreak = maxOf(profile.longestDailyStreak, nextDailyStreak),
        currentWeeklyStreak = nextWeeklyStreak,
        longestWeeklyStreak = maxOf(profile.longestWeeklyStreak, nextWeeklyStreak),
        lastStreakDateKey = nextLastStreakDateKey,
        lastWeeklyStreakKey = nextLastWeeklyStreakKey,
        dailyPlayedMinutesToday = newDailyMinutes,
        dailyDateKey = todayKey,
        dailyTargetBonusClaimedDateKey = nextDailyBonusKey,
        weeklyPlayedMinutesThisWeek = newWeeklyMinutes,
        weeklySessionsCountThisWeek = newWeeklySessions10m,
        weeklyKey = weekKey,
        totalActivePlaytimeMs = newTotalPlaytimeMs,
        totalLauncherSessions = newTotalSessions,
        lastActivePlayAtMs = nowMs,
        lastBehaviorState = postBehavior.id,
        totalDaysPlayed = maxOf(newTotalDaysPlayed, nextDailyStreak),
        lastClockSanityMs = maxOf(profile.lastClockSanityMs, nowMs),
      )
    repository.upsertStreakPetProfile(updatedProfile)

    val currentLanguage = userPrefsSnapshot?.language ?: LanguageMode.INDONESIAN
    val isIndo = currentLanguage == LanguageMode.INDONESIAN
    val rewardResult =
      StreakPetRewardResult(
        sessionId = cleanSessionId,
        applied = true,
        activePlayMs = sanitizedActiveMs,
        baseXpGained = baseSessionXp,
        bonusXpGained = bonusXp,
        totalXpGained = totalXpGained,
        previousLevel = prevLevel,
        newLevel = finalLevel,
        leveledUp = finalLevel > prevLevel,
        dailyStreakUpdated = dailyStreakUpdated,
        newDailyStreak = nextDailyStreak,
        weeklyStreakUpdated = weeklyStreakUpdated,
        newWeeklyStreak = nextWeeklyStreak,
        newlyUnlockedItemIds = unlockedItemIds.toList(),
        newlyUnlockedAchievementIds = unlockedAchievementIds.toList(),
      ).let { res ->
        res.copy(
          speechBubbleText =
            resolveSpeechBubble(
              reward = res,
              profile = updatedProfile,
              isIndo = isIndo,
              behaviorState = postBehavior,
            )
        )
      }

    StreakPetPlaySessionTracker.publishRewardEvent(rewardResult)
    StreakPetNotificationHelper.maybeNotifyMilestone(context, prefs, rewardResult, isIndo, nowMs)
    return@withLock rewardResult
  }

  suspend fun renameCharacter(
    repository: DrxRepository,
    characterId: StreakPetCharacterId,
    newName: String,
  ): Boolean {
    val profile = repository.getStreakPetProfileSnapshot() ?: ensureSeeded(repository)
    val level = maxOf(profile.level, StreakPetCatalog.computeLevelProgress(profile.totalXp).first)
    if (level < StreakPetCatalog.RENAME_UNLOCK_LEVEL) return false
    val cleaned = newName.trim().replace(Regex("\\s+"), " ").take(18)
    val map = parseCustomNames(profile.customCharacterNamesJson).toMutableMap()
    if (cleaned.isBlank() || cleaned.equals(characterId.displayName, ignoreCase = true)) {
      map.remove(characterId)
    } else {
      map[characterId] = cleaned
    }
    repository.upsertStreakPetProfile(
      profile.copy(customCharacterNamesJson = serializeCustomNames(map))
    )
    return true
  }

  fun parseCustomNames(raw: String): Map<StreakPetCharacterId, String> {
    if (raw.isBlank()) return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      val out = mutableMapOf<StreakPetCharacterId, String>()
      StreakPetCharacterId.entries.forEach { cid ->
        val name = obj.optString(cid.id, "").trim()
        if (name.isNotBlank()) out[cid] = name
      }
      out
    }.getOrDefault(emptyMap())
  }

  fun serializeCustomNames(map: Map<StreakPetCharacterId, String>): String {
    if (map.isEmpty()) return ""
    val obj = JSONObject()
    map.forEach { (cid, name) ->
      val trimmed = name.trim()
      if (trimmed.isNotBlank()) obj.put(cid.id, trimmed)
    }
    return if (obj.length() == 0) "" else obj.toString()
  }

  fun toLoadout(entity: StreakPetLoadoutEntity): CharacterEquippedLoadout =
    CharacterEquippedLoadout(
      characterId = StreakPetCharacterId.fromId(entity.characterId),
      outfitId = entity.outfitId,
      shirtId = entity.shirtId,
      pantsSkirtId = entity.pantsSkirtId,
      shoesId = entity.shoesId,
      hairId = entity.hairId,
      hatId = entity.hatId,
      glassesId = entity.glassesId,
      accessoryId = entity.accessoryId,
      visualEffectId = entity.visualEffectId,
      backgroundAuraId = entity.backgroundAuraId,
    )

  fun toEntity(loadout: CharacterEquippedLoadout, nowMs: Long = System.currentTimeMillis()): StreakPetLoadoutEntity =
    StreakPetLoadoutEntity(
      characterId = loadout.characterId.id,
      outfitId = loadout.outfitId,
      shirtId = loadout.shirtId,
      pantsSkirtId = loadout.pantsSkirtId,
      shoesId = loadout.shoesId,
      hairId = loadout.hairId,
      hatId = loadout.hatId,
      glassesId = loadout.glassesId,
      accessoryId = loadout.accessoryId,
      visualEffectId = loadout.visualEffectId,
      backgroundAuraId = loadout.backgroundAuraId,
      updatedAtMs = nowMs,
    )

  fun parsePortraitPaths(raw: String): Map<StreakPetCharacterId, String> {
    if (raw.isBlank()) return emptyMap()
    return raw.split("||").mapNotNull { entry ->
      val parts = entry.split("=", limit = 2)
      if (parts.size == 2 && parts[1].isNotBlank()) {
        StreakPetCharacterId.fromId(parts[0]) to parts[1]
      } else {
        null
      }
    }.toMap()
  }

  fun serializePortraitPaths(map: Map<StreakPetCharacterId, String>): String =
    map.entries
      .filter { it.value.isNotBlank() }
      .joinToString("||") { "${it.key.id}=${it.value}" }

  fun buildStateSnapshot(
    profile: StreakPetProfileEntity?,
    wardrobe: List<StreakPetWardrobeEntity>,
    loadouts: List<StreakPetLoadoutEntity>,
    nowMs: Long = System.currentTimeMillis(),
    appJustOpened: Boolean = false,
    isInWardrobe: Boolean = false,
    wakeUpUntilMs: Long = 0L,
    lastReward: StreakPetRewardResult? = null,
    celebratingUntilMs: Long = 0L,
    dailyMinMinutes: Int = StreakPetCatalog.DAILY_STREAK_MIN_MINUTES,
  ): StreakPetStateSnapshot {
    val p = profile ?: StreakPetProfileEntity()
    val (lvl, xpInto, xpNext) = StreakPetCatalog.computeLevelProgress(p.totalXp)
    val resolvedLevel = maxOf(lvl, p.level).coerceIn(1, StreakPetCatalog.MAX_LEVEL)
    val todayKey = formatDateKey(nowMs)
    val weekKey = formatWeekKey(nowMs)
    val dailyMins = if (p.dailyDateKey == todayKey) p.dailyPlayedMinutesToday else 0
    val weeklyMins = if (p.weeklyKey == weekKey) p.weeklyPlayedMinutesThisWeek else 0
    val weeklySess = if (p.weeklyKey == weekKey) p.weeklySessionsCountThisWeek else 0
    val behavior =
      resolveLivingBehavior(
        profile = p,
        nowMs = nowMs,
        appJustOpened = appJustOpened,
        isInWardrobe = isInWardrobe,
        wakeUpUntilMs = wakeUpUntilMs,
        lastReward = lastReward,
        celebratingUntilMs = celebratingUntilMs,
      )
    val unlocked =
      (StreakPetCatalog.starterUnlockedIds() + wardrobe.filter { it.unlocked }.map { it.itemId }).toSet()
    val loadoutMap =
      StreakPetCharacterId.entries.associateWith { cid ->
        loadouts.find { it.characterId == cid.id }?.let(::toLoadout)
          ?: CharacterEquippedLoadout(characterId = cid)
      }
    return StreakPetStateSnapshot(
      activeCharacter = StreakPetCharacterId.fromId(p.activeCharacterId),
      level = resolvedLevel,
      totalXp = p.totalXp,
      xpIntoCurrentLevel = xpInto,
      xpRequiredForNextLevel = xpNext,
      rank = CompanionRank.forLevel(resolvedLevel),
      currentDailyStreak = p.currentDailyStreak,
      longestDailyStreak = p.longestDailyStreak,
      currentWeeklyStreak = p.currentWeeklyStreak,
      longestWeeklyStreak = p.longestWeeklyStreak,
      dailyPlayedMinutesToday = dailyMins,
      dailyTargetMinutes = StreakPetCatalog.DAILY_TARGET_MINUTES,
      dailyStreakMinMinutes = dailyMinMinutes.coerceIn(1, 60),
      dailyTargetCompletedToday = dailyMins >= StreakPetCatalog.DAILY_TARGET_MINUTES,
      weeklyPlayedMinutesThisWeek = weeklyMins,
      weeklyTargetMinutes = StreakPetCatalog.WEEKLY_TARGET_MINUTES,
      weeklySessionsCountThisWeek = weeklySess,
      totalActivePlaytimeMs = p.totalActivePlaytimeMs,
      totalLauncherSessions = p.totalLauncherSessions,
      totalDaysPlayed = maxOf(p.totalDaysPlayed, p.longestDailyStreak),
      mood = computeMood(p.copy(dailyPlayedMinutesToday = dailyMins), nowMs, isSleeping = behavior == PetLivingBehaviorState.SLEEPING),
      behaviorState = behavior,
      statusIndicator = behavior.toStatusIndicator(),
      unlockedItemIds = unlocked,
      loadoutsByCharacter = loadoutMap,
      customPortraitPaths = parsePortraitPaths(p.customPortraitUrisJson),
      customNamesByCharacter = parseCustomNames(p.customCharacterNamesJson),
    )
  }

  private suspend fun DrxRepository.upsertMissionsIfNeeded(items: List<StreakPetMissionEntity>) {
    upsertStreakPetMissions(items)
  }
}

object StreakPetNotificationHelper {
  const val CHANNEL_ID = "drx_streak_pet_milestones"
  private const val NOTIF_ID = 4109
  private const val COOLDOWN_MS = 4 * 60 * 60 * 1000L // max 1 non-spammy notification per 4h

  suspend fun maybeNotifyMilestone(
    context: Context,
    prefs: DrxPreferences,
    reward: StreakPetRewardResult,
    isIndo: Boolean,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    if (!reward.applied) return
    val hasMilestone = reward.leveledUp || reward.newlyUnlockedItemIds.isNotEmpty() || reward.dailyStreakUpdated
    if (!hasMilestone) return

    val userPrefs = runCatching { prefs.prefsFlow.first() }.getOrNull() ?: return
    if (!userPrefs.streakPetEnabled || !userPrefs.boostNotificationsEnabled) return
    if (abs(nowMs - userPrefs.streakPetLastNotifiedAtMs) < COOLDOWN_MS && !reward.leveledUp) {
      return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    runCatching {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel =
          NotificationChannel(
            CHANNEL_ID,
            if (isIndo) "DRX Streak Pet & Milestone" else "DRX Streak Pet & Milestones",
            NotificationManager.IMPORTANCE_LOW,
          ).apply {
            description =
              if (isIndo) "Notifikasi ringan saat Streak Pet naik level atau membuka outfit baru."
              else "Low-priority milestone notifications for DRX Streak Pet level ups and unlocks."
          }
        nm.createNotificationChannel(channel)
      }

      val title =
        when {
          reward.leveledUp ->
            if (isIndo) "DRX Streak Pet Naik ke Level ${reward.newLevel}!" else "DRX Streak Pet Reached Level ${reward.newLevel}!"
          reward.newlyUnlockedItemIds.isNotEmpty() ->
            if (isIndo) "Item Wardrobe Baru Terbuka!" else "New Streak Pet Item Unlocked!"
          else ->
            if (isIndo) "Daily Streak Bertambah: ${reward.newDailyStreak} Hari!" else "Daily Streak Updated: ${reward.newDailyStreak} Days!"
        }
      val body =
        buildString {
          if (reward.totalXpGained > 0) {
            append("+${reward.totalXpGained} XP")
          }
          if (reward.newlyUnlockedItemIds.isNotEmpty()) {
            val firstItem = StreakPetCatalog.findItem(reward.newlyUnlockedItemIds.first())
            val itemName = if (isIndo) firstItem?.nameId else firstItem?.nameEn
            if (!itemName.isNullOrBlank()) {
              if (isNotEmpty()) append(" • ")
              append(itemName)
            }
          }
          if (isEmpty()) append(reward.speechBubbleText)
        }

      val openIntent =
        Intent(context, MainActivity::class.java).apply {
          putExtra("open_route", "drx://streak_pet")
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
      val pi =
        PendingIntent.getActivity(
          context,
          NOTIF_ID,
          openIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      val notif =
        NotificationCompat.Builder(context, CHANNEL_ID)
          .setSmallIcon(R.mipmap.ic_launcher)
          .setContentTitle(title)
          .setContentText(body)
          .setAutoCancel(true)
          .setContentIntent(pi)
          .setPriority(NotificationCompat.PRIORITY_LOW)
          .build()

      nm.notify(NOTIF_ID, notif)
      prefs.setStreakPetLastNotifiedAtMs(nowMs)
    }
  }
}
