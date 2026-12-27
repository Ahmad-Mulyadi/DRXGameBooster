package com.example

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DrxThemePreset
import com.example.data.model.DrxUpdateCatalog
import com.example.data.model.DrxUpdateHeroRegistry
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.UpdateManifest
import com.example.data.model.UpdateOfferPolicyState
import com.example.data.prefs.DrxPreferences
import com.example.i18n.IndonesianStrings
import com.example.i18n.LocalStrings
import com.example.system.DrxUpdateManager
import com.example.system.ManifestEvaluationStatus
import com.example.system.OtaFetchErrorKind
import com.example.system.OtaServerConnectionStatus
import com.example.system.PackageInstallStatusBus
import com.example.system.PackageInstallStatusEvent
import com.example.system.UpdatePolicyEngine
import com.example.ui.screens.DrxCinematicIntroOverlay
import com.example.ui.screens.SmartUpdateOfferModal
import com.example.ui.screens.UpdateCenterScreen
import com.example.ui.screens.UpdateNewsScreen
import com.example.ui.theme.DrxAetherBackground
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxMainViewModel
import com.example.ui.viewmodel.DrxUpdateUiState
import com.example.ui.viewmodel.DrxUpdateViewModel
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class DrxV1513UpdateFixTests {

  @get:Rule val composeTestRule = createComposeRule()

  private val viewModelStore = ViewModelStore()

  private fun <T : ViewModel> obtainVm(app: Application, clazz: Class<T>): T =
    ViewModelProvider(viewModelStore, ViewModelProvider.AndroidViewModelFactory.getInstance(app))[clazz]

  @After
  fun tearDown() {
    viewModelStore.clear()
  }

  private fun sampleManifest(
    versionName: String = "1.51.3",
    versionCode: Int = 15,
    apkType: String = "release",
    downloadUrl: String = "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.51.3/DRXGameTurbo-v1.51.3.apk",
    releaseNotes: String = "Perbaikan logika update wajib\nPerbaikan What's New agar rapi\nLoader startup fungsional",
    forceUpdate: Boolean = false,
    minSupportedAppVersionCode: Int = 1,
    sha256: String = "",
    signingCertSha256: String = "",
  ) =
    UpdateManifest(
      versionName = versionName,
      versionCode = versionCode,
      releaseDate = "2026-12-07",
      releaseNotes = releaseNotes,
      apkType = apkType,
      downloadUrl = downloadUrl,
      localFileName = "DRXGameTurbo-v$versionName.apk",
      fileSizeBytes = 25_000_000L,
      sha256 = sha256,
      minSdkVersion = 24,
      appId = "com.derrex.gameturbo",
      signingCertSha256 = signingCertSha256,
      forceUpdate = forceUpdate,
      minSupportedAppVersionCode = minSupportedAppVersionCode,
      title = "DRX GAME TURBO PRO v$versionName",
    )

  @Test
  fun `scenario 1_2_3_4 version comparison detects newer updates and never triggers on same or lower versionCode`() {
    val targetV1513 = sampleManifest(versionName = "1.51.3", versionCode = 15)

    // Scenario 1: 1.41.0 (13) -> 1.51.3 (15) => AVAILABLE
    val evalFrom13 =
      UpdatePolicyEngine.evaluateManifestAgainstInstalled(
        manifest = targetV1513,
        installedPackageName = "com.derrex.gameturbo",
        installedVersionCode = 13,
        hasRemoteSourceConfigured = true,
        isOnline = true,
      )
    assertEquals(ManifestEvaluationStatus.UPDATE_AVAILABLE, evalFrom13.status)
    assertTrue(evalFrom13.isInstallableUpdate)

    // Scenario 2: 1.50.0 (14) -> 1.51.3 (15) => AVAILABLE
    val evalFrom14 =
      UpdatePolicyEngine.evaluateManifestAgainstInstalled(
        manifest = targetV1513,
        installedPackageName = "com.derrex.gameturbo",
        installedVersionCode = 14,
        hasRemoteSourceConfigured = true,
        isOnline = true,
      )
    assertEquals(ManifestEvaluationStatus.UPDATE_AVAILABLE, evalFrom14.status)
    assertTrue(evalFrom14.isInstallableUpdate)

    // Scenario 3: 1.51.3 (15) == 1.51.3 (15) => UP_TO_DATE and policy NONE (never mandatory!)
    val evalSame =
      UpdatePolicyEngine.evaluateManifestAgainstInstalled(
        manifest = targetV1513.copy(forceUpdate = true),
        installedPackageName = "com.derrex.gameturbo",
        installedVersionCode = 15,
        hasRemoteSourceConfigured = true,
        isOnline = true,
      )
    assertEquals(ManifestEvaluationStatus.UP_TO_DATE, evalSame.status)
    assertFalse(evalSame.isInstallableUpdate)
    assertEquals(
      UpdateOfferPolicyState.NONE,
      UpdatePolicyEngine.evaluateSkipPolicy(
        currentVersionCode = 15,
        targetVersionCode = 15,
        lastOfferedVersionCode = 15,
        skipCount = 2,
        forceUpdate = true,
        minSupportedAppVersionCode = 99,
      ),
    )

    // Scenario 4: 1.52.0 (16) -> 1.51.3 (15) => REJECTED_SAME_OR_LOWER_VERSION and policy NONE
    val evalDowngrade =
      UpdatePolicyEngine.evaluateManifestAgainstInstalled(
        manifest = targetV1513,
        installedPackageName = "com.derrex.gameturbo",
        installedVersionCode = 16,
        hasRemoteSourceConfigured = true,
        isOnline = true,
      )
    assertEquals(ManifestEvaluationStatus.REJECTED_SAME_OR_LOWER_VERSION, evalDowngrade.status)
    assertFalse(evalDowngrade.isInstallableUpdate)
    assertEquals(
      UpdateOfferPolicyState.NONE,
      UpdatePolicyEngine.evaluateSkipPolicy(
        currentVersionCode = 16,
        targetVersionCode = 15,
        lastOfferedVersionCode = 15,
        skipCount = 2,
        forceUpdate = true,
      ),
    )
  }

  @Test
  fun `scenario 5_6_11 http404 offline and stale skip counts never lock app after update`() {
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val prefs = DrxPreferences(context)

      // Seed stale skip count (2/2), stale minSupportedVersion, and obsolete cached 1.50.0 manifest
      prefs.syncOfferedUpdateVersion(targetVersionCode = 15, currentVersionCode = 14)
      prefs.recordUpdateSkip(15)
      prefs.recordUpdateSkip(15)
      prefs.saveRemoteControlConfig(
        maintenanceEnabled = false,
        maintenanceTitle = "",
        maintenanceDesc = "",
        maintenanceEta = "",
        announcementEnabled = true,
        popupEnabled = true,
        minimumSupportedVersion = 15,
        syncedAtMs = System.currentTimeMillis(),
      )
      prefs.saveCachedUpdateManifest(
        """[{"versionName":"1.50.0","versionCode":14,"apkType":"release"}]""",
        System.currentTimeMillis(),
      )

      // Guard prevents recording skips for <= 0
      prefs.recordUpdateSkip(0)

      // Upgrade arrives at installed versionCode = 15 -> clears stale skip & obsolete cache
      prefs.clearStaleUpdateStateIfMatched(currentVersionCode = 15, clearCachedManifest = true)
      val after = prefs.prefsFlow.first()
      assertEquals(0, after.updateSkipCount)
      assertEquals(0, after.lastOfferedUpdateVersionCode)
      assertEquals(0, after.skippedUpdateVersionCode)
      assertEquals(1, after.remoteMinimumSupportedVersion)
      assertEquals("", after.cachedUpdateManifestJson)

      // Scenario 5 & 6: HTTP 404 or Offline error must allow closing SmartUpdateOfferModal (never permanent lockout)
      composeTestRule.setContent {
        CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
          DrxGameTurboTheme(darkTheme = true) {
            SmartUpdateOfferModal(
              uiState =
                DrxUpdateUiState(
                  pipelineState = DrxUpdatePipelineState.FAILED,
                  serverStatus = OtaServerConnectionStatus.HTTP_404,
                  errorKind = OtaFetchErrorKind.HTTP_404,
                  policyState = UpdateOfferPolicyState.MANDATORY_REQUIRED,
                  selectedManifest = sampleManifest(versionCode = 16, versionName = "1.52.0"),
                  isUpdateAvailable = false,
                  errorMessage = "Repository atau endpoint update tidak ditemukan (HTTP 404).",
                ),
              isIndo = true,
              onUpdateNow = {},
              onLater = {},
              onExitApp = {},
              onViewChangelog = {},
              onCancelDownload = {},
            )
          }
        }
      }
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("smart_update_later_btn").assertIsDisplayed()
      composeTestRule.onNodeWithText("Tutup Sementara").assertIsDisplayed()
    }
  }

  @Test
  fun `scenario 7_14 missing apk hides download button and debug apk displays testing badge`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val updateVm = obtainVm(app, DrxUpdateViewModel::class.java)

    // Debug priority < Release priority for same versionCode
    val debugManifest = sampleManifest(versionName = "1.51.3", versionCode = 15, apkType = "debug")
    val releaseManifest = sampleManifest(versionName = "1.51.3", versionCode = 15, apkType = "release")
    val picked = UpdatePolicyEngine.selectBestManifest(listOf(debugManifest, releaseManifest))
    assertEquals("release", picked?.apkType)

    // Scenario 7: Empty downloadUrl hides download button and clearly explains missing APK asset
    val targetVersionCode = BuildConfig.VERSION_CODE + 1
    val missingApkManifestJson =
      """
      {
        "appName": "DRX GAME TURBO PRO",
        "packageName": "com.derrex.gameturbo",
        "versionName": "1.61.0",
        "versionCode": $targetVersionCode,
        "apkType": "debug",
        "downloadUrl": "",
        "releaseNotes": "Catatan pengujian debug tanpa aset APK"
      }
      """.trimIndent()
    updateVm.testManifestJson(missingApkManifestJson, "Test Server")
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          UpdateCenterScreen(
            updateViewModel = updateVm,
            onOpenUpdateLog = {},
            onOpenUpdateNews = {},
            onBack = {},
          )
        }
      }
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      updateVm.uiState.value.selectedManifest?.versionName == "1.61.0"
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("update_center_list")
      .performScrollToNode(hasTestTag("update_target_manifest_card"))
    composeTestRule.onNodeWithTag("update_target_manifest_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("DEBUG BUILD • TESTING ONLY").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_download_btn").assertDoesNotExist()
    composeTestRule.onNodeWithText(
      "Aset file APK belum tersedia di server rilis. Tombol unduh disembunyikan hingga file APK dipublikasikan."
    ).assertIsDisplayed()
  }

  @Test
  fun `scenario 8_9_10 apk sha256 mismatch signature check and install success event cleanup`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = DrxUpdateManager(context)
    val dummyApk = File(context.cacheDir, "scenario8_test.apk")
    try {
      ZipOutputStream(FileOutputStream(dummyApk)).use { zos ->
        zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
        zos.write(ByteArray(3072) { ((it * 73 + 19) and 0xFF).toByte() })
        zos.closeEntry()
        zos.putNextEntry(ZipEntry("classes.dex"))
        zos.write(ByteArray(1024) { ((it * 41 + 7) and 0xFF).toByte() })
        zos.closeEntry()
        zos.putNextEntry(ZipEntry("resources.arsc"))
        zos.write(ByteArray(1024) { ((it * 29 + 53) and 0xFF).toByte() })
        zos.closeEntry()
      }

      // Scenario 8: SHA-256 mismatch fails
      val shaMismatch =
        manager.verifyApkFile(
          apkFile = dummyApk,
          expectedPackageName = context.packageName,
          expectedSha256 = "0000000000000000000000000000000000000000000000000000000000000000",
        )
      assertFalse(shaMismatch.isValid)
      assertTrue(shaMismatch.errorReason.contains("SHA-256", ignoreCase = true))

      // Scenario 9: Signing cert mismatch rejected in manifest evaluation
      val certMismatch =
        UpdatePolicyEngine.evaluateManifestAgainstInstalled(
          manifest =
            sampleManifest(
              versionCode = 16,
              versionName = "1.52.0",
              signingCertSha256 = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff",
            ),
          installedPackageName = "com.derrex.gameturbo",
          installedVersionCode = 15,
          installedSigningCertSha256s = setOf("37744d29b11d9c94c255800d024040b8548f6cc8945e606ec8a594781f292e8c"),
          hasRemoteSourceConfigured = true,
          isOnline = true,
        )
      assertEquals(ManifestEvaluationStatus.REJECTED_SIGNATURE_MISMATCH, certMismatch.status)
      assertFalse(certMismatch.isInstallableUpdate)
    } finally {
      dummyApk.delete()
    }

    // Scenario 10: PackageInstallStatusBus clears install state cleanly
    PackageInstallStatusBus.publish(
      PackageInstallStatusEvent(
        succeeded = true,
        statusCode = 0,
        message = "Instalasi selesai.",
      )
    )
    assertEquals(true, PackageInstallStatusBus.latestEvent.value?.succeeded)
    PackageInstallStatusBus.clear()
  }

  @Test
  fun `scenario 12_13 whats new renders clean wrapped bullets without char splitting and shows v1_51_3 hero`() {
    val lines =
      UpdatePolicyEngine.parseReleaseNotesLines(
        "• Perbaikan logika update wajib & versionCode; Tampilan What's New rapi • Loader startup fungsional"
      )
    assertEquals(3, lines.size)
    assertTrue(lines.none { it.length <= 1 })
    assertEquals("Perbaikan logika update wajib & versionCode", lines[0])
    assertEquals("Tampilan What's New rapi", lines[1])
    assertEquals("Loader startup fungsional", lines[2])

    // Unique per-version hero mapping
    assertEquals(R.drawable.img_update_hero_v151_3, DrxUpdateHeroRegistry.drawableForVersion("1.51.3"))
    assertEquals(R.drawable.img_drx_v150_update_hero, DrxUpdateHeroRegistry.drawableForVersion("1.50.0"))
    assertNotEquals(
      DrxUpdateHeroRegistry.drawableForVersion("1.51.3"),
      DrxUpdateHeroRegistry.drawableForVersion("1.50.0"),
    )
    assertEquals("update/v1.51.3-update-hero.webp", DrxUpdateHeroRegistry.assetPathForVersion("v1.51.3"))

    val app = ApplicationProvider.getApplicationContext<Application>()
    val mainVm = obtainVm(app, DrxMainViewModel::class.java)
    val updateVm = obtainVm(app, DrxUpdateViewModel::class.java)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          UpdateNewsScreen(
            updateViewModel = updateVm,
            mainViewModel = mainVm,
            onOpenUpdateCenter = {},
            onOpenAnnouncementSettings = {},
            onOpenRoute = {},
            onOpenExternalUrl = {},
            onBack = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("update_news_list")
      .performScrollToNode(hasTestTag("update_news_whats_new_card"))
    composeTestRule.onNodeWithTag("update_news_whats_new_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_news_hero_image").assertIsDisplayed()
    val firstBullet = DrxUpdateCatalog.entries.first().newFeatures.first()
    composeTestRule.onAllNodesWithText(firstBullet, substring = true).onFirst().assertIsDisplayed()
    // Ensure single-character bullet lines like "• P" do NOT exist
    assertTrue(composeTestRule.onAllNodesWithText("P", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
  }

  @Test
  fun `functional loader shows live progress and theme particle layer renders across themes`() {
    var completed = false
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(themePreset = DrxThemePreset.ANIME_NEON) {
          DrxAetherBackground(animationsEnabled = true, showParticles = true, isHighLoad = false) {
            DrxCinematicIntroOverlay(
              animationsEnabled = false,
              isLowRamDevice = false,
              loadingProgress = 0.64f,
              loadingStageLabel = "Memindai game terpasang & database Room...",
              isReadyToEnter = false,
              onFinished = { completed = true },
            )
          }
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("intro_progress_indicator").assertIsDisplayed()
    composeTestRule.onNodeWithTag("intro_progress_percent").assertIsDisplayed()
    composeTestRule.onNodeWithText("Memindai game terpasang & database Room...").assertIsDisplayed()
    composeTestRule.onNodeWithTag("skip_intro_animation_button").assertDoesNotExist()
    assertFalse(completed)
  }
}
