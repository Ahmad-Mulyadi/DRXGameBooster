package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.DrxDatabase
import com.example.data.db.DrxRepository
import com.example.data.db.StreakPetProfileEntity
import com.example.data.model.CharacterEquippedLoadout
import com.example.data.model.CompanionRank
import com.example.data.model.ItemRarity
import com.example.data.model.PetAnimationState
import com.example.data.model.PetLivingBehaviorState
import com.example.data.model.PetSectionTab
import com.example.data.model.PetStatusIndicator
import com.example.data.model.StreakPetCatalog
import com.example.data.model.StreakPetCharacterId
import com.example.data.model.UnlockConditionType
import com.example.data.model.WardrobeCategory
import com.example.data.prefs.DrxPreferences
import com.example.i18n.IndonesianStrings
import com.example.i18n.LocalStrings
import com.example.system.SmartFloatingSessionManager
import com.example.system.StreakPetBackupCodec
import com.example.system.StreakPetEngine
import com.example.system.StreakPetLifecycleCoordinator
import com.example.system.StreakPetOverlayLifecycleEngine
import com.example.system.StreakPetOverlayState
import com.example.system.StreakPetOverlayView
import com.example.system.StreakPetOverlayVisibilityState
import com.example.system.StreakPetPlaySessionTracker
import com.example.system.StreakPetRewardResult
import com.example.system.StreakPetVisualSpec
import com.example.ui.screens.StreakPetScreen
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxStreakPetViewModel
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DrxStreakPetTests {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: DrxDatabase
  private lateinit var repository: DrxRepository
  private lateinit var prefs: DrxPreferences

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext<Application>()
    StreakPetPlaySessionTracker.resetForTests()
    StreakPetLifecycleCoordinator.resetForTests()
    SmartFloatingSessionManager.resetToInactive()
    runBlocking(kotlinx.coroutines.Dispatchers.IO) {
      DrxDatabase.getInstance(context).clearAllTables()
    }
    db =
      Room.inMemoryDatabaseBuilder(context, DrxDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    repository = DrxRepository(db)
    prefs = DrxPreferences(context)
  }

  private suspend fun waitUntil(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!predicate() && System.currentTimeMillis() < deadline) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      delay(25)
    }
    org.robolectric.shadows.ShadowLooper.idleMainLooper()
    assertTrue("Timed out waiting for condition", predicate())
  }

  @After
  fun tearDown() {
    StreakPetPlaySessionTracker.resetForTests()
    StreakPetLifecycleCoordinator.resetForTests()
    if (::db.isInitialized) {
      db.close()
    }
  }

  @Test
  fun `room migration 13 to 14 and 14 to 15 preserves existing data and adds living companion columns`() {
    val dbFile = File(context.cacheDir, "migration_13_15_test.db")
    if (dbFile.exists()) dbFile.delete()

    val config =
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbFile.absolutePath)
        .callback(
          object : SupportSQLiteOpenHelper.Callback(13) {
            override fun onCreate(db: SupportSQLiteDatabase) {
              db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `games` (
                  `packageName` TEXT NOT NULL PRIMARY KEY,
                  `appName` TEXT NOT NULL,
                  `category` TEXT NOT NULL,
                  `totalPlayTimeMs` INTEGER NOT NULL,
                  `lastPlayedAt` INTEGER NOT NULL,
                  `profileName` TEXT NOT NULL,
                  `isFavorite` INTEGER NOT NULL,
                  `isInstalled` INTEGER NOT NULL,
                  `isArchived` INTEGER NOT NULL
                )
                """.trimIndent()
              )
              db.execSQL(
                """
                INSERT INTO `games` VALUES ('com.mobile.legends', 'Mobile Legends', 'MOBA', 1200000, 1700000000000, 'performance', 1, 1, 0)
                """.trimIndent()
              )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
          }
        )
        .build()

    val helper = FrameworkSQLiteOpenHelperFactory().create(config)
    val sqliteDb = helper.writableDatabase
    DrxDatabase.MIGRATION_13_14.migrate(sqliteDb)
    sqliteDb.execSQL(
      """
      INSERT INTO `streak_pet_profile` (
        `id`, `activeCharacterId`, `level`, `totalXp`,
        `currentDailyStreak`, `longestDailyStreak`, `currentWeeklyStreak`, `longestWeeklyStreak`,
        `lastStreakDateKey`, `lastWeeklyStreakKey`,
        `dailyPlayedMinutesToday`, `dailyDateKey`, `dailyTargetBonusClaimedDateKey`,
        `weeklyPlayedMinutesThisWeek`, `weeklySessionsCountThisWeek`, `weeklyKey`,
        `totalActivePlaytimeMs`, `totalLauncherSessions`, `lastActivePlayAtMs`, `customPortraitUrisJson`
      ) VALUES (
        1, 'kaelen', 12, 2400,
        3, 5, 1, 1,
        '2026-01-01', '2026-W01',
        15, '2026-01-01', '',
        60, 2, '2026-W01',
        3600000, 4, 1700000000000, ''
      )
      """.trimIndent()
    )
    DrxDatabase.MIGRATION_14_15.migrate(sqliteDb)

    val profileCols = mutableSetOf<String>()
    sqliteDb.query("PRAGMA table_info(`streak_pet_profile`)").use { cursor ->
      val nameIdx = cursor.getColumnIndex("name")
      while (cursor.moveToNext()) {
        if (nameIdx >= 0) profileCols.add(cursor.getString(nameIdx))
      }
    }
    assertTrue(profileCols.contains("customCharacterNamesJson"))
    assertTrue(profileCols.contains("lastBehaviorState"))
    assertTrue(profileCols.contains("totalDaysPlayed"))
    assertTrue(profileCols.contains("lastClockSanityMs"))

    sqliteDb.query("SELECT level, totalXp FROM streak_pet_profile WHERE id=1").use { cursor ->
      assertTrue(cursor.moveToFirst())
      assertEquals(12, cursor.getInt(0))
      assertEquals(2400, cursor.getInt(1))
    }

    sqliteDb.query("SELECT appName FROM games WHERE packageName='com.mobile.legends'").use { cursor ->
      assertTrue(cursor.moveToFirst())
      assertEquals("Mobile Legends", cursor.getString(0))
    }
    helper.close()
    dbFile.delete()
  }

  @Test
  fun `wardrobe catalog contains over 100 unique items across all 10 categories and 6 rarities`() {
    val items = StreakPetCatalog.wardrobeItems
    assertTrue("Expected >= 100 items, got ${items.size}", items.size >= 100)
    assertEquals(items.size, items.map { it.id }.toSet().size)
    WardrobeCategory.entries.forEach { cat ->
      assertTrue("Missing items for $cat", items.any { it.category == cat })
    }
    ItemRarity.entries.forEach { rarity ->
      assertTrue("Missing items for $rarity", items.any { it.rarity == rarity })
    }
    val nonStarterCount = items.count { it.unlockConditionType != UnlockConditionType.STARTER }
    assertTrue(nonStarterCount >= 95)
  }

  @Test
  fun `anti cheat blocks non-launcher sessions, duplicate claims, clock rollback, and background or screen-off time`() =
    runBlocking {
      // 1) Non-DRX manual open -> 0 XP
      val manualAttempt =
        StreakPetEngine.processLauncherSessionResult(
          context = context,
          repository = repository,
          prefs = prefs,
          sessionId = "manual_1",
          gamePackageName = "com.mobile.legends",
          gameName = "Mobile Legends",
          launchedViaDrx = false,
          startedAtMs = 1_700_000_000_000L,
          endedAtMs = 1_700_003_600_000L,
          activePlayMs = 3_600_000L,
        )
      assertFalse(manualAttempt.applied)
      assertEquals("NOT_LAUNCHED_VIA_DRX", manualAttempt.ignoredReason)
      assertEquals(0, manualAttempt.totalXpGained)

      // 2) Active time tracker strictly excludes background and screen-off duration
      StreakPetPlaySessionTracker.startDrxLaunchedSession(
        sessionId = "drx_session_1",
        gamePackageName = "com.mobile.legends",
        gameName = "Mobile Legends",
        startedAtWallMs = 1_700_000_000_000L,
        nowElapsedMs = 10_000L,
      )
      StreakPetPlaySessionTracker.onGameForegroundChanged(inGameForeground = false, nowElapsedMs = 310_000L)
      StreakPetPlaySessionTracker.onGameForegroundChanged(inGameForeground = true, nowElapsedMs = 2_110_000L)
      StreakPetPlaySessionTracker.onScreenStateChanged(screenOn = false, nowElapsedMs = 2_290_000L)
      StreakPetPlaySessionTracker.onScreenStateChanged(screenOn = true, nowElapsedMs = 3_490_000L)
      val (_, activePlayMs) = StreakPetPlaySessionTracker.stopAndSnapshot("drx_session_1", nowElapsedMs = 3_610_000L)
      assertEquals(600_000L, activePlayMs)

      // 3) Claim valid DRX launcher session
      val validClaim =
        StreakPetEngine.processLauncherSessionResult(
          context = context,
          repository = repository,
          prefs = prefs,
          sessionId = "drx_session_1",
          gamePackageName = "com.mobile.legends",
          gameName = "Mobile Legends",
          launchedViaDrx = true,
          startedAtMs = 1_700_000_000_000L,
          endedAtMs = 1_700_003_600_000L,
          activePlayMs = activePlayMs,
          nowMs = 1_700_003_600_000L,
        )
      assertTrue(validClaim.applied)
      assertEquals(10, validClaim.baseXpGained)
      assertTrue(validClaim.dailyStreakUpdated)
      assertEquals(1, validClaim.newDailyStreak)

      // 4) Replay duplicate sessionId -> strictly rejected
      val dupClaim =
        StreakPetEngine.processLauncherSessionResult(
          context = context,
          repository = repository,
          prefs = prefs,
          sessionId = "drx_session_1",
          gamePackageName = "com.mobile.legends",
          gameName = "Mobile Legends",
          launchedViaDrx = true,
          startedAtMs = 1_700_000_000_000L,
          endedAtMs = 1_700_003_600_000L,
          activePlayMs = activePlayMs,
          nowMs = 1_700_003_600_000L,
        )
      assertFalse(dupClaim.applied)
      assertEquals("DUPLICATE_SESSION", dupClaim.ignoredReason)

      // 5) Clock rollback tampering -> strictly rejected
      val rollbackClaim =
        StreakPetEngine.processLauncherSessionResult(
          context = context,
          repository = repository,
          prefs = prefs,
          sessionId = "drx_session_rollback",
          gamePackageName = "com.mobile.legends",
          gameName = "Mobile Legends",
          launchedViaDrx = true,
          startedAtMs = 1_699_000_000_000L,
          endedAtMs = 1_699_001_800_000L,
          activePlayMs = 1_800_000L,
          nowMs = 1_699_001_800_000L,
        )
      assertFalse(rollbackClaim.applied)
      assertEquals("CLOCK_ROLLBACK_DETECTED", rollbackClaim.ignoredReason)
    }

  @Test
  fun `xp tiers, streak rules, auto-sleep after missed day, wake-up on return, and rank cap at level 50`() =
    runBlocking {
      assertEquals(0, StreakPetEngine.calculateSessionTierXp(9 * 60_000L))
      assertEquals(10, StreakPetEngine.calculateSessionTierXp(10 * 60_000L))
      assertEquals(30, StreakPetEngine.calculateSessionTierXp(30 * 60_000L))
      assertEquals(70, StreakPetEngine.calculateSessionTierXp(60 * 60_000L))

      assertEquals(CompanionRank.BEGINNER, CompanionRank.forLevel(1))
      assertEquals(CompanionRank.GROWING, CompanionRank.forLevel(6))
      assertEquals(CompanionRank.LOYAL, CompanionRank.forLevel(15))
      assertEquals(CompanionRank.ELITE, CompanionRank.forLevel(25))
      assertEquals(CompanionRank.LEGENDARY, CompanionRank.forLevel(35))
      assertEquals(CompanionRank.MAXIMUM, CompanionRank.forLevel(50))
      assertEquals(50, StreakPetCatalog.computeLevelProgress(9_999_999).first)

      val day1Start = 1_704_067_200_000L // 2024-01-01 00:00:00 UTC
      val r1 =
        StreakPetEngine.processLauncherSessionResult(
          context = context,
          repository = repository,
          prefs = prefs,
          sessionId = "d1_s1",
          gamePackageName = "com.pubg",
          gameName = "PUBG",
          launchedViaDrx = true,
          startedAtMs = day1Start,
          endedAtMs = day1Start + 1_800_000L,
          activePlayMs = 1_800_000L,
          nowMs = day1Start + 1_800_000L,
        )
      assertTrue(r1.applied)
      assertEquals(1, r1.newDailyStreak)
      assertTrue(r1.newlyUnlockedItemIds.contains("outfit_gaming_pro"))

      // Same calendar Day 1 second session: daily streak must NOT increment twice
      val r1Second =
        StreakPetEngine.processLauncherSessionResult(
          context = context,
          repository = repository,
          prefs = prefs,
          sessionId = "d1_s2",
          gamePackageName = "com.pubg",
          gameName = "PUBG",
          launchedViaDrx = true,
          startedAtMs = day1Start + 7_200_000L,
          endedAtMs = day1Start + 7_800_000L,
          activePlayMs = 600_000L,
          nowMs = day1Start + 7_800_000L,
        )
      assertTrue(r1Second.applied)
      assertFalse(r1Second.dailyStreakUpdated)
      assertEquals(1, r1Second.newDailyStreak)

      // Consecutive Days 2..7
      var finalRes = r1Second
      for (dayOffset in 1..6) {
        val ts = day1Start + dayOffset * 86_400_000L + 3_600_000L
        finalRes =
          StreakPetEngine.processLauncherSessionResult(
            context = context,
            repository = repository,
            prefs = prefs,
            sessionId = "d_${dayOffset + 1}",
            gamePackageName = "com.pubg",
            gameName = "PUBG",
            launchedViaDrx = true,
            startedAtMs = ts,
            endedAtMs = ts + 3_600_000L,
            activePlayMs = 3_600_000L,
            nowMs = ts + 3_600_000L,
          )
      }
      assertEquals(7, finalRes.newDailyStreak)

      // Missing more than 1 full day triggers auto-sleep & resets currentDailyStreak to 0
      val day10 = day1Start + 9L * 86_400_000L + 10_000L
      val rolled = StreakPetEngine.ensureSeeded(repository, nowMs = day10)
      assertEquals(0, rolled.currentDailyStreak)
      assertEquals(7, rolled.longestDailyStreak)
      assertTrue(StreakPetEngine.isAutoSleepDue(rolled, day10))
      val sleepSnap =
        StreakPetEngine.buildStateSnapshot(
          profile = rolled,
          wardrobe = repository.getStreakPetWardrobeSnapshot(),
          loadouts = repository.getStreakPetLoadoutsSnapshot(),
          nowMs = day10,
        )
      assertEquals(PetLivingBehaviorState.SLEEPING, sleepSnap.behaviorState)
      assertEquals(PetStatusIndicator.SLEEPING, sleepSnap.statusIndicator)

      // Returning via DRXGameBooster wakes up the sleeping pet
      val wakeRes =
        StreakPetEngine.processLauncherSessionResult(
          context = context,
          repository = repository,
          prefs = prefs,
          sessionId = "wake_session",
          gamePackageName = "com.pubg",
          gameName = "PUBG",
          launchedViaDrx = true,
          startedAtMs = day10 + 1_000L,
          endedAtMs = day10 + 601_000L,
          activePlayMs = 600_000L,
          nowMs = day10 + 601_000L,
        )
      assertTrue(wakeRes.applied)
      val afterWakeProfile = repository.getStreakPetProfileSnapshot()!!
      assertEquals(PetLivingBehaviorState.WAKE_UP.id, afterWakeProfile.lastBehaviorState)
      assertFalse(StreakPetEngine.isAutoSleepDue(afterWakeProfile, day10 + 602_000L))
    }

  @Test
  fun `level 50 unlocks custom character renaming and rejects rename below level 50`() =
    runBlocking {
      val lowLevel = StreakPetEngine.ensureSeeded(repository)
      assertEquals(1, lowLevel.level)
      assertFalse(StreakPetEngine.renameCharacter(repository, StreakPetCharacterId.KAELEN, "Shadow"))

      repository.upsertStreakPetProfile(lowLevel.copy(level = 50, totalXp = 95_000))
      assertTrue(StreakPetEngine.renameCharacter(repository, StreakPetCharacterId.KAELEN, "Derrex Prime"))
      val updated = repository.getStreakPetProfileSnapshot()!!
      val snap =
        StreakPetEngine.buildStateSnapshot(
          profile = updated,
          wardrobe = emptyList(),
          loadouts = emptyList(),
        )
      assertTrue(snap.canRenameCharacters)
      assertEquals("Derrex Prime", snap.resolvedCharacterName(StreakPetCharacterId.KAELEN))
      assertEquals("Nanay", snap.resolvedCharacterName(StreakPetCharacterId.VESPERA))
    }

  @Test
  fun `wardrobe items lock correctly, preview apply reset works, and 3 characters maintain independent loadouts`() =
    runBlocking {
      StreakPetEngine.ensureSeeded(repository)
      val initialWardrobe = repository.getStreakPetWardrobeSnapshot().associateBy { it.itemId }
      assertTrue(initialWardrobe["outfit_beginner"]?.unlocked == true)
      assertFalse(initialWardrobe["outfit_gaming_pro"]?.unlocked == true)
      assertFalse(initialWardrobe["outfit_drx_elite"]?.unlocked == true)

      val vm = DrxStreakPetViewModel(context as Application)
      waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.snapshot.unlockedItemIds.contains("outfit_beginner") }

      // Locked item rejected in both direct equip and staging preview
      vm.stageWardrobeItem("outfit_drx_elite")
      assertTrue(vm.uiState.value.isStatusError)
      assertEquals(null, vm.uiState.value.draftLoadout)

      // Unlock an additional outfit and verify staging preview does not overwrite active loadout until Apply is pressed
      DrxRepository(DrxDatabase.getInstance(context)).upsertStreakPetWardrobeItem(
        com.example.data.db.StreakPetWardrobeEntity(
          itemId = "outfit_casual_weekend",
          unlocked = true,
          unlockedAtMs = System.currentTimeMillis(),
          unlockSource = "TEST",
        )
      )
      waitUntil { vm.uiState.value.snapshot.unlockedItemIds.contains("outfit_casual_weekend") }
      vm.stageWardrobeItem("outfit_casual_weekend")
      assertEquals("outfit_casual_weekend", vm.uiState.value.draftLoadout?.outfitId)
      assertEquals("outfit_beginner", vm.uiState.value.snapshot.activeLoadout.outfitId)

      vm.applyDraftLoadout()
      waitUntil { vm.uiState.value.snapshot.activeLoadout.outfitId == "outfit_casual_weekend" }

      // Reset Outfit restores default starter loadout
      vm.resetActiveOutfitToDefault()
      waitUntil { vm.uiState.value.snapshot.activeLoadout.outfitId == "outfit_beginner" }

      // Nanay (VESPERA) unequip stays independent from Derrex (KAELEN)
      vm.selectCharacter(StreakPetCharacterId.VESPERA)
      waitUntil { vm.uiState.value.snapshot.activeCharacter == StreakPetCharacterId.VESPERA }
      vm.unequipWardrobeCategory(WardrobeCategory.OUTFIT)
      waitUntil { vm.uiState.value.snapshot.activeLoadout.outfitId == null }

      vm.selectCharacter(StreakPetCharacterId.KAELEN)
      waitUntil { vm.uiState.value.snapshot.activeCharacter == StreakPetCharacterId.KAELEN }
      assertEquals("outfit_beginner", vm.uiState.value.snapshot.activeLoadout.outfitId)
    }

  @Test
  fun `floating streak pet lifecycle hides in games, other apps, and screen off, and persists alpha`() =
    runBlocking {
      val base =
        StreakPetOverlayState(
          isPetEnabled = true,
          hasOverlayPermission = true,
          isHostAppForeground = true,
        )
      assertEquals(StreakPetOverlayVisibilityState.VISIBLE, StreakPetOverlayLifecycleEngine.evaluate(base))

      val inGame =
        StreakPetLifecycleCoordinator.onDrxGameLaunched(context, "com.mobile.legends")
          .let {
            StreakPetLifecycleCoordinator.updatePreferences(context, petEnabled = true, hasOverlayPermission = true)
          }
      assertEquals(StreakPetOverlayVisibilityState.HIDDEN_IN_GAME, inGame.visibilityState)
      assertFalse(SmartFloatingSessionManager.current().hasLiveSession)

      val returned =
        StreakPetLifecycleCoordinator.onHostAppResumed(
          context = context,
          petEnabled = true,
          hasOverlayPermission = true,
          endGameSessionIfAny = true,
        )
      assertEquals(StreakPetOverlayVisibilityState.VISIBLE, returned.visibilityState)

      val otherApp = StreakPetLifecycleCoordinator.onForegroundAppChanged(context, "com.whatsapp", isGame = false)
      assertEquals(StreakPetOverlayVisibilityState.HIDDEN_OTHER_APP, otherApp.visibilityState)

      StreakPetLifecycleCoordinator.onHostAppResumed(context, petEnabled = true, hasOverlayPermission = true)
      val screenOff = StreakPetLifecycleCoordinator.onScreenStateChanged(context, screenOn = false)
      assertEquals(StreakPetOverlayVisibilityState.HIDDEN_SCREEN_OFF, screenOff.visibilityState)
      val screenOn = StreakPetLifecycleCoordinator.onScreenStateChanged(context, screenOn = true)
      assertEquals(StreakPetOverlayVisibilityState.VISIBLE, screenOn.visibilityState)

      prefs.setStreakPetAlpha(0.55f)
      prefs.setStreakPetPosition(120, 340)
      val p = prefs.prefsFlow.first()
      assertEquals(0.55f, p.streakPetAlpha, 0.01f)
      assertEquals(120, p.streakPetPosX)
      assertEquals(340, p.streakPetPosY)

      val destroyed = StreakPetLifecycleCoordinator.onHostAppDestroyed(context)
      assertEquals(StreakPetOverlayVisibilityState.STOPPED, destroyed.visibilityState)
    }

  @Test
  fun `backup and restore codec preserves profile, unlocks, loadouts, and session ledger`() =
    runBlocking {
      val now = 1_704_153_600_000L
      StreakPetEngine.processLauncherSessionResult(
        context = context,
        repository = repository,
        prefs = prefs,
        sessionId = "backup_sess_1",
        gamePackageName = "com.mobile.legends",
        gameName = "Mobile Legends",
        launchedViaDrx = true,
        startedAtMs = now - 1_800_000L,
        endedAtMs = now,
        activePlayMs = 1_800_000L,
        nowMs = now,
      )
      val exported = StreakPetBackupCodec.exportJson(repository)
      assertTrue(exported.contains("backup_sess_1"))
      assertTrue(exported.contains("outfit_gaming_pro"))

      db.clearAllTables()
      val importRes = StreakPetBackupCodec.importJson(repository, exported, nowMs = now + 5_000L)
      assertTrue(importRes.isSuccess)
      val restoredProfile = repository.getStreakPetProfileSnapshot()!!
      assertEquals(1, restoredProfile.currentDailyStreak)
      assertTrue(restoredProfile.totalXp > 0)
      val restoredWardrobe = repository.getStreakPetWardrobeSnapshot().associateBy { it.itemId }
      assertTrue(restoredWardrobe["outfit_gaming_pro"]?.unlocked == true)
      assertTrue(repository.getStreakPetSessionLedgerSnapshot().any { it.sessionId == "backup_sess_1" })
    }

  @Test
  fun `streak pet screen displays all 9 sections, dedicated wardrobe, and switches characters Derrex Nanay DerreXSA`() {
    val vm = DrxStreakPetViewModel(context as Application)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          StreakPetScreen(viewModel = vm, onNavigateGames = {}, onBack = {})
        }
      }
    }

    composeTestRule.waitUntil(timeoutMillis = 3_000L) {
      composeTestRule.onAllNodesWithTag("streak_pet_section_overview").fetchSemanticsNodes().isNotEmpty()
    }

    val expectedSectionTags =
      mapOf(
        PetSectionTab.OVERVIEW to "streak_pet_section_overview",
        PetSectionTab.CHARACTERS to "streak_pet_section_characters",
        PetSectionTab.WARDROBE to "streak_pet_section_wardrobe",
        PetSectionTab.XP_LEVEL to "streak_pet_section_xp_level",
        PetSectionTab.DAILY_STREAK to "streak_pet_section_daily_streak",
        PetSectionTab.WEEKLY_MISSIONS to "streak_pet_section_weekly_missions",
        PetSectionTab.ACHIEVEMENTS to "streak_pet_section_achievements",
        PetSectionTab.COLLECTION to "streak_pet_section_collection",
        PetSectionTab.SETTINGS to "streak_pet_section_settings",
      )

    expectedSectionTags.forEach { (tab, sectionTag) ->
      if (composeTestRule.onAllNodesWithTag("streak_pet_screen_list").fetchSemanticsNodes().isNotEmpty()) {
        composeTestRule.onNodeWithTag("streak_pet_screen_list")
          .performScrollToNode(hasTestTag("streak_pet_section_tabs"))
      }
      composeTestRule.onNodeWithTag("streak_pet_section_tabs")
        .performScrollToNode(hasTestTag("streak_pet_tab_${tab.id}"))
      composeTestRule.onNodeWithTag("streak_pet_tab_${tab.id}").performClick()
      composeTestRule.waitUntil(timeoutMillis = 3_000L) {
        composeTestRule.onAllNodesWithTag(sectionTag).fetchSemanticsNodes().isNotEmpty()
      }
      if (tab != PetSectionTab.WARDROBE) {
        composeTestRule.onNodeWithTag("streak_pet_screen_list")
          .performScrollToNode(hasTestTag(sectionTag))
      } else {
        composeTestRule.onNodeWithTag("wardrobe_item_grid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("wardrobe_category_chips").assertIsDisplayed()
      }
      composeTestRule.onNodeWithTag(sectionTag).assertIsDisplayed()
    }

    // Switch character to DerreXSA (AETHERON) from Characters tab
    composeTestRule.onNodeWithTag("streak_pet_screen_list")
      .performScrollToNode(hasTestTag("streak_pet_section_tabs"))
    composeTestRule.onNodeWithTag("streak_pet_section_tabs")
      .performScrollToNode(hasTestTag("streak_pet_tab_${PetSectionTab.CHARACTERS.id}"))
    composeTestRule.onNodeWithTag("streak_pet_tab_${PetSectionTab.CHARACTERS.id}").performClick()
    composeTestRule.onNodeWithTag("streak_pet_screen_list")
      .performScrollToNode(hasTestTag("select_char_btn_aetheron"))
    composeTestRule.waitUntil(timeoutMillis = 3_000L) {
      composeTestRule.onAllNodesWithTag("select_char_btn_aetheron").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("select_char_btn_aetheron").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      Thread.sleep(25)
      vm.uiState.value.snapshot.activeCharacter == StreakPetCharacterId.AETHERON
    }
    assertEquals(StreakPetCharacterId.AETHERON, vm.uiState.value.snapshot.activeCharacter)
    assertTrue(StreakPetCatalog.wardrobeItems.size >= 100)
  }

  @Test
  fun `all 3 characters reflect Derrex Nanay DerreXSA identities and overlay renders cleanly`() {
    assertEquals("Derrex", StreakPetCharacterId.KAELEN.displayName)
    assertEquals("Nanay", StreakPetCharacterId.VESPERA.displayName)
    assertEquals("DerreXSA", StreakPetCharacterId.AETHERON.displayName)

    val overlayView = StreakPetOverlayView(context)
    val measureSpec = View.MeasureSpec.makeMeasureSpec(180, View.MeasureSpec.EXACTLY)
    overlayView.measure(measureSpec, measureSpec)
    overlayView.layout(0, 0, 180, 180)
    val canvasBitmap = Bitmap.createBitmap(180, 180, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(canvasBitmap)

    StreakPetCharacterId.entries.forEach { charId ->
      val seenDrawables = mutableSetOf<Int>()
      PetAnimationState.entries.forEach { anim ->
        val drawableId = StreakPetVisualSpec.spriteDrawableFor(charId, anim)
        assertTrue(drawableId != 0)
        seenDrawables.add(drawableId)

        val spec =
          StreakPetVisualSpec.resolve(
            character = charId,
            loadout = CharacterEquippedLoadout(characterId = charId, outfitId = "outfit_beginner"),
            animationState = anim,
          )
        assertEquals(drawableId, spec.spriteResId)
        overlayView.updateVisualState(spec = spec, animationsEnabled = true, lowEndThrottle = false)
        overlayView.draw(canvas)
        overlayView.updateVisualState(spec = spec, animationsEnabled = true, lowEndThrottle = true)
        overlayView.draw(canvas)
      }
      assertTrue(seenDrawables.size >= 6)
    }
    canvasBitmap.recycle()
  }

  @Test
  fun `all 10 wardrobe categories modify visual spec deterministically and speech bubbles match living states`() {
    val base = StreakPetVisualSpec.resolve(StreakPetCharacterId.KAELEN, CharacterEquippedLoadout(StreakPetCharacterId.KAELEN))
    val fullLoadout =
      CharacterEquippedLoadout(
        characterId = StreakPetCharacterId.KAELEN,
        outfitId = "outfit_gaming_pro",
        shirtId = "shirt_pulse_hoodie",
        pantsSkirtId = "pants_cyber_cargo",
        shoesId = "shoes_hover_boots",
        hairId = "hair_neon_fade",
        hatId = "hat_drx_visor",
        glassesId = "glasses_neon_visor",
        accessoryId = "acc_cyber_wings",
        visualEffectId = "vfx_electric_sparks",
        backgroundAuraId = "aura_cyber_grid",
      )
    val fullSpec = StreakPetVisualSpec.resolve(StreakPetCharacterId.KAELEN, fullLoadout)
    assertEquals(10, fullLoadout.equippedCount())
    assertNotEquals(base.outfitStyle, fullSpec.outfitStyle)
    assertNotEquals(base.shirtStyle, fullSpec.shirtStyle)
    assertNotEquals(base.pantsStyle, fullSpec.pantsStyle)
    assertNotEquals(base.shoesStyle, fullSpec.shoesStyle)
    assertNotEquals(base.hairStyle, fullSpec.hairStyle)
    assertNotEquals(base.hatStyle, fullSpec.hatStyle)
    assertNotEquals(base.glassesStyle, fullSpec.glassesStyle)
    assertNotEquals(base.accessoryStyle, fullSpec.accessoryStyle)
    assertNotEquals(base.visualEffectStyle, fullSpec.visualEffectStyle)
    assertNotEquals(base.backgroundAuraStyle, fullSpec.backgroundAuraStyle)

    assertTrue(
      StreakPetEngine.resolveSpeechBubble(
        behaviorState = PetLivingBehaviorState.SLEEPING,
        isIndo = true,
      ).contains("Zzz")
    )
    assertEquals(
      "Kita mendapatkan XP!",
      StreakPetEngine.resolveSpeechBubble(
        reward = StreakPetRewardResult(sessionId = "s1", applied = true, totalXpGained = 30),
        isIndo = true,
      ),
    )
    assertEquals(
      "Outfit baru berhasil dibuka!",
      StreakPetEngine.resolveSpeechBubble(
        reward = StreakPetRewardResult(sessionId = "s2", applied = true, newlyUnlockedItemIds = listOf("outfit_gaming_pro")),
        isIndo = true,
      ),
    )
    assertEquals(
      "Selamat, level kita naik!",
      StreakPetEngine.resolveSpeechBubble(
        reward = StreakPetRewardResult(sessionId = "s3", applied = true, leveledUp = true, newLevel = 2),
        isIndo = true,
      ),
    )
  }

  @Test
  fun `all 3 characters articulate arms forearms legs knees head and blink across animation states`() {
    StreakPetCharacterId.entries.forEach { charId ->
      PetAnimationState.entries.forEach { anim ->
        val p0 = com.example.system.StreakPetRigPose.evaluate(charId, anim, PetLivingBehaviorState.IDLE, 0.12f)
        val p1 = com.example.system.StreakPetRigPose.evaluate(charId, anim, PetLivingBehaviorState.IDLE, 0.42f)
        val p2 = com.example.system.StreakPetRigPose.evaluate(charId, anim, PetLivingBehaviorState.IDLE, 0.72f)
        val armMoved =
          kotlin.math.abs(p0.leftUpperArmDeg - p1.leftUpperArmDeg) > 0.5f ||
            kotlin.math.abs(p1.rightUpperArmDeg - p2.rightUpperArmDeg) > 0.5f ||
            kotlin.math.abs(p0.leftForearmDeg - p1.leftForearmDeg) > 0.5f
        val legMoved =
          kotlin.math.abs(p0.leftThighDeg - p1.leftThighDeg) > 0.5f ||
            kotlin.math.abs(p0.leftShinDeg - p2.leftShinDeg) > 0.5f ||
            kotlin.math.abs(p1.rightThighDeg - p2.rightThighDeg) > 0.5f
        val headOrBodyMoved =
          kotlin.math.abs(p0.headTiltDeg - p1.headTiltDeg) > 0.2f ||
            kotlin.math.abs(p0.pelvisOffsetY - p1.pelvisOffsetY) > 0.002f ||
            kotlin.math.abs(p0.torsoScaleY - p1.torsoScaleY) > 0.003f

        assertTrue("$charId $anim must articulate arms/forearms", armMoved)
        if (anim != PetAnimationState.SLEEP) {
          assertTrue("$charId $anim must articulate legs/knees", legMoved)
        } else {
          assertTrue("$charId SLEEP must show pillow and Zzz", p0.showPillow && p0.showZzz)
        }
        assertTrue("$charId $anim must animate torso/head motion", headOrBodyMoved)
      }

      // Verify idle eye blink triggers smoothly
      val blinkPeak = com.example.system.StreakPetRigPose.evaluate(charId, PetAnimationState.IDLE, PetLivingBehaviorState.IDLE, 0.87f)
      assertTrue("$charId should blink naturally in IDLE", blinkPeak.eyeBlink > 0.7f)
    }

    // Verify Nanay SPECIAL holds phone, Derrex SPECIAL flares magma flames, DerreXSA SPECIAL roars with flames
    val boySpec = com.example.system.StreakPetRigPose.evaluate(StreakPetCharacterId.KAELEN, PetAnimationState.SPECIAL, phase = 0.3f)
    val girlSpec = com.example.system.StreakPetRigPose.evaluate(StreakPetCharacterId.VESPERA, PetAnimationState.SPECIAL, phase = 0.3f)
    val tribalSpec = com.example.system.StreakPetRigPose.evaluate(StreakPetCharacterId.AETHERON, PetAnimationState.SPECIAL, phase = 0.3f)
    assertTrue(boySpec.showFlames)
    assertTrue(girlSpec.showPhone && girlSpec.showHearts)
    assertTrue(tribalSpec.showFlames)
  }
}
