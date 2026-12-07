package com.example.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DrxThemePreset

enum class DrxArtKind {
  CLASSIC_AETHER,
  ANIME_SKETCH,
  HAND_DRAWN_CARTOON,
  MANGA_DARK,
  ANIME_NEON,
  MINIMAL_PAPER,
}

data class DrxArtStyleSpec(
  val kind: DrxArtKind,
  val borderWidthDp: Float,
  val cardCornerRadiusDp: Float,
  val useInkShadowOffset: Boolean,
  val useSketchDoubleStroke: Boolean,
  val useHalftonePattern: Boolean,
  val useNotebookGrid: Boolean,
  val animationEnterDurationMs: Int,
  val stickerLabelEn: String,
  val stickerLabelId: String,
)

object DrxThemeArtEngine {

  fun specFor(preset: DrxThemePreset): DrxArtStyleSpec =
    when (preset) {
      DrxThemePreset.ANIME_SKETCH ->
        DrxArtStyleSpec(
          kind = DrxArtKind.ANIME_SKETCH,
          borderWidthDp = 1.6f,
          cardCornerRadiusDp = 18f,
          useInkShadowOffset = true,
          useSketchDoubleStroke = true,
          useHalftonePattern = true,
          useNotebookGrid = true,
          animationEnterDurationMs = 240,
          stickerLabelEn = "SKETCHBOOK",
          stickerLabelId = "SKETSA ANIME",
        )
      DrxThemePreset.HAND_DRAWN_CARTOON ->
        DrxArtStyleSpec(
          kind = DrxArtKind.HAND_DRAWN_CARTOON,
          borderWidthDp = 2.2f,
          cardCornerRadiusDp = 22f,
          useInkShadowOffset = true,
          useSketchDoubleStroke = false,
          useHalftonePattern = false,
          useNotebookGrid = false,
          animationEnterDurationMs = 260,
          stickerLabelEn = "TOON INK",
          stickerLabelId = "KARTUN INK",
        )
      DrxThemePreset.MANGA_DARK ->
        DrxArtStyleSpec(
          kind = DrxArtKind.MANGA_DARK,
          borderWidthDp = 1.8f,
          cardCornerRadiusDp = 10f,
          useInkShadowOffset = false,
          useSketchDoubleStroke = true,
          useHalftonePattern = true,
          useNotebookGrid = false,
          animationEnterDurationMs = 210,
          stickerLabelEn = "MANGA INK",
          stickerLabelId = "MANGA GELAP",
        )
      DrxThemePreset.ANIME_NEON ->
        DrxArtStyleSpec(
          kind = DrxArtKind.ANIME_NEON,
          borderWidthDp = 1.5f,
          cardCornerRadiusDp = 20f,
          useInkShadowOffset = false,
          useSketchDoubleStroke = true,
          useHalftonePattern = true,
          useNotebookGrid = false,
          animationEnterDurationMs = 220,
          stickerLabelEn = "CYBER ANIME",
          stickerLabelId = "ANIME NEON",
        )
      DrxThemePreset.MINIMAL_PAPER ->
        DrxArtStyleSpec(
          kind = DrxArtKind.MINIMAL_PAPER,
          borderWidthDp = 1.1f,
          cardCornerRadiusDp = 16f,
          useInkShadowOffset = false,
          useSketchDoubleStroke = false,
          useHalftonePattern = false,
          useNotebookGrid = true,
          animationEnterDurationMs = 190,
          stickerLabelEn = "PAPER",
          stickerLabelId = "KERTAS",
        )
      else ->
        DrxArtStyleSpec(
          kind = DrxArtKind.CLASSIC_AETHER,
          borderWidthDp = 1.0f,
          cardCornerRadiusDp = 24f,
          useInkShadowOffset = false,
          useSketchDoubleStroke = false,
          useHalftonePattern = false,
          useNotebookGrid = false,
          animationEnterDurationMs = 220,
          stickerLabelEn = "AETHER",
          stickerLabelId = "AETHER",
        )
    }

  fun DrawScope.drawThemeCardDecoration(
    spec: DrxArtStyleSpec,
    inkColor: Color,
    accentColor: Color,
    isDark: Boolean,
  ) {
    if (spec.useHalftonePattern) {
      val step = 10.dp.toPx()
      val dotColor =
        if (isDark) accentColor.copy(alpha = 0.08f) else inkColor.copy(alpha = 0.06f)
      val cols = 6
      val rows = 4
      val startX = size.width - (cols * step) - 8.dp.toPx()
      val startY = 8.dp.toPx()
      for (r in 0 until rows) {
        for (c in 0 until cols) {
          val radius = ((cols - c + rows - r) * 0.22f).coerceIn(0.6f, 2.0f) * density
          drawCircle(
            color = dotColor,
            radius = radius,
            center = Offset(startX + c * step, startY + r * step),
          )
        }
      }
    }

    if (spec.useSketchDoubleStroke) {
      val inset = 4.dp.toPx()
      val r = (spec.cardCornerRadiusDp - 4f).coerceAtLeast(6f).dp.toPx()
      drawRoundRect(
        color =
          if (isDark) accentColor.copy(alpha = 0.20f)
          else inkColor.copy(alpha = 0.22f),
        topLeft = Offset(inset, inset),
        size = Size((size.width - inset * 2f).coerceAtLeast(0f), (size.height - inset * 2f).coerceAtLeast(0f)),
        cornerRadius = CornerRadius(r, r),
        style =
          Stroke(
            width = 0.9.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f),
          ),
      )
    }

    if (spec.kind == DrxArtKind.HAND_DRAWN_CARTOON) {
      // Subtle comic corner spark mark in bottom-right
      val bx = size.width - 14.dp.toPx()
      val by = size.height - 14.dp.toPx()
      drawLine(
        color = accentColor.copy(alpha = 0.35f),
        start = Offset(bx - 6.dp.toPx(), by),
        end = Offset(bx + 2.dp.toPx(), by - 6.dp.toPx()),
        strokeWidth = 1.6.dp.toPx(),
        cap = StrokeCap.Round,
      )
      drawLine(
        color = accentColor.copy(alpha = 0.35f),
        start = Offset(bx - 2.dp.toPx(), by + 4.dp.toPx()),
        end = Offset(bx + 5.dp.toPx(), by - 1.dp.toPx()),
        strokeWidth = 1.4.dp.toPx(),
        cap = StrokeCap.Round,
      )
    }
  }

  fun DrawScope.drawThemeBackgroundPattern(
    spec: DrxArtStyleSpec,
    inkColor: Color,
    accentColor: Color,
    isDark: Boolean,
  ) {
    if (spec.useNotebookGrid) {
      val step = 28.dp.toPx()
      val lineColor =
        if (isDark) accentColor.copy(alpha = 0.06f) else inkColor.copy(alpha = 0.055f)
      var y = step
      while (y < size.height) {
        drawLine(
          color = lineColor,
          start = Offset(0f, y),
          end = Offset(size.width, y),
          strokeWidth = 0.8.dp.toPx(),
        )
        y += step
      }
      if (spec.kind == DrxArtKind.ANIME_SKETCH) {
        // Vertical sketchbook margin rule
        val marginX = 22.dp.toPx()
        drawLine(
          color = Color(0x28D9465F),
          start = Offset(marginX, 0f),
          end = Offset(marginX, size.height),
          strokeWidth = 1.dp.toPx(),
        )
      }
    }

    if (spec.kind == DrxArtKind.MANGA_DARK || spec.kind == DrxArtKind.ANIME_NEON) {
      // Subtle diagonal speed-line accents at top-right corner
      val lineTint = accentColor.copy(alpha = if (spec.kind == DrxArtKind.ANIME_NEON) 0.12f else 0.09f)
      for (i in 0 until 7) {
        val offset = i * 16.dp.toPx()
        drawLine(
          color = lineTint,
          start = Offset(size.width - 130.dp.toPx() + offset, 0f),
          end = Offset(size.width, 130.dp.toPx() - offset),
          strokeWidth = 1.1.dp.toPx(),
          cap = StrokeCap.Round,
        )
      }
    }
  }
}

@Composable
fun DrxHandDrawnLoadingIndicator(
  animationsEnabled: Boolean = true,
  color: Color = LocalDrxColors.current.electricBlue,
  size: Dp = 24.dp,
  modifier: Modifier = Modifier,
) {
  val drxColors = LocalDrxColors.current
  val spec = DrxThemeArtEngine.specFor(drxColors.themePreset)
  val motionActive = rememberDrxAnimationsActive(animationsEnabled)
  val sweepOffset =
    if (motionActive) {
      val transition = rememberInfiniteTransition(label = "sketch_loader")
      val angle by
        transition.animateFloat(
          initialValue = 0f,
          targetValue = 360f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 1200, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "sketch_spin",
        )
      angle
    } else {
      35f
    }

  val pulse =
    if (motionActive) {
      val transition = rememberInfiniteTransition(label = "sketch_pulse")
      val p by
        transition.animateFloat(
          initialValue = 0.85f,
          targetValue = 1.0f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(650, easing = FastOutSlowInEasing),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "sketch_pulse_val",
        )
      p
    } else {
      1f
    }

  Canvas(modifier = modifier.size(size)) {
    val strokeW = (if (spec.kind == DrxArtKind.HAND_DRAWN_CARTOON) 3.dp else 2.2.dp).toPx()
    val r = (this.size.minDimension / 2f) - strokeW
    val center = Offset(this.size.width / 2f, this.size.height / 2f)
    val topLeft = Offset(center.x - r, center.y - r)
    val arcSize = Size(r * 2f, r * 2f)

    drawArc(
      color = color.copy(alpha = 0.22f),
      startAngle = 0f,
      sweepAngle = 360f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style =
        Stroke(
          width = strokeW,
          pathEffect =
            if (spec.useSketchDoubleStroke) PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            else null,
        ),
    )
    drawArc(
      color = color.copy(alpha = pulse),
      startAngle = sweepOffset,
      sweepAngle = 210f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    if (spec.kind == DrxArtKind.ANIME_SKETCH || spec.kind == DrxArtKind.HAND_DRAWN_CARTOON) {
      val bolt = Path().apply {
        moveTo(center.x + 1.dp.toPx(), center.y - 5.dp.toPx())
        lineTo(center.x - 3.dp.toPx(), center.y + 0.5.dp.toPx())
        lineTo(center.x + 0.5.dp.toPx(), center.y + 0.5.dp.toPx())
        lineTo(center.x - 1.dp.toPx(), center.y + 5.dp.toPx())
      }
      drawPath(
        path = bolt,
        color = color,
        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
    }
  }
}
