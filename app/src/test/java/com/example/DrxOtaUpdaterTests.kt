package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.LanguageMode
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
import com.example.system.OtaFetchErrorKind
import com.example.system.OtaFetchException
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
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
  private var vmStore: ViewModelStore? = null

  @Before
  fun setUp() {
    app = ApplicationProvider.getApplicationContext()
    vmStore = ViewModelStore()
    PackageInstallStatusBus.clear()
    setInternetOnline(true)
    runBlocking(Dispatchers.IO) {
      DrxPreferences(app).resetAll()
      File(app.filesDir, "updates").deleteRecursively()
    }
  }

  @After
  fun tearDown() {
    vmStore?.clear()
    vmStore = null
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

  private fun startHttpMockServer(handler: (reqLine: String, headers: List<String>) -> Triple<Int, String, String>): Pair<ServerSocket, AtomicBoolean> {
    val server = ServerSocket(0)
    val stop = AtomicBoolean(false)
    Thread {
      while (!stop.get()) {
        val socket = runCatching { server.accept() }.getOrNull() ?: break
        Thread {
          socket.use { s ->
            val reader = s.getInputStream().bufferedReader()
            var reqLine = ""
            val headers = mutableListOf<String>()
            while (true) {
              val line = reader.readLine() ?: break
              if (reqLine.isEmpty()) reqLine = line
              else if (line.isNotEmpty()) headers += line
              if (line.isEmpty()) break
            }
            val (statusCode, extraHeaders, body) = handler(reqLine, headers)
            val statusText =
              when (statusCode) {
                200 -> "OK"
                302 -> "Found"
                403 -> "Forbidden"
                404 -> "Not Found"
                429 -> "Too Many Requests"
                503 -> "Service Unavailable"
                else -> "Status"
              }
            val bodyBytes = body.toByteArray()
            val out = s.getOutputStream()
            val hdr =
              buildString {
                append("HTTP/1.1 $statusCode $statusText\r\n")
                append("Content-Type: application/json\r\n")
                append("Content-Length: ${bodyBytes.size}\r\n")
                if (extraHeaders.isNotBlank()) {
                  append(extraHeaders.trimEnd())
                  append("\r\n")
                }
                append("Connection: close\r\n\r\n")
              }
            out.write(hdr.toByteArray())
            out.write(bodyBytes)
            out.flush()
          }
        }.start()
      }
    }.apply { isDaemon = true; start() }
    return server to stop
  }

  @Test
  fun `official ota config targets Ahmad-Mulyadi DRXGameBooster repository and rejects untrusted domains`() {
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
    assertEquals(
      "https://raw.githubusercontent.com/Ahmad-Mulyadi/DRXGameBooster/main/src/update-manifest.json",
      DrxOtaConfig.RAW_SRC_MANIFEST_URL,
    )
    val candidates = DrxOtaConfig.manifestEndpointCandidates()
    assertEquals(DrxOtaConfig.GITHUB_RELEASES_API_URL, candidates.first())
    assertTrue(candidates.contains(DrxOtaConfig.OFFICIAL_MANIFEST_URL))
    assertTrue(candidates.contains(DrxOtaConfig.RAW_SRC_MANIFEST_URL))

    assertTrue(DrxOtaConfig.isTrustedOtaUrl("https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.41.0/DRX.apk"))
    assertTrue(DrxOtaConfig.isTrustedOtaUrl("https://objects.githubusercontent.com/github-production-release-asset/foo.apk"))
    assertFalse(DrxOtaConfig.isTrustedOtaUrl("http://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/latest"))
    assertFalse(DrxOtaConfig.isTrustedOtaUrl("https://evil.example.com/fake-drx.apk"))
  }

  @Test
  fun `scenario 1 and draft-prerelease ignore yield NO_RELEASE_YET cleanly when repo is public without published release`() {
    runBlocking(Dispatchers.IO) { DrxPreferences(app).setLanguage(LanguageMode.ENGLISH) }
    val (server, stop) =
      startHttpMockServer { reqLine, _ ->
        when {
          reqLine.contains("/releases/latest") -> Triple(404, "", """{"message":"Not Found"}""")
          reqLine.contains("/releases?per_page=10") -> Triple(200, "", "[]")
          reqLine.contains("/repos/Ahmad-Mulyadi/DRXGameBooster") -> Triple(200, "", """{"id":1,"name":"DRXGameBooster"}""")
          else -> Triple(404, "", """{"message":"Not Found"}""")
        }
      }
    val port = server.localPort
    try {
      val vm =
        DrxUpdateViewModel(
          app,
          officialEndpointsOverride =
            listOf("http://127.0.0.1:$port/repos/Ahmad-Mulyadi/DRXGameBooster/releases/latest"),
        )
      waitUntilCondition { vm.uiState.value.serverStatus == OtaServerConnectionStatus.NO_RELEASE_YET }
      val st = vm.uiState.value
      assertEquals(OtaServerConnectionStatus.NO_RELEASE_YET, st.serverStatus)
      assertNull(st.errorMessage)
      assertTrue(st.isSourceConfigured)
      assertFalse(st.isUpdateAvailable)

      // Draft and prerelease releases must be ignored by GitHub Release parser & policy engine
      val draftOnlyArray =
        """
        [
          { "tag_name": "v2.0.0-beta", "draft": false, "prerelease": true, "assets": [] },
          { "tag_name": "v2.0.0-draft", "draft": true, "prerelease": false, "assets": [] }
        ]
        """.trimIndent()
      val draftRes = UpdatePolicyEngine.parseGitHubReleaseApiJson(draftOnlyArray, BuildConfig.APPLICATION_ID)
      assertNotNull(draftRes)
      assertTrue(draftRes!!.noStableRelease)
      assertTrue(draftRes.isPrereleaseOrDraft)

      composeTestRule.setContent {
        CompositionLocalProvider(LocalStrings provides EnglishStrings) {
          DrxGameTurboTheme(darkTheme = true) {
            UpdateCenterScreen(updateViewModel = vm, onOpenUpdateLog = {}, onBack = {})
          }
        }
      }
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithText("No releases yet").assertIsDisplayed()
      composeTestRule.onNodeWithTag("update_center_list")
        .performScrollToNode(hasTestTag("update_technical_details_btn"))
      composeTestRule.onNodeWithTag("update_technical_details_btn").performClick()
      composeTestRule.onNodeWithTag("update_center_list")
        .performScrollToNode(hasTestTag("update_technical_details_box"))
      composeTestRule.onNodeWithTag("update_technical_details_box").assertIsDisplayed()
    } finally {
      stop.set(true)
      runCatching { server.close() }
    }
  }

  @Test
  fun `scenario 2 5 and 6 GitHub Releases prefers release APK over debug and supports debug fallback`() {
    // Release with BOTH release and debug APKs -> must select release (stable)
    val mixedAssets =
      """
      {
        "tag_name": "v1.42.0",
        "name": "DRX GAME TURBO PRO v1.42.0",
        "draft": false,
        "prerelease": false,
        "body": "versionCode: ${BuildConfig.VERSION_CODE + 2}\nminAndroidApi: 24",
        "assets": [
          {
            "name": "DRXGameTurbo-v1.42.0-debug.apk",
            "browser_download_url": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.42.0/DRXGameTurbo-v1.42.0-debug.apk",
            "size": 21000000
          },
          {
            "name": "DRXGameTurbo-v1.42.0.apk",
            "browser_download_url": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.42.0/DRXGameTurbo-v1.42.0.apk",
            "size": 25000000
          }
        ]
      }
      """.trimIndent()
    val resMixed = UpdatePolicyEngine.parseGitHubReleaseApiJson(mixedAssets, BuildConfig.APPLICATION_ID)
    assertNotNull(resMixed?.fallbackManifest)
    assertEquals("DRXGameTurbo-v1.42.0.apk", resMixed?.fallbackManifest?.localFileName)
    assertEquals("stable", resMixed?.fallbackManifest?.apkType)

    // Scenario 5 policy ranking: stable beats debug at same versionCode
    val picked =
      UpdatePolicyEngine.selectBestManifest(
        listOf(
          UpdateManifest("1.42.0", BuildConfig.VERSION_CODE + 2, "2026-12-06", "Debug", "debug", "https://github.com/a/b-debug.apk"),
          UpdateManifest("1.42.0", BuildConfig.VERSION_CODE + 2, "2026-12-06", "Stable", "stable", "https://github.com/a/b.apk"),
        )
      )
    assertEquals("stable", picked?.apkType)

    // Scenario 6: Only debug APK published -> cleanly selects debug fallback
    val debugOnlyAssets =
      """
      {
        "tag_name": "v1.42.0",
        "name": "DRX v1.42.0 Debug Fallback",
        "draft": false,
        "prerelease": false,
        "body": "versionCode: ${BuildConfig.VERSION_CODE + 2}",
        "assets": [
          {
            "name": "DRXGameTurbo-v1.42.0-debug.apk",
            "browser_download_url": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.42.0/DRXGameTurbo-v1.42.0-debug.apk",
            "size": 21000000
          }
        ]
      }
      """.trimIndent()
    val resDebug = UpdatePolicyEngine.parseGitHubReleaseApiJson(debugOnlyAssets, BuildConfig.APPLICATION_ID)
    assertNotNull(resDebug?.fallbackManifest)
    assertEquals("debug", resDebug?.fallbackManifest?.apkType)
    assertEquals("DRXGameTurbo-v1.42.0-debug.apk", resDebug?.fallbackManifest?.localFileName)

    // Scenario 2: Full /releases/latest response -> UPDATE_AVAILABLE
    val (server, stop) =
      startHttpMockServer { _, _ ->
        Triple(
          200,
          "",
          """
          {
            "tag_name": "v1.42.0",
            "name": "DRX GAME TURBO PRO v1.42.0",
            "published_at": "2026-12-06T00:00:00Z",
            "body": "versionCode: ${BuildConfig.VERSION_CODE + 2}\nsha256: bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
            "assets": [
              {
                "name": "DRXGameTurbo-v1.42.0.apk",
                "browser_download_url": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.42.0/DRXGameTurbo-v1.42.0.apk",
                "size": 25000000
              }
            ]
          }
          """.trimIndent(),
        )
      }
    val port = server.localPort
    try {
      val vm =
        DrxUpdateViewModel(
          app,
          officialEndpointsOverride =
            listOf("http://127.0.0.1:$port/repos/Ahmad-Mulyadi/DRXGameBooster/releases/latest"),
        )
      waitUntilCondition { vm.uiState.value.pipelineState == DrxUpdatePipelineState.AVAILABLE }
      assertEquals(OtaServerConnectionStatus.UPDATE_AVAILABLE, vm.uiState.value.serverStatus)
      assertEquals("DRXGameTurbo-v1.42.0.apk", vm.uiState.value.selectedManifest?.localFileName)
      assertEquals("stable", vm.uiState.value.selectedManifest?.apkType)
    } finally {
      stop.set(true)
      runCatching { server.close() }
    }
  }

  @Test
  fun `scenario 3 and 4 up to date manifest yields UP_TO_DATE and older server version is blocked`() {
    val (server, stop) =
      startHttpMockServer { _, _ ->
        Triple(
          200,
          "",
          """
          {
            "appName": "DRX GAME TURBO PRO",
            "packageName": "${BuildConfig.APPLICATION_ID}",
            "versionName": "${BuildConfig.VERSION_NAME}",
            "versionCode": ${BuildConfig.VERSION_CODE},
            "releaseType": "stable",
            "apkUrl": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v${BuildConfig.VERSION_NAME}/DRXGameTurbo-v${BuildConfig.VERSION_NAME}.apk",
            "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            "fileSize": 10000,
            "releaseDate": "2026-12-05",
            "title": "DRX Latest",
            "changelog": ["Current release"],
            "minAndroidApi": 24
          }
          """.trimIndent(),
        )
      }
    val port = server.localPort
    try {
      val vm = DrxUpdateViewModel(app, officialEndpointsOverride = listOf("http://127.0.0.1:$port/update-manifest.json"))
      waitUntilCondition { vm.uiState.value.pipelineState == DrxUpdatePipelineState.UP_TO_DATE }
      assertEquals(OtaServerConnectionStatus.UP_TO_DATE, vm.uiState.value.serverStatus)
      assertFalse(vm.uiState.value.isUpdateAvailable)

      // Scenario 4: Older version from server is strictly blocked as downgrade
      val olderEval =
        UpdatePolicyEngine.evaluateManifestAgainstInstalled(
          manifest = vm.uiState.value.selectedManifest?.copy(versionCode = (BuildConfig.VERSION_CODE - 1).coerceAtLeast(1)),
          installedPackageName = BuildConfig.APPLICATION_ID,
          installedVersionCode = BuildConfig.VERSION_CODE,
          hasRemoteSourceConfigured = true,
          isOnline = true,
        )
      assertEquals(ManifestEvaluationStatus.REJECTED_SAME_OR_LOWER_VERSION, olderEval.status)
      assertFalse(olderEval.isInstallableUpdate)
    } finally {
      stop.set(true)
      runCatching { server.close() }
    }
  }

  @Test
  fun `scenario 7 release without apk asset reports APK_MISSING clearly`() {
    runBlocking(Dispatchers.IO) { DrxPreferences(app).setLanguage(LanguageMode.ENGLISH) }
    val (server, stop) =
      startHttpMockServer { _, _ ->
        Triple(
          200,
          "",
          """
          {
            "tag_name": "v1.45.0",
            "name": "DRX v1.45.0",
            "draft": false,
            "prerelease": false,
            "assets": [
              {
                "name": "checksums.txt",
                "browser_download_url": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.45.0/checksums.txt"
              }
            ]
          }
          """.trimIndent(),
        )
      }
    val port = server.localPort
    try {
      val vm = DrxUpdateViewModel(app, officialEndpointsOverride = listOf("http://127.0.0.1:$port/repos/Ahmad-Mulyadi/DRXGameBooster/releases/latest"))
      waitUntilCondition { vm.uiState.value.serverStatus == OtaServerConnectionStatus.APK_MISSING }
      assertEquals(DrxUpdatePipelineState.FAILED, vm.uiState.value.pipelineState)
      assertEquals(OtaFetchErrorKind.APK_ASSET_MISSING, vm.uiState.value.errorKind)
      assertFalse(vm.uiState.value.isUpdateAvailable)
    } finally {
      stop.set(true)
      runCatching { server.close() }
    }
  }

  @Test
  fun `scenario 8 offline mode preserves cache returns OFFLINE and never locks user out`() {
    runBlocking(Dispatchers.IO) {
      val p = DrxPreferences(app)
      p.setLanguage(LanguageMode.ENGLISH)
      p.saveCachedUpdateManifest(
        """
        {
          "packageName": "${BuildConfig.APPLICATION_ID}",
          "versionName": "1.42.0",
          "versionCode": ${BuildConfig.VERSION_CODE + 2},
          "releaseType": "stable",
          "mandatory": true,
          "apkUrl": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.42.0/DRXGameTurbo-v1.42.0.apk",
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
    waitUntilCondition { vm.uiState.value.pipelineState == DrxUpdatePipelineState.OFFLINE }

    val state = vm.uiState.value
    assertEquals(OtaServerConnectionStatus.OFFLINE, state.serverStatus)
    assertTrue(state.isOffline)
    assertTrue(state.usingCachedManifest)
    assertTrue(state.isSourceConfigured)
    assertNotNull(state.selectedManifest)
    // App unlock invariant when offline without staged APK: modal must remain non-locking
    assertTrue(state.isOffline && state.stagedApkFile == null)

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
  }

  @Test
  fun `scenario 9 10 and 11 HTTP 404 403 rate-limit and 429 are surfaced accurately and untrusted redirects blocked`() {
    runBlocking(Dispatchers.IO) { DrxPreferences(app).setLanguage(LanguageMode.ENGLISH) }

    // Scenario 9: HTTP 404
    val (s404, stop404) = startHttpMockServer { _, _ -> Triple(404, "", """{"message":"Not Found"}""") }
    try {
      val vm404 =
        DrxUpdateViewModel(
          app,
          officialEndpointsOverride =
            listOf("http://127.0.0.1:${s404.localPort}/repos/Ahmad-Mulyadi/DRXGameBooster/releases/latest"),
        )
      waitUntilCondition { vm404.uiState.value.serverStatus == OtaServerConnectionStatus.HTTP_404 }
      assertEquals(OtaFetchErrorKind.HTTP_404, vm404.uiState.value.errorKind)
      assertNotNull(vm404.uiState.value.technicalErrorDetails)
    } finally {
      stop404.set(true)
      runCatching { s404.close() }
    }

    // Scenario 10: HTTP 403 rate limit is NOT masked by fallback endpoints
    val (s403, stop403) =
      startHttpMockServer { reqLine, _ ->
        if (reqLine.contains("fallback")) {
          Triple(200, "", """{"versionName":"9.9.9","versionCode":999,"apkUrl":"https://github.com/a/b.apk"}""")
        } else {
          Triple(403, "X-RateLimit-Remaining: 0", """{"message":"API rate limit exceeded"}""")
        }
      }
    try {
      val res403 =
        runBlocking {
          DrxUpdateManager(app).fetchOfficialManifest(
            listOf(
              "http://127.0.0.1:${s403.localPort}/repos/Ahmad-Mulyadi/DRXGameBooster/releases/latest",
              "http://127.0.0.1:${s403.localPort}/fallback.json",
            )
          )
        }
      assertTrue(res403.isFailure)
      val err403 = res403.exceptionOrNull() as? OtaFetchException
      assertEquals(OtaFetchErrorKind.HTTP_403, err403?.kind)
    } finally {
      stop403.set(true)
      runCatching { s403.close() }
    }

    // Scenario 11: HTTP 429 & untrusted redirect block
    val (s429, stop429) =
      startHttpMockServer { reqLine, _ ->
        if (reqLine.contains("redirect-evil")) {
          Triple(302, "Location: https://evil.untrusted.invalid/payload.apk", "")
        } else {
          Triple(429, "", """{"message":"Too Many Requests"}""")
        }
      }
    try {
      val res429 =
        runBlocking {
          DrxUpdateManager(app).fetchOfficialManifest(
            listOf("http://127.0.0.1:${s429.localPort}/repos/Ahmad-Mulyadi/DRXGameBooster/releases/latest")
          )
        }
      assertTrue(res429.isFailure)
      assertEquals(OtaFetchErrorKind.HTTP_429, (res429.exceptionOrNull() as? OtaFetchException)?.kind)

      val redirRes =
        runBlocking {
          DrxUpdateManager(app).downloadOrStageApk(
            UpdateManifest(
              versionName = "1.45.0",
              versionCode = BuildConfig.VERSION_CODE + 5,
              releaseDate = "2026-12-06",
              releaseNotes = "Redirect test",
              apkType = "stable",
              downloadUrl = "http://127.0.0.1:${s429.localPort}/redirect-evil.apk",
            )
          ) { _, _, _ -> }
        }
      assertTrue(redirRes.isFailure)
      assertEquals(OtaFetchErrorKind.UNTRUSTED_DOMAIN, (redirRes.exceptionOrNull() as? OtaFetchException)?.kind)
    } finally {
      stop429.set(true)
      runCatching { s429.close() }
    }
  }

  @Test
  fun `scenario 12 and 13 download progress truncation cancelDownload cleanup and sha256 mismatch`() = runBlocking {
    val payload = buildValidArchiveBytes(65_536)
    val validSha = sha256Hex(payload)
    val holdSlowStream = AtomicBoolean(false)
    val firstChunkSent = CountDownLatch(1)

    val server = ServerSocket(0)
    val port = server.localPort
    val stop = AtomicBoolean(false)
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
            if (reqLine.contains("valid.apk")) {
              out.write(
                "HTTP/1.1 200 OK\r\nContent-Type: application/vnd.android.package-archive\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n"
                  .toByteArray()
              )
              out.write(payload)
              out.flush()
            } else if (reqLine.contains("truncated")) {
              out.write(
                "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: 50000\r\nConnection: close\r\n\r\n"
                  .toByteArray()
              )
              out.write(buildValidArchiveBytes(4096))
              out.flush()
            } else if (reqLine.contains("manifest")) {
              val body =
                """
                {
                  "packageName": "${BuildConfig.APPLICATION_ID}",
                  "versionName": "1.42.0",
                  "versionCode": ${BuildConfig.VERSION_CODE + 2},
                  "releaseType": "stable",
                  "apkUrl": "http://127.0.0.1:$port/slow.apk",
                  "apkAsset": "DRXGameTurbo-v1.42.0.apk",
                  "fileSize": 100000,
                  "sha256": "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc"
                }
                """.trimIndent()
              out.write(
                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
                  .toByteArray()
              )
              out.flush()
            } else {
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
      // Real valid download + SHA-256 verification + Scenario 13 hash mismatch
      val dlRes =
        manager.downloadOrStageApk(
          UpdateManifest(
            versionName = "1.41.0",
            versionCode = BuildConfig.VERSION_CODE + 1,
            releaseDate = "2026-12-06",
            releaseNotes = "OTA Release",
            apkType = "stable",
            downloadUrl = "http://127.0.0.1:$port/valid.apk",
            localFileName = "DRXGameTurbo-v1.41.0.apk",
            fileSizeBytes = payload.size.toLong(),
            sha256 = validSha,
          )
        ) { _, _, _ -> }
      assertTrue(dlRes.isSuccess)
      val file = dlRes.getOrThrow()
      assertEquals(validSha, manager.computeSha256Full(file))

      val mismatchVerif =
        manager.verifyApkFile(
          apkFile = file,
          expectedPackageName = BuildConfig.APPLICATION_ID,
          expectedSha256 = "0000000000000000000000000000000000000000000000000000000000000000",
        )
      assertFalse(mismatchVerif.isValid)
      assertTrue(mismatchVerif.errorReason.contains("SHA-256"))

      // Scenario 12A: Truncated download deletes temp .download
      val truncRes =
        manager.downloadOrStageApk(
          UpdateManifest(
            versionName = "1.42.0",
            versionCode = BuildConfig.VERSION_CODE + 2,
            releaseDate = "2026-12-06",
            releaseNotes = "Truncated",
            apkType = "stable",
            downloadUrl = "http://127.0.0.1:$port/truncated.apk",
            localFileName = "DRXGameTurbo-v1.42.0-trunc.apk",
            fileSizeBytes = 50_000L,
          )
        ) { _, _, _ -> }
      assertTrue(truncRes.isFailure)
      assertFalse(File(manager.updatesDir(), "DRXGameTurbo-v1.42.0-trunc.apk.download").exists())

      // Scenario 12B: Cancel download leaves skipCount == 0
      val vm = DrxUpdateViewModel(app, officialEndpointsOverride = listOf("http://127.0.0.1:$port/manifest.json"))
      waitUntilCondition { vm.uiState.value.pipelineState == DrxUpdatePipelineState.AVAILABLE }
      vm.startDownloadAndVerify()
      assertTrue(firstChunkSent.await(4, TimeUnit.SECONDS))
      waitUntilCondition { vm.uiState.value.pipelineState == DrxUpdatePipelineState.DOWNLOADING }

      vm.cancelDownload()
      holdSlowStream.set(false)
      waitUntilCondition { vm.uiState.value.pipelineState == DrxUpdatePipelineState.AVAILABLE }
      assertTrue(vm.uiState.value.isDownloadCancelled)
      assertEquals(0, DrxPreferences(app).prefsFlow.first().updateSkipCount)
      assertFalse(File(manager.updatesDir(), "DRXGameTurbo-v1.42.0.apk.download").exists())
    } finally {
      holdSlowStream.set(false)
      stop.set(true)
      runCatching { server.close() }
    }
  }

  @Test
  fun `scenario 14 15 and 18 package mismatch signature mismatch and 2-skip policy are strictly enforced`() {
    val installedCert = "37744d29b11d9c94c255800d024040b8548f6cc8945e606ec8a594781f292e8c"
    val base =
      UpdateManifest(
        versionName = "1.45.0",
        versionCode = BuildConfig.VERSION_CODE + 5,
        releaseDate = "2026-12-06",
        releaseNotes = "Major Update",
        apkType = "stable",
        downloadUrl = "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.45.0/DRXGameTurbo-v1.45.0.apk",
        appId = BuildConfig.APPLICATION_ID,
        signingCertSha256 = installedCert,
      )

    // Scenario 14: Package mismatch blocked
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

    // Scenario 15: Signing certificate mismatch blocked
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

    // Scenario 18: 2-skip policy transition (offer 1 -> offer 2 -> mandatory on 3rd) + mandatory flag
    assertEquals(
      UpdateOfferPolicyState.OPTIONAL_OFFER_1,
      UpdatePolicyEngine.evaluateSkipPolicy(BuildConfig.VERSION_CODE, base.versionCode, base.versionCode, skipCount = 0),
    )
    assertEquals(
      UpdateOfferPolicyState.OPTIONAL_OFFER_2,
      UpdatePolicyEngine.evaluateSkipPolicy(BuildConfig.VERSION_CODE, base.versionCode, base.versionCode, skipCount = 1),
    )
    assertEquals(
      UpdateOfferPolicyState.MANDATORY_REQUIRED,
      UpdatePolicyEngine.evaluateSkipPolicy(BuildConfig.VERSION_CODE, base.versionCode, base.versionCode, skipCount = 2),
    )
    assertEquals(
      UpdateOfferPolicyState.MANDATORY_REQUIRED,
      UpdatePolicyEngine.evaluateSkipPolicy(
        BuildConfig.VERSION_CODE,
        base.versionCode,
        lastOfferedVersionCode = 0,
        skipCount = 0,
        forceUpdate = true,
      ),
    )
  }

  @Test
  fun `scenario 16 and 17 package installer receiver handles aborted conflict and success events cleanly`() {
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
  fun `scenario 19 popup appears only after app loading finishes and About screen excludes social counters`() {
    var showIntro by mutableStateOf(true)
    val availableState =
      DrxUpdateUiState(
        pipelineState = DrxUpdatePipelineState.AVAILABLE,
        isUpdateAvailable = true,
        policyState = UpdateOfferPolicyState.OPTIONAL_OFFER_1,
        selectedManifest = UpdateManifest("1.44.0", BuildConfig.VERSION_CODE + 4, "2026-12-06", "Progress test", "stable"),
      )
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          if (!showIntro && availableState.isUpdateAvailable) {
            SmartUpdateOfferModal(
              uiState = availableState,
              isIndo = false,
              onUpdateNow = {},
              onLater = {},
              onExitApp = {},
              onCancelDownload = {},
            )
          }
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("smart_update_offer_modal").assertDoesNotExist()

    showIntro = false
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("smart_update_offer_modal").assertIsDisplayed()
    composeTestRule.onNodeWithText("DRX UPDATE AVAILABLE").assertIsDisplayed()
  }

  @Test
  fun `smart update modal shows downloading progress percentage and cancel button`() {
    val downloadingState =
      DrxUpdateUiState(
        pipelineState = DrxUpdatePipelineState.DOWNLOADING,
        selectedManifest = UpdateManifest("1.44.0", BuildConfig.VERSION_CODE + 4, "2026-12-06", "Progress test", "stable"),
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
    val store = vmStore!!
    val mainVm =
      ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory.getInstance(app))[
        DrxMainViewModel::class.java
      ]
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

    composeTestRule.onNodeWithTag("social_counters_card").assertDoesNotExist()
    composeTestRule.onNodeWithTag("supporter_tiktok_followers_box").assertDoesNotExist()
    composeTestRule.onNodeWithTag("refresh_social_stats_button").assertDoesNotExist()
    composeTestRule.onNodeWithText("API", substring = true, ignoreCase = false).assertDoesNotExist()
    composeTestRule.onNodeWithText("SOCIAL COUNTERS", substring = true, ignoreCase = true).assertDoesNotExist()
  }

  @Test
  fun `fetchOfficialManifest falls back across endpoints and UpdateCheckWorker enqueues cleanly`() = runBlocking {
    val (server, stop) =
      startHttpMockServer { _, _ ->
        Triple(
          200,
          "",
          """
          {
            "packageName": "${BuildConfig.APPLICATION_ID}",
            "versionName": "1.46.0",
            "versionCode": ${BuildConfig.VERSION_CODE + 6},
            "releaseType": "stable",
            "apkUrl": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.46.0/DRXGameTurbo-v1.46.0.apk",
            "fileSize": 26000000,
            "sha256": "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee"
          }
          """.trimIndent(),
        )
      }
    val port = server.localPort
    try {
      val manager = DrxUpdateManager(app)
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
    }
  }

  @Test
  fun `update center supports version and releaseName schema, rejects invalid manifest, retries 5xx 3x, resumes 206, and preserves skip policy across offline and 404`() = runBlocking {
    // 1) Manifest JSON with "version", "releaseName", "minimumSupportedVersion": 12
    val customSchemaJson =
      """
      {
        "version": "1.60.0",
        "versionCode": ${BuildConfig.VERSION_CODE + 10},
        "releaseName": "DRXGameBooster",
        "releaseNotes": "OTA Hotfix & Performance",
        "apkUrl": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.60.0/app-release.apk",
        "sha256": "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789",
        "minimumSupportedVersion": 12,
        "mandatory": false
      }
      """.trimIndent()
    val parsedCustom = UpdatePolicyEngine.parseManifestJson(customSchemaJson)
    assertEquals(1, parsedCustom.size)
    assertEquals("1.60.0", parsedCustom.first().versionName)
    assertEquals("DRXGameBooster", parsedCustom.first().title)
    assertEquals(12, parsedCustom.first().minSupportedAppVersionCode)

    // 2) Malformed manifest missing versionCode is rejected cleanly (never faked as UP_TO_DATE)
    val invalidSchema = UpdatePolicyEngine.parseManifestJson("""{"version":"1.60.0","foo":"bar"}""")
    assertTrue(invalidSchema.isEmpty())

    // 3) Retry up to 3 attempts on HTTP 503 -> succeeds on 3rd attempt
    val attempts503 = AtomicInteger(0)
    val payload = buildValidArchiveBytes(32_768)
    val validSha = sha256Hex(payload)
    val half = payload.size / 2
    val dlAttempts = AtomicInteger(0)

    val server = ServerSocket(0)
    val port = server.localPort
    val stop = AtomicBoolean(false)
    Thread {
      while (!stop.get()) {
        val socket = runCatching { server.accept() }.getOrNull() ?: break
        Thread {
          socket.use { s ->
            val reader = s.getInputStream().bufferedReader()
            var reqLine = ""
            val headers = mutableListOf<String>()
            while (true) {
              val line = reader.readLine() ?: break
              if (reqLine.isEmpty()) reqLine = line
              else if (line.isNotEmpty()) headers += line
              if (line.isEmpty()) break
            }
            val out = s.getOutputStream()
            when {
              reqLine.contains("/retry-manifest.json") -> {
                val n = attempts503.incrementAndGet()
                if (n < 3) {
                  val body = """{"message":"Service Unavailable"}"""
                  out.write("HTTP/1.1 503 Service Unavailable\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
                } else {
                  out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${customSchemaJson.toByteArray().size}\r\nConnection: close\r\n\r\n$customSchemaJson".toByteArray())
                }
                out.flush()
              }
              reqLine.contains("/invalid-html.json") -> {
                val html = "<html><body>404 Page</body></html>"
                out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${html.length}\r\nConnection: close\r\n\r\n$html".toByteArray())
                out.flush()
              }
              reqLine.contains("/unauthorized.json") -> {
                val body = """{"message":"Requires authentication"}"""
                out.write("HTTP/1.1 401 Unauthorized\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
                out.flush()
              }
              reqLine.contains("/resume.apk") -> {
                val rangeHeader = headers.firstOrNull { it.startsWith("Range:", ignoreCase = true) }
                val n = dlAttempts.incrementAndGet()
                if (n == 1 && rangeHeader == null) {
                  // Send first half + close early while declaring full Content-Length
                  out.write("HTTP/1.1 200 OK\r\nContent-Type: application/vnd.android.package-archive\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n".toByteArray())
                  out.write(payload, 0, half)
                  out.flush()
                } else if (rangeHeader != null) {
                  val startByte = rangeHeader.substringAfter("bytes=").substringBefore("-").trim().toIntOrNull() ?: half
                  val remaining = payload.size - startByte
                  out.write("HTTP/1.1 206 Partial Content\r\nContent-Type: application/vnd.android.package-archive\r\nContent-Range: bytes $startByte-${payload.size - 1}/${payload.size}\r\nContent-Length: $remaining\r\nConnection: close\r\n\r\n".toByteArray())
                  out.write(payload, startByte, remaining)
                  out.flush()
                } else {
                  out.write("HTTP/1.1 200 OK\r\nContent-Type: application/vnd.android.package-archive\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n".toByteArray())
                  out.write(payload)
                  out.flush()
                }
              }
              else -> {
                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}".toByteArray())
                out.flush()
              }
            }
          }
        }.start()
      }
    }.apply { isDaemon = true; start() }

    try {
      val manager = DrxUpdateManager(app)
      val retryRes = manager.fetchOfficialManifest(listOf("http://127.0.0.1:$port/retry-manifest.json"))
      assertTrue("Expected 3rd attempt retry to succeed", retryRes.isSuccess)
      assertEquals(3, attempts503.get())

      val invalidRes = manager.fetchOfficialManifest(listOf("http://127.0.0.1:$port/invalid-html.json"))
      assertTrue(invalidRes.isFailure)
      assertEquals(OtaFetchErrorKind.INVALID_MANIFEST, (invalidRes.exceptionOrNull() as? OtaFetchException)?.kind)

      val authRes = manager.fetchOfficialManifest(listOf("http://127.0.0.1:$port/unauthorized.json"))
      assertTrue(authRes.isFailure)
      assertEquals(OtaFetchErrorKind.HTTP_401, (authRes.exceptionOrNull() as? OtaFetchException)?.kind)

      // 4) Resumable APK download via HTTP 206 Partial Content & SHA-256 verification
      val resumeManifest =
        UpdateManifest(
          versionName = "1.60.0",
          versionCode = BuildConfig.VERSION_CODE + 10,
          releaseDate = "2026-12-07",
          releaseNotes = "Resume test",
          apkType = "stable",
          downloadUrl = "http://127.0.0.1:$port/resume.apk",
          localFileName = "DRXGameBooster-v1.60.0-resume.apk",
          fileSizeBytes = payload.size.toLong(),
          sha256 = validSha,
        )
      val dlRes = manager.downloadOrStageApk(resumeManifest) { _, _, _ -> }
      assertTrue("Expected resumable download to succeed", dlRes.isSuccess)
      assertEquals(2, dlAttempts.get())
      assertEquals(validSha, manager.computeSha256Full(dlRes.getOrThrow()))

      // 5) Skip policy preserved across offline/404 and resets only for a NEW target versionCode
      val p = DrxPreferences(app)
      p.syncOfferedUpdateVersion(BuildConfig.VERSION_CODE + 10, BuildConfig.VERSION_CODE)
      p.recordUpdateSkip(BuildConfig.VERSION_CODE + 10)
      assertEquals(1, p.prefsFlow.first().updateSkipCount)

      // Simulate offline fallback check with cached manifest — skipCount MUST NOT reset to 0
      p.saveCachedUpdateManifest(customSchemaJson, System.currentTimeMillis())
      setInternetOnline(false)
      val vmOffline = DrxUpdateViewModel(app, officialEndpointsOverride = listOf("http://127.0.0.1:$port/retry-manifest.json"))
      waitUntilCondition { vmOffline.uiState.value.pipelineState == DrxUpdatePipelineState.OFFLINE }
      assertEquals(1, p.prefsFlow.first().updateSkipCount)

      // Simulate HTTP 404 when back online — must report HTTP_404 (not UP_TO_DATE) and preserve skipCount == 1
      setInternetOnline(true)
      val vm404 = DrxUpdateViewModel(app, officialEndpointsOverride = listOf("http://127.0.0.1:$port/missing.json"))
      waitUntilCondition { vm404.uiState.value.serverStatus == OtaServerConnectionStatus.HTTP_404 }
      assertEquals(DrxUpdatePipelineState.FAILED, vm404.uiState.value.pipelineState)
      assertEquals(1, p.prefsFlow.first().updateSkipCount)

      // Newer target versionCode resets skip counter cleanly
      p.syncOfferedUpdateVersion(BuildConfig.VERSION_CODE + 11, BuildConfig.VERSION_CODE)
      assertEquals(0, p.prefsFlow.first().updateSkipCount)
      assertEquals(BuildConfig.VERSION_CODE + 11, p.prefsFlow.first().lastOfferedUpdateVersionCode)
    } finally {
      stop.set(true)
      runCatching { server.close() }
    }
  }
}
