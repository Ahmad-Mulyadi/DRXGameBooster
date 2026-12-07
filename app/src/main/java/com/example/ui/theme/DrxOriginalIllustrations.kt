package com.example.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DrxThemePreset

/**
 * Original vector/Canvas DRX illustrations tailored to the active theme
 * without relying on third-party copyrighted characters or remote downloads.
 */
@Composable
fun DrxOriginalThemeCrestIllustration(
  themePreset: DrxThemePreset = LocalDrxColors.current.themePreset,
  size: Dp = 64.dp,
  modifier: Modifier = Modifier,
) {
  val drxColors = LocalDrxColors.current
  val primary = Color(themePreset.primaryHex.toInt())
  val secondary = Color(themePreset.secondaryHex.toInt())
  val ink = MaterialTheme.colorScheme.onSurface
  val spec = DrxThemeArtEngine.specFor(themePreset)

  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val cx = w / 2f
    val cy = h / 2f

    // Background badge disk
    drawCircle(
      brush =
        Brush.radialGradient(
          colors =
            listOf(
              primary.copy(alpha = if (spec.useInkShadowOffset) 0.18f else 0.26f),
              secondary.copy(alpha = 0.08f),
              Color.Transparent,
            ),
          center = Offset(cx, cy),
          radius = w * 0.48f,
        ),
      center = Offset(cx, cy),
      radius = w * 0.48f,
    )

    // Hand-drawn comic shadow offset
    if (spec.useInkShadowOffset) {
      drawRoundRect(
        color = ink.copy(alpha = 0.25f),
        topLeft = Offset(w * 0.20f, h * 0.20f),
        size = Size(w * 0.64f, h * 0.64f),
        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
      )
    }

    // Shield silhouette
    val shield =
      Path().apply {
        moveTo(cx, h * 0.14f)
        lineTo(w * 0.80f, h * 0.26f)
        lineTo(w * 0.74f, h * 0.60f)
        quadraticTo(cx, h * 0.88f, cx, h * 0.88f)
        quadraticTo(cx, h * 0.88f, w * 0.26f, h * 0.60f)
        lineTo(w * 0.20f, h * 0.26f)
        close()
      }

    drawPath(
      path = shield,
      brush =
        Brush.verticalGradient(
          colors = listOf(primary.copy(alpha = 0.30f), secondary.copy(alpha = 0.16f))
        ),
    )
    drawPath(
      path = shield,
      color = if (spec.useInkShadowOffset) ink else secondary,
      style =
        Stroke(
          width = (if (spec.kind == DrxArtKind.HAND_DRAWN_CARTOON) 2.6.dp else 2.dp).toPx(),
          cap = StrokeCap.Round,
          join = StrokeJoin.Round,
        ),
    )

    if (spec.useSketchDoubleStroke) {
      drawCircle(
        color = primary.copy(alpha = 0.42f),
        radius = w * 0.37f,
        center = Offset(cx, cy),
        style =
          Stroke(
            width = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f),
          ),
      )
    }

    // Center DRX lightning core
    val bolt =
      Path().apply {
        moveTo(cx + w * 0.04f, h * 0.28f)
        lineTo(cx - w * 0.11f, h * 0.52f)
        lineTo(cx + w * 0.01f, h * 0.52f)
        lineTo(cx - w * 0.05f, h * 0.72f)
        lineTo(cx + w * 0.12f, h * 0.46f)
        lineTo(cx, h * 0.46f)
        close()
      }
    drawPath(path = bolt, color = if (themePreset.isLightPaperStyle) primary else drxColors.neonCyan)
    drawPath(
      path = bolt,
      color = ink.copy(alpha = if (themePreset.isLightPaperStyle) 0.78f else 0.35f),
      style = Stroke(width = 1.1.dp.toPx(), join = StrokeJoin.Round),
    )
  }
}

@Composable
fun DrxOriginalControllerSketch(
  accentColor: Color = LocalDrxColors.current.electricBlue,
  size: Dp = 56.dp,
  modifier: Modifier = Modifier,
) {
  val ink = MaterialTheme.colorScheme.onSurface
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val body =
      Path().apply {
        moveTo(w * 0.26f, h * 0.34f)
        lineTo(w * 0.74f, h * 0.34f)
        quadraticTo(w * 0.90f, h * 0.36f, w * 0.86f, h * 0.68f)
        quadraticTo(w * 0.80f, h * 0.82f, w * 0.68f, h * 0.64f)
        lineTo(w * 0.32f, h * 0.64f)
        quadraticTo(w * 0.20f, h * 0.82f, w * 0.14f, h * 0.68f)
        quadraticTo(w * 0.10f, h * 0.36f, w * 0.26f, h * 0.34f)
        close()
      }
    drawPath(path = body, color = accentColor.copy(alpha = 0.16f))
    drawPath(
      path = body,
      color = ink.copy(alpha = 0.85f),
      style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    // D-pad cross
    drawLine(
      color = accentColor,
      start = Offset(w * 0.28f, h * 0.49f),
      end = Offset(w * 0.40f, h * 0.49f),
      strokeWidth = 2.4.dp.toPx(),
      cap = StrokeCap.Round,
    )
    drawLine(
      color = accentColor,
      start = Offset(w * 0.34f, h * 0.43f),
      end = Offset(w * 0.34f, h * 0.55f),
      strokeWidth = 2.4.dp.toPx(),
      cap = StrokeCap.Round,
    )
    // Action buttons
    drawCircle(color = accentColor, radius = 2.4.dp.toPx(), center = Offset(w * 0.66f, h * 0.45f))
    drawCircle(color = ink.copy(alpha = 0.7f), radius = 2.4.dp.toPx(), center = Offset(w * 0.73f, h * 0.52f))
  }
}
