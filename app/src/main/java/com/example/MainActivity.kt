package com.example

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.InfoLiveFilter
import com.example.data.model.LanguageMode
import com.example.data.model.SessionGuardAlertType
import com.example.data.model.UpdateOfferPolicyState
import com.example.data.remote.DrxControlSyncState
import com.example.i18n.LocalStrings
import com.example.i18n.stringsFor
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AnnouncementCenterScreen
import com.example.ui.screens.BoosterScreen
import com.example.ui.screens.CrashAnalyzerScreen
import com.example.ui.screens.CustomizationScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeviceMonitorScreen
import com.example.ui.screens.DiagnosticHistoryScreen
import com.example.ui.screens.DiagnosticReportScreen
import com.example.ui.screens.DisplayTouchScreen
import com.example.ui.screens.DownloadCenterScreen
import com.example.ui.screens.DrxAiStudioScreen
import com.example.ui.screens.DrxBoostAnimationOverlay
import com.example.ui.screens.DrxBotScreen
import com.example.ui.screens.DrxCinematicIntroOverlay
import com.example.ui.screens.DrxLiveAnnouncementModal
import com.example.ui.screens.DrxMaintenanceScreen
import com.example.ui.screens.FloatingSidebarScreen
import com.example.ui.screens.GameActivityCenterScreen
import com.example.ui.screens.GameCompatibilityScreen
import com.example.ui.screens.GameDetailStatsScreen
import com.example.ui.screens.GameEventTrackerScreen
import com.example.ui.screens.GameLaunchOverlay
import com.example.ui.screens.GameNotificationViewerScreen
import com.example.ui.screens.GameProfileAutomationScreen
import com.example.ui.screens.GameResourceReportScreen
import com.example.ui.screens.GamesScreen
import com.example.ui.screens.GamingAssistantScreen
import com.example.ui.screens.GamingFocusModeScreen
import com.example.ui.screens.GamingHealthScreen
import com.example.ui.screens.LagDetectiveScreen
import com.example.ui.screens.MediaGalleryScreen
import com.example.ui.screens.NetworkToolsScreen
import com.example.ui.screens.NotificationInsightsScreen
import com.example.ui.screens.PerformanceEngineScreen
import com.example.ui.screens.PreGameCheckModal
import com.example.ui.screens.PreGameCheckScreen
import com.example.ui.screens.PremiumScreen
import com.example.ui.screens.ProfileHubScreen
import com.example.ui.screens.ProfilesScreen
import com.example.ui.screens.ScreenRecorderScreen
import com.example.ui.screens.ScreenshotScreen
import com.example.ui.screens.SecurityPrivacyScreen
import com.example.ui.screens.SessionGuardScreen
import com.example.ui.screens.SessionIntelligenceScreen
import com.example.ui.screens.SessionRecapModal
import com.example.ui.screens.SessionRecapScreen
import com.example.ui.screens.SessionTimelineScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartStorageInspectorScreen
import com.example.ui.screens.SmartUpdateOfferModal
import com.example.ui.screens.SoundCenterScreen
import com.example.ui.screens.StabilityWatchScreen
import com.example.ui.screens.StatisticsScreen
import com.example.ui.screens.StreakPetScreen
import com.example.ui.screens.ThermalGuardScreen
import com.example.ui.screens.ToolRoutes
import com.example.ui.screens.ToolsHubScreen
import com.example.ui.screens.TouchResponseTestScreen
import com.example.ui.screens.UpdateCenterScreen
import com.example.ui.screens.UpdateLogScreen
import com.example.ui.screens.UpdateNewsScreen
import com.example.ui.screens.UtilitiesScreen
import com.example.ui.screens.VoiceStudioScreen
import com.example.ui.theme.DrxAetherBackground
import com.example.ui.theme.DrxCustomNavigationBar
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxLogoBadge
import com.example.ui.theme.DrxMotionTokens
import com.example.ui.theme.DrxNavItemUi
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.LocalDrxColors
import com.example.system.DrxImageUtils
import com.example.system.configureAppCheck
import com.example.data.remote.GoogleSignInManager
import com.example.ui.viewmodel.DrxAiViewModel
import com.example.ui.viewmodel.DrxDiagnosticsViewModel
import com.example.ui.viewmodel.DrxMainViewModel
import com.example.ui.viewmodel.DrxNotificationsViewModel
import com.example.ui.viewmodel.DrxPremiumViewModel
import com.example.ui.viewmodel.DrxStreakPetViewModel
import com.example.ui.viewmodel.DrxToolsViewModel
import com.example.ui.viewmodel.DrxUpdateViewModel
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MainRoutes {
  const val HOME = "home"
  const val GAMES = "games"
  const val TOOLS = "tools"
  const val PROFILE = "profile"
  const val SETTINGS = "settings"
  const val ABOUT = "about"
  const val UPDATE_LOG = "update_log"
  const val ANNOUNCEMENT_CENTER = "announcement_center"
  const val CUSTOMIZATION = "customization"
  const val GAME_DETAIL_STATS = "game_detail_stats/{packageName}"

  fun gameDetailStatsRoute(packageName: String): String =
    "game_detail_stats/${Uri.encode(packageName)}"
}

private data class NavTab(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

class MainActivity : ComponentActivity() {
  private var mainViewModelRef: DrxMainViewModel? = null
  private var notificationsViewModelRef: DrxNotificationsViewModel? = null
  private var updateViewModelRef: DrxUpdateViewModel? = null
  private val pendingDeepRoute = mutableStateOf<String?>(null)
  private var wasOutsideAppWithFloating = false

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    pendingDeepRoute.value = intent?.getStringExtra("open_route") ?: intent?.dataString
    enableEdgeToEdge()
    setContent {
      val mainViewModel: DrxMainViewModel = viewModel()
      val toolsViewModel: DrxToolsViewModel = viewModel()
      val diagnosticsViewModel: DrxDiagnosticsViewModel = viewModel()
      val notificationsViewModel: DrxNotificationsViewModel = viewModel()
      val updateViewModel: DrxUpdateViewModel = viewModel()
      val aiViewModel: DrxAiViewModel = viewModel()
      val streakPetViewModel: DrxStreakPetViewModel = viewModel()
      mainViewModelRef = mainViewModel
      notificationsViewModelRef = notificationsViewModel
      updateViewModelRef = updateViewModel

      val prefs by mainViewModel.userPrefs.collectAsStateWithLifecycle()
      val strings = remember(prefs.language) { stringsFor(prefs.language) }
      val routeToOpen by pendingDeepRoute
      val baseDensity = LocalDensity.current
      val scaledDensity =
        remember(baseDensity, prefs.textScalePreset) {
          Density(baseDensity.density, baseDensity.fontScale * prefs.textScalePreset.scale)
        }

      CompositionLocalProvider(LocalStrings provides strings, LocalDensity provides scaledDensity) {
        DrxGameTurboTheme(
          darkTheme = prefs.darkMode,
          themePreset = prefs.themePreset,
          customAccentArgb = prefs.customAccentArgb,
        ) {
          DrxRootShell(
            mainViewModel = mainViewModel,
            toolsViewModel = toolsViewModel,
            diagnosticsViewModel = diagnosticsViewModel,
            notificationsViewModel = notificationsViewModel,
            updateViewModel = updateViewModel,
            aiViewModel = aiViewModel,
            streakPetViewModel = streakPetViewModel,
            pendingDeepRoute = routeToOpen,
            onConsumeDeepRoute = { pendingDeepRoute.value = null },
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    (intent.getStringExtra("open_route") ?: intent.dataString)?.let { pendingDeepRoute.value = it }
  }

  override fun onStop() {
    super.onStop()
    if (!isChangingConfigurations) {
      mainViewModelRef?.onHostAppBackgrounded()
    }
  }

  override fun onResume() {
    super.onResume()
    mainViewModelRef?.onHostAppResumed()
    mainViewModelRef?.reconcileInstalledPackages()
    mainViewModelRef?.refreshSystemStates()
    mainViewModelRef?.syncAnnouncementSchedule(false)
    mainViewModelRef?.syncRemoteControl(forcePopupCheck = false)
    notificationsViewModelRef?.refreshNotificationAccess()
    updateViewModelRef?.refreshInstallPermissionState()
    updateViewModelRef?.checkForUpdatesAuto(forceRefresh = false)
  }

  override fun onDestroy() {
    if (isFinishing && !isChangingConfigurations) {
      mainViewModelRef?.onHostAppDestroyed()
    }
    super.onDestroy()
  }
}

@Composable
fun DrxRootShell(
  mainViewModel: DrxMainViewModel,
  toolsViewModel: DrxToolsViewModel,
  diagnosticsViewModel: DrxDiagnosticsViewModel,
  notificationsViewModel: DrxNotificationsViewModel,
  updateViewModel: DrxUpdateViewModel,
  aiViewModel: DrxAiViewModel = viewModel(),
  streakPetViewModel: DrxStreakPetViewModel = viewModel(),
  pendingDeepRoute: String? = null,
  onConsumeDeepRoute: () -> Unit = {},
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val navController = rememberNavController()
  val activity = LocalActivity.current

  val prefs by mainViewModel.userPrefs.collectAsStateWithLifecycle()
  val telemetry by mainViewModel.telemetry.collectAsStateWithLifecycle()
  val telemetryHistory by mainViewModel.telemetryHistory.collectAsStateWithLifecycle()
  val games by mainViewModel.games.collectAsStateWithLifecycle()
  val allTrackedGames by mainViewModel.allTrackedGames.collectAsStateWithLifecycle()
  val installedApps by mainViewModel.installedApps.collectAsStateWithLifecycle()
  val isScanningGames by mainViewModel.isScanningGames.collectAsStateWithLifecycle()
  val allSessions by mainViewModel.allSessions.collectAsStateWithLifecycle()
  val appUsage by mainViewModel.appUsageStats.collectAsStateWithLifecycle()
  val isBoosting by mainViewModel.isBoosting.collectAsStateWithLifecycle()
  val boostReport by mainViewModel.lastBoostReport.collectAsStateWithLifecycle()
  val activeSession by mainViewModel.activeSession.collectAsStateWithLifecycle()
  val permissionStates by mainViewModel.permissionStates.collectAsStateWithLifecycle()
  val launchState by mainViewModel.launchState.collectAsStateWithLifecycle()
  val announcementHistory by mainViewModel.announcementHistory.collectAsStateWithLifecycle()
  val systemGameUsageMap by mainViewModel.systemGameUsageMap.collectAsStateWithLifecycle()
  val globalStats by mainViewModel.globalStats.collectAsStateWithLifecycle()
  val isMonitoringActive by mainViewModel.isDeviceMonitoringActive.collectAsStateWithLifecycle()
  val notificationCountsByPackage by mainViewModel.notificationCountsByPackage.collectAsStateWithLifecycle()
  val allNotifications by notificationsViewModel.allNotifications.collectAsStateWithLifecycle()
  val unreadGameNotifsCount = remember(allNotifications) { allNotifications.count { !it.isRead } }
  val updateUiState by updateViewModel.uiState.collectAsStateWithLifecycle()
  val preGameCheckReport by mainViewModel.preGameCheckReport.collectAsStateWithLifecycle()
  val pendingPreGameLaunch by mainViewModel.pendingPreGameLaunch.collectAsStateWithLifecycle()
  val boostAnimVisible by mainViewModel.boostAnimationVisible.collectAsStateWithLifecycle()
  val boostStageIndex by mainViewModel.boostStageIndex.collectAsStateWithLifecycle()
  val boostReadyToPlay by mainViewModel.boostReadyToPlay.collectAsStateWithLifecycle()
  val latestSessionRecap by mainViewModel.latestSessionRecap.collectAsStateWithLifecycle()
  val sessionGuardAlert by mainViewModel.sessionGuardAlert.collectAsStateWithLifecycle()
  val activePopupAnnouncement by mainViewModel.activePopupAnnouncement.collectAsStateWithLifecycle()
  val maintenanceDismissedThisSession by mainViewModel.maintenanceDismissedThisSession.collectAsStateWithLifecycle()
  val controlSyncState by mainViewModel.controlSyncState.collectAsStateWithLifecycle()
  val startupEngineState by mainViewModel.startupEngineState.collectAsStateWithLifecycle()
  val streakPetUiState by streakPetViewModel.uiState.collectAsStateWithLifecycle()

  val customWallpaperBitmap by
    produceState<ImageBitmap?>(initialValue = null, key1 = prefs.customWallpaperPath) {
      val path = prefs.customWallpaperPath
      value =
        if (path.isBlank()) {
          null
        } else {
          withContext(Dispatchers.IO) {
            DrxImageUtils.decodeSampledImageBitmap(path, maxWidthPx = 1080, maxHeightPx = 1920)
          }
        }
    }

  val context = LocalContext.current
  val authScope = rememberCoroutineScope()
  var currentAuthUser by remember { mutableStateOf(runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()) }
  DisposableEffect(Unit) {
    val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
    val listener =
      FirebaseAuth.AuthStateListener { firebaseAuth ->
        currentAuthUser = firebaseAuth.currentUser
      }
    auth?.addAuthStateListener(listener)
    onDispose { auth?.removeAuthStateListener(listener) }
  }
  LaunchedEffect(Unit) {
    if (currentAuthUser == null) {
      GoogleSignInManager.attemptAutoSignIn(context = context, scope = authScope)
    }
  }
  val currentAuthUid = currentAuthUser?.uid
  val signedInEmail = if (currentAuthUser != null) "linked" else null
  val premiumViewModel: DrxPremiumViewModel =
    key(currentAuthUid ?: "signed_out") {
      viewModel(
        key = currentAuthUid ?: "signed_out",
        factory = DrxPremiumViewModel.factory(context, currentAuthUid),
      )
    }
  val isPremiumActive by premiumViewModel.isPremiumUnlocked.collectAsStateWithLifecycle()
  val isPermanentVip by premiumViewModel.isPermanentVip.collectAsStateWithLifecycle()
  val isLowRamDevice =
    remember(context) {
      (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }
  val adaptiveConfig =
    remember(prefs.adaptiveDeviceMode, context) {
      com.example.system.DrxPerformanceEngine.resolveAdaptiveRuntimeConfig(context, prefs.adaptiveDeviceMode)
    }
  LaunchedEffect(adaptiveConfig.isLowEndOptimized) {
    DrxImageUtils.configureMemoryBudget(adaptiveConfig.isLowEndOptimized)
  }
  val effectiveAnimationsEnabled = prefs.animationsEnabled && !adaptiveConfig.reduceMotion
  val effectiveLowRam = isLowRamDevice || startupEngineState.deviceProfile.isLowRamDevice || adaptiveConfig.isLowEndOptimized

  val handleDrxActionUrl: (String) -> Unit = { rawUrl ->
    val target = rawUrl.trim()
    if (target.isNotBlank()) {
      if (target.startsWith("https://", ignoreCase = true)) {
        runCatching {
          val viewIntent = Intent(Intent.ACTION_VIEW, target.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
          context.startActivity(viewIntent)
        }
      } else {
        val cleanedFull = target.removePrefix("drx://").trim().trimStart('/')
        val cleaned = cleanedFull.substringBefore('?')
        val querySection =
          cleanedFull.substringAfter('?', "")
            .split('&')
            .firstOrNull { it.startsWith("section=", ignoreCase = true) }
            ?.substringAfter('=')
        val resolvedRoute =
          when (cleaned.lowercase()) {
            "announcements", "announcement_center", "announcement" -> MainRoutes.ANNOUNCEMENT_CENTER
            "updates", "update_center", "tool_update_center" -> ToolRoutes.UPDATE_CENTER
            "update_news", "news", "tool_update_news" -> ToolRoutes.UPDATE_NEWS
            "assistant", "gaming_assistant", "tool_gaming_assistant" -> ToolRoutes.GAMING_ASSISTANT
            "drxbot", "bot", "chat", "tool_drxbot" -> ToolRoutes.DRXBOT
            "ai_studio", "image_studio", "studio", "tool_ai_studio" -> ToolRoutes.AI_STUDIO
            "security", "security_privacy", "privacy", "tool_security_privacy" -> ToolRoutes.SECURITY_PRIVACY
            "lag", "lag_detective", "tool_lag_detective" -> ToolRoutes.LAG_DETECTIVE
            "performance_engine", "perf_engine", "tool_performance_engine" -> ToolRoutes.PERFORMANCE_ENGINE
            "network", "tool_network" -> ToolRoutes.NETWORK
            "booster", "tool_booster" -> ToolRoutes.BOOSTER
            "storage", "storage_inspector", "tool_storage_inspector" -> ToolRoutes.STORAGE_INSPECTOR
            "session", "session_intelligence", "tool_session_intelligence" -> ToolRoutes.SESSION_INTELLIGENCE
            "customization", "tool_customization" -> MainRoutes.CUSTOMIZATION
            "settings" -> MainRoutes.SETTINGS
            "voice", "voice_studio", "tool_voice" -> ToolRoutes.VOICE
            "premium", "vip", "pro", "tool_premium" -> ToolRoutes.PREMIUM
            "streak_pet", "pet", "companion", "tool_streak_pet" -> {
              if (!querySection.isNullOrBlank()) {
                com.example.data.model.PetSectionTab.entries
                  .find { it.id.equals(querySection, ignoreCase = true) }
                  ?.let { streakPetViewModel.selectSection(it) }
              }
              ToolRoutes.STREAK_PET
            }
            "profile" -> MainRoutes.PROFILE
            "home" -> MainRoutes.HOME
            "games" -> MainRoutes.GAMES
            "tools" -> MainRoutes.TOOLS
            else -> target
          }
        runCatching {
          navController.navigate(resolvedRoute) { launchSingleTop = true }
        }
      }
    }
  }

  val showIntro = !startupEngineState.hasDismissedToDashboard
  LaunchedEffect(Unit) {
    mainViewModel.startStartupEngineIfNeeded(
      updateViewModel = updateViewModel,
      toolsViewModel = toolsViewModel,
      notificationsViewModel = notificationsViewModel,
    )
  }

  LaunchedEffect(prefs.preferredDisplayModeId, activity) {
    val act = activity
    if (act != null && prefs.preferredDisplayModeId > 0) {
      mainViewModel.tweaksManager.applyPreferredDisplayMode(act, prefs.preferredDisplayModeId)
    }
  }

  LaunchedEffect(pendingDeepRoute) {
    if (!pendingDeepRoute.isNullOrBlank()) {
      handleDrxActionUrl(pendingDeepRoute)
      onConsumeDeepRoute()
    }
  }

  val navTabs =
    listOf(
      NavTab(MainRoutes.HOME, strings.navHome, Icons.Filled.Home, Icons.Outlined.Home),
      NavTab(MainRoutes.GAMES, strings.navGames, Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports),
      NavTab(MainRoutes.TOOLS, strings.navTools, Icons.Filled.Build, Icons.Outlined.Build),
      NavTab(ToolRoutes.VOICE, strings.navVoiceStudio, Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq),
      NavTab(MainRoutes.SETTINGS, strings.navSettings, Icons.Filled.Settings, Icons.Outlined.Settings),
    )

  val bottomTabRoutes =
    remember {
      setOf(
        MainRoutes.HOME,
        MainRoutes.GAMES,
        MainRoutes.TOOLS,
        ToolRoutes.VOICE,
        MainRoutes.SETTINGS,
      )
    }

  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDest = backStackEntry?.destination

  val navigateTab: (String) -> Unit = { route ->
    runCatching {
      navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
      }
    }
  }

  val navItemsUi =
    navTabs.map { tab ->
      val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
      DrxNavItemUi(
        route = tab.route,
        label = tab.label,
        selectedIcon = tab.selectedIcon,
        unselectedIcon = tab.unselectedIcon,
        selected = selected,
        onClick = { navigateTab(tab.route) },
      )
    }

  val isHighThermalOrRam =
    telemetry.thermalStatusCode >= 2 ||
      telemetry.batteryInfo.temperatureC >= 41.0f ||
      telemetry.memoryInfo.usedPercent >= 85f
  val isMainTab = currentDest?.route in bottomTabRoutes

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isWideScreen = maxWidth >= 600.dp

    DrxAetherBackground(
      animationsEnabled = effectiveAnimationsEnabled,
      showParticles = isMainTab && adaptiveConfig.enableParticles,
      isHighLoad = isHighThermalOrRam,
      modifier = Modifier.fillMaxSize(),
    ) {
      Scaffold(
        contentWindowInsets =
          if (isWideScreen) WindowInsets.safeDrawing
          else WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
          if (!isWideScreen) {
            DrxCustomNavigationBar(items = navItemsUi)
          }
        },
      ) { innerPadding ->
      Row(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
      ) {
        if (isWideScreen) {
          NavigationRail(
            containerColor = drxColors.secondaryBg,
            modifier = Modifier.fillMaxHeight(),
          ) {
            Spacer(Modifier.height(12.dp))
            DrxLogoBadge(size = 38.dp)
            Spacer(Modifier.height(16.dp))
            navTabs.forEach { tab ->
              val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTab(tab.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = drxColors.electricBlue,
                    selectedTextColor = drxColors.electricBlue,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = drxColors.electricBlue.copy(alpha = 0.16f),
                  ),
                modifier = Modifier.testTag("nav_rail_${tab.route}"),
              )
            }
          }
        }

        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.TopCenter,
        ) {
          val wallpaperBmp = customWallpaperBitmap
          if (wallpaperBmp != null) {
            Image(
              bitmap = wallpaperBmp,
              contentDescription = null,
              contentScale = ContentScale.Crop,
              alpha = 0.20f,
              modifier = Modifier.fillMaxSize(),
            )
            Box(
              modifier =
                Modifier
                  .fillMaxSize()
                  .background(MaterialTheme.colorScheme.background.copy(alpha = 0.72f))
            )
          }
          val animDur = if (effectiveAnimationsEnabled) 200 else 50
          NavHost(
            navController = navController,
            startDestination = MainRoutes.HOME,
            enterTransition = {
              fadeIn(tween(animDur)) +
                slideInHorizontally(tween(animDur)) { if (effectiveAnimationsEnabled) it / 20 else 0 }
            },
            exitTransition = {
              fadeOut(tween(animDur)) +
                slideOutHorizontally(tween(animDur)) { if (effectiveAnimationsEnabled) -it / 20 else 0 }
            },
            popEnterTransition = {
              fadeIn(tween(animDur)) +
                slideInHorizontally(tween(animDur)) { if (effectiveAnimationsEnabled) -it / 20 else 0 }
            },
            popExitTransition = {
              fadeOut(tween(animDur)) +
                slideOutHorizontally(tween(animDur)) { if (effectiveAnimationsEnabled) it / 20 else 0 }
            },
            modifier = Modifier.widthIn(max = 860.dp).fillMaxSize(),
          ) {
            composable(MainRoutes.HOME) {
              LaunchedEffect(Unit) {
                updateViewModel.checkForUpdatesAuto(forceRefresh = false)
              }
              DashboardScreen(
                telemetry = telemetry,
                prefs = prefs,
                games = games,
                isBoosting = isBoosting,
                boostReport = boostReport,
                activeSession = activeSession,
                viewModel = mainViewModel,
                onNavigateGames = { navigateTab(MainRoutes.GAMES) },
                onNavigateProfile = { navigateTab(MainRoutes.PROFILE) },
                onNavigateSettings = { navController.navigate(MainRoutes.SETTINGS) },
                onNavigateTool = { route -> navController.navigate(route) },
                onNavigateUpdateLog = { navController.navigate(MainRoutes.UPDATE_LOG) },
                onNavigateTools = { navigateTab(MainRoutes.TOOLS) },
                globalStats = globalStats,
                onOpenGameStats = { pkg -> navController.navigate(MainRoutes.gameDetailStatsRoute(pkg)) },
                onOpenCustomization = { navController.navigate(MainRoutes.CUSTOMIZATION) },
                updateUiState = updateUiState,
                unreadGameNotifsCount = unreadGameNotifsCount,
                onDownloadUpdate = {
                  if (updateUiState.pipelineState == DrxUpdatePipelineState.READY_TO_INSTALL) {
                    updateViewModel.installVerifiedApk()
                  } else {
                    updateViewModel.startDownloadAndVerify()
                  }
                  navController.navigate(ToolRoutes.UPDATE_CENTER) { launchSingleTop = true }
                },
                onLaterUpdate = { updateViewModel.skipCurrentUpdateOffer() },
                isPremiumActive = isPremiumActive,
                isPermanentVip = isPermanentVip,
                onOpenPremium = { navController.navigate(ToolRoutes.PREMIUM) { launchSingleTop = true } },
                streakPetSnapshot = streakPetUiState.snapshot,
                onOpenStreakPet = { navController.navigate(ToolRoutes.STREAK_PET) { launchSingleTop = true } },
              )
            }
            composable(MainRoutes.GAMES) {
              GamesScreen(
                games = games,
                sessions = allSessions,
                installedApps = installedApps,
                isScanning = isScanningGames,
                isGridView = prefs.gamesGridView,
                viewModel = mainViewModel,
                systemUsageMap = systemGameUsageMap,
                notificationCountsByPackage = notificationCountsByPackage,
                onOpenGameStats = { pkg -> navController.navigate(MainRoutes.gameDetailStatsRoute(pkg)) },
                onOpenAutomation = { pkg -> navController.navigate("${ToolRoutes.PROFILE_AUTOMATION}/${Uri.encode(pkg)}") },
              )
            }
            composable(MainRoutes.TOOLS) {
              val recorderState by com.example.system.ScreenRecorderStateHolder.state.collectAsStateWithLifecycle()
              ToolsHubScreen(
                onNavigateTool = { route -> navController.navigate(route) },
                prefs = prefs,
                isRecording = recorderState.isRecording,
                isMonitoringActive = isMonitoringActive,
                unreadNotifsCount = unreadGameNotifsCount,
                isPremiumActive = isPremiumActive,
                isPermanentVip = isPermanentVip,
              )
            }
            composable(MainRoutes.PROFILE) {
              ProfileHubScreen(
                prefs = prefs,
                sessions = allSessions,
                appUsage = appUsage,
                viewModel = mainViewModel,
                onOpenAllProfiles = { navController.navigate(ToolRoutes.PROFILES) },
                onOpenAllStats = { navController.navigate(ToolRoutes.STATS) },
                onOpenSettings = { navigateTab(MainRoutes.SETTINGS) },
                onOpenAbout = { navController.navigate(MainRoutes.ABOUT) },
                onOpenCustomization = { navController.navigate(MainRoutes.CUSTOMIZATION) },
                isPremiumActive = isPremiumActive,
                isPermanentVip = isPermanentVip,
                signedInEmail = signedInEmail,
                onOpenPremium = { navController.navigate(ToolRoutes.PREMIUM) { launchSingleTop = true } },
                streakPetSnapshot = streakPetUiState.snapshot,
                onOpenStreakPet = { navController.navigate(ToolRoutes.STREAK_PET) { launchSingleTop = true } },
                onBack = { navController.popBackStack() },
              )
            }
            composable(MainRoutes.SETTINGS) {
              val prevRoute = navController.previousBackStackEntry?.destination?.route
              val canPopSettings = prevRoute != null && prevRoute !in bottomTabRoutes
              SettingsScreen(
                prefs = prefs,
                permissionStates = permissionStates,
                viewModel = mainViewModel,
                onOpenSidebarSettings = { navController.navigate(ToolRoutes.SIDEBAR) },
                onOpenAbout = { navController.navigate(MainRoutes.ABOUT) },
                onOpenAnnouncementCenter = { navController.navigate(MainRoutes.ANNOUNCEMENT_CENTER) },
                onOpenCustomization = { navController.navigate(MainRoutes.CUSTOMIZATION) },
                onOpenGameNotifications = { navController.navigate(ToolRoutes.GAME_NOTIFICATIONS) },
                onOpenUpdateCenter = { navController.navigate(ToolRoutes.UPDATE_CENTER) },
                isMonitoringActive = isMonitoringActive,
                onToggleMonitoring = { mainViewModel.setDeviceMonitoringActive(it) },
                onOpenDeviceMonitor = { navController.navigate(ToolRoutes.MONITOR) },
                onOpenCaptureStudio = { navController.navigate(ToolRoutes.SCREENSHOT) },
                onOpenProRecorder = { navController.navigate(ToolRoutes.SCREEN_RECORDER) },
                onOpenStorageInspector = { navController.navigate(ToolRoutes.STORAGE_INSPECTOR) },
                onOpenMediaGallery = { navController.navigate(ToolRoutes.MEDIA_GALLERY) },
                onOpenSecurityPrivacy = { navController.navigate(ToolRoutes.SECURITY_PRIVACY) },
                onOpenProfileHub = { navController.navigate(MainRoutes.PROFILE) },
                isPremiumActive = isPremiumActive,
                isPermanentVip = isPermanentVip,
                signedInEmail = signedInEmail,
                onOpenPremium = { navController.navigate(ToolRoutes.PREMIUM) { launchSingleTop = true } },
                onOpenStreakPet = { navController.navigate(ToolRoutes.STREAK_PET) { launchSingleTop = true } },
                onBack = if (canPopSettings) { { navController.popBackStack() } } else null,
              )
            }
            composable(MainRoutes.CUSTOMIZATION) {
              CustomizationScreen(
                prefs = prefs,
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.CUSTOMIZATION) {
              CustomizationScreen(
                prefs = prefs,
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(
              route = MainRoutes.GAME_DETAIL_STATS,
              arguments = listOf(navArgument("packageName") { type = NavType.StringType }),
            ) { entry ->
              val encodedPkg = entry.arguments?.getString("packageName").orEmpty()
              val pkg = Uri.decode(encodedPkg)
              GameDetailStatsScreen(
                packageName = pkg,
                prefs = prefs,
                games = allTrackedGames,
                sessions = allSessions,
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
                notificationCount = notificationCountsByPackage[pkg] ?: 0,
                onOpenNotifications = { navController.navigate(ToolRoutes.GAME_NOTIFICATIONS) },
                onOpenMediaGallery = { navController.navigate(ToolRoutes.MEDIA_GALLERY) },
              )
            }
            composable(MainRoutes.ABOUT) {
              AboutScreen(
                prefs = prefs,
                viewModel = mainViewModel,
                onOpenUpdateLog = { navController.navigate(MainRoutes.UPDATE_LOG) },
                onOpenUpdateCenter = { navController.navigate(ToolRoutes.UPDATE_CENTER) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(MainRoutes.UPDATE_LOG) {
              UpdateNewsScreen(
                updateViewModel = updateViewModel,
                mainViewModel = mainViewModel,
                aiViewModel = aiViewModel,
                initialFilter = InfoLiveFilter.UPDATE_LOG,
                onOpenUpdateCenter = { navController.navigate(ToolRoutes.UPDATE_CENTER) { launchSingleTop = true } },
                onOpenAnnouncementSettings = { navController.navigate("announcement_settings") { launchSingleTop = true } },
                onOpenRoute = { route -> handleDrxActionUrl(route) },
                onOpenExternalUrl = { url -> handleDrxActionUrl(url) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(MainRoutes.ANNOUNCEMENT_CENTER) {
              UpdateNewsScreen(
                updateViewModel = updateViewModel,
                mainViewModel = mainViewModel,
                aiViewModel = aiViewModel,
                initialFilter = InfoLiveFilter.ANNOUNCEMENTS,
                onOpenUpdateCenter = { navController.navigate(ToolRoutes.UPDATE_CENTER) { launchSingleTop = true } },
                onOpenAnnouncementSettings = { navController.navigate("announcement_settings") { launchSingleTop = true } },
                onOpenRoute = { route -> handleDrxActionUrl(route) },
                onOpenExternalUrl = { url -> handleDrxActionUrl(url) },
                onBack = { navController.popBackStack() },
              )
            }
            composable("announcement_settings") {
              AnnouncementCenterScreen(
                prefs = prefs,
                history = announcementHistory,
                viewModel = mainViewModel,
                onOpenActionUrl = { handleDrxActionUrl(it) },
                onBack = { navController.popBackStack() },
              )
            }

            composable(ToolRoutes.PERFORMANCE_ENGINE) {
              PerformanceEngineScreen(
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.BOOSTER) {
              BoosterScreen(
                telemetry = telemetry,
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.SIDEBAR) {
              FloatingSidebarScreen(
                prefs = prefs,
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.NETWORK) {
              NetworkToolsScreen(
                telemetry = telemetry,
                toolsViewModel = toolsViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.DISPLAY) {
              DisplayTouchScreen(
                telemetry = telemetry,
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
                onOpenProRecorder = { navController.navigate(ToolRoutes.SCREEN_RECORDER) },
                onOpenTouchTest = { navController.navigate(ToolRoutes.TOUCH_TEST) },
              )
            }
            composable(ToolRoutes.SOUND) {
              SoundCenterScreen(
                toolsViewModel = toolsViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.VOICE) {
              val prevRoute = navController.previousBackStackEntry?.destination?.route
              val canPopVoice = prevRoute != null && prevRoute !in bottomTabRoutes
              VoiceStudioScreen(
                prefs = prefs,
                mainViewModel = mainViewModel,
                toolsViewModel = toolsViewModel,
                onBack = if (canPopVoice) { { navController.popBackStack() } } else null,
              )
            }
            composable(ToolRoutes.MONITOR) {
              DeviceMonitorScreen(
                telemetry = telemetry,
                history = telemetryHistory,
                onBack = { navController.popBackStack() },
                isMonitoringActive = isMonitoringActive,
                onToggleMonitoring = { mainViewModel.setDeviceMonitoringActive(it) },
              )
            }
            composable(ToolRoutes.PROFILES) {
              ProfilesScreen(
                prefs = prefs,
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.UTILITIES) {
              UtilitiesScreen(
                prefs = prefs,
                toolsViewModel = toolsViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.STATS) {
              val prevRoute = navController.previousBackStackEntry?.destination?.route
              val canPopStats = prevRoute != null
              StatisticsScreen(
                sessions = allSessions,
                onBack = if (canPopStats) { { navController.popBackStack() } } else null,
                globalStats = globalStats,
                onOpenGameStats = { pkg -> navController.navigate(MainRoutes.gameDetailStatsRoute(pkg)) },
                onGrantUsageAccess = { mainViewModel.tweaksManager.openUsageAccessSettings() },
                onClearHistory = { mainViewModel.clearHistory() },
                onRefreshStats = { mainViewModel.refreshSystemStates() },
              )
            }
            composable(ToolRoutes.LAG_DETECTIVE) {
              LagDetectiveScreen(
                diagnosticsViewModel = diagnosticsViewModel,
                onOpenHistory = { navController.navigate(ToolRoutes.DIAGNOSTIC_HISTORY) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.CRASH_ANALYZER) {
              CrashAnalyzerScreen(
                games = games,
                installedApps = installedApps,
                sessions = allSessions,
                diagnosticsViewModel = diagnosticsViewModel,
                onOpenHistory = { navController.navigate(ToolRoutes.DIAGNOSTIC_HISTORY) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.GAMING_HEALTH) {
              GamingHealthScreen(
                diagnosticsViewModel = diagnosticsViewModel,
                onOpenHistory = { navController.navigate(ToolRoutes.DIAGNOSTIC_HISTORY) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.SCREEN_RECORDER) {
              ScreenRecorderScreen(
                diagnosticsViewModel = diagnosticsViewModel,
                onOpenGallery = { navController.navigate(ToolRoutes.MEDIA_GALLERY) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.MEDIA_GALLERY) {
              MediaGalleryScreen(
                diagnosticsViewModel = diagnosticsViewModel,
                onBack = { navController.popBackStack() },
                onOpenStorageInspector = { navController.navigate(ToolRoutes.STORAGE_INSPECTOR) },
              )
            }
            composable(ToolRoutes.DIAGNOSTIC_HISTORY) {
              DiagnosticHistoryScreen(
                diagnosticsViewModel = diagnosticsViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.DOWNLOAD_CENTER) {
              DownloadCenterScreen(
                diagnosticsViewModel = diagnosticsViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.GAME_NOTIFICATIONS) {
              GameNotificationViewerScreen(
                notificationsViewModel = notificationsViewModel,
                mainViewModel = mainViewModel,
                installedApps = installedApps,
                onOpenInsights = { navController.navigate(ToolRoutes.NOTIFICATION_INSIGHTS) },
                onOpenEvents = { navController.navigate(ToolRoutes.GAME_EVENTS) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.NOTIFICATION_INSIGHTS) {
              NotificationInsightsScreen(
                notificationsViewModel = notificationsViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.GAME_EVENTS) {
              GameEventTrackerScreen(
                notificationsViewModel = notificationsViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.ACTIVITY_CENTER) {
              val prevRoute = navController.previousBackStackEntry?.destination?.route
              val canPopActivity = prevRoute != null && prevRoute !in bottomTabRoutes
              GameActivityCenterScreen(
                notificationsViewModel = notificationsViewModel,
                globalStats = globalStats,
                onNavigateRoute = { route -> navController.navigate(route) },
                onOpenGameStats = { pkg -> navController.navigate(MainRoutes.gameDetailStatsRoute(pkg)) },
                recentSessions = allSessions,
                onBack = if (canPopActivity) { { navController.popBackStack() } } else null,
              )
            }
            composable(ToolRoutes.UPDATE_CENTER) {
              UpdateCenterScreen(
                updateViewModel = updateViewModel,
                onOpenUpdateLog = { navController.navigate(MainRoutes.UPDATE_LOG) },
                onOpenUpdateNews = { navController.navigate(ToolRoutes.UPDATE_NEWS) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.UPDATE_NEWS) {
              UpdateNewsScreen(
                updateViewModel = updateViewModel,
                mainViewModel = mainViewModel,
                aiViewModel = aiViewModel,
                initialFilter = InfoLiveFilter.ALL,
                onOpenUpdateCenter = { navController.navigate(ToolRoutes.UPDATE_CENTER) { launchSingleTop = true } },
                onOpenAnnouncementSettings = { navController.navigate("announcement_settings") { launchSingleTop = true } },
                onOpenRoute = { route -> handleDrxActionUrl(route) },
                onOpenExternalUrl = { url -> handleDrxActionUrl(url) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.SESSION_INTELLIGENCE) {
              SessionIntelligenceScreen(
                viewModel = mainViewModel,
                onOpenGameStats = { pkg -> navController.navigate(MainRoutes.gameDetailStatsRoute(pkg)) },
                onBack = { navController.popBackStack() },
                onOpenSessionRecap = { navController.navigate(ToolRoutes.SESSION_RECAP) },
              )
            }
            composable(ToolRoutes.STABILITY_WATCH) {
              StabilityWatchScreen(
                diagnosticsViewModel = diagnosticsViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.SESSION_TIMELINE) {
              SessionTimelineScreen(
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.RESOURCE_REPORT) {
              GameResourceReportScreen(
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.PROFILE_AUTOMATION) {
              GameProfileAutomationScreen(
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(
              route = "${ToolRoutes.PROFILE_AUTOMATION}/{packageName}",
              arguments = listOf(navArgument("packageName") { type = NavType.StringType }),
            ) { entry ->
              val pkg = Uri.decode(entry.arguments?.getString("packageName").orEmpty())
              GameProfileAutomationScreen(
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
                initialPackageName = pkg.takeIf { it.isNotBlank() },
              )
            }
            composable(ToolRoutes.PRE_GAME_CHECK) {
              PreGameCheckScreen(
                viewModel = mainViewModel,
                onOpenTool = { r -> navController.navigate(r) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.TOUCH_TEST) {
              TouchResponseTestScreen(
                language = prefs.language,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.FOCUS_MODE) {
              GamingFocusModeScreen(
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.SCREENSHOT) {
              ScreenshotScreen(
                diagnosticsViewModel = diagnosticsViewModel,
                onOpenGallery = { navController.navigate(ToolRoutes.MEDIA_GALLERY) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.THERMAL_GUARD) {
              ThermalGuardScreen(
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.SESSION_RECAP) {
              SessionRecapScreen(
                viewModel = mainViewModel,
                onOpenTimeline = { navController.navigate(ToolRoutes.SESSION_TIMELINE) },
                onOpenGallery = { navController.navigate(ToolRoutes.MEDIA_GALLERY) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.STORAGE_INSPECTOR) {
              SmartStorageInspectorScreen(
                diagnosticsViewModel = diagnosticsViewModel,
                games = games,
                onOpenGallery = { navController.navigate(ToolRoutes.MEDIA_GALLERY) },
                onOpenRecorder = { navController.navigate(ToolRoutes.SCREEN_RECORDER) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.COMPATIBILITY_CHECK) {
              GameCompatibilityScreen(
                diagnosticsViewModel = diagnosticsViewModel,
                telemetry = telemetry,
                permissionStates = permissionStates,
                games = games,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.SESSION_GUARD) {
              SessionGuardScreen(
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.DIAGNOSTIC_REPORT) {
              DiagnosticReportScreen(
                diagnosticsViewModel = diagnosticsViewModel,
                games = games,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.GAMING_ASSISTANT) {
              GamingAssistantScreen(
                viewModel = mainViewModel,
                onNavigateRoute = { handleDrxActionUrl(it) },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.SECURITY_PRIVACY) {
              SecurityPrivacyScreen(
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.DRXBOT) {
              DrxBotScreen(
                aiViewModel = aiViewModel,
                telemetry = telemetry,
                language = prefs.language,
                onOpenAiStudio = { navController.navigate(ToolRoutes.AI_STUDIO) { launchSingleTop = true } },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.AI_STUDIO) {
              DrxAiStudioScreen(
                aiViewModel = aiViewModel,
                isPremiumActive = isPremiumActive,
                language = prefs.language,
                onOpenPremium = { navController.navigate(ToolRoutes.PREMIUM) { launchSingleTop = true } },
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.PREMIUM) {
              PremiumScreen(
                prefs = prefs,
                premiumViewModel = premiumViewModel,
                onBack = { navController.popBackStack() },
              )
            }
            composable(ToolRoutes.STREAK_PET) {
              StreakPetScreen(
                viewModel = streakPetViewModel,
                onNavigateGames = { navigateTab(MainRoutes.GAMES) },
                onBack = { navController.popBackStack() },
              )
            }
          }
        }
      }
    }
    }

    // Functional DRX SMART STARTUP ENGINE Overlay (non-skippable; reflects real 4-stage init)
    val isIndo = prefs.language == LanguageMode.INDONESIAN
    val isStartupReady = startupEngineState.isMandatoryReady
    val effectiveStartupProgress = startupEngineState.progress
    val effectiveStartupStageLabel =
      if (isStartupReady) {
        "DRX SYSTEM READY"
      } else {
        if (isIndo) {
          "${startupEngineState.currentStageTitleId} • ${startupEngineState.currentItemLabelId}"
        } else {
          "${startupEngineState.currentStageTitleEn} • ${startupEngineState.currentItemLabelEn}"
        }
      }

    AnimatedVisibility(
      visible = showIntro,
      enter = fadeIn(tween(120)),
      exit = fadeOut(tween(260)),
    ) {
      DrxCinematicIntroOverlay(
        animationsEnabled = effectiveAnimationsEnabled,
        isLowRamDevice = effectiveLowRam,
        loadingProgress = effectiveStartupProgress,
        loadingStageLabel = effectiveStartupStageLabel,
        isReadyToEnter = isStartupReady,
        startupState = startupEngineState,
        onFinished = { mainViewModel.markStartupTransitionComplete() },
        onRetry = {
          mainViewModel.retryStartupEngine(
            updateViewModel = updateViewModel,
            toolsViewModel = toolsViewModel,
            notificationsViewModel = notificationsViewModel,
          )
        },
        onContinueFallback = { mainViewModel.continueStartupDespiteTimeout() },
      )
    }

    // Cinematic Game Launch Animation Overlay
    val activeLaunchState = launchState
    AnimatedVisibility(
      visible = activeLaunchState != null,
      enter = fadeIn(),
      exit = fadeOut(),
    ) {
      if (activeLaunchState != null) {
        GameLaunchOverlay(
          state = activeLaunchState,
          quality = prefs.launchAnimationQuality,
          soundEnabled = prefs.launchSoundEnabled,
          onSkip = { mainViewModel.completePendingLaunch() },
          onAnimationCompleted = { mainViewModel.completePendingLaunch() },
          onRetry = { failedGame -> mainViewModel.startGameLaunch(failedGame, activity) },
          onDismissError = { mainViewModel.dismissLaunchError() },
        )
      }
    }

    // Smart Update Offer Policy Modal (Offers 1 & 2 optional; Offer 3 mandatory blocking)
    // Never lock the app when installed version >= target, server errors (HTTP 404), offline, or APK asset missing.
    val installedVc =
      remember(updateUiState.selectedManifest, updateUiState.pipelineState) {
        updateViewModel.updateManager.getInstalledVersionCode()
      }
    val updateTarget = updateUiState.selectedManifest
    val hasHealthyUpdatePipeline =
      updateUiState.pipelineState == DrxUpdatePipelineState.AVAILABLE ||
        updateUiState.pipelineState == DrxUpdatePipelineState.READY_TO_INSTALL ||
        updateUiState.pipelineState == DrxUpdatePipelineState.DOWNLOADING ||
        updateUiState.pipelineState == DrxUpdatePipelineState.VERIFYING ||
        updateUiState.pipelineState == DrxUpdatePipelineState.INSTALLING
    val hasUsableApkPayload =
      (updateTarget?.downloadUrl?.isNotBlank() == true) ||
        (updateUiState.stagedApkFile?.exists() == true)
    val hasBlockingFetchError =
      updateUiState.errorKind != com.example.system.OtaFetchErrorKind.NONE ||
        updateUiState.isOffline
    val isMandatoryOffer =
      !hasBlockingFetchError &&
        hasUsableApkPayload &&
        updateUiState.policyState == UpdateOfferPolicyState.MANDATORY_REQUIRED
    val isOptionalOffer =
      !hasBlockingFetchError &&
        hasUsableApkPayload &&
        (updateUiState.policyState == UpdateOfferPolicyState.OPTIONAL_OFFER_1 ||
          updateUiState.policyState == UpdateOfferPolicyState.OPTIONAL_OFFER_2)
    val isOnUpdateCenter = currentDest?.route == ToolRoutes.UPDATE_CENTER
    val shouldShowUpdateModal =
      !showIntro &&
        hasHealthyUpdatePipeline &&
        hasUsableApkPayload &&
        !hasBlockingFetchError &&
        updateUiState.isUpdateAvailable &&
        updateTarget != null &&
        updateTarget.versionCode > installedVc &&
        (isMandatoryOffer || (isOptionalOffer && !updateUiState.dialogDismissedThisSession && !isOnUpdateCenter))

    if (shouldShowUpdateModal) {
      SmartUpdateOfferModal(
        uiState = updateUiState,
        isIndo = prefs.language == LanguageMode.INDONESIAN,
        onUpdateNow = {
          if (isMandatoryOffer) {
            if (updateUiState.stagedApkFile != null) {
              updateViewModel.installVerifiedApk()
            } else if (updateUiState.pipelineState != DrxUpdatePipelineState.DOWNLOADING &&
              updateUiState.pipelineState != DrxUpdatePipelineState.VERIFYING
            ) {
              updateViewModel.startDownloadAndVerify()
            }
          } else {
            updateViewModel.dismissOptionalDialogForSession()
            navController.navigate(ToolRoutes.UPDATE_CENTER) { launchSingleTop = true }
          }
        },
        onLater = { updateViewModel.skipCurrentUpdateOffer() },
        onExitApp = { activity?.finishAffinity() },
        onViewChangelog = {
          if (!isMandatoryOffer) {
            updateViewModel.dismissOptionalDialogForSession()
          }
          navController.navigate(MainRoutes.UPDATE_LOG) { launchSingleTop = true }
        },
        onCancelDownload = { updateViewModel.cancelDownload() },
      )
    }

    val pendingGame = pendingPreGameLaunch
    val checkReport = preGameCheckReport
    if (pendingGame != null && checkReport != null) {
      PreGameCheckModal(
        game = pendingGame,
        report = checkReport,
        isIndo = prefs.language == LanguageMode.INDONESIAN,
        onPlayAnyway = { mainViewModel.confirmPreGameLaunch(activity) },
        onDismiss = { mainViewModel.dismissPreGameModal() },
        onDisablePrompt = {
          mainViewModel.setPreGameCheckBeforeLaunch(false)
          mainViewModel.confirmPreGameLaunch(activity)
        },
      )
    }

    AnimatedVisibility(
      visible = boostAnimVisible,
      enter = fadeIn(tween(150)),
      exit = fadeOut(tween(220)),
    ) {
      DrxBoostAnimationOverlay(
        stageIndex = boostStageIndex,
        isReadyToPlay = boostReadyToPlay,
        animationsEnabled = effectiveAnimationsEnabled,
        isIndo = prefs.language == LanguageMode.INDONESIAN,
        onSkip = { mainViewModel.dismissBoostAnimation() },
      )
    }

    latestSessionRecap?.let { recap ->
      SessionRecapModal(
        recap = recap,
        isIndo = prefs.language == LanguageMode.INDONESIAN,
        onOpenTimeline = { navController.navigate(ToolRoutes.SESSION_TIMELINE) },
        onOpenGallery = { navController.navigate(ToolRoutes.MEDIA_GALLERY) },
        onDismiss = { mainViewModel.dismissSessionRecap() },
      )
    }

    val guardAlert = sessionGuardAlert
    AnimatedVisibility(
      visible = !showIntro && activeLaunchState == null && !boostAnimVisible && guardAlert != null,
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(180)),
      modifier = Modifier.align(Alignment.TopCenter),
    ) {
      if (guardAlert != null) {
        val alertColor = if (guardAlert.isCritical) drxColors.alertCrimson else drxColors.warningAmber
        val isIndo = prefs.language == LanguageMode.INDONESIAN
        DrxGlassCard(
          accentColor = alertColor,
          highlighted = true,
          cornerRadius = 20.dp,
          onClick = { navController.navigate(ToolRoutes.SESSION_GUARD) { launchSingleTop = true } },
          modifier =
            Modifier
              .statusBarsPadding()
              .padding(horizontal = 16.dp, vertical = 10.dp)
              .widthIn(max = 560.dp)
              .fillMaxWidth()
              .testTag("session_guard_alert_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(Icons.Default.Shield, contentDescription = null, tint = alertColor)
              Spacer(Modifier.width(8.dp))
              Text(
                text = guardAlert.title,
                style = MaterialTheme.typography.titleSmall,
                color = alertColor,
              )
            }
            DrxStatusPill(text = guardAlert.metricText, color = alertColor)
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text = guardAlert.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (guardAlert.type == SessionGuardAlertType.BREAK_REMINDER) {
              DrxSecondaryButton(
                label = if (isIndo) "Tunda 15m" else "Snooze 15m",
                onClick = { mainViewModel.snoozeSessionGuardBreak(15) },
                modifier = Modifier.weight(1f).height(40.dp),
              )
            }
            DrxPrimaryButton(
              label = if (isIndo) "Tutup" else "Dismiss",
              accentColor = alertColor,
              onClick = { mainViewModel.dismissSessionGuardAlert() },
              modifier = Modifier.weight(1f).height(40.dp),
            )
          }
        }
      }
    }

    // Remote DRX Live Announcement Popup Overlay (shows after intro finishes)
    if (!showIntro && prefs.announcementsEnabled && prefs.remoteAnnouncementEnabled) {
      DrxLiveAnnouncementModal(
        announcement = activePopupAnnouncement,
        animationsEnabled = prefs.animationsEnabled,
        onDismiss = { item -> mainViewModel.dismissPopupAnnouncement(item) },
        onActionClick = { item ->
          mainViewModel.dismissPopupAnnouncement(item)
          if (item.buttonUrl.isNotBlank()) {
            handleDrxActionUrl(item.buttonUrl)
          }
        },
      )
    }

    // Remote Maintenance Screen Overlay (controlled via Discord Owner Bot / DRX Control)
    if (!showIntro && prefs.remoteMaintenanceEnabled && !maintenanceDismissedThisSession) {
      DrxMaintenanceScreen(
        title = prefs.remoteMaintenanceTitle,
        description = prefs.remoteMaintenanceDesc,
        eta = prefs.remoteMaintenanceEta,
        isSyncing = controlSyncState == DrxControlSyncState.SYNCING,
        onRecheck = { mainViewModel.syncRemoteControl(forcePopupCheck = false) },
        onContinueOffline = { mainViewModel.dismissMaintenanceOverlayForSession() },
      )
    }
  }
}
