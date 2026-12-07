package com.example.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * DRX AETHER layered background surface: deep #05060A -> #090D15 gradient
 * with soft ambient radial electric blue and neon cyan glows and optional
 * lightweight lifecycle-aware micro-particles.
 */
@Composable
fun DrxAetherBackground(
  animationsEnabled: Boolean = true,
  showParticles: Boolean = true,
  isHighLoad: Boolean = false,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val drxColors = LocalDrxColors.current
  val spec = DrxThemeArtEngine.specFor(drxColors.themePreset)
  val baseColor = androidx.compose.material3.MaterialTheme.colorScheme.background
  val secondaryBg = drxColors.secondaryBg
  val inkColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground

  Box(modifier = modifier.fillMaxSize().background(baseColor)) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawRect(
        brush =
          Brush.verticalGradient(
            colors =
              if (drxColors.isDark) {
                listOf(baseColor, secondaryBg, baseColor)
              } else {
                listOf(baseColor, drxColors.cardSurface, secondaryBg.copy(alpha = 0.45f))
              }
          )
      )

      // Top-right soft ambient aura
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                drxColors.electricBlue.copy(alpha = if (drxColors.isDark) 0.14f else 0.08f),
                Color.Transparent,
              ),
            center = Offset(size.width * 0.85f, size.height * 0.08f),
            radius = size.maxDimension * 0.55f,
          ),
        radius = size.maxDimension * 0.55f,
        center = Offset(size.width * 0.85f, size.height * 0.08f),
      )

      // Mid-left soft accent glow
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                drxColors.neonCyan.copy(alpha = if (drxColors.isDark) 0.08f else 0.06f),
                Color.Transparent,
              ),
            center = Offset(size.width * 0.12f, size.height * 0.36f),
            radius = size.maxDimension * 0.44f,
          ),
        radius = size.maxDimension * 0.44f,
        center = Offset(size.width * 0.12f, size.height * 0.36f),
      )

      with(DrxThemeArtEngine) {
        drawThemeBackgroundPattern(
          spec = spec,
          inkColor = inkColor,
          accentColor = drxColors.electricBlue,
          isDark = drxColors.isDark,
        )
      }
    }

    if (showParticles) {
      DrxAetherParticleLayer(
        animationsEnabled = animationsEnabled,
        isHighLoad = isHighLoad,
        maxParticles = if (drxColors.isDark) 14 else 10,
        modifier = Modifier.fillMaxSize(),
      )
    }

    content()
  }
}

/**
 * Lightweight Theme-Aware DRX Aether Particle Engine:
 * - Zero per-frame object allocations (pre-allocated FloatArray coordinates)
 * - Strictly capped particle count (14 normal, 6 high-load, 0 low-RAM/reduced motion)
 * - Automatically pauses on background/ON_STOP via LocalLifecycleOwner
 * - Adapts colors, alpha, and subtle spark geometry to the active DrxThemePreset
 */
@Composable
fun DrxAetherParticleLayer(
  animationsEnabled: Boolean,
  isHighLoad: Boolean = false,
  maxParticles: Int = 14,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val isInspection = LocalInspectionMode.current
  val motionActive = rememberDrxAnimationsActive(animationsEnabled) && !isInspection
  val isLowRam =
    remember(context) {
      (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }

  if (!motionActive || isLowRam) return

  val activeCount = if (isHighLoad) (maxParticles / 2).coerceAtLeast(4).coerceAtMost(6) else maxParticles.coerceIn(4, 16)
  val lifecycleOwner = LocalLifecycleOwner.current
  var isStarted by remember(lifecycleOwner) {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> isStarted = true
        Lifecycle.Event.ON_STOP -> isStarted = false
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Pre-allocated state arrays (no per-frame heap allocation)
  val xNorm = remember(activeCount) { FloatArray(activeCount) { ((it * 37 + 13) % 100) / 100f } }
  val yNorm = remember(activeCount) { FloatArray(activeCount) { ((it * 53 + 29) % 100) / 100f } }
  val speedY = remember(activeCount) { FloatArray(activeCount) { 0.0042f + ((it % 5) * 0.0017f) } }
  val driftPhase = remember(activeCount) { FloatArray(activeCount) { it * 0.85f } }
  val radiusScale = remember(activeCount) { FloatArray(activeCount) { 1.05f + ((it % 4) * 0.35f) } }
  val baseAlpha = remember(activeCount) { FloatArray(activeCount) { 0.065f + ((it % 5) * 0.03f) } }
  val toneBucket = remember(activeCount) { IntArray(activeCount) { it % 3 } }

  var frameTimeMs by remember { mutableLongStateOf(0L) }

  LaunchedEffect(isStarted, activeCount) {
    if (!isStarted) return@LaunchedEffect
    var lastMs = SystemClock.uptimeMillis()
    while (true) {
      delay(33L) // ~30 FPS gentle drift keeps CPU overhead minimal
      val now = SystemClock.uptimeMillis()
      val dtSec = ((now - lastMs).coerceIn(8L, 80L)) / 1000f
      lastMs = now
      for (i in 0 until activeCount) {
        yNorm[i] = yNorm[i] - speedY[i] * dtSec
        if (yNorm[i] < -0.04f) {
          yNorm[i] = 1.04f
        }
      }
      frameTimeMs = now
    }
  }

  val drxColors = LocalDrxColors.current
  val primaryTint = drxColors.electricBlue
  val secondaryTint = drxColors.neonCyan
  val tertiaryTint =
    when (drxColors.themePreset) {
      com.example.data.model.DrxThemePreset.MANGA_DARK -> drxColors.neonCyan
      com.example.data.model.DrxThemePreset.ANIME_SKETCH,
      com.example.data.model.DrxThemePreset.HAND_DRAWN_CARTOON -> drxColors.electricBlue
      else -> drxColors.optimalGreen
    }
  val maxAlphaBound = if (drxColors.isDark) 0.24f else 0.14f
  val minAlphaBound = if (drxColors.isDark) 0.045f else 0.03f

  Canvas(modifier = modifier) {
    val tSec = frameTimeMs / 1000f
    val dp1 = 1.dp.toPx()
    for (i in 0 until activeCount) {
      val sway = sin(tSec * 0.55f + driftPhase[i]) * 0.014f
      val px = ((xNorm[i] + sway).coerceIn(0.02f, 0.98f)) * size.width
      val py = yNorm[i] * size.height
      val r = radiusScale[i] * dp1
      val pulse = 0.72f + 0.28f * sin(tSec * 1.1f + driftPhase[i])
      val tint =
        when (toneBucket[i]) {
          0 -> secondaryTint
          1 -> primaryTint
          else -> tertiaryTint
        }
      val a = (baseAlpha[i] * pulse).coerceIn(minAlphaBound, maxAlphaBound)

      // Subtle soft halo + crisp micro-core
      drawCircle(
        color = tint.copy(alpha = a * 0.34f),
        radius = r * 2.6f,
        center = Offset(px, py),
      )
      drawCircle(
        color = tint.copy(alpha = a),
        radius = r,
        center = Offset(px, py),
      )
    }
  }
}

/**
 * Circular Performance Center gauge ring with animated sweep progress and a gentle
 * electric-blue/cyan orbiting highlight light.
 */
@Composable
fun DrxAetherPerformanceRing(
  scorePercent: Int,
  accentColor: Color,
  animationsEnabled: Boolean,
  ringSize: Dp = 124.dp,
  modifier: Modifier = Modifier,
  centerContent: @Composable () -> Unit,
) {
  val drxColors = LocalDrxColors.current
  val motionActive = rememberDrxAnimationsActive(animationsEnabled)
  val animatedSweep by
    animateFloatAsState(
      targetValue = (scorePercent.coerceIn(0, 100) / 100f) * 270f,
      animationSpec = if (motionActive) tween(520, easing = FastOutSlowInEasing) else tween(0),
      label = "perf_ring_sweep",
    )

  val orbitPhase =
    if (motionActive) {
      val transition = rememberInfiniteTransition(label = "aether_ring_orbit")
      val angle by
        transition.animateFloat(
          initialValue = 0f,
          targetValue = 360f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 5600, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "orbit_angle",
        )
      angle
    } else {
      45f
    }

  Box(
    modifier = modifier.size(ringSize),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokePx = 7.dp.toPx()
      val pad = strokePx + 6.dp.toPx()
      val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
      val arcTopLeft = Offset(pad, pad)
      val center = Offset(size.width / 2f, size.height / 2f)
      val radius = arcSize.width / 2f

      // Subtle inner ambient glow
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(accentColor.copy(alpha = 0.14f), Color.Transparent),
            center = center,
            radius = radius * 1.15f,
          ),
        radius = radius * 1.15f,
        center = center,
      )

      // Outer hairline ring
      drawCircle(
        color = drxColors.glassBorder,
        radius = radius + strokePx * 0.9f,
        center = center,
        style = Stroke(width = 1.dp.toPx()),
      )

      // Track arc
      drawArc(
        color = drxColors.elevatedSurface,
        startAngle = 135f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )

      // Soft outer glow arc
      if (animatedSweep > 4f) {
        drawArc(
          color = accentColor.copy(alpha = 0.22f),
          startAngle = 135f,
          sweepAngle = animatedSweep,
          useCenter = false,
          topLeft = arcTopLeft,
          size = arcSize,
          style = Stroke(width = strokePx * 2.1f, cap = StrokeCap.Round),
        )
      }

      // Main Electric Blue -> Neon Cyan sweep gradient arc
      drawArc(
        brush =
          Brush.sweepGradient(
            colors = listOf(drxColors.electricBlue, accentColor, drxColors.iceBlue),
            center = center,
          ),
        startAngle = 135f,
        sweepAngle = animatedSweep,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )

      // Gentle orbiting blue light highlight along outer perimeter
      if (motionActive) {
        val rad = orbitPhase * (PI.toFloat() / 180f)
        val dotR = radius + strokePx * 0.9f
        val dotPos = Offset(center.x + cos(rad) * dotR, center.y + sin(rad) * dotR)
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(drxColors.iceBlue.copy(alpha = 0.55f), Color.Transparent),
              center = dotPos,
              radius = 9.dp.toPx(),
            ),
          radius = 9.dp.toPx(),
          center = dotPos,
        )
        drawCircle(
          color = drxColors.iceBlue,
          radius = 2.4.dp.toPx(),
          center = dotPos,
        )
      }
    }

    centerContent()
  }
}
