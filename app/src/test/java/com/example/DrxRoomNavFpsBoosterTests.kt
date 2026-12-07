package com.example

import android.app.Application
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.example.data.model.GameCategory
import com.example.data.model.GamingProfile
import com.example.data.model.InstalledAppItem
import com.example.i18n.EnglishStrings
import com.example.i18n.LocalStrings
import com.example.system.AutoFpsBoostTier
import com.example.system.AutoFpsBoosterCoordinator
import com.example.system.SystemTweaksManager
import com.example.ui.screens.ToolRoutes
import com.example.ui.theme.DrxCustomNavigationBar
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.theme.DrxNavItemUi
import com.example.ui.viewmodel.DrxMainViewModel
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
class DrxRoomNavFpsBoosterTests {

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
    val context = ApplicationProvider.getApplicationContext<Context>()
    AutoFpsBoosterCoordinator.deactivateAndRestore(
      context = context,
      systemTweaks = SystemTweaksManager(context),
      activity = null,
      globalEnabled = true,
    )
  }

  @Test
  fun `room migration 9 to 10 preserves games and adds custom performance profile columns`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_9_10_test.db"
    context.deleteDatabase(dbName)

    val factory = FrameworkSQLiteOpenHelperFactory()
    val helper =
      factory.create(
        SupportSQLiteOpenHelper.Configuration.builder(context)
          .name(dbName)
          .callback(
            object : SupportSQLiteOpenHelper.Callback(9) {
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
                    `addedAt` INTEGER NOT NULL,
                    `isInstalled` INTEGER NOT NULL DEFAULT 1,
                    `isArchived` INTEGER NOT NULL DEFAULT 0,
                    `uninstalledAtMs` INTEGER NOT NULL DEFAULT 0,
                    `firstDetectedAtMs` INTEGER NOT NULL DEFAULT 0,
                    `lastKnownVersionName` TEXT NOT NULL DEFAULT '',
                    `lastKnownVersionCode` INTEGER NOT NULL DEFAULT 0,
                    `previousNotes` TEXT NOT NULL DEFAULT ''
                  )
                  """.trimIndent()
                )
                db.execSQL(
                  "INSERT INTO `games` VALUES ('com.mobile.legends', 'Mobile Legends', 'moba', 1, 'performance', 1000, 5, 1200000, 500, 1, 0, 0, 500, '1.9.0', 190, 'Ranked build')"
                )
              }

              override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }
          )
          .build()
      )

    val rawDb = helper.writableDatabase
    DrxDatabase.MIGRATION_9_10.migrate(rawDb)

    rawDb.query(
      "SELECT targetFpsOverride, autoFpsBoostEnabled, customBoostTier, customBrightnessPercent, customDndEnabled, customImmersiveMode, customPreferHighRefresh FROM games WHERE packageName='com.mobile.legends'"
    ).use { cursor ->
      assertTrue(cursor.moveToFirst())
      assertEquals(0, cursor.getInt(0))
      assertEquals(1, cursor.getInt(1))
      assertEquals("balanced", cursor.getString(2))
      assertEquals(-1, cursor.getInt(3))
      assertEquals(0, cursor.getInt(4))
      assertEquals(1, cursor.getInt(5))
      assertEquals(1, cursor.getInt(6))
    }

    rawDb.close()
    helper.close()
    context.deleteDatabase(dbName)
  }

  @Test
  fun `repository persists custom per game performance profile and manual add remove`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, DrxDatabase::class.java).allowMainThreadQueries().build()
    try {
      val repo = DrxRepository(db)
      val pkg = "com.example.fpsarena"
      repo.upsertGame(
        GameEntity(
          packageName = pkg,
          appName = "FPS Arena",
          category = GameCategory.FPS.id,
        )
      )

      repo.updateGameCustomPerformanceProfile(
        packageName = pkg,
        profileName = GamingProfile.PERFORMANCE.id,
        targetFpsOverride = 120,
        autoFpsBoostEnabled = true,
        customBoostTier = AutoFpsBoostTier.COMPETITIVE.id,
        customBrightnessPercent = 90,
        customDndEnabled = true,
        customImmersiveMode = true,
        customPreferHighRefresh = true,
      )

      val saved = repo.installedGames.first().first { it.packageName == pkg }
      assertEquals(GamingProfile.PERFORMANCE.id, saved.profileName)
      assertEquals(120, saved.targetFpsOverride)
      assertTrue(saved.autoFpsBoostEnabled)
      assertEquals(AutoFpsBoostTier.COMPETITIVE.id, saved.customBoostTier)
      assertEquals(90, saved.customBrightnessPercent)
      assertTrue(saved.customDndEnabled)
      assertTrue(saved.customPreferHighRefresh)

      repo.deleteGame(pkg)
      assertTrue(repo.installedGames.first().none { it.packageName == pkg })
    } finally {
      db.close()
    }
  }

  @Test
  fun `package manager scan returns valid list and manual add or remove works on ViewModel`() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val tweaks = SystemTweaksManager(app)
    val scanned = tweaks.scanInstalledLauncherApps()
    assertTrue(scanned.all { it.packageName != app.packageName })

    val vm =
      ViewModelProvider(
        viewModelStore,
        ViewModelProvider.AndroidViewModelFactory.getInstance(app),
      )[DrxMainViewModel::class.java]

    val syntheticApp = InstalledAppItem("com.manual.testgame", "Manual Test Game", isLikelyGame = true, suggestedCategory = GameCategory.FPS)
    vm.addGameManually(syntheticApp, GameCategory.FPS)
    kotlinx.coroutines.delay(250)
    val added = vm.repository.getAllGamesSnapshot().find { it.packageName == "com.manual.testgame" }
    assertEquals("Manual Test Game", added?.appName)

    vm.removeGame("com.manual.testgame")
    kotlinx.coroutines.delay(250)
    val afterRemove = vm.repository.getAllGamesSnapshot().find { it.packageName == "com.manual.testgame" }
    assertEquals(null, afterRemove)
  }

  @Test
  fun `material 3 navigation bar shows Home Games Tools Voice Studio Settings and switches routes`() {
    var selectedRoute by mutableStateOf(MainRoutes.HOME)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          DrxCustomNavigationBar(
            items = listOf(
              DrxNavItemUi(MainRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, selectedRoute == MainRoutes.HOME) { selectedRoute = MainRoutes.HOME },
              DrxNavItemUi(MainRoutes.GAMES, "Games", Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports, selectedRoute == MainRoutes.GAMES) { selectedRoute = MainRoutes.GAMES },
              DrxNavItemUi(MainRoutes.TOOLS, "Tools", Icons.Filled.Build, Icons.Outlined.Build, selectedRoute == MainRoutes.TOOLS) { selectedRoute = MainRoutes.TOOLS },
              DrxNavItemUi(ToolRoutes.VOICE, "Voice Studio", Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq, selectedRoute == ToolRoutes.VOICE) { selectedRoute = ToolRoutes.VOICE },
              DrxNavItemUi(MainRoutes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, selectedRoute == MainRoutes.SETTINGS) { selectedRoute = MainRoutes.SETTINGS },
            )
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Home").assertIsDisplayed()
    composeTestRule.onNodeWithText("Games").assertIsDisplayed()
    composeTestRule.onNodeWithText("Tools").assertIsDisplayed()
    composeTestRule.onNodeWithText("Voice Studio").assertIsDisplayed()
    composeTestRule.onNodeWithText("Settings").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_${ToolRoutes.VOICE}").performClick()
    assertEquals(ToolRoutes.VOICE, selectedRoute)
    composeTestRule.onNodeWithTag("nav_${MainRoutes.SETTINGS}").performClick()
    assertEquals(MainRoutes.SETTINGS, selectedRoute)
  }

  @Test
  fun `auto fps booster activates automatically respects thermal guard and restores on exit`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tweaks = SystemTweaksManager(context)
    val game =
      GameEntity(
        packageName = "com.mobile.legends",
        appName = "Mobile Legends",
        category = "moba",
        targetFpsOverride = 120,
        autoFpsBoostEnabled = true,
        customBoostTier = AutoFpsBoostTier.COMPETITIVE.id,
      )

    val activeState =
      AutoFpsBoosterCoordinator.activateForGame(
        context = context,
        game = game,
        fallbackPackage = game.packageName,
        fallbackName = game.appName,
        activationSource = "DRX_LAUNCH",
        systemTweaks = tweaks,
        activity = null,
        displayHz = 120f,
        uiFps = 118f,
        thermalStatusCode = 0,
        batteryTempC = 34.5f,
        globalEnabled = true,
        isIndonesian = false,
      )

    assertTrue(activeState.isActive)
    assertTrue(activeState.antiCheatSafeVerified)
    assertEquals(120, activeState.effectiveTargetFps)
    assertFalse(activeState.thermalGuardDownshifted)
    assertTrue(activeState.activeActions.isNotEmpty())

    // Simulate thermal spike -> should safely downshift target FPS to 60 FPS
    AutoFpsBoosterCoordinator.updateLiveMetrics(
      context = context,
      uiFps = 59f,
      displayHz = 120f,
      batteryTempC = 43.2f,
      thermalStatusCode = 3,
      isIndonesian = false,
    )
    val hotState = AutoFpsBoosterCoordinator.state.value
    assertTrue(hotState.thermalGuardDownshifted)
    assertEquals(60, hotState.effectiveTargetFps)

    // Exit game -> clean deactivation and restore
    val restored = AutoFpsBoosterCoordinator.deactivateAndRestore(context, tweaks, null, true)
    assertFalse(restored.isActive)
    assertFalse(restored.snapshotCaptured)
    assertTrue(restored.lastRestoredAtMs > 0L)
  }
}
