package com.example.system

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.PowerManager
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
import com.example.data.model.AnimationIntensity
import com.example.data.model.DrxThemePreset
import com.example.data.model.FloatingAppShortcut
import com.example.data.model.FloatingPanelStyle
import com.example.data.model.GamingProfile
import com.example.data.model.HudIconStyle
import com.example.data.model.SystemTelemetry
import com.example.data.model.VoicePreset
import com.example.data.prefs.DrxUserPrefs
import com.example.ui.screens.ToolRoutes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Island2Tab {
  PERFORMANCE,
  GAMING_TOOLS,
  GAMES,
  SYSTEM_MONITOR,
  CUSTOMIZATION,
  SETTINGS,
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
  val onOpenTimerMiniWindow: () -> Unit = {},
  val onQuickPingProbe: () -> Unit = {},
  val onOpenCalculatorMiniWindow: () -> Unit = {},
  val onAdjustOpacity: (Float) -> Unit = {},
  val onAdjustScale: (Float) -> Unit = {},
  val onToggleEdgeSide: (Int) -> Unit = {},
  val onToggleAutoHide: (Boolean) -> Unit = {},
  val onStopHudService: () -> Unit = {},
  val onEndGameSession: () -> Unit = {},
  val onOpenOverlayPermissionSettings: () -> Unit = {},
  val onOpenBatteryOptimizationSettings: () -> Unit = {},
  val onOpenUsageAccessSettings: () -> Unit = {},
  val onAdjustMediaVolumeDelta: (Int) -> Unit = {},
  val onToggleMuteMediaVolume: () -> Unit = {},
  val onAdjustBrightnessDelta: (Int) -> Unit = {},
  val onToggleAutoRotation: () -> Unit = {},
  val onToggleDnd: () -> Unit = {},
  val onOpenNotificationAccessSettings: () -> Unit = {},
)

data class HudThemePalette(
  val isLightPaper: Boolean,
  val panelStartHex: String,
  val panelEndHex: String,
  val dockBgHex: String,
  val cardBgHex: String,
  val secondaryBgHex: String,
  val borderHex: String,
  val primaryHex: String,
  val accentHex: String,
  val textPrimaryHex: String,
  val textSilverHex: String,
  val textMutedHex: String,
  val dangerBgHex: String,
  val cornerRadiusDp: Int,
  val panelStrokeDp: Int,
)

class ControlIsland2Bindings(
  val rootAssembly: LinearLayout,
  val mainCard: LinearLayout,
  val dockContainer: LinearLayout,
  val clockView: TextView,
  val statusDot: View,
  val statusPill: TextView,
  val sessionSubtitleView: TextView,
  val toolsTabBtn: TextView,
  val gamesTabBtn: TextView,
  val railButtons: Map<Island2Tab, RailButtonRefs>,
  val pages: Map<Island2Tab, ScrollView>,
  val performancePage: ScrollView,
  val toolsPage: ScrollView,
  val gamesPage: ScrollView,
  val monitorPage: ScrollView,
  val customizationPage: ScrollView,
  val settingsPage: ScrollView,
  val gamesListContainer: LinearLayout,
  val fpsGauge: DrxCircularFpsGaugeView,
  val fpsHonestySubtext: TextView,
  val palette: HudThemePalette,
  val cpuBar: MetricBarRefs,
  val gpuBar: MetricBarRefs,
  val ramBar: MetricBarRefs,
  val batBar: MetricBarRefs,
  val tempBar: MetricBarRefs,
  val netBar: MetricBarRefs,
  val saverBtn: TextView,
  val balancedBtn: TextView,
  val performanceBtn: TextView,
  val recTileBtn: TextView,
  val voiceTileBtn: TextView,
  val hudToggleBtn: TextView,
  val timerReadoutView: TextView,
  val timerToggleBtn: TextView,
  val feedbackLine: TextView,
  val monitorSummaryText: TextView,
  val monitorThermalBadge: TextView,
  val monitorDetailText: TextView,
  val opacityReadoutText: TextView,
  val scaleCompactBtn: TextView,
  val scaleNormalBtn: TextView,
  val scaleLargeBtn: TextView,
  val edgeLeftBtn: TextView,
  val edgeRightBtn: TextView,
  val autoHideToggleBtn: TextView,
  val volumeReadoutText: TextView,
  val volumeMuteBtn: TextView,
  val brightnessReadoutText: TextView,
  val autoRotateToggleBtn: TextView,
  val dndToggleBtn: TextView,
) {
  data class MetricBarRefs(
    val row: LinearLayout,
    val valueText: TextView,
    val progressBar: ProgressBar,
    val statusBadge: TextView,
  )

  data class RailButtonRefs(
    val container: LinearLayout,
    val indicator: View,
    val icon: ImageView,
    val label: TextView,
  )
}

@SuppressLint("SetTextI18n")
object DrxControlIsland2Builder {

  private const val BG_ROOT = "#F2080C14"
  private const val BG_DOCK = "#EB080C14"
  private const val BG_PANEL = "#111824"
  private const val BG_SECONDARY = "#172232"
  private const val BORDER_DEFAULT = "#27364A"
  private const val COLOR_BLUE = "#1677FF"
  private const val COLOR_CYAN = "#22D3EE"
  private const val COLOR_SILVER = "#DCE4EF"
  private const val TEXT_PRIMARY = "#F4F7FC"
  private const val TEXT_MUTED = "#8492A6"
  private const val COLOR_GREEN = "#39D98A"
  private const val COLOR_AMBER = "#FFB020"
  private const val COLOR_RED = "#FF5C70"

  private fun Long.toRgbHex(alphaPrefix: String = ""): String =
    "#$alphaPrefix${String.format(Locale.US, "%06X", (this and 0xFFFFFFL))}"

  fun resolveHudPalette(prefs: DrxUserPrefs): HudThemePalette {
    val followTheme = prefs.hudFollowAppTheme
    val preset = prefs.themePreset
    val customHex = if (prefs.customAccentArgb != 0L) prefs.customAccentArgb.toRgbHex() else null
    val basePrimary = customHex ?: preset.primaryHex.toRgbHex()
    val baseAccent = customHex ?: preset.secondaryHex.toRgbHex()

    if (!followTheme) {
      val start =
        when (prefs.floatingPanelStyle) {
          FloatingPanelStyle.MINIMAL_HUD -> "#DF0B1220"
          FloatingPanelStyle.CYBER_GRID -> "#F5050A14"
          FloatingPanelStyle.DRX_GLASS -> "#F2081020"
        }
      val end =
        when (prefs.floatingPanelStyle) {
          FloatingPanelStyle.CYBER_GRID -> "#F5061529"
          FloatingPanelStyle.MINIMAL_HUD -> "#DC0C121C"
          FloatingPanelStyle.DRX_GLASS -> "#EE0B172B"
        }
      val border =
        when (prefs.floatingPanelStyle) {
          FloatingPanelStyle.CYBER_GRID -> COLOR_CYAN
          FloatingPanelStyle.MINIMAL_HUD -> "#4438BDF8"
          FloatingPanelStyle.DRX_GLASS -> "#6622D3EE"
        }
      return HudThemePalette(
        isLightPaper = false,
        panelStartHex = start,
        panelEndHex = end,
        dockBgHex = BG_DOCK,
        cardBgHex = BG_PANEL,
        secondaryBgHex = BG_SECONDARY,
        borderHex = border,
        primaryHex = customHex ?: COLOR_BLUE,
        accentHex = customHex ?: COLOR_CYAN,
        textPrimaryHex = TEXT_PRIMARY,
        textSilverHex = COLOR_SILVER,
        textMutedHex = TEXT_MUTED,
        dangerBgHex = "#4A1826",
        cornerRadiusDp = if (prefs.floatingPanelStyle == FloatingPanelStyle.MINIMAL_HUD) 18 else 26,
        panelStrokeDp = if (prefs.floatingPanelStyle == FloatingPanelStyle.CYBER_GRID) 2 else 1,
      )
    }

    if (preset.isLightPaperStyle) {
      val start =
        when (preset) {
          DrxThemePreset.ANIME_SKETCH -> "#F7F7F3E9"
          DrxThemePreset.HAND_DRAWN_CARTOON -> "#F7FFF8E8"
          else -> "#F7F2F4F0"
        }
      val end =
        when (preset) {
          DrxThemePreset.ANIME_SKETCH -> "#F7EFEAD9"
          DrxThemePreset.HAND_DRAWN_CARTOON -> "#F7FFEED2"
          else -> "#F7E7EAE4"
        }
      val cardBg =
        when (preset) {
          DrxThemePreset.ANIME_SKETCH -> "#FFFDF8"
          DrxThemePreset.HAND_DRAWN_CARTOON -> "#FFFFFF"
          else -> "#FAFCF8"
        }
      val secBg =
        when (preset) {
          DrxThemePreset.ANIME_SKETCH -> "#EDE8DA"
          DrxThemePreset.HAND_DRAWN_CARTOON -> "#FFECC9"
          else -> "#E5EAE1"
        }
      return HudThemePalette(
        isLightPaper = true,
        panelStartHex = start,
        panelEndHex = end,
        dockBgHex = start,
        cardBgHex = cardBg,
        secondaryBgHex = secBg,
        borderHex = if (preset.isSketchOutline) "#232838" else "#94A3B8",
        primaryHex = basePrimary,
        accentHex = baseAccent,
        textPrimaryHex = "#181C26",
        textSilverHex = "#2E3548",
        textMutedHex = "#5A647A",
        dangerBgHex = "#FDE2E6",
        cornerRadiusDp = if (preset == DrxThemePreset.HAND_DRAWN_CARTOON) 22 else 18,
        panelStrokeDp = if (preset.isSketchOutline) 2 else 1,
      )
    }

    val darkStart = preset.bgHex.toRgbHex("F2")
    val darkEnd = preset.cardHex.toRgbHex("F2")
    val darkBorder =
      if (preset == DrxThemePreset.MANGA_DARK) "#D1D5DB"
      else baseAccent
    return HudThemePalette(
      isLightPaper = false,
      panelStartHex = darkStart,
      panelEndHex = darkEnd,
      dockBgHex = preset.bgHex.toRgbHex("EB"),
      cardBgHex = preset.cardHex.toRgbHex(),
      secondaryBgHex =
        when (preset) {
          DrxThemePreset.MANGA_DARK -> "#222530"
          DrxThemePreset.ANIME_NEON -> "#211842"
          DrxThemePreset.PURPLE_NEON -> "#21193B"
          DrxThemePreset.RED_INFERNO -> "#2C161D"
          else -> BG_SECONDARY
        },
      borderHex = darkBorder,
      primaryHex = basePrimary,
      accentHex = baseAccent,
      textPrimaryHex = TEXT_PRIMARY,
      textSilverHex = COLOR_SILVER,
      textMutedHex = TEXT_MUTED,
      dangerBgHex = "#4A1826",
      cornerRadiusDp =
        when {
          preset == DrxThemePreset.MANGA_DARK -> 12
          prefs.floatingPanelStyle == FloatingPanelStyle.MINIMAL_HUD -> 18
          else -> 26
        },
      panelStrokeDp = if (preset.isSketchOutline || prefs.floatingPanelStyle == FloatingPanelStyle.CYBER_GRID) 2 else 1,
    )
  }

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
    val palette = resolveHudPalette(prefs)
    val metrics = context.resources.displayMetrics
    val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val safeScale = prefs.floatingScale.sanitizeFinite(1f).coerceIn(0.75f, 1.25f)
    val screenW = metrics.widthPixels.coerceAtLeast(320)
    val screenH = metrics.heightPixels.coerceAtLeast(320)

    val dockWidth = dp(context, 48)
    val gapWidth = dp(context, 8)
    val maxAvailableForPanel = (screenW - dockWidth - gapWidth - dp(context, 20)).coerceAtLeast(dp(context, 240))
    val desiredPanelW =
      dp(
        context,
        ((if (isLandscape) 456 else 334) * safeScale).safeRoundToInt(334).coerceIn(256, 510),
      )
    val panelWidth = desiredPanelW.coerceAtMost(maxAvailableForPanel)
    val panelMaxHeight =
      (screenH * (if (isLandscape) 0.88f else 0.78f)).safeRoundToInt(540).coerceAtLeast(dp(context, 270))

    val rootAssembly =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }

    val panelStrokeWidth = dp(context, palette.panelStrokeDp).coerceAtLeast(1)
    val tileAnimEnabled = prefs.animationsEnabled && prefs.animationIntensity != AnimationIntensity.OFF
    val sharpMonoIcons = prefs.hudIconStyle == HudIconStyle.SHARP_MONO || prefs.themePreset == DrxThemePreset.MANGA_DARK

    // 1. Left Quick App Sidebar Dock (8 items)
    val dockShell =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background =
          GradientDrawable().apply {
            setColor(palette.dockBgHex.toColorInt())
            setStroke(panelStrokeWidth, palette.borderHex.toColorInt())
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
      val iconDrawable = entry.shortcut?.packageName?.let { tweaksManager.loadAppIconDrawable(it) }
      dockItemsCol.addView(
        createDockItemButton(
          context = context,
          label = entry.shortTag,
          contentDesc = entry.contentDesc,
          appDrawable = iconDrawable,
          fallbackIconRes = entry.fallbackIconRes,
          accentHex = if (sharpMonoIcons) palette.textSilverHex else entry.accentHex,
          palette = palette,
          animationsEnabled = tileAnimEnabled,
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

    // 2. Main Control Center Panel (Theme-Matched Glass / Paper / Manga HUD)
    val mainCard =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background =
          GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
              palette.panelStartHex.toColorInt(),
              palette.panelEndHex.toColorInt(),
            ),
          ).apply {
            setStroke(
              panelStrokeWidth,
              palette.borderHex.toColorInt(),
            )
            cornerRadius = dp(context, palette.cornerRadiusDp).toFloat()
          }
        alpha = prefs.floatingAlpha.coerceIn(0.55f, 1.0f)
        setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
        layoutParams = LinearLayout.LayoutParams(panelWidth, panelMaxHeight)
        isClickable = true
        setOnClickListener {}
      }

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
          val outward = if (isRight) dx > dp(context, 56) else dx < -dp(context, 56)
          if (outward) {
            callbacks.onCollapseOnly()
            true
          } else false
        }
        else -> false
      }
    }

    // Header: DRX Logo + Title + Subtitle + Clock + Status Dot + Vector Actions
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
            setColor(palette.cardBgHex.toColorInt())
            setStroke(1, palette.primaryHex.toColorInt())
            cornerRadius = dp(context, 10).toFloat()
          }
        setPadding(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4))
        layoutParams =
          LinearLayout.LayoutParams(dp(context, 32), dp(context, 32)).apply {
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
        text = "DRX GAME SPACE"
        setTextColor(palette.textPrimaryHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        typeface = DrxOverlayFonts.manropeBold(context)
      }
    val subtitleTxt =
      TextView(context).apply {
        text =
          SmartFloatingSessionManager.current().gameName?.takeIf { it.isNotBlank() }
            ?: "PERFORMANCE CONTROL CENTER"
        setTextColor(palette.accentHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        typeface = DrxOverlayFonts.interBold(context)
      }
    val metaRow =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(context, 2), 0, 0)
      }
    val clockView =
      TextView(context).apply {
        text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        setTextColor(palette.textSilverHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        fontFeatureSettings = "tnum"
        typeface = DrxOverlayFonts.interSemiBold(context)
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
          ).apply { marginEnd = dp(context, 6) }
      }
    val statusDot =
      View(context).apply {
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(palette.accentHex.toColorInt())
          }
        layoutParams =
          LinearLayout.LayoutParams(dp(context, 6), dp(context, 6)).apply {
            marginEnd = dp(context, 4)
          }
      }
    val statusPill =
      TextView(context).apply {
        text = "GAME ACTIVE — 00:00"
        setTextColor(palette.accentHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        fontFeatureSettings = "tnum"
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        typeface = DrxOverlayFonts.interSemiBold(context)
      }
    metaRow.addView(clockView)
    metaRow.addView(statusDot)
    metaRow.addView(statusPill)
    titleCol.addView(titleTxt)
    titleCol.addView(subtitleTxt)
    titleCol.addView(metaRow)

    headerRow.addView(logo)
    headerRow.addView(titleCol)
    headerRow.addView(
      createHeaderVectorBtn(
        context = context,
        iconRes = R.drawable.ic_hud_minimize,
        tintHex = palette.textSilverHex,
        palette = palette,
        desc = "Minimize Panel",
        onClick = callbacks.onCollapseOnly,
      )
    )
    headerRow.addView(
      createHeaderVectorBtn(
        context = context,
        iconRes = R.drawable.ic_rail_settings,
        tintHex = palette.textSilverHex,
        palette = palette,
        desc = "Overlay Settings",
        onClick = callbacks.onOpenSettings,
      )
    )
    headerRow.addView(
      createHeaderVectorBtn(
        context = context,
        iconRes = R.drawable.ic_hud_close,
        tintHex = COLOR_RED,
        palette = palette,
        desc = "Close Panel",
        onClick = callbacks.onStopHudService,
      )
    )
    mainCard.addView(headerRow)

    val feedbackLine =
      TextView(context).apply {
        text = if (isIndo) "DRX Game Space aktif (${prefs.themePreset.displayName})" else "DRX Game Space ready (${prefs.themePreset.displayName})"
        setTextColor(palette.accentHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        typeface = DrxOverlayFonts.interMedium(context)
        setPadding(dp(context, 2), dp(context, 5), dp(context, 2), dp(context, 6))
      }
    mainCard.addView(feedbackLine)

    // Body Split: 6-Item Left Vertical Vector Navigation Rail + Right Pages Frame
    val bodySplit =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
      }

    val railWidth = dp(context, if (isLandscape) 64 else 58)
    val railScroll =
      ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        background =
          GradientDrawable().apply {
            setColor(palette.cardBgHex.toColorInt())
            setStroke(1, palette.borderHex.toColorInt())
            cornerRadius = dp(context, 16).toFloat()
          }
        setPadding(dp(context, 3), dp(context, 4), dp(context, 3), dp(context, 4))
        layoutParams =
          LinearLayout.LayoutParams(railWidth, LinearLayout.LayoutParams.MATCH_PARENT).apply {
            marginEnd = dp(context, 8)
          }
      }
    val railCol =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
      }

    val railSpecs =
      listOf(
        Triple(Island2Tab.PERFORMANCE, "Perf", R.drawable.ic_rail_performance),
        Triple(Island2Tab.GAMING_TOOLS, "Tools", R.drawable.ic_rail_tools),
        Triple(Island2Tab.GAMES, "Apps", R.drawable.ic_rail_apps),
        Triple(Island2Tab.SYSTEM_MONITOR, "Monitor", R.drawable.ic_rail_monitor),
        Triple(Island2Tab.CUSTOMIZATION, "Custom", R.drawable.ic_rail_custom),
        Triple(Island2Tab.SETTINGS, "Settings", R.drawable.ic_rail_settings),
      )
    val railButtons = LinkedHashMap<Island2Tab, ControlIsland2Bindings.RailButtonRefs>()
    railSpecs.forEach { (tab, label, iconRes) ->
      val refs =
        createRailButton(
          context = context,
          label = label,
          iconRes = iconRes,
          selected = activeTab == tab,
          palette = palette,
          onClick = { callbacks.onSelectTab(tab) },
        )
      railButtons[tab] = refs
      railCol.addView(refs.container)
    }
    railScroll.addView(railCol)
    bodySplit.addView(railScroll)

    val pagesWrapper =
      FrameLayout(context).apply {
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
      }

    // PAGE 1: PERFORMANCE
    val performancePage =
      ScrollView(context).apply {
        visibility = if (activeTab == Island2Tab.PERFORMANCE) View.VISIBLE else View.GONE
        isVerticalScrollBarEnabled = false
      }
    val perfCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    val telemetryCard = createCardBox(context, palette)
    val telemetrySplit =
      LinearLayout(context).apply {
        orientation = if (isLandscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
      }
    val visibleStats = prefs.floatingVisibleStats
    val fpsGauge =
      DrxCircularFpsGaugeView(context).apply {
        visibility = if ("FPS" in visibleStats) View.VISIBLE else View.GONE
        applyThemeColors(
          innerBg = palette.cardBgHex.toColorInt(),
          track = palette.secondaryBgHex.toColorInt(),
          rim = palette.borderHex.toColorInt(),
          valueColor = palette.textPrimaryHex.toColorInt(),
          naValueColor = palette.textSilverHex.toColorInt(),
          labelColor = palette.accentHex.toColorInt(),
          sweepStart = palette.primaryHex.toColorInt(),
          sweepEnd = palette.accentHex.toColorInt(),
        )
        layoutParams =
          LinearLayout.LayoutParams(dp(context, 86), dp(context, 86)).apply {
            if (isLandscape) marginEnd = dp(context, 10) else bottomMargin = dp(context, 6)
            gravity = Gravity.CENTER_HORIZONTAL
          }
      }
    val barsCol =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams =
          if (isLandscape) LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
          else LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
      }
    val cpuBar = appendMetricBar(context, barsCol, "CPU", palette.accentHex, palette).also {
      it.row.visibility = if ("CPU" in visibleStats) View.VISIBLE else View.GONE
    }
    val gpuBar = appendMetricBar(context, barsCol, "GPU", palette.textMutedHex, palette)
    val ramBar = appendMetricBar(context, barsCol, "RAM", palette.primaryHex, palette).also {
      it.row.visibility = if ("RAM" in visibleStats) View.VISIBLE else View.GONE
    }
    val batBar = appendMetricBar(context, barsCol, "BAT", COLOR_GREEN, palette).also {
      it.row.visibility = if ("BATTERY" in visibleStats) View.VISIBLE else View.GONE
    }
    val tempBar = appendMetricBar(context, barsCol, "TMP", COLOR_AMBER, palette).also {
      it.row.visibility = if ("TEMP" in visibleStats) View.VISIBLE else View.GONE
    }
    val netBar = appendMetricBar(context, barsCol, "NET", palette.accentHex, palette).also {
      it.row.visibility = if ("NETWORK" in visibleStats) View.VISIBLE else View.GONE
    }
    telemetrySplit.addView(fpsGauge)
    telemetrySplit.addView(barsCol)
    telemetryCard.addView(telemetrySplit)
    val fpsHonestySubtext =
      TextView(context).apply {
        text = "DRX UI FPS • Display 60Hz • Game FPS: N/A"
        setTextColor(palette.textMutedHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        typeface = DrxOverlayFonts.interMedium(context)
        setPadding(0, dp(context, 4), 0, 0)
      }
    telemetryCard.addView(fpsHonestySubtext)
    perfCol.addView(telemetryCard)

    val modeCard = createCardBox(context, palette)
    val modeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    val saverBtn =
      createModePill(
        context = context,
        label = if (isIndo) "Hemat" else "Saver",
        selected = prefs.activeProfile == GamingProfile.BATTERY_SAVER,
        palette = palette,
      ) {
        callbacks.onSelectProfile(GamingProfile.BATTERY_SAVER)
      }
    val balancedBtn =
      createModePill(
        context = context,
        label = "Balanced",
        selected = prefs.activeProfile == GamingProfile.BALANCED,
        palette = palette,
      ) {
        callbacks.onSelectProfile(GamingProfile.BALANCED)
      }
    val performanceBtn =
      createModePill(
        context = context,
        label = "Performance",
        selected = prefs.activeProfile == GamingProfile.PERFORMANCE,
        palette = palette,
      ) {
        callbacks.onSelectProfile(GamingProfile.PERFORMANCE)
      }
    (performanceBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
    modeRow.addView(saverBtn)
    modeRow.addView(balancedBtn)
    modeRow.addView(performanceBtn)
    modeCard.addView(modeRow)
    val quickBoostRow =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(0, dp(context, 6), 0, 0)
      }
    quickBoostRow.addView(
      createCompactActionBtn(
        context,
        "Boost RAM",
        palette.primaryHex,
        palette,
        callbacks.onBoostMemory,
      )
    )
    quickBoostRow.addView(
      createCompactActionBtn(
        context,
        if (isIndo) "Akhiri Sesi" else "End Session",
        palette.dangerBgHex,
        palette,
        callbacks.onEndGameSession,
      ).apply {
        (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
      }
    )
    modeCard.addView(quickBoostRow)
    perfCol.addView(modeCard)
    performancePage.addView(perfCol)

    // PAGE 2: GAMING TOOLS (10 Wired Tools + Session Timer Footer)
    val toolsPage =
      ScrollView(context).apply {
        visibility = if (activeTab == Island2Tab.GAMING_TOOLS) View.VISIBLE else View.GONE
        isVerticalScrollBarEnabled = false
      }
    val toolsCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    val gridCard = createCardBox(context, palette)
    gridCard.addView(
      TextView(context).apply {
        text = if (isIndo) "Alat Gaming Cepat" else "Gaming Tools"
        setTextColor(palette.accentHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = DrxOverlayFonts.manropeSemiBold(context)
        setPadding(0, 0, 0, dp(context, 6))
      }
    )

    val shotTile = createVectorToolTile(context, "Screenshot", R.drawable.ic_hud_screenshot, false, tileAnimEnabled, sharpMonoIcons, palette, callbacks.onScreenshot)
    val recTile = createVectorToolTile(
      context,
      if (isRecording) "Stop Rec" else "Screen Rec",
      R.drawable.ic_hud_record,
      isRecording,
      tileAnimEnabled,
      sharpMonoIcons,
      palette,
      callbacks.onScreenRecorder,
    )
    val voiceTile = createVectorToolTile(
      context,
      if (isVoicePreviewRunning) "Voice ON" else "Voice: ${voicePreset.name.take(5)}",
      R.drawable.ic_hud_voice,
      isVoicePreviewRunning,
      tileAnimEnabled,
      sharpMonoIcons,
      palette,
      callbacks.onVoiceChanger,
    )
    val boostTile = createVectorToolTile(context, "Boost RAM", R.drawable.ic_hud_boost, false, tileAnimEnabled, sharpMonoIcons, palette, callbacks.onBoostMemory)
    val pingTile = createVectorToolTile(context, "Ping Probe", R.drawable.ic_hud_network, false, tileAnimEnabled, sharpMonoIcons, palette, callbacks.onQuickPingProbe)
    val calcTile = createVectorToolTile(context, "Calculator", R.drawable.ic_hud_notes, false, tileAnimEnabled, sharpMonoIcons, palette, callbacks.onOpenCalculatorMiniWindow)
    val netTile = createVectorToolTile(context, "Net Test", R.drawable.ic_hud_network, false, tileAnimEnabled, sharpMonoIcons, palette) {
      callbacks.onOpenRoute(ToolRoutes.NETWORK)
    }
    val lagTile = createVectorToolTile(context, "Lag Check", R.drawable.ic_hud_lag, false, tileAnimEnabled, sharpMonoIcons, palette) {
      callbacks.onOpenRoute(ToolRoutes.LAG_DETECTIVE)
    }
    val touchTile = createVectorToolTile(context, "Touch Test", R.drawable.ic_hud_touch, false, tileAnimEnabled, sharpMonoIcons, palette) {
      callbacks.onOpenRoute(ToolRoutes.TOUCH_TEST)
    }
    val notesTile = createVectorToolTile(context, "Notes", R.drawable.ic_hud_notes, false, tileAnimEnabled, sharpMonoIcons, palette, callbacks.onQuickNotes)
    val timerTile = createVectorToolTile(context, "Mini Timer", R.drawable.ic_hud_timer, false, tileAnimEnabled, sharpMonoIcons, palette, callbacks.onOpenTimerMiniWindow)
    val moreTile = createVectorToolTile(context, "Perf Engine", R.drawable.ic_rail_performance, false, tileAnimEnabled, sharpMonoIcons, palette) {
      callbacks.onOpenRoute(ToolRoutes.PERFORMANCE_ENGINE)
    }

    val toolPairs =
      listOf(
        shotTile to recTile,
        voiceTile to boostTile,
        pingTile to calcTile,
        netTile to lagTile,
        touchTile to notesTile,
        timerTile to moreTile,
      )
    toolPairs.forEachIndexed { idx, (left, right) ->
      val row =
        LinearLayout(context).apply {
          orientation = LinearLayout.HORIZONTAL
          if (idx < toolPairs.lastIndex) setPadding(0, 0, 0, dp(context, 5))
        }
      (right.first.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
      row.addView(left.first)
      row.addView(right.first)
      gridCard.addView(row)
    }
    toolsCol.addView(gridCard)

    val volumeCard = createCardBox(context, palette)
    val volumeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    val volumeReadoutText =
      TextView(context).apply {
        text = "VOL: --%"
        setTextColor(palette.textPrimaryHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        fontFeatureSettings = "tnum"
        typeface = DrxOverlayFonts.manropeSemiBold(context)
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
          ).apply { marginEnd = dp(context, 8) }
      }
    val volDownBtn =
      createCompactActionBtn(context, "Vol -", palette.secondaryBgHex, palette) {
        callbacks.onAdjustMediaVolumeDelta(-10)
      }
    val volUpBtn =
      createCompactActionBtn(context, "Vol +", palette.secondaryBgHex, palette) {
        callbacks.onAdjustMediaVolumeDelta(10)
      }
    val volumeMuteBtn =
      createCompactActionBtn(context, "Mute", palette.primaryHex, palette) {
        callbacks.onToggleMuteMediaVolume()
      }.apply {
        (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
      }
    volumeRow.addView(volumeReadoutText)
    volumeRow.addView(volDownBtn)
    volumeRow.addView(volUpBtn)
    volumeRow.addView(volumeMuteBtn)
    volumeCard.addView(volumeRow)
    toolsCol.addView(volumeCard)

    val displayControlCard = createCardBox(context, palette)
    val brightRow = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      setPadding(0, 0, 0, dp(context, 6))
    }
    val brightnessReadoutText =
      TextView(context).apply {
        text = "BRT: --%"
        setTextColor(palette.textPrimaryHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        fontFeatureSettings = "tnum"
        typeface = DrxOverlayFonts.manropeSemiBold(context)
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
          ).apply { marginEnd = dp(context, 8) }
      }
    val brtDownBtn =
      createCompactActionBtn(context, "Brt -", palette.secondaryBgHex, palette) {
        callbacks.onAdjustBrightnessDelta(-15)
      }
    val brtUpBtn =
      createCompactActionBtn(context, "Brt +", palette.secondaryBgHex, palette) {
        callbacks.onAdjustBrightnessDelta(15)
      }.apply {
        (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
      }
    brightRow.addView(brightnessReadoutText)
    brightRow.addView(brtDownBtn)
    brightRow.addView(brtUpBtn)
    displayControlCard.addView(brightRow)

    val quickSwitchRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    val autoRotateToggleBtn =
      createCompactActionBtn(
        context,
        if (tweaksManager.isSystemAutoRotationEnabled()) "Rot: Auto" else "Rot: Lock",
        if (tweaksManager.isSystemAutoRotationEnabled()) palette.primaryHex else palette.secondaryBgHex,
        palette,
        callbacks.onToggleAutoRotation,
      )
    val dndToggleBtn =
      createCompactActionBtn(
        context,
        if (tweaksManager.isDndEnabled()) "DND: ON" else "DND: OFF",
        if (tweaksManager.isDndEnabled()) palette.primaryHex else palette.secondaryBgHex,
        palette,
        callbacks.onToggleDnd,
      )
    val notifAccessBtn =
      createCompactActionBtn(
        context,
        if (isIndo) "Izin Notif" else "Notif Access",
        palette.secondaryBgHex,
        palette,
        callbacks.onOpenNotificationAccessSettings,
      ).apply {
        (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
      }
    quickSwitchRow.addView(autoRotateToggleBtn)
    quickSwitchRow.addView(dndToggleBtn)
    quickSwitchRow.addView(notifAccessBtn)
    displayControlCard.addView(quickSwitchRow)
    toolsCol.addView(displayControlCard)

    val footerCard = createCardBox(context, palette)
    val footerRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    val timerReadoutView =
      TextView(context).apply {
        text = "00:00"
        setTextColor(palette.textPrimaryHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        fontFeatureSettings = "tnum"
        typeface = DrxOverlayFonts.manropeBold(context)
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
          ).apply { marginEnd = dp(context, 8) }
      }
    val timerToggleBtn =
      createCompactActionBtn(
        context,
        if (timerRunning) "Pause" else "Start",
        if (timerRunning) palette.primaryHex else palette.secondaryBgHex,
        palette,
        callbacks.onToggleTimer,
      )
    val timerResetBtn = createCompactActionBtn(context, "Reset", palette.secondaryBgHex, palette, callbacks.onResetTimer)
    val hudToggleBtn =
      createCompactActionBtn(
        context,
        if (prefs.hudOverlayEnabled) "HUD ON" else "HUD",
        if (prefs.hudOverlayEnabled) palette.primaryHex else palette.secondaryBgHex,
        palette,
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

    // PAGE 3: APPS / GAMES
    val gamesPage =
      ScrollView(context).apply {
        visibility = if (activeTab == Island2Tab.GAMES) View.VISIBLE else View.GONE
        isVerticalScrollBarEnabled = false
      }
    val gamesListContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    gamesPage.addView(gamesListContainer)

    // PAGE 4: SYSTEM MONITOR
    val monitorPage =
      ScrollView(context).apply {
        visibility = if (activeTab == Island2Tab.SYSTEM_MONITOR) View.VISIBLE else View.GONE
        isVerticalScrollBarEnabled = false
      }
    val monitorCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val monitorCard = createCardBox(context, palette)
    val monitorHeader =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, 0, 0, dp(context, 6))
      }
    val monitorSummaryText =
      TextView(context).apply {
        text = if (isIndo) "Pemantauan Sistem Langsung" else "Live System Monitor"
        setTextColor(palette.textPrimaryHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = DrxOverlayFonts.manropeSemiBold(context)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
      }
    val monitorThermalBadge = createStatusChip(context, "Normal", COLOR_GREEN)
    monitorHeader.addView(monitorSummaryText)
    monitorHeader.addView(monitorThermalBadge)
    val monitorDetailText =
      TextView(context).apply {
        text = "Reading live device telemetry..."
        setTextColor(palette.textSilverHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        fontFeatureSettings = "tnum"
        setLineSpacing(dp(context, 3).toFloat(), 1f)
        typeface = DrxOverlayFonts.interRegular(context)
      }
    val monitorOpenBtn =
      createCompactActionBtn(
        context,
        if (isIndo) "Buka Device Monitor Penuh" else "Open Full Device Monitor",
        palette.primaryHex,
        palette,
      ) {
        callbacks.onOpenRoute(MainRoutes.TOOLS)
      }.apply {
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, 38),
          ).apply { topMargin = dp(context, 8) }
      }
    monitorCard.addView(monitorHeader)
    monitorCard.addView(monitorDetailText)
    monitorCard.addView(monitorOpenBtn)
    monitorCol.addView(monitorCard)
    monitorPage.addView(monitorCol)

    // PAGE 5: CUSTOMIZATION
    val customizationPage =
      ScrollView(context).apply {
        visibility = if (activeTab == Island2Tab.CUSTOMIZATION) View.VISIBLE else View.GONE
        isVerticalScrollBarEnabled = false
      }
    val customCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val customCard = createCardBox(context, palette)
    customCard.addView(
      TextView(context).apply {
        text = if (isIndo) "Kustomisasi HUD Cepat" else "HUD Quick Customization"
        setTextColor(palette.accentHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = DrxOverlayFonts.manropeSemiBold(context)
        setPadding(0, 0, 0, dp(context, 6))
      }
    )

    val opacityReadoutText =
      TextView(context).apply {
        text = "Opacity: ${(prefs.floatingAlpha * 100f).safeRoundToInt()}%"
        setTextColor(palette.textPrimaryHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = DrxOverlayFonts.interMedium(context)
        setPadding(0, 0, 0, dp(context, 4))
      }
    val opacityRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(context, 8)) }
    val opDownBtn =
      createCompactActionBtn(context, "Opacity -", palette.secondaryBgHex, palette) {
        val next = (prefs.floatingAlpha - 0.1f).coerceIn(0.55f, 1.0f)
        callbacks.onAdjustOpacity(next)
      }
    val opUpBtn =
      createCompactActionBtn(context, "Opacity +", palette.secondaryBgHex, palette) {
        val next = (prefs.floatingAlpha + 0.1f).coerceIn(0.55f, 1.0f)
        callbacks.onAdjustOpacity(next)
      }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 }
    opacityRow.addView(opDownBtn)
    opacityRow.addView(opUpBtn)

    customCard.addView(opacityReadoutText)
    customCard.addView(opacityRow)

    customCard.addView(
      TextView(context).apply {
        text = if (isIndo) "Ukuran Panel" else "Panel Scale"
        setTextColor(palette.textMutedHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = DrxOverlayFonts.interMedium(context)
        setPadding(0, 0, 0, dp(context, 4))
      }
    )
    val scaleRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(context, 8)) }
    val scaleCompactBtn = createModePill(context, "Compact", prefs.floatingScale <= 0.88f, palette) { callbacks.onAdjustScale(0.84f) }
    val scaleNormalBtn = createModePill(context, "Normal", prefs.floatingScale in 0.89f..1.08f, palette) { callbacks.onAdjustScale(1.0f) }
    val scaleLargeBtn = createModePill(context, "Large", prefs.floatingScale > 1.08f, palette) { callbacks.onAdjustScale(1.16f) }
    (scaleLargeBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
    scaleRow.addView(scaleCompactBtn)
    scaleRow.addView(scaleNormalBtn)
    scaleRow.addView(scaleLargeBtn)
    customCard.addView(scaleRow)

    customCard.addView(
      TextView(context).apply {
        text = if (isIndo) "Posisi Edge Handle" else "Edge Handle Side"
        setTextColor(palette.textMutedHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = DrxOverlayFonts.interMedium(context)
        setPadding(0, 0, 0, dp(context, 4))
      }
    )
    val edgeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(context, 8)) }
    val edgeLeftBtn = createModePill(context, "Left", prefs.floatingEdgeSide == 0, palette) { callbacks.onToggleEdgeSide(0) }
    val edgeRightBtn = createModePill(context, "Right", prefs.floatingEdgeSide == 1, palette) { callbacks.onToggleEdgeSide(1) }
    (edgeRightBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
    edgeRow.addView(edgeLeftBtn)
    edgeRow.addView(edgeRightBtn)
    customCard.addView(edgeRow)

    val autoHideToggleBtn =
      createCompactActionBtn(
        context,
        if (prefs.floatingAutoHide) "Auto-Hide Handle: ON" else "Auto-Hide Handle: OFF",
        if (prefs.floatingAutoHide) palette.primaryHex else palette.secondaryBgHex,
        palette,
      ) {
        callbacks.onToggleAutoHide(!prefs.floatingAutoHide)
      }.apply {
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, 36),
          ).apply { bottomMargin = dp(context, 6) }
      }
    customCard.addView(autoHideToggleBtn)

    val openCustomCenterBtn =
      createCompactActionBtn(
        context,
        if (isIndo) "Buka DRX Theme Studio" else "Open DRX Theme Studio",
        palette.secondaryBgHex,
        palette,
      ) {
        callbacks.onOpenRoute(ToolRoutes.CUSTOMIZATION)
      }.apply {
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, 36),
          )
      }
    customCard.addView(openCustomCenterBtn)
    customCol.addView(customCard)
    customizationPage.addView(customCol)

    // PAGE 6: SETTINGS
    val settingsPage =
      ScrollView(context).apply {
        visibility = if (activeTab == Island2Tab.SETTINGS) View.VISIBLE else View.GONE
        isVerticalScrollBarEnabled = false
      }
    val settingsCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val settingsCard = createCardBox(context, palette)
    settingsCard.addView(
      TextView(context).apply {
        text = if (isIndo) "Pengaturan Floating HUD" else "Floating HUD Settings"
        setTextColor(palette.accentHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = DrxOverlayFonts.manropeSemiBold(context)
        setPadding(0, 0, 0, dp(context, 8))
      }
    )

    fun addSettingsBtn(label: String, bgHex: String, onClick: () -> Unit) {
      settingsCard.addView(
        createCompactActionBtn(context, label, bgHex, palette, onClick).apply {
          layoutParams =
            LinearLayout.LayoutParams(
              LinearLayout.LayoutParams.MATCH_PARENT,
              dp(context, 38),
            ).apply { bottomMargin = dp(context, 6) }
        }
      )
    }

    addSettingsBtn(
      if (isIndo) "Izin Akses Penggunaan (Usage Access)" else "Usage Access Permission Settings",
      palette.secondaryBgHex,
      callbacks.onOpenUsageAccessSettings,
    )
    addSettingsBtn(
      if (isIndo) "Setelan Izin Overlay" else "Overlay Permission Settings",
      palette.secondaryBgHex,
      callbacks.onOpenOverlayPermissionSettings,
    )
    addSettingsBtn(
      if (isIndo) "Setelan Optimasi Baterai" else "Battery Optimization Settings",
      palette.secondaryBgHex,
      callbacks.onOpenBatteryOptimizationSettings,
    )
    addSettingsBtn(
      if (isIndo) "Buka Pengaturan & Diagnostik HUD" else "Open HUD Settings & Diagnostics",
      palette.primaryHex,
      callbacks.onOpenSettings,
    )
    addSettingsBtn(
      if (isIndo) "Akhiri Sesi Bermain" else "End Game Session",
      palette.dangerBgHex,
      callbacks.onEndGameSession,
    )
    settingsCol.addView(settingsCard)
    settingsPage.addView(settingsCol)

    val pagesMap =
      mapOf(
        Island2Tab.PERFORMANCE to performancePage,
        Island2Tab.GAMING_TOOLS to toolsPage,
        Island2Tab.GAMES to gamesPage,
        Island2Tab.SYSTEM_MONITOR to monitorPage,
        Island2Tab.CUSTOMIZATION to customizationPage,
        Island2Tab.SETTINGS to settingsPage,
      )
    pagesMap.values.forEach { pagesWrapper.addView(it) }

    bodySplit.addView(pagesWrapper)
    mainCard.addView(bodySplit)

    rootAssembly.addView(dockShell)
    rootAssembly.addView(mainCard)

    val toolsBtnRef = railButtons.getValue(Island2Tab.GAMING_TOOLS).label
    val gamesBtnRef = railButtons.getValue(Island2Tab.GAMES).label

    return ControlIsland2Bindings(
      rootAssembly = rootAssembly,
      mainCard = mainCard,
      dockContainer = dockShell,
      clockView = clockView,
      statusDot = statusDot,
      statusPill = statusPill,
      sessionSubtitleView = subtitleTxt,
      toolsTabBtn = toolsBtnRef,
      gamesTabBtn = gamesBtnRef,
      railButtons = railButtons,
      pages = pagesMap,
      performancePage = performancePage,
      toolsPage = toolsPage,
      gamesPage = gamesPage,
      monitorPage = monitorPage,
      customizationPage = customizationPage,
      settingsPage = settingsPage,
      gamesListContainer = gamesListContainer,
      fpsGauge = fpsGauge,
      fpsHonestySubtext = fpsHonestySubtext,
      palette = palette,
      cpuBar = cpuBar,
      gpuBar = gpuBar,
      ramBar = ramBar,
      batBar = batBar,
      tempBar = tempBar,
      netBar = netBar,
      saverBtn = saverBtn,
      balancedBtn = balancedBtn,
      performanceBtn = performanceBtn,
      recTileBtn = recTile.second,
      voiceTileBtn = voiceTile.second,
      hudToggleBtn = hudToggleBtn,
      timerReadoutView = timerReadoutView,
      timerToggleBtn = timerToggleBtn,
      feedbackLine = feedbackLine,
      monitorSummaryText = monitorSummaryText,
      monitorThermalBadge = monitorThermalBadge,
      monitorDetailText = monitorDetailText,
      opacityReadoutText = opacityReadoutText,
      scaleCompactBtn = scaleCompactBtn,
      scaleNormalBtn = scaleNormalBtn,
      scaleLargeBtn = scaleLargeBtn,
      edgeLeftBtn = edgeLeftBtn,
      edgeRightBtn = edgeRightBtn,
      autoHideToggleBtn = autoHideToggleBtn,
      volumeReadoutText = volumeReadoutText,
      volumeMuteBtn = volumeMuteBtn,
      brightnessReadoutText = brightnessReadoutText,
      autoRotateToggleBtn = autoRotateToggleBtn,
      dndToggleBtn = dndToggleBtn,
    )
  }

  fun applySelectedTab(
    context: Context,
    bindings: ControlIsland2Bindings,
    activeTab: Island2Tab,
    animationsEnabled: Boolean,
  ) {
    val palette = bindings.palette
    bindings.pages.forEach { (tab, page) ->
      page.visibility = if (tab == activeTab) View.VISIBLE else View.GONE
    }
    bindings.railButtons.forEach { (tab, refs) ->
      val selected = tab == activeTab
      refs.container.background =
        GradientDrawable().apply {
          setColor(if (selected) palette.secondaryBgHex.toColorInt() else Color.TRANSPARENT)
          setStroke(1, if (selected) palette.primaryHex.toColorInt() else Color.TRANSPARENT)
          cornerRadius = dp(context, 12).toFloat()
        }
      refs.indicator.visibility = if (selected) View.VISIBLE else View.INVISIBLE
      refs.icon.setColorFilter((if (selected) palette.accentHex else palette.textMutedHex).toColorInt())
      refs.label.setTextColor((if (selected) palette.accentHex else palette.textMutedHex).toColorInt())
      refs.label.typeface =
        if (selected) DrxOverlayFonts.interBold(context) else DrxOverlayFonts.interMedium(context)
    }
    bindings.fpsGauge.setAnimationsAllowed(activeTab == Island2Tab.PERFORMANCE && animationsEnabled)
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
    sessionSnapshot: SmartFloatingSessionSnapshot = SmartFloatingSessionManager.current(),
    mediaVolumePercent: Int = -1,
    brightnessPercent: Int = -1,
    autoRotateEnabled: Boolean = true,
    dndEnabled: Boolean = false,
  ) {
    val monActive = prefs.deviceMonitoringActive
    val palette = bindings.palette
    bindings.clockView.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    if (!sessionSnapshot.gameName.isNullOrBlank()) {
      bindings.sessionSubtitleView.text = sessionSnapshot.gameName
    } else {
      bindings.sessionSubtitleView.text = "PERFORMANCE CONTROL CENTER"
    }

    val displayPhase = sessionSnapshot.resolveDisplayPhase()
    val statusColorHex =
      when {
        isRecording -> COLOR_RED
        displayPhase == SessionDisplayPhase.GAME_SESSION_ENDING -> COLOR_RED
        displayPhase == SessionDisplayPhase.GAME_TEMPORARILY_BACKGROUND ||
          displayPhase == SessionDisplayPhase.UNKNOWN -> COLOR_AMBER
        !monActive -> COLOR_AMBER
        displayPhase == SessionDisplayPhase.GAME_ACTIVE || prefs.gamingModeActive -> COLOR_GREEN
        else -> palette.accentHex
      }
    (bindings.statusDot.background as? GradientDrawable)?.setColor(statusColorHex.toColorInt())
    bindings.statusPill.apply {
      text =
        when {
          isRecording -> "REC ${ScreenRecorderService.formatDuration(recElapsedSeconds)}"
          sessionSnapshot.hasLiveSession || sessionSnapshot.state == SmartFloatingSessionState.SESSION_ENDED ->
            sessionSnapshot.formatDisplayPhaseBanner(isIndo = isIndo)
          !monActive -> "PAUSED"
          else -> "MONITORING"
        }
      setTextColor(statusColorHex.toColorInt())
    }

    val refreshMax = telemetry.displayInfo.refreshRateHz.sanitizeFinite(60f).coerceAtLeast(60f)
    val gaugeAnimOn = prefs.animationsEnabled && prefs.animationIntensity != AnimationIntensity.OFF
    bindings.fpsGauge.updateTelemetry(
      fpsValue = if (monActive) telemetry.uiFps else null,
      targetMaxFps = refreshMax,
      monitoringActive = monActive,
      animationsEnabled = gaugeAnimOn,
    )
    bindings.fpsHonestySubtext.text =
      if (isIndo) {
        "DRX UI: ${if (monActive) telemetry.uiFps.safeRoundToInt(60) else "N/A"} FPS • Layar ${refreshMax.safeRoundToInt(60)}Hz • FPS Game: N/A"
      } else {
        "DRX UI: ${if (monActive) telemetry.uiFps.safeRoundToInt(60) else "N/A"} FPS • Display ${refreshMax.safeRoundToInt(60)}Hz • Game FPS: N/A"
      }

    val cpuPct = telemetry.cpuInfo.usagePercent
    val cpuValPct = cpuPct?.safeRoundToInt()?.coerceIn(0, 100)
    val cpuLabel =
      cpuPct?.let { "${it.safeRoundToInt()}%" }
        ?: telemetry.cpuInfo.currentFreqMhz?.let { "${it}MHz" }
        ?: "N/A"
    val (cpuStatus, cpuStatusHex) = classifyLoad(cpuValPct)
    updateMetricBar(bindings.cpuBar, cpuLabel, cpuValPct ?: 0, cpuStatus, cpuStatusHex)

    // Honest GPU metric: Android non-root apps cannot query GPU % directly
    updateMetricBar(bindings.gpuBar, "N/A", 0, "N/A", TEXT_MUTED)

    val ramPct = telemetry.memoryInfo.usedPercent.safeRoundToInt().coerceIn(0, 100)
    val availMb = telemetry.memoryInfo.availBytes / (1024L * 1024L)
    val totalMb = telemetry.memoryInfo.totalBytes / (1024L * 1024L)
    val (ramStatus, ramStatusHex) = classifyRam(ramPct)
    updateMetricBar(bindings.ramBar, "$ramPct% (${availMb}MB)", ramPct, ramStatus, ramStatusHex)

    val batPct = telemetry.batteryInfo.levelPercent.coerceIn(0, 100)
    val (batStatus, batStatusHex) =
      when {
        batPct >= 50 -> "Good" to COLOR_GREEN
        batPct >= 20 -> "Normal" to COLOR_CYAN
        else -> "Critical" to COLOR_RED
      }
    updateMetricBar(bindings.batBar, "$batPct%", batPct, batStatus, batStatusHex)

    val tempC = telemetry.batteryInfo.temperatureC.sanitizeFinite(30f)
    val tempProgress = (((tempC - 20f) / 30f) * 100f).safeRoundToInt().coerceIn(5, 100)
    val (tempStatus, tempStatusHex) =
      when {
        tempC >= 44f -> "Critical" to COLOR_RED
        tempC >= 40f -> "High Usage" to COLOR_AMBER
        tempC >= 35f -> "Normal" to COLOR_CYAN
        else -> "Good" to COLOR_GREEN
      }
    updateMetricBar(bindings.tempBar, String.format(Locale.US, "%.1f°C", tempC), tempProgress, tempStatus, tempStatusHex)

    val netText =
      if (!telemetry.networkSnapshot.isConnected) "Offline"
      else {
        val spd = telemetry.networkSnapshot.linkSpeedMbps?.let { " ${it}M" } ?: ""
        "${telemetry.networkSnapshot.transportType}$spd"
      }
    val (netStatus, netStatusHex) =
      if (!telemetry.networkSnapshot.isConnected) "Critical" to COLOR_RED
      else if (telemetry.networkSnapshot.qualityLevel <= 1) "High Usage" to COLOR_AMBER
      else "Good" to COLOR_GREEN
    updateMetricBar(
      bindings.netBar,
      netText,
      if (telemetry.networkSnapshot.isConnected) 85 else 0,
      netStatus,
      netStatusHex,
    )

    // System Monitor Tab Detail Binding
    val thermalLabel =
      if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
        when (telemetry.thermalStatusCode) {
          PowerManager.THERMAL_STATUS_NONE -> "Normal"
          PowerManager.THERMAL_STATUS_LIGHT -> "Light"
          PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
          PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
          PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
          else -> "Normal"
        }
      } else {
        "Normal"
      }
    val thermalHex =
      if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
        when {
          telemetry.thermalStatusCode >= PowerManager.THERMAL_STATUS_SEVERE -> COLOR_RED
          telemetry.thermalStatusCode >= PowerManager.THERMAL_STATUS_MODERATE -> COLOR_AMBER
          else -> COLOR_GREEN
        }
      } else {
        COLOR_GREEN
      }
    styleStatusChip(bindings.monitorThermalBadge, "Thermal: $thermalLabel", thermalHex)
    val uiFpsLabel = if (monActive) "${telemetry.uiFps.safeRoundToInt(60)} UI FPS" else "PAUSED"
    val freeStorage = TimeAndSizeFormatters.formatBytesAuto(telemetry.storageInfo.freeBytes)
    bindings.monitorDetailText.text =
      buildString {
        appendLine("Display   : $uiFpsLabel (${refreshMax.safeRoundToInt(60)} Hz)")
        appendLine("CPU       : $cpuLabel (${telemetry.cpuInfo.cores} cores)")
        appendLine("GPU Load  : N/A (Android OS restricted)")
        appendLine("Memory    : $ramPct% used ($availMb / $totalMb MB free)")
        appendLine("Battery   : $batPct% | ${String.format(Locale.US, "%.1f°C", tempC)} (${telemetry.batteryInfo.chargeSource})")
        appendLine("Storage   : $freeStorage free")
        append("Network   : $netText (${telemetry.networkSnapshot.networkSubType})")
      }

    val mins = elapsedSeconds / 60L
    val secs = elapsedSeconds % 60L
    bindings.timerReadoutView.text =
      String.format(Locale.US, "%02d:%02d%s", mins, secs, if (timerRunning) " •" else "")
    bindings.timerToggleBtn.text = if (timerRunning) "Pause" else "Start"
    bindings.recTileBtn.text = if (isRecording) "Stop Rec" else "Screen Rec"
    bindings.hudToggleBtn.text = if (prefs.hudOverlayEnabled) "HUD ON" else "HUD"
    bindings.opacityReadoutText.text =
      if (isIndo) "Transparansi: ${(prefs.floatingAlpha * 100f).safeRoundToInt()}%"
      else "Opacity: ${(prefs.floatingAlpha * 100f).safeRoundToInt()}%"
    if (mediaVolumePercent >= 0) {
      bindings.volumeReadoutText.text =
        if (mediaVolumePercent == 0) (if (isIndo) "VOL: Bisu" else "VOL: Muted")
        else "VOL: $mediaVolumePercent%"
      bindings.volumeMuteBtn.text = if (mediaVolumePercent == 0) "Unmute" else "Mute"
    }
    if (brightnessPercent >= 0) {
      bindings.brightnessReadoutText.text = "BRT: $brightnessPercent%"
    }
    bindings.autoRotateToggleBtn.text = if (autoRotateEnabled) "Rot: Auto" else "Rot: Lock"
    bindings.dndToggleBtn.text = if (dndEnabled) "DND: ON" else "DND: OFF"
  }

  private fun classifyLoad(pct: Int?): Pair<String, String> =
    when {
      pct == null -> "N/A" to TEXT_MUTED
      pct >= 85 -> "Critical" to COLOR_RED
      pct >= 65 -> "High Usage" to COLOR_AMBER
      pct >= 40 -> "Normal" to COLOR_CYAN
      else -> "Good" to COLOR_GREEN
    }

  private fun classifyRam(usedPct: Int): Pair<String, String> =
    when {
      usedPct >= 88 -> "Critical" to COLOR_RED
      usedPct >= 75 -> "High Usage" to COLOR_AMBER
      usedPct >= 55 -> "Normal" to COLOR_CYAN
      else -> "Good" to COLOR_GREEN
    }

  fun populateGamesTab(
    context: Context,
    bindings: ControlIsland2Bindings,
    games: List<GameEntity>,
    tweaksManager: SystemTweaksManager,
    isIndo: Boolean,
    activeGamePkg: String? = null,
    shortcuts: List<FloatingAppShortcut> = emptyList(),
    onLaunchShortcut: (FloatingAppShortcut) -> Unit = {},
    onManagePinnedApps: () -> Unit = {},
    onLaunchGame: (GameEntity) -> Unit,
    onOpenLibrary: () -> Unit,
  ) {
    val container = bindings.gamesListContainer
    val palette = bindings.palette
    container.removeAllViews()

    if (shortcuts.isNotEmpty()) {
      appendFloatingAppsLauncherCard(
        context = context,
        container = container,
        shortcuts = shortcuts,
        tweaksManager = tweaksManager,
        isIndo = isIndo,
        palette = palette,
        onLaunchShortcut = onLaunchShortcut,
        onManagePinnedApps = onManagePinnedApps,
      )
    }

    val recent = games.filter { it.lastPlayedAt > 0L }.sortedByDescending { it.lastPlayedAt }.take(5)
    val favorites = games.filter { it.isFavorite }.sortedBy { it.appName.lowercase() }.take(6)
    val installed = games.sortedBy { it.appName.lowercase() }.take(12)

    if (games.isEmpty()) {
      val emptyBox = createCardBox(context, palette)
      emptyBox.addView(
        TextView(context).apply {
          text =
            if (isIndo) "Belum ada game di pustaka DRX. Buka Pustaka Game untuk memindai game terpasang."
            else "No games in DRX library yet. Open Game Library to scan installed games."
          setTextColor(palette.textSilverHex.toColorInt())
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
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
          activeGamePkg = activeGamePkg,
          palette = palette,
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
          activeGamePkg = activeGamePkg,
          palette = palette,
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
        activeGamePkg = activeGamePkg,
        palette = palette,
        onLaunchGame = onLaunchGame,
      )
    }

    val openLibBtn =
      TextView(context).apply {
        text = if (isIndo) "Kelola Pustaka Game" else "Manage Game Library"
        gravity = Gravity.CENTER
        setTextColor(palette.textPrimaryHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        minHeight = dp(context, 42)
        typeface = DrxOverlayFonts.interSemiBold(context)
        background =
          GradientDrawable().apply {
            setColor(palette.secondaryBgHex.toColorInt())
            setStroke(1, palette.primaryHex.toColorInt())
            cornerRadius = dp(context, 12).toFloat()
          }
        setOnClickListener { onOpenLibrary() }
      }
    container.addView(openLibBtn)
  }

  private fun appendFloatingAppsLauncherCard(
    context: Context,
    container: LinearLayout,
    shortcuts: List<FloatingAppShortcut>,
    tweaksManager: SystemTweaksManager,
    isIndo: Boolean,
    palette: HudThemePalette,
    onLaunchShortcut: (FloatingAppShortcut) -> Unit,
    onManagePinnedApps: () -> Unit,
  ) {
    val freeformCapable = tweaksManager.isFreeformWindowSupported()
    val card = createCardBox(context, palette)
    val headerRow =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, 0, 0, dp(context, 4))
      }
    headerRow.addView(
      TextView(context).apply {
        text = if (isIndo) "Peluncur Aplikasi Mengambang" else "Floating App Launcher"
        setTextColor(palette.accentHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = DrxOverlayFonts.manropeSemiBold(context)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
      }
    )
    headerRow.addView(
      createStatusChip(
        context = context,
        text = if (freeformCapable) "Freeform Ready" else (if (isIndo) "Multi/Normal" else "Multi/Normal"),
        hex = if (freeformCapable) COLOR_GREEN else COLOR_CYAN,
      )
    )
    card.addView(headerRow)

    card.addView(
      TextView(context).apply {
        text =
          if (freeformCapable) {
            if (isIndo) "Perangkat mendukung Freeform Window. Aplikasi pihak ketiga akan dibuka mengambang jika diizinkan sistem."
            else "Device supports Freeform Window. Third-party apps launch floating when permitted by the OS."
          } else {
            if (isIndo) "Catatan: Catatan/Kalkulator/Timer memakai Mini-Window DRX. Aplikasi luar (WhatsApp, dll.) dibuka normal/split-screen jika Freeform tidak didukung."
            else "Note: Notes/Calc/Timer use DRX Mini-Window. External apps (WhatsApp, etc.) open normally or via split-screen when Freeform is unsupported."
          }
        setTextColor(palette.textMutedHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
        typeface = DrxOverlayFonts.interRegular(context)
        setPadding(0, 0, 0, dp(context, 6))
      }
    )

    val launchables = shortcuts.filter { it.key != "drx_tools" }
    val rows = launchables.chunked(2)
    rows.forEachIndexed { idx, pair ->
      val row =
        LinearLayout(context).apply {
          orientation = LinearLayout.HORIZONTAL
          if (idx < rows.lastIndex) setPadding(0, 0, 0, dp(context, 5))
        }
      pair.forEachIndexed { colIdx, item ->
        val isAvailable = item.isBuiltInMiniWindow || !item.packageName.isNullOrBlank()
        val modeTag =
          when {
            item.isBuiltInMiniWindow -> "Mini"
            !isAvailable -> "N/A"
            item.supportsFreeform -> "Freeform"
            else -> if (isIndo) "Buka" else "Open"
          }
        val chip =
          LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = if (isAvailable) 1f else 0.55f
            background =
              GradientDrawable().apply {
                setColor(palette.secondaryBgHex.toColorInt())
                setStroke(1, (if (item.isBuiltInMiniWindow) palette.accentHex else palette.borderHex).toColorInt())
                cornerRadius = dp(context, 10).toFloat()
              }
            setPadding(dp(context, 7), dp(context, 6), dp(context, 7), dp(context, 6))
            layoutParams =
              LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (colIdx == 0 && pair.size > 1) marginEnd = dp(context, 5)
              }
            setOnClickListener { onLaunchShortcut(item) }
          }
        val iconView =
          ImageView(context).apply {
            val drawable = item.packageName?.let { tweaksManager.loadAppIconDrawable(it) }
            if (drawable != null) setImageDrawable(drawable)
            else setImageResource(if (item.isBuiltInMiniWindow) R.drawable.ic_hud_notes else R.drawable.ic_rail_apps)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = item.defaultLabel
            layoutParams =
              LinearLayout.LayoutParams(dp(context, 20), dp(context, 20)).apply {
                marginEnd = dp(context, 6)
              }
          }
        val txtCol =
          LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
          }
        txtCol.addView(
          TextView(context).apply {
            text = item.defaultLabel
            setTextColor(palette.textPrimaryHex.toColorInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            typeface = DrxOverlayFonts.interSemiBold(context)
          }
        )
        txtCol.addView(
          TextView(context).apply {
            text = modeTag
            setTextColor((if (item.isBuiltInMiniWindow || item.supportsFreeform) palette.accentHex else palette.textMutedHex).toColorInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
            maxLines = 1
            typeface = DrxOverlayFonts.interMedium(context)
          }
        )
        chip.addView(iconView)
        chip.addView(txtCol)
        row.addView(chip)
      }
      if (pair.size == 1) {
        row.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
      }
      card.addView(row)
    }

    val manageBtn =
      createCompactActionBtn(
        context,
        if (isIndo) "Atur Aplikasi Favorit" else "Manage Favorite Apps",
        palette.primaryHex,
        palette,
        onManagePinnedApps,
      ).apply {
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, 36),
          ).apply { topMargin = dp(context, 6) }
      }
    card.addView(manageBtn)
    container.addView(card)
  }

  private fun appendGameSection(
    context: Context,
    container: LinearLayout,
    title: String,
    games: List<GameEntity>,
    tweaksManager: SystemTweaksManager,
    isIndo: Boolean,
    activeGamePkg: String?,
    palette: HudThemePalette,
    onLaunchGame: (GameEntity) -> Unit,
  ) {
    val card = createCardBox(context, palette)
    card.addView(
      TextView(context).apply {
        text = title
        setTextColor(palette.accentHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = DrxOverlayFonts.manropeSemiBold(context)
        setPadding(0, 0, 0, dp(context, 6))
      }
    )

    val dateFmt = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
    games.forEachIndexed { idx, game ->
      val isActive = activeGamePkg != null && activeGamePkg == game.packageName
      val row =
        LinearLayout(context).apply {
          orientation = LinearLayout.HORIZONTAL
          gravity = Gravity.CENTER_VERTICAL
          setPadding(dp(context, 4), dp(context, 5), dp(context, 4), dp(context, 5))
          if (isActive) {
            background =
              GradientDrawable().apply {
                setColor(palette.secondaryBgHex.toColorInt())
                setStroke(1, palette.accentHex.toColorInt())
                cornerRadius = dp(context, 10).toFloat()
              }
          }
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
          if (drawable != null) setImageDrawable(drawable) else setImageResource(R.drawable.drx_logo)
          scaleType = ImageView.ScaleType.FIT_CENTER
          contentDescription = game.appName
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
      val nameRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
      nameRow.addView(
        TextView(context).apply {
          text = game.appName
          setTextColor(palette.textPrimaryHex.toColorInt())
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
          maxLines = 1
          ellipsize = TextUtils.TruncateAt.END
          typeface = DrxOverlayFonts.interSemiBold(context)
          layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
      )
      if (isActive) {
        nameRow.addView(createStatusChip(context, "ACTIVE", COLOR_GREEN))
      }
      infoCol.addView(nameRow)
      val playedText =
        if (game.lastPlayedAt > 0L) dateFmt.format(Date(game.lastPlayedAt))
        else if (isIndo) "Siap" else "Ready"
      infoCol.addView(
        TextView(context).apply {
          text = "${game.profileName.uppercase()} | $playedText"
          setTextColor(palette.textMutedHex.toColorInt())
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
          maxLines = 1
          ellipsize = TextUtils.TruncateAt.END
          typeface = DrxOverlayFonts.interRegular(context)
        }
      )
      val launchBtn =
        TextView(context).apply {
          text = if (isIndo) "Main" else "Launch"
          gravity = Gravity.CENTER
          setTextColor(Color.WHITE)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
          typeface = DrxOverlayFonts.interSemiBold(context)
          background =
            GradientDrawable().apply {
              setColor(palette.primaryHex.toColorInt())
              cornerRadius = dp(context, 10).toFloat()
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
      DockEntry("youtube", "YT", "YouTube", COLOR_RED, R.drawable.ic_sidebar_apps, find("youtube")),
      DockEntry("calculator", "CALC", "Calculator", COLOR_BLUE, R.drawable.ic_sidebar_tools, find("calculator")),
      DockEntry("notes", "NOTE", "Quick Notes", COLOR_CYAN, R.drawable.ic_sidebar_tools, find("notes")),
      DockEntry("browser", "WEB", "Browser", COLOR_BLUE, R.drawable.ic_sidebar_apps, find("browser")),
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
    palette: HudThemePalette,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
  ): FrameLayout {
    val box =
      FrameLayout(context).apply {
        contentDescription = contentDesc
        background =
          GradientDrawable().apply {
            setColor(palette.secondaryBgHex.toColorInt())
            setStroke(1, palette.borderHex.toColorInt())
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
          layoutParams = FrameLayout.LayoutParams(dp(context, 24), dp(context, 24), Gravity.CENTER)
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
          setTextColor(palette.textSilverHex.toColorInt())
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 7.5f)
          typeface = DrxOverlayFonts.interBold(context)
        }
      )
      box.addView(col)
    }
    return box
  }

  private fun createRailButton(
    context: Context,
    label: String,
    iconRes: Int,
    selected: Boolean,
    palette: HudThemePalette,
    onClick: () -> Unit,
  ): ControlIsland2Bindings.RailButtonRefs {
    val container =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(context, 48)
        background =
          GradientDrawable().apply {
            setColor(if (selected) palette.secondaryBgHex.toColorInt() else Color.TRANSPARENT)
            setStroke(1, if (selected) palette.primaryHex.toColorInt() else Color.TRANSPARENT)
            cornerRadius = dp(context, 12).toFloat()
          }
        setPadding(dp(context, 3), dp(context, 6), dp(context, 4), dp(context, 6))
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
          ).apply { bottomMargin = dp(context, 4) }
        setOnClickListener { onClick() }
      }

    val indicator =
      View(context).apply {
        background =
          GradientDrawable().apply {
            setColor(palette.accentHex.toColorInt())
            cornerRadius = dp(context, 3).toFloat()
          }
        visibility = if (selected) View.VISIBLE else View.INVISIBLE
        layoutParams =
          LinearLayout.LayoutParams(dp(context, 3), dp(context, 24)).apply {
            marginEnd = dp(context, 4)
          }
      }

    val stack =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
      }
    val icon =
      ImageView(context).apply {
        setImageResource(iconRes)
        setColorFilter((if (selected) palette.accentHex else palette.textMutedHex).toColorInt())
        contentDescription = label
        layoutParams = LinearLayout.LayoutParams(dp(context, 17), dp(context, 17))
      }
    val textView =
      TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextColor((if (selected) palette.accentHex else palette.textMutedHex).toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
        typeface =
          if (selected) DrxOverlayFonts.interBold(context) else DrxOverlayFonts.interMedium(context)
        setPadding(0, dp(context, 2), 0, 0)
      }
    stack.addView(icon)
    stack.addView(textView)

    container.addView(indicator)
    container.addView(stack)
    return ControlIsland2Bindings.RailButtonRefs(container, indicator, icon, textView)
  }

  private fun appendMetricBar(
    context: Context,
    parent: LinearLayout,
    label: String,
    accentHex: String,
    palette: HudThemePalette,
  ): ControlIsland2Bindings.MetricBarRefs {
    val row =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(context, 2), 0, dp(context, 2))
      }
    val lbl =
      TextView(context).apply {
        text = label
        setTextColor(palette.textMutedHex.toColorInt())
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
        setTextColor(palette.textPrimaryHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        fontFeatureSettings = "tnum"
        maxLines = 1
        typeface = DrxOverlayFonts.interSemiBold(context)
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
          ).apply { marginEnd = dp(context, 4) }
      }
    val statusBadge = createStatusChip(context, "N/A", palette.textMutedHex)
    row.addView(lbl)
    row.addView(bar)
    row.addView(valueText)
    row.addView(statusBadge)
    parent.addView(row)
    return ControlIsland2Bindings.MetricBarRefs(row, valueText, bar, statusBadge)
  }

  private fun updateMetricBar(
    refs: ControlIsland2Bindings.MetricBarRefs,
    text: String,
    progressPct: Int,
    statusText: String,
    statusHex: String,
  ) {
    refs.valueText.text = text
    refs.progressBar.progress = progressPct.coerceIn(0, 100)
    styleStatusChip(refs.statusBadge, statusText, statusHex)
  }

  private fun createStatusChip(context: Context, text: String, hex: String): TextView =
    TextView(context).apply {
      this.text = text
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f)
      typeface = DrxOverlayFonts.interBold(context)
      maxLines = 1
      setPadding(dp(context, 5), dp(context, 1), dp(context, 5), dp(context, 1))
      styleStatusChip(this, text, hex)
    }

  private fun styleStatusChip(view: TextView, text: String, hex: String) {
    val c = hex.toColorInt()
    view.text = text
    view.setTextColor(c)
    view.background =
      GradientDrawable().apply {
        setColor(Color.argb(32, Color.red(c), Color.green(c), Color.blue(c)))
        setStroke(1, Color.argb(120, Color.red(c), Color.green(c), Color.blue(c)))
        cornerRadius = 99f
      }
  }

  private fun createBarDrawable(accentHex: String): GradientDrawable =
    GradientDrawable().apply {
      setColor(accentHex.toColorInt())
      cornerRadius = 8f
    }

  private fun createCardBox(context: Context, palette: HudThemePalette): LinearLayout =
    LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      background =
        GradientDrawable().apply {
          setColor(palette.cardBgHex.toColorInt())
          setStroke(palette.panelStrokeDp.coerceIn(1, 2), palette.borderHex.toColorInt())
          cornerRadius = dp(context, if (palette.cornerRadiusDp <= 14) 10 else 16).toFloat()
        }
      layoutParams =
        LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.MATCH_PARENT,
          LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = dp(context, 7) }
      setPadding(dp(context, 10), dp(context, 9), dp(context, 10), dp(context, 9))
    }

  private fun createHeaderVectorBtn(
    context: Context,
    iconRes: Int,
    tintHex: String,
    palette: HudThemePalette,
    desc: String,
    onClick: () -> Unit,
  ): FrameLayout =
    FrameLayout(context).apply {
      contentDescription = desc
      background =
        GradientDrawable().apply {
          setColor(palette.secondaryBgHex.toColorInt())
          setStroke(1, palette.borderHex.toColorInt())
          cornerRadius = dp(context, 12).toFloat()
        }
      layoutParams =
        LinearLayout.LayoutParams(dp(context, 34), dp(context, 34)).apply {
          marginStart = dp(context, 4)
        }
      addView(
        ImageView(context).apply {
          setImageResource(iconRes)
          setColorFilter(tintHex.toColorInt())
          layoutParams = FrameLayout.LayoutParams(dp(context, 17), dp(context, 17), Gravity.CENTER)
        }
      )
      setOnClickListener { onClick() }
    }

  private fun createModePill(
    context: Context,
    label: String,
    selected: Boolean,
    palette: HudThemePalette,
    onClick: () -> Unit,
  ): TextView =
    TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      setTextColor(if (selected) Color.WHITE else palette.textSilverHex.toColorInt())
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
      typeface = DrxOverlayFonts.interSemiBold(context)
      background =
        GradientDrawable().apply {
          setColor((if (selected) palette.primaryHex else palette.secondaryBgHex).toColorInt())
          setStroke(1, (if (selected) palette.accentHex else palette.borderHex).toColorInt())
          cornerRadius = dp(context, 12).toFloat()
        }
      layoutParams =
        LinearLayout.LayoutParams(0, dp(context, 34), 1f).apply {
          marginEnd = dp(context, 6)
        }
      setOnClickListener { onClick() }
    }

  private fun createVectorToolTile(
    context: Context,
    label: String,
    iconRes: Int,
    highlighted: Boolean,
    animationsEnabled: Boolean,
    sharpMono: Boolean = false,
    palette: HudThemePalette,
    onClick: () -> Unit,
  ): Pair<LinearLayout, TextView> {
    val tile =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background =
          GradientDrawable().apply {
            setColor((if (highlighted) palette.dangerBgHex else palette.secondaryBgHex).toColorInt())
            setStroke(1, (if (highlighted) COLOR_RED else palette.borderHex).toColorInt())
            cornerRadius = dp(context, 12).toFloat()
          }
        layoutParams =
          LinearLayout.LayoutParams(0, dp(context, 44), 1f).apply {
            marginEnd = dp(context, 5)
          }
        setPadding(dp(context, 8), dp(context, 4), dp(context, 6), dp(context, 4))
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
    val iconView =
      ImageView(context).apply {
        setImageResource(iconRes)
        val tintColor =
          when {
            highlighted -> COLOR_RED
            sharpMono -> palette.textSilverHex
            else -> palette.accentHex
          }
        setColorFilter(tintColor.toColorInt())
        layoutParams =
          LinearLayout.LayoutParams(dp(context, 16), dp(context, 16)).apply {
            marginEnd = dp(context, 6)
          }
      }
    val textView =
      TextView(context).apply {
        text = label
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(palette.textPrimaryHex.toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = DrxOverlayFonts.interSemiBold(context)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
      }
    tile.addView(iconView)
    tile.addView(textView)
    return tile to textView
  }

  private fun createCompactActionBtn(
    context: Context,
    label: String,
    bgHex: String,
    palette: HudThemePalette,
    onClick: () -> Unit,
  ): TextView {
    val isPrimaryOrDanger =
      bgHex.equals(palette.primaryHex, ignoreCase = true) ||
        (bgHex.equals(palette.dangerBgHex, ignoreCase = true) && !palette.isLightPaper)
    val textHex =
      if (isPrimaryOrDanger) "#FFFFFF"
      else palette.textPrimaryHex
    return TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      maxLines = 1
      ellipsize = TextUtils.TruncateAt.END
      setTextColor(textHex.toColorInt())
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
      typeface = DrxOverlayFonts.interSemiBold(context)
      background =
        GradientDrawable().apply {
          setColor(bgHex.toColorInt())
          setStroke(1, palette.borderHex.toColorInt())
          cornerRadius = dp(context, 12).toFloat()
        }
      layoutParams =
        LinearLayout.LayoutParams(0, dp(context, 34), 1f).apply {
          marginEnd = dp(context, 5)
        }
      setPadding(dp(context, 6), 0, dp(context, 6), 0)
      setOnClickListener { onClick() }
    }
  }

  private fun dp(context: Context, v: Int): Int =
    TypedValue.applyDimension(
      TypedValue.COMPLEX_UNIT_DIP,
      v.toFloat(),
      context.resources.displayMetrics,
    ).safeRoundToInt(v)
}
