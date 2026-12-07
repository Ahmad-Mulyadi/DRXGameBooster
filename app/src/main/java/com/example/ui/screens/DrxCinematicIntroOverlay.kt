package com.example.ui.screens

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.i18n.LocalStrings
import com.example.ui.theme.CinematicBlack
import com.example.ui.theme.DrxAetherParticleLayer
import com.example.ui.theme.DrxAnimatedGifLogo
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.LocalDrxColors
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMain
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.rememberDrxAnimationsActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Functional DRX startup loader overlay without any Skip button.
 * Reflects real initialization stages (preferences, Room/PackageManager scan,
 * telemetry warmup, and bounded OTA check) before smoothly entering the Dashboard.
 */
@Composable
fun DrxCinematicIntroOverlay(
  animationsEnabled: Boolean,
  isLowRamDevice: Boolean,
  loadingProgress: Float = 1f,
  loadingStageLabel: String = "",
  isReadyToEnter: Boolean = true,
  onFinished: () -> Unit,
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val motionActive = rememberDrxAnimationsActive(animationsEnabled) && !isLowRamDevice
  val targetProgress = (if (isReadyToEnter) 1f else loadingProgress).coerceIn(0.06f, 1f)
  val animatedProgress by
    animateFloatAsState(
      targetValue = targetProgress,
      animationSpec =
        tween(
          durationMillis = if (motionActive) 280 else 0,
          easing = FastOutSlowInEasing,
        ),
      label = "startup_loader_progress",
    )
  var completed by remember { mutableStateOf(false) }

  LaunchedEffect(isReadyToEnter, motionActive) {
    if (!isReadyToEnter || completed) return@LaunchedEffect
    if (motionActive) {
      delay(360L)
    } else {
      delay(40L)
    }
    if (!completed) {
      completed = true
      onFinished()
    }
  }

  val orbitPhase =
    if (motionActive) {
      val infinite = rememberInfiniteTransition(label = "startup_loader_orbit")
      val angle by
        infinite.animateFloat(
          initialValue = 0f,
          targetValue = 360f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 2600, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "startup_orbit_angle",
        )
      angle
    } else {
      0f
    }

  val logoScale =
    if (!motionActive) 1f
    else 0.92f + 0.08f * animatedProgress

  val glowPrimary = drxColors.electricBlue
  val glowSecondary = drxColors.neonCyan
  val resolvedStageText =
    loadingStageLabel.ifBlank {
      if (isReadyToEnter) "DRX Engine Ready" else "Initializing DRX Engine..."
    }
  val percentInt = (animatedProgress * 100f).roundToInt().coerceIn(0, 100)

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors =
              listOf(
                CinematicBlack,
                drxColors.secondaryBg,
                CinematicBlack,
              )
          )
        )
        .systemBarsPadding()
        .testTag("drx_cinematic_intro_overlay"),
  ) {
    if (motionActive) {
      DrxAetherParticleLayer(
        animationsEnabled = true,
        isHighLoad = false,
        maxParticles = 12,
        modifier = Modifier.fillMaxSize(),
      )
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width / 2f
      val cy = size.height / 2f - 48.dp.toPx()

      val glowRadius = 175.dp.toPx() * (0.80f + 0.20f * animatedProgress)
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                glowPrimary.copy(alpha = 0.24f),
                glowSecondary.copy(alpha = 0.10f),
                Color.Transparent,
              ),
            center = Offset(cx, cy),
            radius = glowRadius,
          ),
        center = Offset(cx, cy),
        radius = glowRadius,
      )

      if (motionActive) {
        val orbitRadius = 96.dp.toPx()
        drawCircle(
          color = glowPrimary.copy(alpha = 0.18f),
          radius = orbitRadius,
          center = Offset(cx, cy),
          style = Stroke(width = 1.2.dp.toPx()),
        )

        drawArc(
          brush =
            Brush.sweepGradient(
              colors =
                listOf(
                  Color.Transparent,
                  glowPrimary,
                  glowSecondary,
                  SilverChrome,
                ),
              center = Offset(cx, cy),
            ),
          startAngle = orbitPhase - 90f,
          sweepAngle = 125f,
          useCenter = false,
          topLeft = Offset(cx - orbitRadius, cy - orbitRadius),
          size = Size(orbitRadius * 2f, orbitRadius * 2f),
          style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
          alpha = 0.88f,
        )

        val outerRadius = orbitRadius + 12.dp.toPx()
        val particleCount = 6
        for (i in 0 until particleCount) {
          val rad = ((i * (360f / particleCount)) + orbitPhase) * (PI / 180.0)
          val dist = outerRadius + 6.dp.toPx() + sin(orbitPhase * 0.05 + i) * 3.dp.toPx()
          val px = cx + (cos(rad) * dist).toFloat()
          val py = cy + (sin(rad) * dist).toFloat()
          drawCircle(
            color = if (i % 2 == 0) glowSecondary else SilverChrome,
            radius = 1.6.dp.toPx(),
            center = Offset(px, py),
            alpha = 0.65f,
          )
        }
      }
    }

    Column(
      modifier =
        Modifier
          .align(Alignment.Center)
          .widthIn(max = 380.dp)
          .padding(horizontal = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Box(
        modifier =
          Modifier
            .size(188.dp)
            .scale(logoScale),
        contentAlignment = Alignment.Center,
      ) {
        DrxAnimatedGifLogo(
          animationsEnabled = motionActive,
          contentDescription = "DRX GAME TURBO PRO Logo",
          modifier = Modifier.fillMaxSize(),
        )
      }

      Spacer(Modifier.height(28.dp))

      Text(
        text = strings.appName,
        style =
          MaterialTheme.typography.headlineMedium.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp,
          ),
        color = TextMain,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(8.dp))
      Text(
        text = strings.introTagline,
        style =
          MaterialTheme.typography.labelLarge.copy(
            letterSpacing = 1.1.sp,
            fontWeight = FontWeight.SemiBold,
          ),
        color = glowSecondary,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = strings.developerBy,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )

      Spacer(Modifier.height(22.dp))

      Row(
        modifier = Modifier.width(248.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = resolvedStageText,
          style = MaterialTheme.typography.bodySmall,
          color = SilverChrome,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier =
            Modifier
              .weight(1f)
              .padding(end = 8.dp)
              .testTag("intro_loading_stage_text"),
        )
        Text(
          text = "$percentInt%",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = glowSecondary,
          modifier = Modifier.testTag("intro_progress_percent"),
        )
      }

      Spacer(Modifier.height(8.dp))

      LinearProgressIndicator(
        progress = { animatedProgress },
        modifier =
          Modifier
            .width(248.dp)
            .height(5.dp)
            .clip(RoundedCornerShape(50))
            .testTag("intro_progress_indicator"),
        color = glowSecondary,
        trackColor = SurfaceElevated,
      )

      Spacer(Modifier.height(14.dp))

      DrxStatusPill(
        text = "v${BuildConfig.VERSION_NAME}",
        color = glowPrimary,
        modifier = Modifier.testTag("intro_version_pill"),
      )
    }
  }
}
