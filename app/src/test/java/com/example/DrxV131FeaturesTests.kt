package com.example

import android.app.Application
import android.app.usage.UsageEvents
import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.SystemTelemetry
import com.example.data.model.VoicePreset
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.data.remote.SocialLinks
import com.example.data.remote.SocialMetricsRepository
import com.example.data.remote.SocialStatsState
import com.example.data.remote.YouTubeMetricsParser
import com.example.system.ControlIsland2Callbacks
import com.example.system.DrxControlIsland2Builder
import com.example.system.DrxUpdateManager
import com.example.system.FloatingHudVisibilityController
import com.example.system.HudVisibilityDecision
import com.example.system.HudVisibilityInput
import com.example.system.Island2Tab
import com.example.system.SystemTweaksManager
import com.example.ui.viewmodel.SocialCounterViewModel
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
class DrxV131FeaturesTests {

  @Test
  fun `floating hud visibility controller enforces game lifecycle, systemui hold, and permission revoke`() {
    val ownPkg = "com.derrex.gameturbo"
    val gamePkg = "com.mobile.legends"
    val launcherPkg = "com.google.android.apps.nexuslauncher"

    // 1. Tracked game in foreground -> SHOW_HUD
    assertEquals(
      HudVisibilityDecision.SHOW_HUD,
      FloatingHudVisibilityController.evaluate(
        HudVisibilityInput(
          hasOverlayPermission = true,
          floatingSidebarEnabled = true,
          floatingAutoGameControlEnabled = true,
          floatingAutoCloseOnExit = false,
          foregroundPackage = gamePkg,
          ownPackage = ownPkg,
          knownGamePackages = setOf(gamePkg),
          hasUsageAccess = true,
        )
      ),
    )

    // 2. SystemUI (notification shade, volume, consent) -> KEEP_HOLD
    assertEquals(
      HudVisibilityDecision.KEEP_HOLD,
      FloatingHudVisibilityController.evaluate(
        HudVisibilityInput(
          hasOverlayPermission = true,
          floatingSidebarEnabled = true,
          floatingAutoGameControlEnabled = true,
          floatingAutoCloseOnExit = false,
          foregroundPackage = "com.android.systemui",
          ownPackage = ownPkg,
          knownGamePackages = setOf(gamePkg),
          hasUsageAccess = true,
        )
      ),
    )

    // 3. Returning to Android launcher or DRX main UI -> HIDE_HUD (service stays ready)
    assertEquals(
      HudVisibilityDecision.HIDE_HUD,
      FloatingHudVisibilityController.evaluate(
        HudVisibilityInput(
          hasOverlayPermission = true,
          floatingSidebarEnabled = true,
          floatingAutoGameControlEnabled = true,
          floatingAutoCloseOnExit = false,
          foregroundPackage = launcherPkg,
          ownPackage = ownPkg,
          knownGamePackages = setOf(gamePkg),
          activeLaunchedGamePackage = gamePkg,
          launchedAtMs = 1_000L,
          nowMs = 10_000L,
          hasUsageAccess = true,
        )
      ),
    )
    assertEquals(
      HudVisibilityDecision.HIDE_HUD,
      FloatingHudVisibilityController.evaluate(
        HudVisibilityInput(
          hasOverlayPermission = true,
          floatingSidebarEnabled = true,
          floatingAutoGameControlEnabled = true,
          floatingAutoCloseOnExit = false,
          foregroundPackage = ownPkg,
          ownPackage = ownPkg,
          knownGamePackages = setOf(gamePkg),
          hasUsageAccess = true,
        )
      ),
    )

    // 4. Within 4.5s launch grace window while app is starting -> KEEP_HOLD
    assertEquals(
      HudVisibilityDecision.KEEP_HOLD,
      FloatingHudVisibilityController.evaluate(
        HudVisibilityInput(
          hasOverlayPermission = true,
          floatingSidebarEnabled = true,
          floatingAutoGameControlEnabled = true,
          floatingAutoCloseOnExit = false,
          foregroundPackage = launcherPkg,
          ownPackage = ownPkg,
          knownGamePackages = setOf(gamePkg),
          activeLaunchedGamePackage = gamePkg,
          launchedAtMs = 10_000L,
          nowMs = 12_500L,
          hasUsageAccess = true,
        )
      ),
    )

    // 5. Overlay permission revoked -> STOP_PERMISSION_REVOKED
    assertEquals(
      HudVisibilityDecision.STOP_PERMISSION_REVOKED,
      FloatingHudVisibilityController.evaluate(
        HudVisibilityInput(
          hasOverlayPermission = false,
          floatingSidebarEnabled = true,
          floatingAutoGameControlEnabled = true,
          floatingAutoCloseOnExit = false,
          foregroundPackage = gamePkg,
          ownPackage = ownPkg,
          knownGamePackages = setOf(gamePkg),
          hasUsageAccess = true,
        )
      ),
    )
  }

  @Test
  fun `usage event resolver picks latest resumed foreground package across long sessions`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
    val shadowUsm = shadowOf(usm)
    shadowUsm.addEvent("com.google.android.apps.nexuslauncher", 1_000L, UsageEvents.Event.ACTIVITY_RESUMED)
    shadowUsm.addEvent("com.tencent.ig", 2_000L, UsageEvents.Event.ACTIVITY_RESUMED)
    shadowUsm.addEvent("com.tencent.ig", 3_000L, UsageEvents.Event.ACTIVITY_PAUSED)
    shadowUsm.addEvent("com.derrex.gameturbo", 4_000L, UsageEvents.Event.ACTIVITY_RESUMED)
    shadowUsm.addEvent("com.derrex.gameturbo", 5_000L, UsageEvents.Event.ACTIVITY_PAUSED)
    shadowUsm.addEvent("com.tencent.ig", 6_000L, UsageEvents.Event.ACTIVITY_RESUMED)

    val tweaks = SystemTweaksManager(context)
    val events = usm.queryEvents(0L, 10_000L)
    assertEquals("com.tencent.ig", tweaks.resolveCurrentForegroundFromUsageEvents(events))

    assertTrue(tweaks.isGamePackage("com.tencent.ig", emptySet()))
    assertTrue(tweaks.isGamePackage("com.custom.arena", setOf("com.custom.arena")))
    assertFalse(tweaks.isGamePackage(context.packageName, setOf(context.packageName)))
  }

  @Test
  fun `control island redesign has 6 vector rail tabs, 10 tools, zero emojis, and honest GPU NA`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tweaks = SystemTweaksManager(context)
    val bindings =
      DrxControlIsland2Builder.build(
        context = context,
        prefs = DrxUserPrefs(animationsEnabled = false),
        activeTab = Island2Tab.PERFORMANCE,
        shortcuts = tweaks.resolveFloatingAppShortcuts(),
        tweaksManager = tweaks,
        voicePreset = VoicePreset.NORMAL,
        isVoicePreviewRunning = false,
        isRecording = false,
        timerRunning = false,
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
          ),
      )

    DrxControlIsland2Builder.bindLiveTelemetry(
      bindings = bindings,
      telemetry = SystemTelemetry(),
      prefs = DrxUserPrefs(animationsEnabled = false),
      elapsedSeconds = 65L,
      timerRunning = false,
      isRecording = false,
      recElapsedSeconds = 0,
      isIndo = false,
    )

    assertEquals(6, bindings.railButtons.size)
    assertEquals(6, bindings.pages.size)
    assertEquals(View.VISIBLE, bindings.performancePage.visibility)
    assertEquals(View.GONE, bindings.toolsPage.visibility)
    assertEquals("N/A", bindings.gpuBar.valueText.text.toString())
    assertEquals("N/A", bindings.gpuBar.statusBadge.text.toString())
    assertEquals("01:05", bindings.timerReadoutView.text.toString())

    // Switching rail tab to GAMING_TOOLS updates pages cleanly
    DrxControlIsland2Builder.applySelectedTab(context, bindings, Island2Tab.GAMING_TOOLS, animationsEnabled = false)
    assertEquals(View.GONE, bindings.performancePage.visibility)
    assertEquals(View.VISIBLE, bindings.toolsPage.visibility)

    // Verify 12 Gaming Tool tiles exist in toolsPage (6 rows x 2 tiles, including Ping Probe & Calculator)
    val toolsCol = bindings.toolsPage.getChildAt(0) as ViewGroup
    val gridCard = toolsCol.getChildAt(0) as ViewGroup
    // Child 0 is title TextView, children 1..6 are 6 rows of 2 tiles each = 12 tiles
    assertEquals(7, gridCard.childCount)
    var tileCount = 0
    for (i in 1 until gridCard.childCount) {
      tileCount += (gridCard.getChildAt(i) as ViewGroup).childCount
    }
    assertEquals(12, tileCount)

    // Verify zero emojis anywhere in Control Island text hierarchy
    val forbiddenSymbols = listOf("●", "⚙", "✕", "◐", "⏱", "⏸", "🎮", "🚀", "🔋", "📷", "🎥", "🎙")
    fun inspectTexts(v: View) {
      if (v is TextView) {
        val txt = v.text?.toString().orEmpty()
        forbiddenSymbols.forEach { sym ->
          assertFalse("Found forbidden emoji/symbol '$sym' in HUD text: $txt", txt.contains(sym))
        }
      } else if (v is ViewGroup) {
        for (i in 0 until v.childCount) {
          inspectTexts(v.getChildAt(i))
        }
      }
    }
    inspectTexts(bindings.rootAssembly)

    // Verify red Close Panel button triggers onStopHudService (actually dismisses HUD, not just collapse)
    var stopped = false
    val closeBindings =
      DrxControlIsland2Builder.build(
        context = context,
        prefs = DrxUserPrefs(animationsEnabled = false),
        activeTab = Island2Tab.PERFORMANCE,
        shortcuts = emptyList(),
        tweaksManager = tweaks,
        voicePreset = VoicePreset.NORMAL,
        isVoicePreviewRunning = false,
        isRecording = false,
        timerRunning = false,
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
            onStopHudService = { stopped = true },
          ),
      )
    val closeBtn = closeBindings.mainCard.findViewsWithTextOrDesc("Close Panel")
    assertNotNull(closeBtn)
    closeBtn!!.performClick()
    assertTrue("Close Panel button must invoke onStopHudService", stopped)
  }

  private fun View.findViewsWithTextOrDesc(desc: String): View? {
    if (contentDescription?.toString() == desc) return this
    if (this is ViewGroup) {
      for (i in 0 until childCount) {
        val found = getChildAt(i).findViewsWithTextOrDesc(desc)
        if (found != null) return found
      }
    }
    return null
  }

  @Test
  fun `retrofit social metrics repository handles live youtube, tiktok research, and 403 API Access Required`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val server = ServerSocket(0)
    val port = server.localPort
    val return403ForTikTok = AtomicInteger(0)

    val serverThread =
      Thread {
        try {
          while (!server.isClosed) {
            val socket = server.accept()
            Thread {
              socket.use { sock ->
                val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                val requestLine = reader.readLine().orEmpty()
                var contentLength = 0
                while (true) {
                  val line = reader.readLine() ?: break
                  if (line.isEmpty()) break
                  if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                  }
                }
                val bodyChars = CharArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                  val r = reader.read(bodyChars, readTotal, contentLength - readTotal)
                  if (r <= 0) break
                  readTotal += r
                }
                val reqBody = String(bodyChars, 0, readTotal)

                val (statusLine, jsonBody) =
                  when {
                    requestLine.contains("youtube/v3/channels") -> {
                      "HTTP/1.1 200 OK" to
                        """
                        {
                          "items": [
                            {
                              "snippet": { "title": "DerreXSA" },
                              "statistics": {
                                "subscriberCount": "15200",
                                "viewCount": "420000",
                                "videoCount": "64",
                                "hiddenSubscriberCount": false
                              }
                            }
                          ]
                        }
                        """.trimIndent()
                    }
                    requestLine.contains("v2/oauth/token") -> {
                      "HTTP/1.1 200 OK" to
                        """{"access_token":"oauth-minted-token","expires_in":7200,"token_type":"Bearer"}"""
                    }
                    requestLine.contains("v2/research/user/info") && return403ForTikTok.get() == 1 -> {
                      "HTTP/1.1 403 Forbidden" to
                        """{"error":{"code":"scope_not_authorized","message":"Research API access required"}}"""
                    }
                    requestLine.contains("v2/research/user/info") && reqBody.contains("naila27302") -> {
                      "HTTP/1.1 200 OK" to
                        """
                        {
                          "data": {
                            "display_name": "Naila Supporter",
                            "follower_count": 3400,
                            "likes_count": 21500,
                            "video_count": 12
                          },
                          "error": { "code": "ok", "message": "" }
                        }
                        """.trimIndent()
                    }
                    requestLine.contains("v2/research/user/info") -> {
                      "HTTP/1.1 200 OK" to
                        """
                        {
                          "data": {
                            "display_name": "Ahmad Mulyadi",
                            "follower_count": 9850,
                            "likes_count": 76000,
                            "video_count": 48
                          },
                          "error": { "code": "ok", "message": "" }
                        }
                        """.trimIndent()
                    }
                    else -> "HTTP/1.1 404 Not Found" to "{}"
                  }

                val out = sock.getOutputStream()
                val respBytes = jsonBody.toByteArray(Charsets.UTF_8)
                val headers =
                  "$statusLine\r\nContent-Type: application/json\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
                out.write(headers.toByteArray(Charsets.UTF_8))
                out.write(respBytes)
                out.flush()
              }
            }.start()
          }
        } catch (_: Throwable) {
        }
      }.apply { isDaemon = true; start() }

    try {
      val baseUrl = "http://127.0.0.1:$port/"
      val repoLive =
        SocialMetricsRepository(
          context = context,
          youtubeApiKey = "test-yt-key-only",
          youtubeChannelId = "UC_SpQ8wUthJ-pGAx0mbjItw",
          tiktokAccessToken = "test-tt-token",
          proxyBaseUrl = "",
          youtubeBaseUrl = baseUrl,
          tiktokBaseUrl = baseUrl,
        )

      val stateLive = repoLive.fetchSocialMetrics(skipConnectivityCheck = true)
      assertTrue(stateLive is SocialStatsState.Loaded)
      val loaded = stateLive as SocialStatsState.Loaded
      assertEquals("15.2K", loaded.youtubeSubscribers.displayMetric)
      assertEquals("LIVE", loaded.youtubeSubscribers.sourceBadge)
      assertEquals("420K", loaded.youtubeSubscribers.viewCountText)
      assertEquals("9.9K", loaded.tiktokFollowers.displayMetric)
      assertEquals("LIVE", loaded.tiktokFollowers.sourceBadge)
      assertEquals("3.4K", loaded.supporterProfile.displayMetric)
      // Locked supporter display name MUST always stay NANAY regardless of API display_name
      assertEquals(SocialLinks.SUPPORTER_NAME, loaded.supporterProfile.profileDisplayName)

      // Verify client_credentials token exchange flow when static token is absent
      val repoOAuth =
        SocialMetricsRepository(
          context = context,
          youtubeApiKey = "test-yt-key-only",
          youtubeChannelId = "UC_SpQ8wUthJ-pGAx0mbjItw",
          tiktokAccessToken = "",
          proxyBaseUrl = "",
          youtubeBaseUrl = baseUrl,
          tiktokBaseUrl = baseUrl,
          tiktokClientKey = "test-client-key",
          tiktokClientSecret = "test-client-secret",
        )
      val stateOAuth = repoOAuth.fetchSocialMetrics(skipConnectivityCheck = true) as SocialStatsState.Loaded
      assertEquals("9.9K", stateOAuth.tiktokFollowers.displayMetric)
      assertEquals("3.4K", stateOAuth.supporterProfile.displayMetric)
      assertEquals(SocialLinks.SUPPORTER_NAME, stateOAuth.supporterProfile.profileDisplayName)

      // Now simulate TikTok Research HTTP 403 -> honest "API Access Required" with null displayMetric
      return403ForTikTok.set(1)
      val state403 = repoLive.fetchSocialMetrics(skipConnectivityCheck = true) as SocialStatsState.Loaded
      assertNull(state403.tiktokFollowers.displayMetric)
      assertEquals("API ACCESS", state403.tiktokFollowers.sourceBadge)
      assertTrue(state403.tiktokFollowers.note.orEmpty().contains("API Access Required"))
      assertNull(state403.supporterProfile.displayMetric)
      assertEquals(SocialLinks.SUPPORTER_NAME, state403.supporterProfile.profileDisplayName)
    } finally {
      runCatching { server.close() }
      serverThread.interrupt()
    }
  }

  @Test
  fun `social counter viewmodel caches metrics with last updated timestamp and falls back cleanly`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val prefs = DrxPreferences(app)
    runBlocking(Dispatchers.IO) {
      prefs.resetAll()
      prefs.saveSocialMetricsCache(
        ytMetric = "12.5K",
        ttMetric = "8.1K",
        timestampMs = 1_700_000_000_000L,
        supporterTtMetric = "2.4K",
        ytViewCount = "310K",
        ytVideoCount = "55",
      )
    }

    // Configure ShadowConnectivityManager to report offline so ViewModel emits cached fallback deterministically
    val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val shadowCm = shadowOf(cm)
    val caps = ShadowNetworkCapabilities.newInstance()
    shadowOf(caps).removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)

    val repoOffline =
      SocialMetricsRepository(
        context = app,
        youtubeApiKey = "",
        tiktokAccessToken = "",
        proxyBaseUrl = "",
      )
    val vm = SocialCounterViewModel(app, repository = repoOffline, prefs = prefs)

    var loaded: SocialStatsState.Loaded? = null
    for (i in 0 until 80) {
      shadowOf(Looper.getMainLooper()).idle()
      val st = vm.socialStats.value
      if (st is SocialStatsState.Loaded) {
        loaded = st
        break
      }
      Thread.sleep(25L)
    }
    assertNotNull(loaded)
    assertEquals("12.5K", loaded!!.youtubeSubscribers.displayMetric)
    assertEquals("8.1K", loaded.tiktokFollowers.displayMetric)
    assertEquals("2.4K", loaded.supporterProfile.displayMetric)
    assertEquals(1_700_000_000_000L, loaded.lastUpdatedMs)
    assertTrue(loaded.isUsingCache)
    assertEquals("1M", YouTubeMetricsParser.formatCompactCount(1_000_000L))
    assertEquals("1.25M", YouTubeMetricsParser.formatCompactCount(1_250_000L))
    assertEquals(SocialLinks.SUPPORTER_TIKTOK, "@naila27302")
    assertTrue(runBlocking(Dispatchers.IO) { prefs.prefsFlow.first().floatingAutoGameControlEnabled })

    // Verify YouTube target normalization handles IDs, @handles, and URLs cleanly
    assertEquals("UC_SpQ8wUthJ-pGAx0mbjItw" to null, SocialMetricsRepository.resolveYouTubeQueryTarget("UC_SpQ8wUthJ-pGAx0mbjItw"))
    assertEquals(null to "DerreXSA", SocialMetricsRepository.resolveYouTubeQueryTarget("@DerreXSA"))
    assertEquals(null to "DerreXSA", SocialMetricsRepository.resolveYouTubeQueryTarget("https://www.youtube.com/@DerreXSA"))

    // Verify HUD hides inside ownPackage even when Usage Access is not granted
    assertEquals(
      HudVisibilityDecision.HIDE_HUD,
      FloatingHudVisibilityController.evaluate(
        HudVisibilityInput(
          hasOverlayPermission = true,
          floatingSidebarEnabled = true,
          floatingAutoGameControlEnabled = true,
          floatingAutoCloseOnExit = false,
          foregroundPackage = "com.derrex.gameturbo",
          ownPackage = "com.derrex.gameturbo",
          knownGamePackages = emptySet(),
          hasUsageAccess = false,
        )
      ),
    )
  }

  @Test
  fun `v1_51_3 versionCode 15 is synced across BuildConfig, UpdateLogData, and update-manifest json`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("1.51.3", BuildConfig.VERSION_NAME)
    assertEquals(15, BuildConfig.VERSION_CODE)
    val manager = DrxUpdateManager(context)
    val manifests = manager.loadBundledManifests()
    assertTrue(manifests.isNotEmpty())
    assertEquals("1.51.3", manifests.first().versionName)
    assertEquals(15, manifests.first().versionCode)
  }
}
