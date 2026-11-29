package com.example.system

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.toColorInt
import com.example.MainRoutes
import com.example.R
import com.example.data.db.GameEntity
import com.example.data.model.FloatingAppShortcut
import com.example.data.model.GamingProfile
import com.example.data.model.SystemTelemetry
import com.example.data.model.VoicePreset
import com.example.data.prefs.DrxUserPrefs
import com.example.ui.screens.ToolRoutes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class Island2Tab {
  GAMING_TOOLS,
  GAMES,
}

data class ControlIsland2Callbacks(
  val onCollapseOnly: () -> Unit,
  val onOpenSettings: () -> Unit,
  val onOpenRoute: (String) -> Unit,
  val onSelectTab: (Island2Tab) -> Unit,
  val onSelectProfile: (GamingProfile) -> Unit,
  val onLaunchShortcut: (FloatingAppShortcut) -> Unit,
  val onLaunchGame: (GameEntity) -> Unit,
  val onScreenshot: () -> Unit,
  val onScreenRecorder: () -> Unit,
  val onVoiceChanger: () -> Unit,
  val onBoostMemory: () -> Unit,
  val onQuickNotes: () -> Unit,
  val onToggleLiveHud: () -> Unit,
  val onToggleTimer: () -> Unit,
  val onResetTimer: () -> Unit,
)

class ControlIsland2Bindings(
  val rootAssembly: LinearLayout,
  val mainCard: LinearLayout,
  val dockContainer: LinearLayout,
  val clockView: TextView,
  val statusPill: TextView,
  val toolsTabBtn: TextView,
  val gamesTabBtn: TextView,
  val toolsPage: ScrollView,
  val gamesPage: ScrollView,
  val gamesListContainer: LinearLayout,
  val fpsGauge: DrxCircularFpsGaugeView,
  val cpuBar: MetricBarRefs,
  val gpuBar: MetricBarRefs,
  val ramBar: MetricBarRefs,
  val batBar: MetricBarRefs,
  val tempBar: MetricBarRefs,
  val netBar: MetricBarRefs,
  val balancedBtn: TextView,
  val performanceBtn: TextView,
  val recTileBtn: TextView,
  val voiceTileBtn: TextView,
  val hudToggleBtn: TextView,
  val timerReadoutView: TextView,
  val timerToggleBtn: TextView,
  val feedbackLine: TextView,
) {
  data class MetricBarRefs(
    val valueText: TextView,
    val progressBar: ProgressBar,
  )
}

@SuppressLint("SetTextI18n")
object DrxControlIsland2Builder {

  private const val BG_PANEL = "#F2090D15"
  private const val BG_DOCK = "#E8070A11"
  private const val BG_CARD = "#101722"
  private const val BG_TILE = "#151E2B"
  private const val STROKE_CYAN = "#4415D9FF"
  private const val STROKE_GLASS = "#1EFFFFFF"
  private const val COLOR_BLUE = "#087BFF"
  private const val COLOR_CYAN = "#15D9FF"
  private const val COLOR_GREEN = "#39D98A"
  private const val COLOR_RED = "#FF5C70"
  private const val COLOR_AMBER = "#FFB020"
  private const val TEXT_PRIMARY = "#F5F8FF"
  private const val TEXT_SILVER = "#B8C4D6"
  private const val TEXT_MUTED = "#8FA0B8"

  fun build(
    context: Context,
    prefs: DrxUserPrefs,
    activeTab: Island2Tab,
    shortcuts: List<FloatingAppShortcut>,
    tweaksManager: SystemTweaksManager,
    voicePreset: VoicePreset,
    isVoicePreviewRunning: Boolean,
    isRecording: Boolean,
    timerRunning: Boolean,
    callbacks: ControlIsland2Callbacks,
  ): ControlIsland2Bindings {
    val isIndo = prefs.language.code == "id"
    val metrics = context.resources.displayMetrics
    val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val safeScale = prefs.floatingScale.sanitizeFinite(1f).coerceIn(0.75f, 1.25f)
    val screenW = metrics.widthPixels.coerceAtLeast(320)
    val screenH = metrics.heightPixels.coerceAtLeast(320)

    val dockWidth = dp(context, 48)
    val gapWidth = dp(context, 8)
    val maxAvailableForPanel = (screenW - dockWidth - gapWidth - dp(context, 24)).coerceAtLeast(dp(context, 220))
    val desiredPanelW =
      dp(
        context,
        ((if (isLandscape) 420 else 318) * safeScale).safeRoundToInt(318).coerceIn(248, 460),
      )
    val panelWidth = desiredPanelW.coerceAtMost(maxAvailableForPanel)
    val panelMaxHeight =
      (screenH * (if (isLandscape) 0.86f else 0.78f)).safeRoundToInt(520).coerceAtLeast(dp(context, 260))

    val rootAssembly =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }

    // 1. Left Vertical Translucent Launcher Dock
    val dockShell =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background =
          GradientDrawable().apply {
            setColor(BG_DOCK.toColorInt())
            setStroke(dp(context, 1), STROKE_CYAN.toColorInt())
            cornerRadius = dp(context, 22).toFloat()
          }
        alpha = prefs.floatingAlpha.coerceIn(0.55f, 1.0f)
        setPadding(dp(context, 5), dp(context, 8), dp(context, 5), dp(context, 8))
        layoutParams =
          LinearLayout.LayoutParams(dockWidth, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = gapWidth
          }
        isClickable = true
        setOnClickListener {}
      }

    val dockScroll =
      ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
          )
      }
    val dockItemsCol =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
      }

    val dockEntries = resolveDockEntries(shortcuts)
    dockEntries.forEach { entry ->
      val iconDrawable =
        entry.shortcut?.packageName?.let { tweaksManager.loadAppIconDrawable(it) }
      dockItemsCol.addView(
        createDockItemButton(
          context = context,
          label = entry.shortTag,
          contentDesc = entry.contentDesc,
          appDrawable = iconDrawable,
          fallbackIconRes = entry.fallbackIconRes,
          accentHex = entry.accentHex,
          animationsEnabled = prefs.animationsEnabled,
        ) {
          when (entry.actionKey) {
            "screenshot" -> callbacks.onScreenshot()
            "notes" -> callbacks.onQuickNotes()
            "drx_tools" -> callbacks.onOpenRoute(MainRoutes.TOOLS)
            else -> entry.shortcut?.let { callbacks.onLaunchShortcut(it) }
          }
        }
      )
    }
    dockScroll.addView(dockItemsCol)
    dockShell.addView(dockScroll)

    // 2. Main Translucent Glass Panel (DRX Control Island 2.0)
    val mainCard =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background =
          GradientDrawable().apply {
            setColor(BG_PANEL.toColorInt())
            setStroke(dp(context, 1), STROKE_CYAN.toColorInt())
            cornerRadius = dp(context, 26).toFloat()
          }
        alpha = prefs.floatingAlpha.coerceIn(0.55f, 1.0f)
        setPadding(dp(context, 12), dp(context, 11), dp(context, 12), dp(context, 11))
        layoutParams = LinearLayout.LayoutParams(panelWidth, panelMaxHeight)
        isClickable = true
        setOnClickListener {}
      }

    // Swipe-out gesture on main panel collapses ONLY (never stops service)
    var downX = 0f
    @Suppress("ClickableViewAccessibility")
    mainCard.setOnTouchListener { _, ev ->
      when (ev.action) {
        MotionEvent.ACTION_DOWN -> {
          downX = ev.rawX
          false
        }
        MotionEvent.ACTION_UP -> {
          val dx = ev.rawX - downX
          val isRight = prefs.floatingEdgeSide == 1
          val outward = if (isRight) dx > dp(context, 78) else dx < -dp(context, 78)
          if (outward) {
            callbacks.onCollapseOnly()
            true
          } else false
        }
        else -> false
      }
    }

    // Header Row: DRX Logo + Title + Clock/Status + Minimize + Close + Settings
    val headerRow =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }
    val logo =
      ImageView(context).apply {
        setImageResource(R.drawable.drx_logo)
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = "DRX Logo"
        background =
          GradientDrawable().apply {
            setColor("#050609".toColorInt())
            setStroke(1, "#44087BFF".toColorInt())
            cornerRadius = dp(context, 10).toFloat()
          }
        setPadding(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4))
        layoutParams = LinearLayout.LayoutParams(dp(context, 30), dp(context, 30)).apply {
          marginEnd = dp(context, 8)
        }
      }
    val titleCol =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
      }
    val titleTxt =
      TextView(context).apply {
        text = "DRX GAME TURBO PRO"
        setTextColor(TEXT_PRIMARY.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        typeface = DrxOverlayFonts.manropeBold(context)
      }
    val metaRow =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }
    val clockView =
      TextView(context).apply {
        text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        setTextColor(TEXT_SILVER.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        fontFeatureSettings = "tnum"
        typeface = DrxOverlayFonts.interSemiBold(context)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
          marginEnd = dp(context, 6)
        }
      }
    val statusPill =
      TextView(context).apply {
        text = "● MONITORING"
        setTextColor(COLOR_CYAN.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        typeface = DrxOverlayFonts.interSemiBold(context)
      }
    metaRow.addView(clockView)
    metaRow.addView(statusPill)
    titleCol.addView(titleTxt)
    titleCol.addView(metaRow)

    headerRow.addView(logo)
    headerRow.addView(titleCol)
    headerRow.addView(createHeaderActionBtn(context, "–", TEXT_SILVER, "Minimize Panel", callbacks.onCollapseOnly))
    headerRow.addView(createHeaderActionBtn(context, "⚙", TEXT_SILVER, "Overlay Settings", callbacks.onOpenSettings))
    headerRow.addView(createHeaderActionBtn(context, "✕", COLOR_RED, "Close Panel", callbacks.onCollapseOnly))
    mainCard.addView(headerRow)

    // Tab Row: Gaming Tools | Games
    val tabRow =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(0, dp(context, 8), 0, dp(context, 8))
      }
    val toolsTabBtn =
      createTabButton(
        context = context,
        label = if (isIndo) "Gaming Tools" else "Gaming Tools",
        selected = activeTab == Island2Tab.GAMING_TOOLS,
      ) {
        callbacks.onSelectTab(Island2Tab.GAMING_TOOLS)
      }
    val gamesTabBtn =
      createTabButton(
        context = context,
        label = if (isIndo) "Games" else "Games",
        selected = activeTab == Island2Tab.GAMES,
      ) {
        callbacks.onSelectTab(Island2Tab.GAMES)
      }
    (gamesTabBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
    tabRow.addView(toolsTabBtn)
    tabRow.addView(gamesTabBtn)
    mainCard.addView(tabRow)

    // Feedback status bar
    val feedbackLine =
      TextView(context).apply {
        text = if (isIndo) "DRX Control Island 2.0 siap" else "DRX Control Island 2.0 ready"
        setTextColor(COLOR_CYAN.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        typeface = DrxOverlayFonts.interMedium(context)
        setPadding(dp(context, 2), 0, dp(context, 2), dp(context, 6))
      }
    mainCard.addView(feedbackLine)

    // Scrollable Pages Container
    val pagesWrapper =
      FrameLayout(context).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
      }

    // PAGE 1: GAMING TOOLS
    val toolsPage =
      ScrollView(context).apply {
        visibility = if (activeTab == Island2Tab.GAMING_TOOLS) View.VISIBLE else View.GONE
        isVerticalScrollBarEnabled = false
      }
    val toolsCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    // Telemetry Card: Circular FPS Gauge (left) + 6 Metric Bars (right)
    val telemetryCard = createCardBox(context)
    val telemetrySplit =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }
    val fpsGauge =
      DrxCircularFpsGaugeView(context).apply {
        layoutParams = LinearLayout.LayoutParams(dp(context, 88), dp(context, 88)).apply {
          marginEnd = dp(context, 10)
        }
      }
    val barsCol =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
      }
    val cpuBar = appendMetricBar(context, barsCol, "CPU", COLOR_CYAN)
    val gpuBar = appendMetricBar(context, barsCol, "GPU", TEXT_MUTED)
    val ramBar = appendMetricBar(context, barsCol, "RAM", COLOR_BLUE)
    val batBar = appendMetricBar(context, barsCol, "BAT", COLOR_GREEN)
    val tempBar = appendMetricBar(context, barsCol, "TMP", COLOR_AMBER)
    val netBar = appendMetricBar(context, barsCol, "NET", COLOR_CYAN)

    telemetrySplit.addView(fpsGauge)
    telemetrySplit.addView(barsCol)
    telemetryCard.addView(telemetrySplit)
    toolsCol.addView(telemetryCard)

    // Mode Selector: Balanced vs Performance
    val modeCard = createCardBox(context)
    val modeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    val balancedBtn =
      createModePill(
        context = context,
        label = "Balanced",
        selected = prefs.activeProfile == GamingProfile.BALANCED || prefs.activeProfile == GamingProfile.BATTERY_SAVER,
      ) {
        callbacks.onSelectProfile(GamingProfile.BALANCED)
      }
    val performanceBtn =
      createModePill(
        context = context,
        label = "Performance",
        selected = prefs.activeProfile == GamingProfile.PERFORMANCE,
      ) {
        callbacks.onSelectProfile(GamingProfile.PERFORMANCE)
      }
    (performanceBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
    modeRow.addView(balancedBtn)
    modeRow.addView(performanceBtn)
    modeCard.addView(modeRow)
    toolsCol.addView(modeCard)

    // 9-Button Gaming Tools Grid (3x3)
    val gridCard = createCardBox(context)
    val row1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(context, 5)) }
    val row2 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(context, 5)) }
    val row3 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

    val shotBtn = createToolTile(context, if (isIndo) "Screenshot" else "Screenshot", false, prefs.animationsEnabled, callbacks.onScreenshot)
    val recBtn = createToolTile(
      context,
      if (isRecording) "Stop Rec" else "Screen Rec",
      isRecording,
      prefs.animationsEnabled,
      callbacks.onScreenRecorder,
    )
    val voiceBtn = createToolTile(
      context,
      if (isVoicePreviewRunning) "Voice ON" else "Voice: ${voicePreset.name.take(5)}",
      isVoicePreviewRunning,
      prefs.animationsEnabled,
      callbacks.onVoiceChanger,
    )
    (voiceBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
    row1.addView(shotBtn)
    row1.addView(recBtn)
    row1.addView(voiceBtn)

    val boostBtn = createToolTile(context, "Boost RAM", false, prefs.animationsEnabled, callbacks.onBoostMemory)
    val netBtn = createToolTile(context, "Net Test", false, prefs.animationsEnabled) {
      callbacks.onOpenRoute(ToolRoutes.NETWORK)
    }
    val lagBtn = createToolTile(context, "Lag Check", false, prefs.animationsEnabled) {
      callbacks.onOpenRoute(ToolRoutes.LAG_DETECTIVE)
    }
    (lagBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
    row2.addView(boostBtn)
    row2.addView(netBtn)
    row2.addView(lagBtn)

    val touchBtn = createToolTile(context, "Touch Test", false, prefs.animationsEnabled) {
      callbacks.onOpenRoute(ToolRoutes.TOUCH_TEST)
    }
    val notesBtn = createToolTile(context, "Notes", false, prefs.animationsEnabled, callbacks.onQuickNotes)
    val moreBtn = createToolTile(context, "More Tools", false, prefs.animationsEnabled) {
      callbacks.onOpenRoute(MainRoutes.TOOLS)
    }
    (moreBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
    row3.addView(touchBtn)
    row3.addView(notesBtn)
    row3.addView(moreBtn)

    gridCard.addView(row1)
    gridCard.addView(row2)
    gridCard.addView(row3)
    toolsCol.addView(gridCard)

    // Session Timer & Live HUD Capsule Strip
    val footerCard = createCardBox(context)
    val footerRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    val timerReadoutView =
      TextView(context).apply {
        text = "00:00"
        setTextColor(TEXT_PRIMARY.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        fontFeatureSettings = "tnum"
        typeface = DrxOverlayFonts.manropeBold(context)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
          marginEnd = dp(context, 8)
        }
      }
    val timerToggleBtn = createCompactActionBtn(
      context,
      if (timerRunning) "Pause" else "Timer",
      if (timerRunning) COLOR_BLUE else BG_TILE,
      callbacks.onToggleTimer,
    )
    val timerResetBtn = createCompactActionBtn(context, "Reset", BG_TILE, callbacks.onResetTimer)
    val hudToggleBtn = createCompactActionBtn(
      context,
      if (prefs.hudOverlayEnabled) "HUD ON" else "HUD",
      if (prefs.hudOverlayEnabled) COLOR_BLUE else BG_TILE,
      callbacks.onToggleLiveHud,
    )
    (hudToggleBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
    footerRow.addView(timerReadoutView)
    footerRow.addView(timerToggleBtn)
    footerRow.addView(timerResetBtn)
    footerRow.addView(hudToggleBtn)
    footerCard.addView(footerRow)
    toolsCol.addView(footerCard)

    toolsPage.addView(toolsCol)

    // PAGE 2: GAMES TAB
    val gamesPage =
      ScrollView(context).apply {
        visibility = if (activeTab == Island2Tab.GAMES) View.VISIBLE else View.GONE
        isVerticalScrollBarEnabled = false
      }
    val gamesListContainer =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
      }
    gamesPage.addView(gamesListContainer)

    pagesWrapper.addView(toolsPage)
    pagesWrapper.addView(gamesPage)
    mainCard.addView(pagesWrapper)

    rootAssembly.addView(dockShell)
    rootAssembly.addView(mainCard)

    return ControlIsland2Bindings(
      rootAssembly = rootAssembly,
      mainCard = mainCard,
      dockContainer = dockShell,
      clockView = clockView,
      statusPill = statusPill,
      toolsTabBtn = toolsTabBtn,
      gamesTabBtn = gamesTabBtn,
      toolsPage = toolsPage,
      gamesPage = gamesPage,
      gamesListContainer = gamesListContainer,
      fpsGauge = fpsGauge,
      cpuBar = cpuBar,
      gpuBar = gpuBar,
      ramBar = ramBar,
      batBar = batBar,
      tempBar = tempBar,
      netBar = netBar,
      balancedBtn = balancedBtn,
      performanceBtn = performanceBtn,
      recTileBtn = recBtn,
      voiceTileBtn = voiceBtn,
      hudToggleBtn = hudToggleBtn,
      timerReadoutView = timerReadoutView,
      timerToggleBtn = timerToggleBtn,
      feedbackLine = feedbackLine,
    )
  }

  fun bindLiveTelemetry(
    bindings: ControlIsland2Bindings,
    telemetry: SystemTelemetry,
    prefs: DrxUserPrefs,
    elapsedSeconds: Long,
    timerRunning: Boolean,
    isRecording: Boolean,
    recElapsedSeconds: Int,
    isIndo: Boolean,
  ) {
    val monActive = prefs.deviceMonitoringActive
    bindings.clockView.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    bindings.statusPill.apply {
      text =
        when {
          isRecording -> "● REC ${ScreenRecorderService.formatDuration(recElapsedSeconds)}"
          !monActive -> "● PAUSED"
          prefs.gamingModeActive -> "● ACTIVE"
          else -> "● MONITORING"
        }
      setTextColor(
        (
          when {
            isRecording -> COLOR_RED
            !monActive -> COLOR_AMBER
            prefs.gamingModeActive -> COLOR_GREEN
            else -> COLOR_CYAN
          }
          ).toColorInt()
      )
    }

    val refreshMax = telemetry.displayInfo.refreshRateHz.sanitizeFinite(60f).coerceAtLeast(60f)
    bindings.fpsGauge.updateTelemetry(
      fpsValue = if (monActive) telemetry.uiFps else null,
      targetMaxFps = refreshMax,
      monitoringActive = monActive,
      animationsEnabled = prefs.animationsEnabled,
    )

    val cpuPct = telemetry.cpuInfo.usagePercent
    val cpuLabel =
      cpuPct?.let { "${it.safeRoundToInt()}%" }
        ?: telemetry.cpuInfo.currentFreqMhz?.let { "${it}MHz" }
        ?: "N/A"
    updateMetricBar(bindings.cpuBar, cpuLabel, cpuPct?.safeRoundToInt() ?: 0)

    // Honest GPU metric: never fabricated
    updateMetricBar(bindings.gpuBar, "N/A", 0)

    val ramPct = telemetry.memoryInfo.usedPercent.safeRoundToInt().coerceIn(0, 100)
    val availMb = telemetry.memoryInfo.availBytes / (1024L * 1024L)
    updateMetricBar(bindings.ramBar, "$ramPct% (${availMb}MB)", ramPct)

    val batPct = telemetry.batteryInfo.levelPercent.coerceIn(0, 100)
    updateMetricBar(bindings.batBar, "$batPct%", batPct)

    val tempC = telemetry.batteryInfo.temperatureC.sanitizeFinite(30f)
    val tempProgress = (((tempC - 20f) / 30f) * 100f).safeRoundToInt().coerceIn(5, 100)
    updateMetricBar(bindings.tempBar, String.format(Locale.US, "%.1f°C", tempC), tempProgress)

    val netText =
      if (!telemetry.networkSnapshot.isConnected) {
        if (isIndo) "Offline" else "Offline"
      } else {
        val spd = telemetry.networkSnapshot.linkSpeedMbps?.let { " ${it}M" } ?: ""
        "${telemetry.networkSnapshot.transportType}$spd"
      }
    updateMetricBar(
      bindings.netBar,
      netText,
      if (telemetry.networkSnapshot.isConnected) 85 else 0,
    )

    val mins = elapsedSeconds / 60L
    val secs = elapsedSeconds % 60L
    bindings.timerReadoutView.text =
      String.format(Locale.US, "%02d:%02d%s", mins, secs, if (timerRunning) " •" else "")
    bindings.timerToggleBtn.text = if (timerRunning) "Pause" else "Start"
  }

  fun populateGamesTab(
    context: Context,
    bindings: ControlIsland2Bindings,
    games: List<GameEntity>,
    tweaksManager: SystemTweaksManager,
    isIndo: Boolean,
    onLaunchGame: (GameEntity) -> Unit,
    onOpenLibrary: () -> Unit,
  ) {
    val container = bindings.gamesListContainer
    container.removeAllViews()

    val recent = games.filter { it.lastPlayedAt > 0L }.sortedByDescending { it.lastPlayedAt }.take(5)
    val favorites = games.filter { it.isFavorite }.sortedBy { it.appName.lowercase() }.take(6)
    val installed = games.sortedBy { it.appName.lowercase() }.take(12)

    if (games.isEmpty()) {
      val emptyBox = createCardBox(context)
      emptyBox.addView(
        TextView(context).apply {
          text =
            if (isIndo) "Belum ada game di pustaka DRX. Buka Pustaka Game untuk memindai game terpasang."
            else "No games in DRX library yet. Open Game Library to scan installed games."
          setTextColor(TEXT_SILVER.toColorInt())
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
          typeface = DrxOverlayFonts.interRegular(context)
        }
      )
      container.addView(emptyBox)
    } else {
      if (recent.isNotEmpty()) {
        appendGameSection(
          context = context,
          container = container,
          title = if (isIndo) "Baru Dimainkan" else "Recently Played",
          games = recent,
          tweaksManager = tweaksManager,
          isIndo = isIndo,
          onLaunchGame = onLaunchGame,
        )
      }
      if (favorites.isNotEmpty()) {
        appendGameSection(
          context = context,
          container = container,
          title = if (isIndo) "Game Favorit" else "Favorite Games",
          games = favorites,
          tweaksManager = tweaksManager,
          isIndo = isIndo,
          onLaunchGame = onLaunchGame,
        )
      }
      appendGameSection(
        context = context,
        container = container,
        title = if (isIndo) "Game Terpasang" else "Installed Games",
        games = installed,
        tweaksManager = tweaksManager,
        isIndo = isIndo,
        onLaunchGame = onLaunchGame,
      )
    }

    val openLibBtn =
      TextView(context).apply {
        text = if (isIndo) "Kelola Pustaka Game" else "Manage Game Library"
        gravity = Gravity.CENTER
        setTextColor(TEXT_PRIMARY.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        minHeight = dp(context, 42)
        typeface = DrxOverlayFonts.interSemiBold(context)
        background =
          GradientDrawable().apply {
            setColor(BG_TILE.toColorInt())
            setStroke(1, STROKE_CYAN.toColorInt())
            cornerRadius = dp(context, 14).toFloat()
          }
        setOnClickListener { onOpenLibrary() }
      }
    container.addView(openLibBtn)
  }

  private fun appendGameSection(
    context: Context,
    container: LinearLayout,
    title: String,
    games: List<GameEntity>,
    tweaksManager: SystemTweaksManager,
    isIndo: Boolean,
    onLaunchGame: (GameEntity) -> Unit,
  ) {
    val card = createCardBox(context)
    card.addView(
      TextView(context).apply {
        text = title
        setTextColor(COLOR_CYAN.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = DrxOverlayFonts.manropeSemiBold(context)
        setPadding(0, 0, 0, dp(context, 6))
      }
    )

    games.forEachIndexed { idx, game ->
      val row =
        LinearLayout(context).apply {
          orientation = LinearLayout.HORIZONTAL
          gravity = Gravity.CENTER_VERTICAL
          setPadding(dp(context, 4), dp(context, 5), dp(context, 4), dp(context, 5))
          if (idx < games.lastIndex) {
            layoutParams =
              LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
              ).apply { bottomMargin = dp(context, 4) }
          }
        }
      val iconView =
        ImageView(context).apply {
          val drawable = tweaksManager.loadAppIconDrawable(game.packageName)
          if (drawable != null) setImageDrawable(drawable)
          else setImageResource(R.drawable.drx_logo)
          scaleType = ImageView.ScaleType.FIT_CENTER
          layoutParams =
            LinearLayout.LayoutParams(dp(context, 30), dp(context, 30)).apply {
              marginEnd = dp(context, 8)
            }
        }
      val infoCol =
        LinearLayout(context).apply {
          orientation = LinearLayout.VERTICAL
          layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
      infoCol.addView(
        TextView(context).apply {
          text = game.appName
          setTextColor(TEXT_PRIMARY.toColorInt())
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
          maxLines = 1
          ellipsize = TextUtils.TruncateAt.END
          typeface = DrxOverlayFonts.interSemiBold(context)
        }
      )
      infoCol.addView(
        TextView(context).apply {
          text = "${game.category} • ${game.profileName.uppercase()}"
          setTextColor(TEXT_MUTED.toColorInt())
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
          maxLines = 1
          typeface = DrxOverlayFonts.interRegular(context)
        }
      )
      val launchBtn =
        TextView(context).apply {
          text = if (isIndo) "Main" else "Launch"
          gravity = Gravity.CENTER
          setTextColor(TEXT_PRIMARY.toColorInt())
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
          typeface = DrxOverlayFonts.interSemiBold(context)
          background =
            GradientDrawable().apply {
              setColor(COLOR_BLUE.toColorInt())
              cornerRadius = dp(context, 12).toFloat()
            }
          setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
          setOnClickListener { onLaunchGame(game) }
        }
      row.addView(iconView)
      row.addView(infoCol)
      row.addView(launchBtn)
      card.addView(row)
    }
    container.addView(card)
  }

  private data class DockEntry(
    val actionKey: String,
    val shortTag: String,
    val contentDesc: String,
    val accentHex: String,
    val fallbackIconRes: Int,
    val shortcut: FloatingAppShortcut?,
  )

  private fun resolveDockEntries(shortcuts: List<FloatingAppShortcut>): List<DockEntry> {
    fun find(key: String) = shortcuts.firstOrNull { it.key == key }
    return listOf(
      DockEntry("whatsapp", "WA", "WhatsApp", COLOR_GREEN, R.drawable.ic_sidebar_apps, find("whatsapp")),
      DockEntry("telegram", "TG", "Telegram", COLOR_CYAN, R.drawable.ic_sidebar_apps, find("telegram")),
      DockEntry("files", "FILE", "File Manager", COLOR_BLUE, R.drawable.ic_sidebar_tools, find("files")),
      DockEntry("notes", "NOTE", "Quick Notes", COLOR_CYAN, R.drawable.ic_sidebar_tools, find("notes")),
      DockEntry("browser", "WEB", "Browser", COLOR_BLUE, R.drawable.ic_sidebar_apps, find("browser")),
      DockEntry("gallery", "IMG", "Gallery", COLOR_CYAN, R.drawable.ic_sidebar_monitor, find("gallery")),
      DockEntry("screenshot", "SHOT", "Screenshot", COLOR_BLUE, R.drawable.ic_sidebar_record, null),
      DockEntry("drx_tools", "DRX", "DRX Tools", COLOR_CYAN, R.drawable.drx_logo, find("drx_tools")),
    )
  }

  private fun createDockItemButton(
    context: Context,
    label: String,
    contentDesc: String,
    appDrawable: Drawable?,
    fallbackIconRes: Int,
    accentHex: String,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
  ): FrameLayout {
    val box =
      FrameLayout(context).apply {
        contentDescription = contentDesc
        background =
          GradientDrawable().apply {
            setColor(BG_TILE.toColorInt())
            setStroke(1, "#3315D9FF".toColorInt())
            cornerRadius = dp(context, 12).toFloat()
          }
        layoutParams =
          LinearLayout.LayoutParams(dp(context, 36), dp(context, 36)).apply {
            bottomMargin = dp(context, 6)
          }
        setOnClickListener { onClick() }
        if (animationsEnabled) {
          @Suppress("ClickableViewAccessibility")
          setOnTouchListener { v, ev ->
            when (ev.action) {
              MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80L).start()
              MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(130L).setInterpolator(OvershootInterpolator()).start()
            }
            false
          }
        }
      }

    if (appDrawable != null) {
      box.addView(
        ImageView(context).apply {
          setImageDrawable(appDrawable)
          scaleType = ImageView.ScaleType.FIT_CENTER
          layoutParams =
            FrameLayout.LayoutParams(dp(context, 24), dp(context, 24), Gravity.CENTER)
        }
      )
    } else {
      val col =
        LinearLayout(context).apply {
          orientation = LinearLayout.VERTICAL
          gravity = Gravity.CENTER
          layoutParams =
            FrameLayout.LayoutParams(
              FrameLayout.LayoutParams.MATCH_PARENT,
              FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }
      col.addView(
        ImageView(context).apply {
          setImageResource(fallbackIconRes)
          if (fallbackIconRes != R.drawable.drx_logo) {
            setColorFilter(accentHex.toColorInt())
          }
          layoutParams = LinearLayout.LayoutParams(dp(context, 15), dp(context, 15))
        }
      )
      col.addView(
        TextView(context).apply {
          text = label
          gravity = Gravity.CENTER
          setTextColor(TEXT_SILVER.toColorInt())
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 7.5f)
          typeface = DrxOverlayFonts.interBold(context)
        }
      )
      box.addView(col)
    }
    return box
  }

  private fun appendMetricBar(
    context: Context,
    parent: LinearLayout,
    label: String,
    accentHex: String,
  ): ControlIsland2Bindings.MetricBarRefs {
    val row =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(context, 1), 0, dp(context, 1))
      }
    val lbl =
      TextView(context).apply {
        text = label
        setTextColor(TEXT_MUTED.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        typeface = DrxOverlayFonts.interBold(context)
        layoutParams = LinearLayout.LayoutParams(dp(context, 28), LinearLayout.LayoutParams.WRAP_CONTENT)
      }
    val bar =
      ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100
        progress = 0
        progressDrawable = createBarDrawable(accentHex)
        layoutParams =
          LinearLayout.LayoutParams(0, dp(context, 5), 1f).apply {
            marginEnd = dp(context, 6)
          }
      }
    val valueText =
      TextView(context).apply {
        text = "N/A"
        gravity = Gravity.END
        setTextColor(TEXT_PRIMARY.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        fontFeatureSettings = "tnum"
        maxLines = 1
        typeface = DrxOverlayFonts.interSemiBold(context)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
      }
    row.addView(lbl)
    row.addView(bar)
    row.addView(valueText)
    parent.addView(row)
    return ControlIsland2Bindings.MetricBarRefs(valueText, bar)
  }

  private fun updateMetricBar(
    refs: ControlIsland2Bindings.MetricBarRefs,
    text: String,
    progressPct: Int,
  ) {
    refs.valueText.text = text
    refs.progressBar.progress = progressPct.coerceIn(0, 100)
  }

  private fun createBarDrawable(accentHex: String): GradientDrawable =
    GradientDrawable().apply {
      setColor(accentHex.toColorInt())
      cornerRadius = 8f
    }

  private fun createCardBox(context: Context): LinearLayout =
    LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      background =
        GradientDrawable().apply {
          setColor(BG_CARD.toColorInt())
          setStroke(1, STROKE_GLASS.toColorInt())
          cornerRadius = dp(context, 16).toFloat()
        }
      layoutParams =
        LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.MATCH_PARENT,
          LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = dp(context, 7) }
      setPadding(dp(context, 9), dp(context, 8), dp(context, 9), dp(context, 8))
    }

  private fun createHeaderActionBtn(
    context: Context,
    symbol: String,
    textHex: String,
    desc: String,
    onClick: () -> Unit,
  ): TextView =
    TextView(context).apply {
      text = symbol
      contentDescription = desc
      gravity = Gravity.CENTER
      setTextColor(textHex.toColorInt())
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
      typeface = DrxOverlayFonts.interSemiBold(context)
      background =
        GradientDrawable().apply {
          setColor(BG_TILE.toColorInt())
          setStroke(1, STROKE_GLASS.toColorInt())
          cornerRadius = dp(context, 14).toFloat()
        }
      layoutParams =
        LinearLayout.LayoutParams(dp(context, 28), dp(context, 28)).apply {
          marginStart = dp(context, 4)
        }
      setOnClickListener { onClick() }
    }

  private fun createTabButton(
    context: Context,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
  ): TextView =
    TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      setTextColor((if (selected) COLOR_CYAN else TEXT_MUTED).toColorInt())
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
      typeface =
        if (selected) DrxOverlayFonts.interBold(context)
        else DrxOverlayFonts.interMedium(context)
      background =
        GradientDrawable().apply {
          setColor((if (selected) BG_TILE else BG_CARD).toColorInt())
          setStroke(1, (if (selected) COLOR_BLUE else STROKE_GLASS).toColorInt())
          cornerRadius = dp(context, 14).toFloat()
        }
      layoutParams =
        LinearLayout.LayoutParams(0, dp(context, 34), 1f).apply {
          marginEnd = dp(context, 6)
        }
      setOnClickListener { onClick() }
    }

  private fun createModePill(
    context: Context,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
  ): TextView =
    TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      setTextColor((if (selected) Color.WHITE else TEXT_SILVER).let { if (it is Int) it else TEXT_SILVER.toColorInt() })
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
      typeface = DrxOverlayFonts.interSemiBold(context)
      background =
        GradientDrawable().apply {
          setColor((if (selected) COLOR_BLUE else BG_TILE).toColorInt())
          setStroke(1, (if (selected) COLOR_CYAN else STROKE_GLASS).toColorInt())
          cornerRadius = dp(context, 12).toFloat()
        }
      layoutParams =
        LinearLayout.LayoutParams(0, dp(context, 34), 1f).apply {
          marginEnd = dp(context, 6)
        }
      setOnClickListener { onClick() }
    }

  private fun createToolTile(
    context: Context,
    label: String,
    highlighted: Boolean,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
  ): TextView =
    TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      maxLines = 2
      ellipsize = TextUtils.TruncateAt.END
      setTextColor(TEXT_PRIMARY.toColorInt())
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
      typeface = DrxOverlayFonts.interSemiBold(context)
      background =
        GradientDrawable().apply {
          setColor((if (highlighted) "#2A1525" else BG_TILE).toColorInt())
          setStroke(1, (if (highlighted) COLOR_RED else STROKE_GLASS).toColorInt())
          cornerRadius = dp(context, 12).toFloat()
        }
      layoutParams =
        LinearLayout.LayoutParams(0, dp(context, 42), 1f).apply {
          marginEnd = dp(context, 5)
        }
      setPadding(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4))
      setOnClickListener { onClick() }
      if (animationsEnabled) {
        @Suppress("ClickableViewAccessibility")
        setOnTouchListener { v, ev ->
          when (ev.action) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80L).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
              v.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
          }
          false
        }
      }
    }

  private fun createCompactActionBtn(
    context: Context,
    label: String,
    bgHex: String,
    onClick: () -> Unit,
  ): TextView =
    TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      maxLines = 1
      setTextColor(TEXT_PRIMARY.toColorInt())
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
      typeface = DrxOverlayFonts.interSemiBold(context)
      background =
        GradientDrawable().apply {
          setColor(bgHex.toColorInt())
          setStroke(1, STROKE_GLASS.toColorInt())
          cornerRadius = dp(context, 12).toFloat()
        }
      layoutParams =
        LinearLayout.LayoutParams(0, dp(context, 34), 1f).apply {
          marginEnd = dp(context, 5)
        }
      setOnClickListener { onClick() }
    }

  private fun dp(context: Context, v: Int): Int =
    TypedValue.applyDimension(
      TypedValue.COMPLEX_UNIT_DIP,
      v.toFloat(),
      context.resources.displayMetrics,
    ).safeRoundToInt(v)
}
