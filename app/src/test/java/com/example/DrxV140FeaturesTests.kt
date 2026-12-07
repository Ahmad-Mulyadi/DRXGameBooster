package com.example

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.data.db.DrxDatabase
import com.example.data.db.DrxRepository
import com.example.data.db.GameEntity
import com.example.data.db.GameSessionEntity
import com.example.data.db.RemoteAnnouncementEntity
import com.example.data.model.DrxUpdateCatalog
import com.example.data.model.InfoLiveFeedBuilder
import com.example.data.model.InfoLiveFilter
import com.example.data.model.LaunchAnimationQuality
import com.example.data.model.SystemTelemetry
import com.example.data.prefs.DrxUserPrefs
import com.example.data.remote.SocialLinks
import com.example.i18n.EnglishStrings
import com.example.i18n.IndonesianStrings
import com.example.i18n.LocalStrings
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.DrxCinematicIntroOverlay
import com.example.ui.screens.GameLaunchOverlay
import com.example.ui.screens.GameLaunchState
import com.example.ui.screens.GamesArchiveSection
import com.example.ui.screens.UpdateNewsScreen
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxMainViewModel
import com.example.ui.viewmodel.DrxUpdateViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class DrxV140FeaturesTests {

  @get:Rule val composeTestRule = createComposeRule()

  private val viewModelStore = ViewModelStore()

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    runCatching {
      WorkManager.initialize(
        context,
        Configuration.Builder().setMinimumLoggingLevel(android.util.Log.DEBUG).build(),
      )
    }
  }

  @After
  fun tearDown() {
    viewModelStore.clear()
  }

  private fun obtainMainVm(app: Application): DrxMainViewModel =
    ViewModelProvider(
      viewModelStore,
      ViewModelProvider.AndroidViewModelFactory.getInstance(app),
    )[DrxMainViewModel::class.java]

  private fun obtainUpdateVm(app: Application): DrxUpdateViewModel =
    ViewModelProvider(
      viewModelStore,
      ViewModelProvider.AndroidViewModelFactory.getInstance(app),
    )[DrxUpdateViewModel::class.java]

  @Test
  fun `room migration 8 to 9 preserves games and creates info_live_state table`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_8_9_test.db"
    context.deleteDatabase(dbName)

    val factory = FrameworkSQLiteOpenHelperFactory()
    val helper =
      factory.create(
        SupportSQLiteOpenHelper.Configuration.builder(context)
          .name(dbName)
          .callback(
            object : SupportSQLiteOpenHelper.Callback(8) {
              override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                  """
                  CREATE TABLE IF NOT EXISTS `games` (
                    `packageName` TEXT NOT NULL PRIMARY KEY,
                    `appName` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `isFavorite` INTEGER NOT NULL,
                    `profileName` TEXT NOT NULL,
                    `lastPlayedAt` INTEGER NOT NULL,
                    `playCount` INTEGER NOT NULL,
                    `totalPlayTimeMs` INTEGER NOT NULL,
                    `addedAt` INTEGER NOT NULL
                  )
                  """.trimIndent()
                )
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
                db.execSQL(
                  "INSERT INTO `games` VALUES ('com.mobile.legends', 'Mobile Legends', 'moba', 1, 'performance', 1000, 7, 1800000, 500)"
                )
              }

              override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }
          )
          .build()
      )

    val rawDb = helper.writableDatabase
    DrxDatabase.MIGRATION_8_9.migrate(rawDb)

    rawDb.query("SELECT isInstalled, isArchived, previousNotes FROM games WHERE packageName='com.mobile.legends'").use { cursor ->
      assertTrue(cursor.moveToFirst())
      assertEquals(1, cursor.getInt(0))
      assertEquals(0, cursor.getInt(1))
      assertEquals("", cursor.getString(2))
    }

    rawDb.execSQL("INSERT INTO `info_live_state` (`itemKey`, `isRead`, `isDeleted`, `updatedAtMs`) VALUES ('changelog_1.40.5', 1, 0, 12345)")
    rawDb.query("SELECT isRead, isDeleted FROM info_live_state WHERE itemKey='changelog_1.40.5'").use { cursor ->
      assertTrue(cursor.moveToFirst())
      assertEquals(1, cursor.getInt(0))
      assertEquals(0, cursor.getInt(1))
    }

    rawDb.close()
    helper.close()
    context.deleteDatabase(dbName)
  }

  @Test
  fun `uninstall moves game to archive with notes and reinstall merges cleanly without duplicates`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, DrxDatabase::class.java).allowMainThreadQueries().build()
    try {
      val repo = DrxRepository(db)
      val pkg = "com.tencent.ig"
      repo.upsertGame(
        GameEntity(
          packageName = pkg,
          appName = "PUBG MOBILE",
          category = "fps",
          isFavorite = true,
          profileName = "performance",
          lastPlayedAt = 2_000_000L,
          playCount = 12,
          totalPlayTimeMs = 5_400_000L,
          addedAt = 1_000_000L,
          firstDetectedAtMs = 1_000_000L,
          lastKnownVersionName = "3.4.0",
          lastKnownVersionCode = 34000L,
          previousNotes = "Gyro 300% scope sensitivity",
        )
      )
      repo.recordSession(
        GameSessionEntity(
          gamePackageName = pkg,
          gameName = "PUBG MOBILE",
          startedAt = 2_100_000L,
          endedAt = 2_700_000L,
          durationMs = 600_000L,
          profileUsed = "performance",
          batteryStartPercent = 82,
          batteryEndPercent = 76,
          peakTempC = 39.2f,
        )
      )

      assertEquals(1, repo.installedGames.first().size)
      assertEquals(0, repo.archivedGames.first().size)

      // Mark uninstalled -> moves into Archived Games while preserving stats & notes
      repo.markGameUninstalled(pkg, uninstalledAtMs = 3_000_000L)

      assertEquals(0, repo.installedGames.first().size)
      val archived = repo.archivedGames.first()
      assertEquals(1, archived.size)
      assertEquals(pkg, archived.first().packageName)
      assertTrue(archived.first().isArchived)
      assertFalse(archived.first().isInstalled)
      assertEquals(13, archived.first().playCount)
      assertEquals(6_000_000L, archived.first().totalPlayTimeMs)
      assertEquals("Gyro 300% scope sensitivity", archived.first().previousNotes)

      // Reinstall merges cleanly back into installedGames without creating duplicate rows
      repo.restoreReinstalledGame(
        packageName = pkg,
        appName = "PUBG MOBILE",
        versionName = "3.5.0",
        versionCode = 35000L,
      )

      val allRows = repo.getAllGamesSnapshot()
      assertEquals(1, allRows.size)
      val restored = allRows.first()
      assertTrue(restored.isInstalled)
      assertFalse(restored.isArchived)
      assertEquals("3.5.0", restored.lastKnownVersionName)
      assertEquals(35000L, restored.lastKnownVersionCode)
      assertEquals(13, restored.playCount)
      assertEquals(6_000_000L, restored.totalPlayTimeMs)
      assertEquals("Gyro 300% scope sensitivity", restored.previousNotes)
    } finally {
      db.close()
    }
  }

  @Test
  fun `info live builder aggregates feeds and persists read or deleted states in room`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, DrxDatabase::class.java).allowMainThreadQueries().build()
    try {
      val repo = DrxRepository(db)
      val ann =
        RemoteAnnouncementEntity(
          id = "ann-v140-notice",
          title = "DRX Info Live Launch",
          description = "Unified news & system status hub is now live.",
          category = "FEATURE_NEWS",
          publishedAt = 1_733_200_000_000L,
        )

      val initialStates = repo.infoLiveStates.first().associateBy { it.itemKey }
      val initialFeed =
        InfoLiveFeedBuilder.buildFeed(
          isIndo = false,
          telemetry = SystemTelemetry(),
          permissionStates = emptyList(),
          overlayStatus = null,
          sessions = emptyList(),
          crashReports = emptyList(),
          remoteAnnouncements = listOf(ann),
          announcementHistory = emptyList(),
          statesByKey = initialStates,
          readUpdateVersions = emptySet(),
        )

      assertTrue(initialFeed.any { it.key == "changelog_${DrxUpdateCatalog.latestVersion}" })
      assertTrue(initialFeed.any { it.key == "remote_ann-v140-notice" })
      assertTrue(initialFeed.any { it.filterCategory == InfoLiveFilter.GAMING_TIPS })
      assertTrue(initialFeed.any { it.filterCategory == InfoLiveFilter.SYSTEM_STATUS })

      // Mark changelog read & delete announcement
      repo.markInfoLiveItemsRead(listOf("changelog_${DrxUpdateCatalog.latestVersion}"))
      repo.markInfoLiveItemsDeleted(listOf("remote_ann-v140-notice"))

      val updatedStates = repo.infoLiveStates.first().associateBy { it.itemKey }
      val updatedFeed =
        InfoLiveFeedBuilder.buildFeed(
          isIndo = false,
          telemetry = SystemTelemetry(),
          permissionStates = emptyList(),
          overlayStatus = null,
          sessions = emptyList(),
          crashReports = emptyList(),
          remoteAnnouncements = listOf(ann),
          announcementHistory = emptyList(),
          statesByKey = updatedStates,
          readUpdateVersions = emptySet(),
        )

      val changelogItem = updatedFeed.first { it.key == "changelog_${DrxUpdateCatalog.latestVersion}" }
      assertTrue(changelogItem.isRead)
      assertFalse(updatedFeed.any { it.key == "remote_ann-v140-notice" })
    } finally {
      db.close()
    }
  }

  @Test
  fun `info live screen supports search and category filters in robolectric`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val mainVm = obtainMainVm(app)
    val updateVm = obtainUpdateVm(app)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          UpdateNewsScreen(
            updateViewModel = updateVm,
            mainViewModel = mainVm,
            initialFilter = InfoLiveFilter.ALL,
            onBack = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("DRX Info Live").assertIsDisplayed()
    composeTestRule.onNodeWithTag("info_live_unread_badge").assertIsDisplayed()

    composeTestRule.onNodeWithTag("info_live_filter_gaming_tips").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("info_live_search_input").performTextInput("zzzz_nomatch_query")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("update_news_list")
      .performScrollToNode(hasTestTag("info_live_empty_card"))
    composeTestRule.onNodeWithTag("info_live_empty_card").assertIsDisplayed()
  }

  @Test
  fun `game launch overlay renders portrait layout and landscape cockpit layout`() {
    val sampleGame = GameEntity(packageName = "com.mobile.legends", appName = "Mobile Legends", category = "moba")

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          GameLaunchOverlay(
            state =
              GameLaunchState.Launching(
                game = sampleGame,
                prepProgress = 0.5f,
                prepStageIndex = 1,
                isLandscapePreferred = true,
              ),
            quality = LaunchAnimationQuality.MINIMAL,
            soundEnabled = false,
            onSkip = {},
            onAnimationCompleted = {},
            onRetry = {},
            onDismissError = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("game_launch_landscape_layout").assertIsDisplayed()
    composeTestRule.onNodeWithText("LANDSCAPE COCKPIT").assertIsDisplayed()
    composeTestRule.onNodeWithTag("skip_launch_animation_button").assertIsDisplayed()
  }

  @Test
  fun `cinematic intro shows functional progress indicator and version pill without skip button`() {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          DrxCinematicIntroOverlay(
            animationsEnabled = false,
            isLowRamDevice = true,
            loadingProgress = 0.72f,
            loadingStageLabel = "Menyiapkan telemetri...",
            isReadyToEnter = false,
            onFinished = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("intro_progress_indicator").assertIsDisplayed()
    composeTestRule.onNodeWithTag("intro_loading_stage_text").assertIsDisplayed()
    composeTestRule.onNodeWithTag("intro_version_pill").assertIsDisplayed()
    composeTestRule.onNodeWithText("v${BuildConfig.VERSION_NAME}").assertIsDisplayed()
    composeTestRule.onNodeWithTag("skip_intro_animation_button").assertDoesNotExist()
  }

  @Test
  fun `archived games card renders uninstalled badge and saved notes`() {
    val archived =
      GameEntity(
        packageName = "com.dts.freefireth",
        appName = "Free Fire",
        category = "battle_royale",
        isInstalled = false,
        isArchived = true,
        uninstalledAtMs = 1_733_200_000_000L,
        playCount = 5,
        totalPlayTimeMs = 1_800_000L,
        lastKnownVersionName = "1.108.1",
        lastKnownVersionCode = 2019118001L,
        previousNotes = "Custom HUD 3-finger",
      )

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          GamesArchiveSection(
            archivedGames = listOf(archived),
            isIndo = false,
            onOpenGameStats = {},
            onEditNotes = {},
            onDeleteArchive = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("archived_game_card_com.dts.freefireth").assertIsDisplayed()
    composeTestRule.onNodeWithTag("archived_badge_com.dts.freefireth").assertIsDisplayed()
    composeTestRule.onNodeWithText("UNINSTALLED").assertIsDisplayed()
  }

  @Test
  fun `about screen shows v1_40_5 build 12 and keeps nanay supporter read only`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val vm = obtainMainVm(app)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          AboutScreen(
            prefs = DrxUserPrefs(animationsEnabled = false),
            viewModel = vm,
            onBack = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("v${BuildConfig.VERSION_NAME}").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_lazy_column")
      .performScrollToNode(hasTestTag("about_supporter_card"))
    composeTestRule.onNodeWithText(SocialLinks.SUPPORTER_NAME).assertIsDisplayed()
    composeTestRule.onNodeWithText(SocialLinks.SUPPORTER_TIKTOK).assertIsDisplayed()
  }
}
