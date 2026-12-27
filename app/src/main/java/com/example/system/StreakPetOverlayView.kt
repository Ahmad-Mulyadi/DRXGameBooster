package com.example.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.annotation.DrawableRes
import com.example.data.model.CharacterEquippedLoadout
import com.example.data.model.PetAnimationState
import com.example.data.model.StreakPetCharacterId
import java.io.File

/**
 * Ultra-lightweight pure Android View renderer for the Floating DRX Streak Pet overlay.
 * Renders real articulated limb animations (arms, forearms, hands, legs, knees, feet, head,
 * blinking eyes, hair/bandana sway, and attached wardrobe layers) without ComposeView overhead,
 * while preserving user-uploaded custom portrait override and low-end frame throttling.
 */
class StreakPetOverlayView(context: Context) : View(context) {
  private var visualSpec: StreakPetVisualSpec =
    StreakPetVisualSpec.resolve(
      character = StreakPetCharacterId.KAELEN,
      loadout = CharacterEquippedLoadout(),
    )

  private var animationsEnabled: Boolean = true
  private var lowEndThrottle: Boolean = false
  private var phase: Float = 0f

  private var cachedPortraitPath: String? = null
  private var cachedPortraitBitmap: Bitmap? = null

  @DrawableRes private var cachedSpriteResId: Int = 0

  private val rigRenderer = StreakPetCanvasRenderer()
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
  private val dstRect = RectF()

  private val animHandler = Handler(Looper.getMainLooper())
  private var animScheduled = false

  private val frameRunnable =
    object : Runnable {
      override fun run() {
        animScheduled = false
        if (!isAttachedToWindow || visibility != VISIBLE || !animationsEnabled) return
        val step =
          when {
            lowEndThrottle -> 0.048f
            visualSpec.animationState == PetAnimationState.SLEEP -> 0.022f
            visualSpec.animationState == PetAnimationState.IDLE -> 0.028f
            visualSpec.animationState == PetAnimationState.WALK -> 0.048f
            else -> 0.056f
          }
        phase = (phase + step) % 1f
        invalidate()
        // Smooth ~25fps normal / ~10fps low-end throttle for battery efficiency
        val delayMs = if (lowEndThrottle) 100L else 40L
        animHandler.postDelayed(this, delayMs)
        animScheduled = true
      }
    }

  fun updateVisualState(
    spec: StreakPetVisualSpec,
    animationsEnabled: Boolean,
    lowEndThrottle: Boolean,
  ) {
    this.visualSpec = spec
    this.animationsEnabled = animationsEnabled
    this.lowEndThrottle = lowEndThrottle
    this.cachedSpriteResId = spec.spriteResId

    val path = spec.customPortraitPath
    if (path != cachedPortraitPath) {
      cachedPortraitPath = path
      cachedPortraitBitmap =
        if (!path.isNullOrBlank()) {
          runCatching {
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
          }.getOrNull()
        } else {
          null
        }
    }

    syncAnimationLoop()
    invalidate()
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    syncAnimationLoop()
  }

  override fun onDetachedFromWindow() {
    super.onDetachedFromWindow()
    stopAnimationLoop()
  }

  override fun onVisibilityChanged(changedView: View, visibility: Int) {
    super.onVisibilityChanged(changedView, visibility)
    syncAnimationLoop()
  }

  private fun syncAnimationLoop() {
    if (isAttachedToWindow && visibility == VISIBLE && animationsEnabled) {
      if (!animScheduled) {
        animScheduled = true
        animHandler.post(frameRunnable)
      }
    } else {
      stopAnimationLoop()
    }
  }

  private fun stopAnimationLoop() {
    animScheduled = false
    animHandler.removeCallbacks(frameRunnable)
  }

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    val w = width.toFloat()
    val h = height.toFloat()
    if (w <= 0f || h <= 0f) return

    val spec = visualSpec
    val p = if (animationsEnabled) phase else 0.18f
    val pose =
      StreakPetRigPose.evaluate(
        character = spec.character,
        animationState = spec.animationState,
        behaviorState = spec.behaviorState,
        phase = p,
      )

    val customBmp = cachedPortraitBitmap
    if (customBmp != null && !customBmp.isRecycled) {
      val cx = w * 0.5f + pose.pelvisOffsetX * w
      val cy = h * 0.52f + pose.pelvisOffsetY * h
      val boxSize = minOf(w, h) * 0.80f
      val bw = customBmp.width.toFloat().coerceAtLeast(1f)
      val bh = customBmp.height.toFloat().coerceAtLeast(1f)
      val scale = minOf(boxSize / bw, boxSize / bh)
      val drawW = bw * scale
      val drawH = bh * scale
      paint.color = 0x4D000000
      canvas.drawOval(w * 0.26f, h * 0.86f, w * 0.74f, h * 0.93f, paint)
      canvas.save()
      canvas.translate(cx, cy)
      canvas.rotate(pose.torsoTiltDeg + pose.headTiltDeg * 0.3f)
      canvas.scale(pose.torsoScaleX, pose.torsoScaleY)
      dstRect.set(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)
      paint.color = Color.WHITE
      canvas.drawBitmap(customBmp, null, dstRect, paint)
      canvas.restore()
      return
    }

    rigRenderer.draw(
      canvas = canvas,
      w = w,
      h = h,
      spec = spec,
      pose = pose,
      phase = p,
      lowEndThrottle = lowEndThrottle,
    )
  }
}
