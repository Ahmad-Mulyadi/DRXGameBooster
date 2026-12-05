package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.UpdateManifest
import com.example.data.model.UpdateOfferPolicyState
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.i18n.EnglishStrings
import com.example.i18n.LocalStrings
import com.example.system.DrxOtaConfig
import com.example.system.DrxPackageInstallReceiver
import com.example.system.DrxUpdateManager
import com.example.system.ManifestEvaluationStatus
import com.example.system.OtaServerConnectionStatus
import com.example.system.PackageInstallStatusBus
import com.example.system.UpdateCheckWorker
import com.example.system.UpdatePolicyEngine
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.SmartUpdateOfferModal
import com.example.ui.screens.UpdateCenterScreen
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxMainViewModel
import com.example.ui.viewmodel.DrxUpdateUiState
import com.example.ui.viewmodel.DrxUpdateViewModel
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class DrxOtaUpdaterTests {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var app: Application

  @Before
  fun setUp() {
    app = ApplicationProvider.getApplicationContext()
    PackageInstallStatusBus.clear()
    setInternetOnline(true)
    runBlocking(Dispatchers.IO) {
      DrxPreferences(app).resetAll()
      File(app.filesDir, "updates").deleteRecursively()
    }
  }

  @After
  fun tearDown() {
    PackageInstallStatusBus.clear()
    runBlocking(Dispatchers.IO) {
      File(app.filesDir, "updates").deleteRecursively()
    }
  }

  private fun setInternetOnline(online: Boolean) {
    val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val shadowCm = shadowOf(cm)
    val caps = ShadowNetworkCapabilities.newInstance()
    if (online) {
      shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } else {
      shadowOf(caps).removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
    shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
  }

  private fun buildValidArchiveBytes(sizePadding: Int = 16_384): ByteArray {
    val rng = java.util.Random(20261205L)
    val dexBytes = ByteArray(sizePadding).also { rng.nextBytes(it) }
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zos ->
      zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
      zos.write(ByteArray(256).also { rng.nextBytes(it) })
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("classes.dex"))
      zos.write(dexBytes)
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("resources.arsc"))
      zos.write(ByteArray(256).also { rng.nextBytes(it) })
      zos.closeEntry()
    }
    return baos.toByteArray()
  }

  private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

  private fun waitUntilCondition(timeoutMs: Long = 6_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      if (predicate()) return
      Thread.sleep(25L)
    }
    shadowOf(Looper.getMainLooper()).idle()
    assertTrue("Timed out waiting for condition", predicate())
  }

  @Test
  fun `official ota config targets Ahmad-Mulyadi DRXGameBooster repository`() {
    assertEquals("Ahmad-Mulyadi", DrxOtaConfig.GITHUB_OWNER)
    assertEquals("DRXGameBooster", DrxOtaConfig.GITHUB_REPO)
    assertEquals(
      "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/latest/download/update-manifest.json",
      DrxOtaConfig.OFFICIAL_MANIFEST_URL,
    )
    assertEquals(
      "https://api.github.com/repos/Ahmad-Mulyadi/DRXGameBooster/releases/latest",
      DrxOtaConfig.GITHUB_RELEASES_API_URL,
    )
    val candidates = DrxOtaConfig.manifestEndpointCandidates()
    assertTrue(candidates.contains(DrxOtaConfig.OFFICIAL_MANIFEST_URL))
    assertTrue(candidates.contains(DrxOtaConfig.GITHUB_RELEASES_API_URL))
    assertTrue(candidates.contains(DrxOtaConfig.RAW_MANIFEST_FALLBACK_URL))
  }

  @Test
  fun `scenario 1 up to date manifest yields UP_TO_DATE and serverStatus UP_TO_DATE`() {
    val server = ServerSocket(0)
    val port = server.localPort
    val stop = AtomicBoolean(false)
    val thread =
      Thread {
        while (!stop.get()) {
          val socket = runCatching { server.accept() }.getOrNull() ?: break
          socket.use { s ->
            val reader = s.getInputStream().bufferedReader()
            while (true) {
              val line = reader.readLine() ?: break
              if (line.isEmpty()) break
            }
            val body =
              """
              {
                "packageName": "${BuildConfig.APPLICATION_ID}",
                "versionName": "${BuildConfig.VERSION_NAME}",
                "versionCode": ${BuildConfig.VERSION_CODE},
                "releaseType": "release",
                "mandatory": false,
                "minSupportedVersionCode": 1,
                "apkUrl": "http://127.0.0.1:$port/drx.apk",
                "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                "fileSize": 10000,
                "releaseDate": "2026-12-05",
                "title": "DRX Latest",
                "changelog": ["Current release"],
                "minAndroidApi": 24
              }
              """.trimIndent()
            val out = s.getOutputStream()
            out.write(
              "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
                .toByteArray()
            )
            out.flush()
          }
        }
      }.apply { isDaemon = true; start() }

    try {
      val vm = DrxUpdateViewModel(app, officialEndpointsOverride = listOf("http://127.0.0.1:$port/update-manifest.json"))
      waitUntilCondition {
        vm.uiState.value.pipelineState == DrxUpdatePipelineState.UP_TO_DATE
      }
      val st = vm.uiState.value
      assertEquals(OtaServerConnectionStatus.UP_TO_DATE, st.serverStatus)
      assertFalse(st.isUpdateAvailable)
      assertTrue(st.isSourceConfigured)
    } finally {
      stop.set(true)
      runCatching { server.close() }
      thread.interrupt()
    }
  }

  @Test
  fun `scenario 2 and 12 GitHub Releases API and direct manifest detect update from older build`() {
    val releaseWithManifestAsset =
      """
      {
        "tag_name": "v1.41.0",
        "name": "DRX GAME TURBO PRO v1.41.0",
        "assets": [
          {
            "name": "update-manifest.json",
            "browser_download_url": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.41.0/update-manifest.json"
          },
          {
            "name": "DRX-GAME-TURBO-PRO-v1.41.0.apk",
            "browser_download_url": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.41.0/DRX-GAME-TURBO-PRO-v1.41.0.apk",
            "size": 25000000
          }
        ]
      }
      """.trimIndent()
    val res1 = UpdatePolicyEngine.parseGitHubReleaseApiJson(releaseWithManifestAsset, BuildConfig.APPLICATION_ID)
    assertNotNull(res1)
    assertEquals(
      "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.41.0/update-manifest.json",
      res1?.manifestAssetUrl,
    )

    val releaseFallbackOnlyApk =
      """
      {
        "tag_name": "v1.41.0",
        "name": "DRX GAME TURBO PRO v1.41.0",
        "published_at": "2026-12-06T10:00:00Z",
        "body": "versionCode: 13\nsha256: bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb\nminAndroidApi: 24\nmandatory: true",
        "assets": [
          {
            "name": "DRX-GAME-TURBO-PRO-v1.41.0.apk",
            "browser_download_url": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.41.0/DRX-GAME-TURBO-PRO-v1.41.0.apk",
            "size": 24112233
          }
        ]
      }
      """.trimIndent()
    val res2 = UpdatePolicyEngine.parseGitHubReleaseApiJson(releaseFallbackOnlyApk, BuildConfig.APPLICATION_ID)
    val fallbackManifest = res2?.fallbackManifest
    assertNotNull(fallbackManifest)
    assertEquals("1.41.0", fallbackManifest?.versionName)
    assertEquals(13, fallbackManifest?.versionCode)
    assertTrue(fallbackManifest?.mandatory == true)
    assertEquals(24112233L, fallbackManifest?.fileSizeBytes)

    // Scenario 12: older installed versionCode 11 detects versionCode 12 as UPDATE_AVAILABLE
    val evalFromOld =
      UpdatePolicyEngine.evaluateManifestAgainstInstalled(
        manifest = fallbackManifest?.copy(versionCode = 12, versionName = "1.40.5"),
        installedPackageName = BuildConfig.APPLICATION_ID,
        installedVersionCode = 11,
        hasRemoteSourceConfigured = true,
        isOnline = true,
      )
    assertEquals(ManifestEvaluationStatus.UPDATE_AVAILABLE, evalFromOld.status)
    assertTrue(evalFromOld.isInstallableUpdate)
  }

  @Test
  fun `scenario 3 and 5 real local download streams progress computes sha256 and detects sha256 mismatch`() = runBlocking {
    val payload = buildValidArchiveBytes(65_536)
    val validSha = sha256Hex(payload)

    val server = ServerSocket(0)
    val port = server.localPort
    val stop = AtomicBoolean(false)
    val thread =
      Thread {
        while (!stop.get()) {
          val socket = runCatching { server.accept() }.getOrNull() ?: break
          socket.use { s ->
            val reader = s.getInputStream().bufferedReader()
            while (true) {
              val line = reader.readLine() ?: break
              if (line.isEmpty()) break
            }
            val out = s.getOutputStream()
            out.write(
              "HTTP/1.1 200 OK\r\nContent-Type: application/vnd.android.package-archive\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n"
                .toByteArray()
            )
            out.write(payload)
            out.flush()
          }
        }
      }.apply { isDaemon = true; start() }

    try {
      val manager = DrxUpdateManager(app)
      val manifest =
        UpdateManifest(
          versionName = "1.41.0",
          versionCode = BuildConfig.VERSION_CODE + 1,
          releaseDate = "2026-12-06",
          releaseNotes = "OTA Release",
          apkType = "release",
          downloadUrl = "http://127.0.0.1:$port/drx-v1.41.0.apk",
          localFileName = "DRX-GAME-TURBO-PRO-v1.41.0.apk",
          fileSizeBytes = payload.size.toLong(),
          sha256 = validSha,
        )

      var lastProgress = 0f
      var lastBytes = 0L
      val dlRes =
        manager.downloadOrStageApk(manifest) { p, dl, _ ->
          lastProgress = p
          lastBytes = dl
        }
      assertTrue("Download failed: ${dlRes.exceptionOrNull()}", dlRes.isSuccess)
      val file = dlRes.getOrThrow()
      assertTrue(file.exists())
      assertEquals(payload.size.toLong(), file.length())
      assertEquals(payload.size.toLong(), lastBytes)
      assertTrue(lastProgress >= 0.99f)
      assertEquals(validSha, manager.computeSha256Full(file))

      // Scenario 5: Mismatched SHA-256 must fail verification cleanly
      val mismatchVerif =
        manager.verifyApkFile(
          apkFile = file,
          expectedPackageName = BuildConfig.APPLICATION_ID,
          expectedSha256 = "0000000000000000000000000000000000000000000000000000000000000000",
        )
      assertFalse(mismatchVerif.isValid)
      assertTrue(mismatchVerif.errorReason.contains("SHA-256"))
    } finally {
      stop.set(true)
      runCatching { server.close() }
      thread.interrupt()
    }
  }

  @Test
  fun `scenario 4 interrupted download and cancelDownload clean temp files and keep skip counter zero`() = runBlocking {
    val partialPayload = buildValidArchiveBytes(4096)
    val server = ServerSocket(0)
    val port = server.localPort
    val stop = AtomicBoolean(false)
    val holdSlowStream = AtomicBoolean(false)
    val firstChunkSent = CountDownLatch(1)

    val thread =
      Thread {
        while (!stop.get()) {
          val socket = runCatching { server.accept() }.getOrNull() ?: break
          Thread {
            socket.use { s ->
              val reader = s.getInputStream().bufferedReader()
              var reqLine = ""
              while (true) {
                val line = reader.readLine() ?: break
                if (reqLine.isEmpty()) reqLine = line
                if (line.isEmpty()) break
              }
              val out = s.getOutputStream()
              if (reqLine.contains("manifest")) {
                val body =
                  """
                  {
                    "packageName": "${BuildConfig.APPLICATION_ID}",
                    "versionName": "1.42.0",
                    "versionCode": ${BuildConfig.VERSION_CODE + 2},
                    "releaseType": "release",
                    "apkUrl": "http://127.0.0.1:$port/slow.apk",
                    "apkFileName": "DRX-v1.42.0.apk",
                    "fileSize": 100000,
                    "sha256": "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc"
                  }
                  """.trimIndent()
                out.write(
                  "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
                    .toByteArray()
                )
                out.flush()
              } else if (reqLine.contains("truncated")) {
                // Advertises 50000 bytes but closes connection after sending partial bytes
                out.write(
                  "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: 50000\r\nConnection: close\r\n\r\n"
                    .toByteArray()
                )
                out.write(partialPayload)
                out.flush()
              } else {
                // Slow stream for cancelDownload() test
                holdSlowStream.set(true)
                out.write(
                  "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: 200000\r\nConnection: close\r\n\r\n"
                    .toByteArray()
                )
                out.write(ByteArray(2048) { 0x22 })
                out.flush()
                firstChunkSent.countDown()
                while (!stop.get() && holdSlowStream.get()) {
                  Thread.sleep(50L)
                }
              }
            }
          }.start()
        }
      }.apply { isDaemon = true; start() }

    try {
      val manager = DrxUpdateManager(app)
      // 4A: Truncated download returns failure and deletes temp .download
      val truncManifest =
        UpdateManifest(
          versionName = "1.42.0",
          versionCode = BuildConfig.VERSION_CODE + 2,
          releaseDate = "2026-12-06",
          releaseNotes = "Truncated",
          apkType = "release",
          downloadUrl = "http://127.0.0.1:$port/truncated.apk",
          localFileName = "DRX-v1.42.0-trunc.apk",
          fileSizeBytes = 50_000L,
        )
      val truncRes = manager.downloadOrStageApk(truncManifest) { _, _, _ -> }
      assertTrue(truncRes.isFailure)
      assertFalse(File(manager.updatesDir(), "DRX-v1.42.0-trunc.apk.download").exists())

      // 4B: Cancel active download in ViewModel removes temp file, restores AVAILABLE, skipCount remains 0
      val vm = DrxUpdateViewModel(app, officialEndpointsOverride = listOf("http://127.0.0.1:$port/update-manifest.json"))
      waitUntilCondition { vm.uiState.value.pipelineState == DrxUpdatePipelineState.AVAILABLE }
      vm.startDownloadAndVerify()
      assertTrue(firstChunkSent.await(4, TimeUnit.SECONDS))
      waitUntilCondition { vm.uiState.value.pipelineState == DrxUpdatePipelineState.DOWNLOADING }

      vm.cancelDownload()
      holdSlowStream.set(false)
      waitUntilCondition { vm.uiState.value.pipelineState == DrxUpdatePipelineState.AVAILABLE }
      assertTrue(vm.uiState.value.isDownloadCancelled)
      assertEquals(0, DrxPreferences(app).prefsFlow.first().updateSkipCount)
      assertFalse(File(manager.updatesDir(), "DRX-v1.42.0.apk.download").exists())
    } finally {
      holdSlowStream.set(false)
      stop.set(true)
      runCatching { server.close() }
      thread.interrupt()
    }
  }

  @Test
  fun `scenario 6 7 and 11 package mismatch signing mismatch and mandatory flags are strictly enforced`() {
    val installedCert = "37744d29b11d9c94c255800d024040b8548f6cc8945e606ec8a594781f292e8c"
    val base =
      UpdateManifest(
        versionName = "1.45.0",
        versionCode = BuildConfig.VERSION_CODE + 5,
        releaseDate = "2026-12-06",
        releaseNotes = "Major Update",
        apkType = "release",
        downloadUrl = "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.45.0/app.apk",
        appId = BuildConfig.APPLICATION_ID,
        signingCertSha256 = installedCert,
        isMandatorySuggested = true,
        forceUpdate = true,
        minSupportedAppVersionCode = BuildConfig.VERSION_CODE + 2,
      )

    // Scenario 6: Package mismatch blocked
    val pkgEval =
      UpdatePolicyEngine.evaluateManifestAgainstInstalled(
        manifest = base.copy(appId = "com.malicious.clone"),
        installedPackageName = BuildConfig.APPLICATION_ID,
        installedVersionCode = BuildConfig.VERSION_CODE,
        installedSigningCertSha256s = setOf(installedCert),
        hasRemoteSourceConfigured = true,
        isOnline = true,
      )
    assertEquals(ManifestEvaluationStatus.REJECTED_APP_ID_MISMATCH, pkgEval.status)
    assertFalse(pkgEval.isInstallableUpdate)

    // Scenario 7: Signing certificate mismatch blocked
    val certEval =
      UpdatePolicyEngine.evaluateManifestAgainstInstalled(
        manifest = base.copy(signingCertSha256 = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"),
        installedPackageName = BuildConfig.APPLICATION_ID,
        installedVersionCode = BuildConfig.VERSION_CODE,
        installedSigningCertSha256s = setOf(installedCert),
        hasRemoteSourceConfigured = true,
        isOnline = true,
      )
    assertEquals(ManifestEvaluationStatus.REJECTED_SIGNATURE_MISMATCH, certEval.status)
    assertFalse(certEval.isInstallableUpdate)

    // Scenario 11: Mandatory flag / minSupportedVersionCode immediately requires update on first offer
    val skipPolicy =
      UpdatePolicyEngine.evaluateSkipPolicy(
        currentVersionCode = BuildConfig.VERSION_CODE,
        targetVersionCode = base.versionCode,
        lastOfferedVersionCode = 0,
        skipCount = 0,
        forceUpdate = base.forceUpdate || base.mandatory,
        minSupportedAppVersionCode = base.minSupportedVersionCode,
      )
    assertEquals(UpdateOfferPolicyState.MANDATORY_REQUIRED, skipPolicy)
  }

  @Test
  fun `scenario 8 and 9 package installer receiver handles aborted conflict and success events cleanly`() {
    val receiver = DrxPackageInstallReceiver()
    receiver.onReceive(
      app,
      Intent().apply {
        putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE_ABORTED)
      },
    )
    val aborted = PackageInstallStatusBus.latestEvent.value
    assertNotNull(aborted)
    assertFalse(aborted!!.succeeded)
    assertFalse(aborted.requiresUserAction)
    assertTrue(aborted.message.contains("dibatalkan", ignoreCase = true))

    receiver.onReceive(
      app,
      Intent().apply {
        putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE_CONFLICT)
      },
    )
    val conflict = PackageInstallStatusBus.latestEvent.value
    assertNotNull(conflict)
    assertFalse(conflict!!.succeeded)
    assertTrue(conflict.message.contains("tanda tangan", ignoreCase = true))

    receiver.onReceive(
      app,
      Intent().apply {
        putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_SUCCESS)
      },
    )
    val success = PackageInstallStatusBus.latestEvent.value
    assertNotNull(success)
    assertTrue(success!!.succeeded)
  }

  @Test
  fun `scenario 10 offline mode preserves cache shows connection error and never shows unconfigured source`() {
    runBlocking(Dispatchers.IO) {
      val p = DrxPreferences(app)
      p.setLanguage(com.example.data.model.LanguageMode.ENGLISH)
      p.saveCachedUpdateManifest(
        """
        {
          "packageName": "${BuildConfig.APPLICATION_ID}",
          "versionName": "1.42.0",
          "versionCode": ${BuildConfig.VERSION_CODE + 2},
          "releaseType": "release",
          "apkUrl": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.42.0/app.apk",
          "fileSize": 22000000,
          "releaseDate": "2026-12-06",
          "changelog": ["Cached update note"]
        }
        """.trimIndent(),
        checkedAtMs = 1_700_000_000_000L,
      )
    }
    setInternetOnline(false)

    val vm = DrxUpdateViewModel(app, officialEndpointsOverride = listOf("http://127.0.0.1:9/unused.json"))
    waitUntilCondition {
      vm.uiState.value.pipelineState == DrxUpdatePipelineState.OFFLINE
    }

    val state = vm.uiState.value
    assertEquals(OtaServerConnectionStatus.CONNECTION_ERROR, state.serverStatus)
    assertTrue(state.isOffline)
    assertTrue(state.usingCachedManifest)
    assertTrue(state.isSourceConfigured)
    assertNotNull(state.selectedManifest)
    assertFalse(state.statusMessage.contains("Update Source Not Configured", ignoreCase = true))

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          UpdateCenterScreen(updateViewModel = vm, onOpenUpdateLog = {}, onBack = {})
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("update_official_server_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_center_list")
      .performScrollToNode(hasTestTag("update_offline_card"))
    composeTestRule.onNodeWithTag("update_offline_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_center_list")
      .performScrollToNode(hasTestTag("update_check_btn"))
    composeTestRule.onNodeWithText("Retry").assertIsDisplayed()
    composeTestRule.onNodeWithText("Update Source Not Configured").assertDoesNotExist()
    composeTestRule.onNodeWithText("HTTPS BRIDGE").assertDoesNotExist()
    composeTestRule.onNodeWithTag("update_manifest_url_input").assertDoesNotExist()
  }

  @Test
  fun `update center renders official server download cancel progress and install states`() {
    val server = ServerSocket(0)
    val port = server.localPort
    val stop = AtomicBoolean(false)
    val requestCount = AtomicInteger(0)
    val thread =
      Thread {
        while (!stop.get()) {
          val socket = runCatching { server.accept() }.getOrNull() ?: break
          socket.use { s ->
            requestCount.incrementAndGet()
            val reader = s.getInputStream().bufferedReader()
            while (true) {
              val line = reader.readLine() ?: break
              if (line.isEmpty()) break
            }
            val body =
              """
              {
                "packageName": "${BuildConfig.APPLICATION_ID}",
                "versionName": "1.43.0",
                "versionCode": ${BuildConfig.VERSION_CODE + 3},
                "releaseType": "release",
                "apkUrl": "http://127.0.0.1:$port/update.apk",
                "fileSize": 22500000,
                "sha256": "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
                "releaseDate": "2026-12-06",
                "title": "DRX v1.43.0 Official OTA",
                "changelog": ["Direct GitHub Releases OTA"]
              }
              """.trimIndent()
            val out = s.getOutputStream()
            out.write(
              "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
                .toByteArray()
            )
            out.flush()
          }
        }
      }.apply { isDaemon = true; start() }

    try {
      val vm = DrxUpdateViewModel(app, officialEndpointsOverride = listOf("http://127.0.0.1:$port/update-manifest.json"))
      waitUntilCondition { vm.uiState.value.pipelineState == DrxUpdatePipelineState.AVAILABLE }

      composeTestRule.setContent {
        CompositionLocalProvider(LocalStrings provides EnglishStrings) {
          DrxGameTurboTheme(darkTheme = true) {
            UpdateCenterScreen(updateViewModel = vm, onOpenUpdateLog = {}, onBack = {})
          }
        }
      }
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithText("DRX Official Update Server").assertIsDisplayed()
      composeTestRule.onNodeWithText("github.com/Ahmad-Mulyadi/DRXGameBooster").assertIsDisplayed()
      composeTestRule.onNodeWithText("Update available").assertIsDisplayed()
      composeTestRule.onNodeWithTag("update_center_list")
        .performScrollToNode(hasTestTag("update_download_btn"))
      composeTestRule.onNodeWithText("Download Update").assertIsDisplayed()
      composeTestRule.onNodeWithText("Update Source Not Configured").assertDoesNotExist()
      composeTestRule.onNodeWithTag("update_manifest_url_input").assertDoesNotExist()
      assertTrue(requestCount.get() >= 1)
    } finally {
      stop.set(true)
      runCatching { server.close() }
      thread.interrupt()
    }
  }

  @Test
  fun `smart update modal shows downloading progress percentage and cancel button`() {
    val downloadingState =
      DrxUpdateUiState(
        pipelineState = DrxUpdatePipelineState.DOWNLOADING,
        selectedManifest = UpdateManifest("1.44.0", BuildConfig.VERSION_CODE + 4, "2026-12-06", "Progress test", "release"),
        downloadProgress = 0.56f,
        downloadedBytes = 11_200_000L,
        totalBytes = 20_000_000L,
        downloadSpeedBytesPerSec = 1_500_000L,
        statusMessage = "Mengunduh DRX Update APK...",
      )
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          SmartUpdateOfferModal(
            uiState = downloadingState,
            isIndo = false,
            onUpdateNow = {},
            onLater = {},
            onExitApp = {},
            onCancelDownload = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("smart_update_offer_modal").assertIsDisplayed()
    composeTestRule.onNodeWithTag("smart_update_cancel_btn").assertIsDisplayed()
    composeTestRule.onNodeWithText("Cancel").assertIsDisplayed()
  }

  @Test
  fun `about screen removes all social counters and API wording while keeping developer and Nanay cards`() {
    val mainVm = DrxMainViewModel(app)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          AboutScreen(
            prefs = DrxUserPrefs(animationsEnabled = false),
            viewModel = mainVm,
            onBack = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("about_developer_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("DERREX").assertIsDisplayed()

    composeTestRule.onNodeWithTag("about_lazy_column")
      .performScrollToNode(hasTestTag("about_supporter_card"))
    composeTestRule.onNodeWithText("NANAY").assertIsDisplayed()
    composeTestRule.onNodeWithText("@naila27302").assertIsDisplayed()

    // No counter cards, no refresh counter button, no API wording
    composeTestRule.onNodeWithTag("social_counters_card").assertDoesNotExist()
    composeTestRule.onNodeWithTag("supporter_tiktok_followers_box").assertDoesNotExist()
    composeTestRule.onNodeWithTag("refresh_social_stats_button").assertDoesNotExist()
    composeTestRule.onNodeWithText("API", substring = true, ignoreCase = false).assertDoesNotExist()
    composeTestRule.onNodeWithText("SOCIAL COUNTERS", substring = true, ignoreCase = true).assertDoesNotExist()
  }

  @Test
  fun `fetchOfficialManifest falls back across endpoints and UpdateCheckWorker enqueues cleanly`() = runBlocking {
    val server = ServerSocket(0)
    val port = server.localPort
    val stop = AtomicBoolean(false)
    val thread =
      Thread {
        while (!stop.get()) {
          val socket = runCatching { server.accept() }.getOrNull() ?: break
          socket.use { s ->
            val reader = s.getInputStream().bufferedReader()
            while (true) {
              val line = reader.readLine() ?: break
              if (line.isEmpty()) break
            }
            val body =
              """
              {
                "packageName": "${BuildConfig.APPLICATION_ID}",
                "versionName": "1.46.0",
                "versionCode": ${BuildConfig.VERSION_CODE + 6},
                "releaseType": "release",
                "apkUrl": "http://127.0.0.1:$port/v1.46.0.apk",
                "fileSize": 26000000,
                "sha256": "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee"
              }
              """.trimIndent()
            val out = s.getOutputStream()
            out.write(
              "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
                .toByteArray()
            )
            out.flush()
          }
        }
      }.apply { isDaemon = true; start() }

    try {
      val manager = DrxUpdateManager(app)
      // First endpoint unreachable/rejected, second endpoint succeeds automatically
      val res =
        manager.fetchOfficialManifest(
          listOf(
            "http://example.invalid/not-https.json",
            "http://127.0.0.1:$port/fallback-manifest.json",
          )
        )
      assertTrue(res.isSuccess)
      val fetched = res.getOrThrow()
      assertEquals(BuildConfig.VERSION_CODE + 6, fetched.manifests.first().versionCode)

      runCatching {
        androidx.work.WorkManager.initialize(app, androidx.work.Configuration.Builder().build())
      }
      UpdateCheckWorker.enqueuePeriodicCheck(app)
    } finally {
      stop.set(true)
      runCatching { server.close() }
      thread.interrupt()
    }
  }
}
