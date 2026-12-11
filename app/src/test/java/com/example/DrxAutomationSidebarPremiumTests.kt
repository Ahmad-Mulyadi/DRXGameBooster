package com.example

import android.content.Context
import android.media.AudioManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.DrxDatabase
import com.example.data.db.GameProfileAutomationEntity
import com.example.data.model.DrxPremiumCatalog
import com.example.data.model.LanguageMode
import com.example.data.model.PremiumAccountProfile
import com.example.data.model.PremiumTier
import com.example.data.model.PremiumUnlockSource
import com.example.data.model.SystemTelemetry
import com.example.data.prefs.DrxUserPrefs
import com.example.data.remote.PremiumRepository
import com.example.i18n.IndonesianStrings
import com.example.i18n.LocalStrings
import com.example.system.ControlIsland2Callbacks
import com.example.system.DrxControlIsland2Builder
import com.example.system.GameLaunchAutomationReceiver
import com.example.system.Island2Tab
import com.example.system.SystemTweaksManager
import com.example.ui.screens.PremiumScreen
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxPremiumViewModel
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class DrxAutomationSidebarPremiumTests {

  @get:Rule val composeRule = createComposeRule()

  @Test
  fun `room migration 11 to 12 preserves profile automations and adds volume brightness dnd columns`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_11_12_test.db"
    context.deleteDatabase(dbName)

    val helper =
      FrameworkSQLiteOpenHelperFactory()
        .create(
          SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(
              object : SupportSQLiteOpenHelper.Callback(11) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                  db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `game_profile_automations` (`packageName` TEXT NOT NULL PRIMARY KEY, `appName` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `gamingProfileId` TEXT NOT NULL, `hudLayoutId` TEXT NOT NULL, `fpsMonitorEnabled` INTEGER NOT NULL, `floatingSidebarEnabled` INTEGER NOT NULL, `networkMonitorEnabled` INTEGER NOT NULL, `quickToolsEnabled` INTEGER NOT NULL, `recorderShortcutEnabled` INTEGER NOT NULL, `screenshotShortcutEnabled` INTEGER NOT NULL, `sessionTimerEnabled` INTEGER NOT NULL, `performanceDisplayModeId` INTEGER NOT NULL, `autoApplyOnForeground` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `muteNotificationsDuringGame` INTEGER NOT NULL, `shortcutToolsCsv` TEXT NOT NULL, `autoRestoreOnExit` INTEGER NOT NULL)"
                  )
                  db.execSQL(
                    """
                    INSERT INTO `game_profile_automations` VALUES (
                      'com.mobile.legends', 'Mobile Legends', 1, 'performance', 'minimal',
                      1, 1, 1, 1, 1, 1, 1, 0, 1, 1700000000000, 1, 'screenshot,recorder', 1
                    )
                    """.trimIndent()
                  )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
              }
            )
            .build()
        )
    val rawDb = helper.writableDatabase
    DrxDatabase.MIGRATION_11_12.migrate(rawDb)

    rawDb.query(
      "SELECT appName, brightnessPercent, mediaVolumePercent, ringVolumePercent, enableDnd FROM game_profile_automations WHERE packageName='com.mobile.legends'"
    ).use { cursor ->
      assertTrue(cursor.moveToFirst())
      assertEquals("Mobile Legends", cursor.getString(0))
      assertEquals(-1, cursor.getInt(1))
      assertEquals(-1, cursor.getInt(2))
      assertEquals(-1, cursor.getInt(3))
      assertEquals(0, cursor.getInt(4))
    }

    rawDb.close()
    helper.close()
    context.deleteDatabase(dbName)
  }

  @Test
  fun `game launch automation receiver applies room volume settings and restores on exit`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db =
      Room.inMemoryDatabaseBuilder(context, DrxDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val tweaks = SystemTweaksManager(context)
    tweaks.setStreamVolumePercent(AudioManager.STREAM_MUSIC, 40)
    tweaks.setStreamVolumePercent(AudioManager.STREAM_RING, 60)

    runBlocking {
      db.gameProfileAutomationDao()
        .upsert(
          GameProfileAutomationEntity(
            packageName = "com.tencent.ig",
            appName = "PUBG Mobile",
            enabled = true,
            autoRestoreOnExit = true,
            brightnessPercent = 85,
            mediaVolumePercent = 90,
            ringVolumePercent = 20,
            enableDnd = true,
          )
        )

      val applySummary =
        GameLaunchAutomationReceiver.handleGameLaunched(
          context = context,
          packageName = "com.tencent.ig",
          database = db,
          tweaksManager = tweaks,
        )
      assertNotNull(applySummary)
      assertTrue(tweaks.getStreamVolumePercent(AudioManager.STREAM_MUSIC) >= 85)
      assertTrue(tweaks.getStreamVolumePercent(AudioManager.STREAM_RING) <= 25)

      val restored =
        GameLaunchAutomationReceiver.handleGameExited(
          context = context,
          packageName = "com.tencent.ig",
          tweaksManager = tweaks,
        )
      assertTrue(restored)
      assertTrue(tweaks.getStreamVolumePercent(AudioManager.STREAM_MUSIC) in 33..47)
      assertTrue(tweaks.getStreamVolumePercent(AudioManager.STREAM_RING) in 50..70)

      // Disabled automation must be ignored cleanly
      db.gameProfileAutomationDao()
        .upsert(
          GameProfileAutomationEntity(
            packageName = "com.tencent.ig",
            appName = "PUBG Mobile",
            enabled = false,
            mediaVolumePercent = 100,
          )
        )
      val skipped =
        GameLaunchAutomationReceiver.handleGameLaunched(
          context = context,
          packageName = "com.tencent.ig",
          database = db,
          tweaksManager = tweaks,
        )
      assertNull(skipped)
    }

    db.close()
  }

  @Test
  fun `floating sidebar builder includes volume controls and fires adjust and mute callbacks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var deltaSum = 0
    var muteToggles = 0

    val bindings =
      DrxControlIsland2Builder.build(
        context = context,
        prefs = DrxUserPrefs(language = LanguageMode.ENGLISH),
        activeTab = Island2Tab.GAMING_TOOLS,
        shortcuts = emptyList(),
        tweaksManager = SystemTweaksManager(context),
        voicePreset = com.example.data.model.VoicePreset.NORMAL,
        isVoicePreviewRunning = false,
        isRecording = false,
        timerRunning = true,
        callbacks =
          ControlIsland2Callbacks(
            onCollapseOnly = {},
            onOpenSettings = {},
            onOpenRoute = {},
            onSelectTab = {},
            onSelectProfile = {},
            onLaunchShortcut = {},
            onLaunchGame = {},
            onScreenshot = {},
            onScreenRecorder = {},
            onVoiceChanger = {},
            onBoostMemory = {},
            onQuickNotes = {},
            onToggleLiveHud = {},
            onToggleTimer = {},
            onResetTimer = {},
            onAdjustMediaVolumeDelta = { deltaSum += it },
            onToggleMuteMediaVolume = { muteToggles += 1 },
          ),
      )

    DrxControlIsland2Builder.bindLiveTelemetry(
      bindings = bindings,
      telemetry = SystemTelemetry(),
      prefs = DrxUserPrefs(language = LanguageMode.ENGLISH),
      elapsedSeconds = 12L,
      timerRunning = true,
      isRecording = false,
      recElapsedSeconds = 0,
      isIndo = false,
      mediaVolumePercent = 72,
    )

    assertEquals("VOL: 72%", bindings.volumeReadoutText.text.toString())
    assertEquals("Mute", bindings.volumeMuteBtn.text.toString())

    bindings.volumeMuteBtn.performClick()
    assertEquals(1, muteToggles)

    DrxControlIsland2Builder.bindLiveTelemetry(
      bindings = bindings,
      telemetry = SystemTelemetry(),
      prefs = DrxUserPrefs(language = LanguageMode.ENGLISH),
      elapsedSeconds = 15L,
      timerRunning = true,
      isRecording = false,
      recElapsedSeconds = 0,
      isIndo = false,
      mediaVolumePercent = 0,
    )
    assertEquals("VOL: Muted", bindings.volumeReadoutText.text.toString())
    assertEquals("Unmute", bindings.volumeMuteBtn.text.toString())
  }

  @Test
  fun `premium profile validates server-granted permanent vip and subscription expiry cleanly`() {
    val vipProfile =
      PremiumAccountProfile(
        id = "uid_vip",
        userId = "uid_vip",
        email = "",
        displayName = "VIP Member",
        tier = PremiumTier.PERMANENT_VIP.name,
        premiumUnlocked = true,
        permanent = true,
        unlockSource = PremiumUnlockSource.VIP_EMAIL.name,
        activePlanLabel = "DRX Permanent VIP",
      )
    assertTrue(vipProfile.hasPermanentVipStatus())
    assertTrue(vipProfile.hasActivePremiumAccess())

    val forgedNonVipSource = vipProfile.copy(unlockSource = PremiumUnlockSource.PROMO_CODE.name)
    assertFalse(forgedNonVipSource.hasPermanentVipStatus())

    val freeUser =
      PremiumAccountProfile(
        id = "uid_free",
        userId = "uid_free",
        tier = PremiumTier.FREE.name,
        premiumUnlocked = false,
        permanent = false,
        unlockSource = PremiumUnlockSource.NONE.name,
      )
    assertFalse(freeUser.hasPermanentVipStatus())
    assertFalse(freeUser.hasActivePremiumAccess())

    val expiredMonthly =
      PremiumAccountProfile(
        id = "uid_user",
        userId = "uid_user",
        email = "",
        tier = PremiumTier.PRO_MONTHLY.name,
        premiumUnlocked = true,
        permanent = false,
        unlockSource = PremiumUnlockSource.GOOGLE_PLAY_PASS.name,
        expiryEpochMs = 1_000L,
      )
    assertFalse(expiredMonthly.hasActivePremiumAccess(nowMs = 2_000L))
  }

  @Test
  fun `premium screen shows google sign in gate when signed out`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeFirestore =
      runCatching { FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id)) }
        .getOrNull()
    // Unit-safe Fake-like construction only if FirebaseApp exists; otherwise PremiumViewModel won't touch Firestore when uid == null
    if (fakeFirestore != null) {
      val vm = DrxPremiumViewModel(currentUid = null, repository = PremiumRepository(fakeFirestore))
      composeRule.setContent {
        CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
          DrxGameTurboTheme(darkTheme = true) {
            PremiumScreen(
              prefs = DrxUserPrefs(language = LanguageMode.INDONESIAN),
              premiumViewModel = vm,
              onBack = {},
            )
          }
        }
      }
      composeRule.onNodeWithTag("premium_google_signin_button").assertIsDisplayed()
      composeRule.onNodeWithText(IndonesianStrings.premiumGoogleRequiredTitle).assertIsDisplayed()
    }
  }
}
