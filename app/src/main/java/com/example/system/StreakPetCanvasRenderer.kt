package com.example.system

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.example.data.model.StreakPetCharacterId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight zero-Compose android.graphics.Canvas articulated chibi renderer
 * mirroring the Compose StreakPetArticulatedDraw rig for the Floating Overlay Service.
 */
class StreakPetCanvasRenderer {
  private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
  private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
  }
  private val path = Path()
  private val rect = RectF()

  private val inkColor = 0xFF15131B.toInt()
  private val boySkin = 0xFFFAD7C2.toInt()
  private val girlSkin = 0xFFFCE1D4.toInt()
  private val tribalSkin = 0xFFE7B89A.toInt()
  private val jerseyBlue = 0xFF34A2F0.toInt()
  private val jerseyWhite = 0xFFF6F9FD.toInt()
  private val boyShorts = 0xFF232936.toInt()
  private val girlJeans = 0xFF6BA3D6.toInt()
  private val tribalFur = 0xFFE0A44E.toInt()
  private val tribalSpot = 0xFF3A2314.toInt()
  private val tribalWrap = 0xFF6A4226.toInt()
  private val bandanaGreen = 0xFF61962B.toInt()
  private val bandanaLight = 0xFF83C43E.toInt()
  private val stoneBase = 0xFF82888E.toInt()
  private val stoneLight = 0xFFAEB4BA.toInt()
  private val stoneDark = 0xFF4F555B.toInt()
  private val boyHair = 0xFF352B2D.toInt()
  private val girlHair = 0xFF3A2628.toInt()

  fun draw(
    canvas: Canvas,
    w: Float,
    h: Float,
    spec: StreakPetVisualSpec,
    pose: StreakPetRigPose,
    phase: Float,
    lowEndThrottle: Boolean,
  ) {
    val u = minOf(w, h)
    val ink = (u * 0.014f).coerceAtLeast(1.3f)
    stroke.strokeWidth = ink
    val cx = w * 0.5f
    val groundY = h * 0.89f
    val charId = spec.character
    val skin = skinFor(charId)

    // 1. Background Aura
    if (spec.backgroundAuraStyle != null) {
      val r = u * 0.44f
      fill.color = (spec.auraPrimaryInt and 0x00FFFFFF) or (if (lowEndThrottle) 0x26000000 else 0x38000000)
      canvas.drawCircle(cx, h * 0.52f, r * 1.05f, fill)
      stroke.color = (spec.auraAccentInt and 0x00FFFFFF) or 0xAA000000.toInt()
      stroke.strokeWidth = u * 0.016f
      canvas.drawCircle(cx, h * 0.52f, r * 0.90f, stroke)
      stroke.strokeWidth = ink
    }

    // 2. Dynamic Ground Shadow
    fill.color = 0x56000000
    canvas.drawOval(
      cx - u * 0.24f * pose.shadowScale,
      groundY - u * 0.032f,
      cx + u * 0.24f * pose.shadowScale,
      groundY + u * 0.032f,
      fill,
    )

    // 3. Sleep Pillow
    if (pose.showPillow) {
      rect.set(cx - u * 0.34f, h * 0.60f, cx + u * 0.34f, h * 0.82f)
      fill.color = 0xFFEAF1F8.toInt()
      canvas.drawRoundRect(rect, u * 0.09f, u * 0.09f, fill)
      stroke.color = inkColor
      canvas.drawRoundRect(rect, u * 0.09f, u * 0.09f, stroke)
    }

    val rootX = cx + pose.pelvisOffsetX * u
    val rootY = h * 0.66f + pose.pelvisOffsetY * u

    // 4. Energy Flames (SPECIAL / LEVEL_UP)
    if (pose.showFlames || pose.showLevelUpBurst) {
      drawFlames(canvas, rootX, rootY - u * 0.08f, u, phase, pose.showLevelUpBurst)
    }

    canvas.save()
    canvas.translate(rootX, rootY)
    canvas.rotate(pose.bodyRotationDeg)

    // 5. Back Wings
    if (spec.accessoryStyle == "acc_wings") {
      drawWings(canvas, spec, u, ink, pose.wingFlapDeg)
    }

    // 6. Back Hair / Bandana Tails
    if (charId == StreakPetCharacterId.VESPERA) {
      drawGirlBackHair(canvas, spec, u, ink, pose.hairSwayDeg, pose.secondarySwayDeg)
    } else if (charId == StreakPetCharacterId.AETHERON) {
      drawBandanaTails(canvas, u, ink, pose.secondarySwayDeg)
    }

    // 7. Articulated Legs
    drawLeg(canvas, spec, isLeft = false, u * 0.072f, u * 0.028f, -pose.rightThighDeg * 0.65f, pose.rightShinDeg, u, ink, skin)
    drawLeg(canvas, spec, isLeft = true, -u * 0.072f, u * 0.028f, pose.leftThighDeg * 0.65f, pose.leftShinDeg, u, ink, skin)

    // 8. Torso + Arms + Head Hierarchy
    canvas.save()
    canvas.rotate(pose.torsoTiltDeg)
    canvas.scale(pose.torsoScaleX, pose.torsoScaleY)

    drawArm(canvas, spec, isLeft = true, -u * 0.132f, -u * 0.135f, pose.leftUpperArmDeg, pose.leftForearmDeg, u, ink, skin, holdPhone = false)
    drawTorso(canvas, spec, u, ink)
    drawArm(canvas, spec, isLeft = false, u * 0.132f, -u * 0.135f, pose.rightUpperArmDeg, pose.rightForearmDeg, u, ink, skin, holdPhone = pose.showPhone)

    canvas.save()
    canvas.translate(0f, -u * 0.185f + pose.headBobY * u)
    canvas.rotate(pose.headTiltDeg)
    drawHead(canvas, spec, pose, u, ink, skin)
    drawGlasses(canvas, spec, u, ink)
    drawHat(canvas, spec, u, ink)
    canvas.restore()

    canvas.restore()
    canvas.restore()

    // 9. Floating Drone
    if (spec.accessoryStyle == "acc_drone") {
      val dx = rootX - u * 0.32f
      val dy = rootY - u * 0.34f + pose.droneOffsetY * u
      rect.set(dx - u * 0.068f, dy - u * 0.038f, dx + u * 0.068f, dy + u * 0.038f)
      fill.color = spec.accessoryPrimaryInt
      canvas.drawRoundRect(rect, u * 0.024f, u * 0.024f, fill)
      fill.color = spec.accessoryAccentInt
      canvas.drawCircle(dx - u * 0.026f, dy, u * 0.014f, fill)
      canvas.drawCircle(dx + u * 0.026f, dy, u * 0.014f, fill)
    }

    // 10. Mood Indicators: Zzz / Hearts / Orbit Sparks
    if (pose.showZzz) {
      drawZzz(canvas, rootX + u * 0.25f, rootY - u * 0.42f, u, phase)
    }
    if (pose.showHearts && !lowEndThrottle) {
      drawHearts(canvas, rootX, rootY - u * 0.48f, u, phase)
    }
    if (spec.visualEffectStyle != null || pose.showSparks || pose.showLevelUpBurst) {
      drawOrbitVfx(canvas, spec, rootX, rootY - u * 0.12f, u, phase, pose.showLevelUpBurst)
    }
  }

  private fun skinFor(charId: StreakPetCharacterId): Int =
    when (charId) {
      StreakPetCharacterId.KAELEN -> boySkin
      StreakPetCharacterId.VESPERA -> girlSkin
      StreakPetCharacterId.AETHERON -> tribalSkin
    }

  private fun drawFlames(canvas: Canvas, cx: Float, cy: Float, u: Float, phase: Float, isGold: Boolean) {
    val flicker = sin(phase * 4f * PI).toFloat() * u * 0.03f
    fill.color = if (isGold) 0x88FFD54F.toInt() else 0x88FF5722.toInt()
    path.reset()
    path.moveTo(cx - u * 0.28f, cy + u * 0.22f)
    path.quadTo(cx - u * 0.36f, cy - u * 0.06f, cx - u * 0.16f, cy - u * 0.34f + flicker)
    path.lineTo(cx, cy - u * 0.44f - flicker)
    path.lineTo(cx + u * 0.18f, cy - u * 0.36f + flicker)
    path.quadTo(cx + u * 0.36f, cy - u * 0.04f, cx + u * 0.28f, cy + u * 0.22f)
    path.close()
    canvas.drawPath(path, fill)
  }

  private fun drawWings(canvas: Canvas, spec: StreakPetVisualSpec, u: Float, ink: Float, flapDeg: Float) {
    for (dir in intArrayOf(-1, 1)) {
      canvas.save()
      canvas.translate(dir * u * 0.08f, -u * 0.10f)
      canvas.rotate(dir * flapDeg)
      path.reset()
      path.moveTo(0f, 0f)
      path.lineTo(dir * u * 0.30f, -u * 0.16f)
      path.lineTo(dir * u * 0.24f, u * 0.02f)
      path.lineTo(dir * u * 0.28f, u * 0.10f)
      path.lineTo(0f, u * 0.07f)
      path.close()
      fill.color = (spec.accessoryPrimaryInt and 0x00FFFFFF) or 0xDD000000.toInt()
      canvas.drawPath(path, fill)
      stroke.color = spec.accessoryAccentInt
      stroke.strokeWidth = ink * 0.85f
      canvas.drawPath(path, stroke)
      stroke.strokeWidth = ink
      canvas.restore()
    }
  }

  private fun drawGirlBackHair(canvas: Canvas, spec: StreakPetVisualSpec, u: Float, ink: Float, swayDeg: Float, secondaryDeg: Float) {
    canvas.save()
    canvas.translate(0f, -u * 0.28f)
    canvas.rotate(swayDeg * 0.65f)
    path.reset()
    path.moveTo(-u * 0.20f, -u * 0.04f)
    path.quadTo(-u * 0.26f, u * 0.22f, -u * 0.20f + secondaryDeg * u * 0.004f, u * 0.38f)
    path.quadTo(0f, u * 0.44f, u * 0.20f + secondaryDeg * u * 0.004f, u * 0.38f)
    path.quadTo(u * 0.26f, u * 0.22f, u * 0.20f, -u * 0.04f)
    path.close()
    fill.color = if (spec.hairStyle.startsWith("hair_tint_")) spec.hairPrimaryInt else girlHair
    canvas.drawPath(path, fill)
    stroke.color = inkColor
    canvas.drawPath(path, stroke)
    canvas.restore()
  }

  private fun drawBandanaTails(canvas: Canvas, u: Float, ink: Float, swayDeg: Float) {
    canvas.save()
    canvas.translate(-u * 0.19f, -u * 0.36f)
    canvas.rotate(swayDeg)
    path.reset()
    path.moveTo(0f, 0f)
    path.lineTo(-u * 0.11f, -u * 0.04f)
    path.lineTo(-u * 0.09f, u * 0.03f)
    path.close()
    fill.color = bandanaGreen
    canvas.drawPath(path, fill)
    stroke.color = inkColor
    stroke.strokeWidth = ink * 0.85f
    canvas.drawPath(path, stroke)
    path.reset()
    path.moveTo(0f, u * 0.01f)
    path.lineTo(-u * 0.10f, u * 0.08f)
    path.lineTo(-u * 0.04f, u * 0.10f)
    path.close()
    fill.color = bandanaLight
    canvas.drawPath(path, fill)
    canvas.drawPath(path, stroke)
    stroke.strokeWidth = ink
    canvas.restore()
  }

  private fun drawLeg(
    canvas: Canvas,
    spec: StreakPetVisualSpec,
    isLeft: Boolean,
    hx: Float,
    hy: Float,
    thighDeg: Float,
    shinDeg: Float,
    u: Float,
    ink: Float,
    skin: Int,
  ) {
    val dir = if (isLeft) -1f else 1f
    val charId = spec.character
    val thighLen = u * 0.095f
    val shinLen = u * 0.090f
    val legW = u * 0.084f
    val hasCustomPants = spec.pantsStyle != "none" && spec.pantsStyle != "skirt_pleated"
    val pantColor = when {
      hasCustomPants -> spec.pantsPrimaryInt
      charId == StreakPetCharacterId.KAELEN -> boyShorts
      charId == StreakPetCharacterId.VESPERA -> girlJeans
      else -> tribalFur
    }
    val shoeMain = if (spec.shoesStyle != "none") spec.shoesPrimaryInt else if (charId == StreakPetCharacterId.AETHERON) tribalWrap else jerseyWhite
    val shoeAcc = if (spec.shoesStyle != "none") spec.shoesAccentInt else if (charId == StreakPetCharacterId.AETHERON) tribalFur else 0xFFB8C4D4.toInt()

    canvas.save()
    canvas.translate(hx, hy)
    canvas.rotate(dir * thighDeg)

    val bareThigh = charId == StreakPetCharacterId.AETHERON && !hasCustomPants
    rect.set(-legW / 2f, -u * 0.01f, legW / 2f, thighLen + u * 0.008f)
    fill.color = if (bareThigh) skin else pantColor
    canvas.drawRoundRect(rect, legW * 0.4f, legW * 0.4f, fill)
    if (bareThigh) {
      fill.color = tribalFur
      rect.set(-legW * 0.56f, -u * 0.01f, legW * 0.56f, thighLen * 0.65f)
      canvas.drawRoundRect(rect, u * 0.02f, u * 0.02f, fill)
      fill.color = tribalSpot
      canvas.drawCircle(0f, thighLen * 0.25f, u * 0.012f, fill)
      rect.set(-legW / 2f, -u * 0.01f, legW / 2f, thighLen + u * 0.008f)
    }
    stroke.color = inkColor
    canvas.drawRoundRect(rect, legW * 0.4f, legW * 0.4f, stroke)

    canvas.translate(0f, thighLen * 0.88f)
    canvas.rotate(-dir * shinDeg * 0.42f)

    val longPants = (charId == StreakPetCharacterId.VESPERA && spec.pantsStyle != "pants_shorts" && spec.pantsStyle != "skirt_pleated") ||
      spec.pantsStyle == "pants_jeans" || spec.pantsStyle == "pants_jogger" || spec.pantsStyle == "pants_cargo"
    rect.set(-legW * 0.44f, 0f, legW * 0.44f, shinLen)
    fill.color = if (longPants) pantColor else skin
    canvas.drawRoundRect(rect, legW * 0.36f, legW * 0.36f, fill)
    if (charId == StreakPetCharacterId.VESPERA && longPants && !hasCustomPants) {
      fill.color = skin
      rect.set(-legW * 0.30f, shinLen * 0.16f, legW * 0.30f, shinLen * 0.38f)
      canvas.drawRoundRect(rect, 4f, 4f, fill)
      rect.set(-legW * 0.44f, 0f, legW * 0.44f, shinLen)
    }
    if (charId == StreakPetCharacterId.AETHERON) {
      fill.color = tribalWrap
      rect.set(-legW * 0.47f, shinLen * 0.56f, legW * 0.47f, shinLen * 0.90f)
      canvas.drawRoundRect(rect, 6f, 6f, fill)
      rect.set(-legW * 0.44f, 0f, legW * 0.44f, shinLen)
    }
    canvas.drawRoundRect(rect, legW * 0.36f, legW * 0.36f, stroke)

    val footW = u * 0.125f
    val footH = u * 0.068f
    val fx = dir * u * 0.015f
    rect.set(fx - footW * 0.5f, shinLen - footH * 0.35f, fx + footW * 0.5f, shinLen + footH * 0.65f)
    fill.color = shoeMain
    canvas.drawRoundRect(rect, footH * 0.48f, footH * 0.48f, fill)
    stroke.color = shoeAcc
    stroke.strokeWidth = u * 0.014f
    canvas.drawLine(fx - footW * 0.42f, shinLen + footH * 0.42f, fx + footW * 0.42f, shinLen + footH * 0.42f, stroke)
    stroke.color = inkColor
    stroke.strokeWidth = ink
    canvas.drawRoundRect(rect, footH * 0.48f, footH * 0.48f, stroke)

    canvas.restore()
  }

  private fun drawTorso(canvas: Canvas, spec: StreakPetVisualSpec, u: Float, ink: Float) {
    val charId = spec.character
    val tw = u * 0.255f
    val th = u * 0.205f
    val left = -tw / 2f
    val top = -th + u * 0.032f
    val hasCustomShirt = spec.shirtStyle != "none"
    val hasCustomOutfit = spec.outfitStyle != "none" && spec.outfitStyle != "beginner_set"
    val baseColor = when {
      hasCustomShirt -> spec.shirtPrimaryInt
      hasCustomOutfit -> spec.outfitPrimaryInt
      charId == StreakPetCharacterId.AETHERON -> tribalSkin
      else -> jerseyWhite
    }

    rect.set(left, top, left + tw, top + th)
    fill.color = baseColor
    canvas.drawRoundRect(rect, u * 0.065f, u * 0.065f, fill)

    if (!hasCustomShirt && !hasCustomOutfit) {
      if (charId == StreakPetCharacterId.KAELEN || charId == StreakPetCharacterId.VESPERA) {
        val sw = tw / 5f
        fill.color = jerseyBlue
        canvas.drawRect(left + sw * 0.12f, top + ink, left + sw, top + th - ink, fill)
        canvas.drawRect(left + sw * 2f, top + ink, left + sw * 3f, top + th - ink, fill)
        canvas.drawRect(left + sw * 4f, top + ink, left + sw * 4.88f, top + th - ink, fill)
        fill.color = 0xFFFFD54F.toInt()
        canvas.drawCircle(u * 0.055f, top + th * 0.34f, u * 0.018f, fill)
      } else {
        path.reset()
        path.moveTo(left + tw * 0.05f, top + th * 0.08f)
        path.lineTo(left + tw * 0.42f, top + th * 0.08f)
        path.lineTo(left + tw * 0.95f, top + th * 0.92f)
        path.lineTo(left + tw * 0.10f, top + th * 0.95f)
        path.close()
        fill.color = tribalFur
        canvas.drawPath(path, fill)
        fill.color = tribalSpot
        canvas.drawCircle(left + tw * 0.25f, top + th * 0.32f, u * 0.014f, fill)
        canvas.drawCircle(left + tw * 0.45f, top + th * 0.62f, u * 0.016f, fill)
      }
    } else {
      stroke.color = if (hasCustomShirt) spec.shirtAccentInt else spec.outfitAccentInt
      stroke.strokeWidth = u * 0.018f
      canvas.drawLine(left + tw * 0.18f, top + th * 0.12f, 0f, top + th * 0.56f, stroke)
      canvas.drawLine(left + tw * 0.82f, top + th * 0.12f, 0f, top + th * 0.56f, stroke)
      stroke.strokeWidth = ink
    }

    stroke.color = inkColor
    canvas.drawRoundRect(rect, u * 0.065f, u * 0.065f, stroke)

    if (spec.pantsStyle == "skirt_pleated") {
      path.reset()
      path.moveTo(-tw * 0.52f, u * 0.004f)
      path.lineTo(tw * 0.52f, u * 0.004f)
      path.lineTo(tw * 0.68f, u * 0.092f)
      path.lineTo(-tw * 0.68f, u * 0.092f)
      path.close()
      fill.color = spec.pantsPrimaryInt
      canvas.drawPath(path, fill)
      stroke.color = spec.pantsAccentInt
      canvas.drawLine(-tw * 0.64f, u * 0.080f, tw * 0.64f, u * 0.080f, stroke)
      stroke.color = inkColor
      canvas.drawPath(path, stroke)
    }
  }

  private fun drawArm(
    canvas: Canvas,
    spec: StreakPetVisualSpec,
    isLeft: Boolean,
    sx: Float,
    sy: Float,
    upperDeg: Float,
    forearmDeg: Float,
    u: Float,
    ink: Float,
    skin: Int,
    holdPhone: Boolean,
  ) {
    val dir = if (isLeft) -1f else 1f
    val charId = spec.character
    val upperLen = u * 0.095f
    val foreLen = u * 0.088f
    val armW = u * 0.068f
    val sleeveColor = when {
      spec.shirtStyle != "none" -> spec.shirtPrimaryInt
      spec.outfitStyle != "none" && spec.outfitStyle != "beginner_set" -> spec.outfitPrimaryInt
      charId == StreakPetCharacterId.AETHERON -> skin
      else -> jerseyBlue
    }

    canvas.save()
    canvas.translate(sx, sy)
    canvas.rotate(-dir * upperDeg)

    rect.set(-armW / 2f, -armW * 0.35f, armW / 2f, upperLen)
    fill.color = skin
    canvas.drawRoundRect(rect, armW * 0.48f, armW * 0.48f, fill)
    if (charId != StreakPetCharacterId.AETHERON || spec.shirtStyle != "none") {
      rect.set(-armW * 0.56f, -armW * 0.35f, armW * 0.56f, upperLen * 0.58f)
      fill.color = sleeveColor
      canvas.drawRoundRect(rect, armW * 0.42f, armW * 0.42f, fill)
      rect.set(-armW / 2f, -armW * 0.35f, armW / 2f, upperLen)
    }
    stroke.color = inkColor
    canvas.drawRoundRect(rect, armW * 0.48f, armW * 0.48f, stroke)

    canvas.translate(0f, upperLen * 0.85f)
    canvas.rotate(dir * forearmDeg)

    rect.set(-armW * 0.45f, -armW * 0.25f, armW * 0.45f, foreLen)
    fill.color = skin
    canvas.drawRoundRect(rect, armW * 0.42f, armW * 0.42f, fill)
    if (charId == StreakPetCharacterId.AETHERON) {
      fill.color = tribalWrap
      rect.set(-armW * 0.48f, foreLen * 0.38f, armW * 0.48f, foreLen * 0.82f)
      canvas.drawRoundRect(rect, 6f, 6f, fill)
      rect.set(-armW * 0.45f, -armW * 0.25f, armW * 0.45f, foreLen)
    }
    if ((spec.accessoryStyle == "acc_watch" || spec.accessoryStyle == "acc_band") && isLeft) {
      fill.color = spec.accessoryAccentInt
      rect.set(-armW * 0.50f, foreLen * 0.56f, armW * 0.50f, foreLen * 0.56f + u * 0.024f)
      canvas.drawRoundRect(rect, 4f, 4f, fill)
      rect.set(-armW * 0.45f, -armW * 0.25f, armW * 0.45f, foreLen)
    }
    canvas.drawRoundRect(rect, armW * 0.42f, armW * 0.42f, stroke)

    val handR = armW * 0.52f
    val hy = foreLen + handR * 0.22f
    fill.color = skin
    canvas.drawCircle(0f, hy, handR, fill)
    canvas.drawCircle(0f, hy, handR, stroke)

    if (holdPhone) {
      rect.set(-u * 0.032f, hy - u * 0.088f, u * 0.032f, hy + u * 0.017f)
      fill.color = 0xFF1F2430.toInt()
      canvas.drawRoundRect(rect, u * 0.012f, u * 0.012f, fill)
      rect.set(-u * 0.023f, hy - u * 0.076f, u * 0.023f, hy + u * 0.002f)
      fill.color = 0xFF72DDF7.toInt()
      canvas.drawRoundRect(rect, u * 0.008f, u * 0.008f, fill)
    }

    canvas.restore()
  }

  private fun drawHead(canvas: Canvas, spec: StreakPetVisualSpec, pose: StreakPetRigPose, u: Float, ink: Float, skin: Int) {
    val hr = u * 0.215f
    val hCy = -hr * 0.78f
    fill.color = skin
    stroke.color = inkColor
    canvas.drawCircle(-hr * 0.94f, hCy + hr * 0.14f, hr * 0.22f, fill)
    canvas.drawCircle(-hr * 0.94f, hCy + hr * 0.14f, hr * 0.22f, stroke)
    canvas.drawCircle(hr * 0.94f, hCy + hr * 0.14f, hr * 0.22f, fill)
    canvas.drawCircle(hr * 0.94f, hCy + hr * 0.14f, hr * 0.22f, stroke)

    canvas.drawOval(-hr, hCy - hr * 0.92f, hr, hCy + hr * 0.92f, fill)
    canvas.drawOval(-hr, hCy - hr * 0.92f, hr, hCy + hr * 0.92f, stroke)

    val open = (1f - pose.eyeBlink).coerceIn(0.08f, 1f)
    when (spec.character) {
      StreakPetCharacterId.KAELEN -> {
        path.reset()
        path.moveTo(-hr * 0.88f, hCy - hr * 0.25f)
        path.lineTo(0f, hCy - hr * 0.62f)
        path.lineTo(hr * 0.88f, hCy - hr * 0.25f)
        path.lineTo(hr * 0.72f, hCy + hr * 0.62f)
        path.lineTo(0f, hCy + hr * 0.95f)
        path.lineTo(-hr * 0.72f, hCy + hr * 0.62f)
        path.close()
        fill.color = 0xFF1A1821.toInt()
        canvas.drawPath(path, fill)
        stroke.color = inkColor
        canvas.drawPath(path, stroke)

        val eyeY = hCy + hr * 0.08f
        stroke.color = if (pose.showFlames || pose.showLevelUpBurst) 0xFFFFD54F.toInt() else 0xFFFF6D00.toInt()
        stroke.strokeWidth = u * 0.015f
        canvas.drawLine(-hr * 0.04f, hCy - hr * 0.56f, -hr * 0.16f, hCy - hr * 0.12f, stroke)
        canvas.drawLine(hr * 0.18f, hCy - hr * 0.42f, hr * 0.06f, hCy - hr * 0.04f, stroke)
        stroke.strokeWidth = ink

        if (pose.eyeExpression == RigEyeExpression.SLEEP || pose.eyeBlink > 0.8f) {
          stroke.color = 0xFFFF9100.toInt()
          canvas.drawLine(-hr * 0.52f, eyeY, -hr * 0.16f, eyeY + hr * 0.04f, stroke)
          canvas.drawLine(hr * 0.16f, eyeY + hr * 0.04f, hr * 0.52f, eyeY, stroke)
        } else {
          fill.color = 0xFFFF9800.toInt()
          canvas.drawOval(-hr * 0.52f, eyeY - hr * 0.14f * open, -hr * 0.12f, eyeY + hr * 0.16f * open, fill)
          canvas.drawOval(hr * 0.12f, eyeY - hr * 0.14f * open, hr * 0.52f, eyeY + hr * 0.16f * open, fill)
        }

        path.reset()
        path.moveTo(-hr * 0.96f, hCy - hr * 0.10f)
        path.lineTo(-hr * 1.24f, hCy - hr * 0.42f)
        path.lineTo(-hr * 0.88f, hCy - hr * 0.62f)
        path.lineTo(-hr * 1.06f, hCy - hr * 1.08f)
        path.lineTo(-hr * 0.52f, hCy - hr * 0.98f)
        path.lineTo(-hr * 0.30f, hCy - hr * 1.46f)
        path.lineTo(hr * 0.04f, hCy - hr * 1.12f)
        path.lineTo(hr * 0.38f, hCy - hr * 1.48f)
        path.lineTo(hr * 0.56f, hCy - hr * 0.98f)
        path.lineTo(hr * 1.06f, hCy - hr * 1.05f)
        path.lineTo(hr * 0.88f, hCy - hr * 0.62f)
        path.lineTo(hr * 1.24f, hCy - hr * 0.38f)
        path.lineTo(hr * 0.96f, hCy - hr * 0.10f)
        path.quadTo(0f, hCy - hr * 0.52f, -hr * 0.96f, hCy - hr * 0.10f)
        path.close()
        fill.color = if (spec.hairStyle.startsWith("hair_tint_")) spec.hairPrimaryInt else boyHair
        canvas.drawPath(path, fill)
        stroke.color = inkColor
        canvas.drawPath(path, stroke)
      }
      StreakPetCharacterId.VESPERA -> {
        val eyeY = hCy + hr * 0.10f
        if (pose.blushAlpha > 0f) {
          fill.color = Color.argb((pose.blushAlpha * 140).toInt().coerceIn(0, 180), 255, 122, 162)
          canvas.drawOval(-hr * 0.72f, eyeY + hr * 0.24f, -hr * 0.38f, eyeY + hr * 0.40f, fill)
          canvas.drawOval(hr * 0.38f, eyeY + hr * 0.24f, hr * 0.72f, eyeY + hr * 0.40f, fill)
        }
        for (dir in intArrayOf(-1, 1)) {
          val ex = dir * hr * 0.42f
          val closed = pose.eyeExpression == RigEyeExpression.SLEEP || pose.eyeBlink > 0.78f ||
            (pose.eyeExpression == RigEyeExpression.WINK && dir > 0)
          if (closed) {
            stroke.color = inkColor
            canvas.drawArc(ex - hr * 0.20f, eyeY - hr * 0.04f, ex + hr * 0.20f, eyeY + hr * 0.14f, 10f, 160f, false, stroke)
          } else {
            val eh = hr * 0.42f * open
            fill.color = 0xFF281922.toInt()
            canvas.drawOval(ex - hr * 0.20f, eyeY - eh * 0.5f, ex + hr * 0.20f, eyeY + eh * 0.5f, fill)
            fill.color = 0xFFD63384.toInt()
            canvas.drawOval(ex - hr * 0.16f, eyeY - eh * 0.34f, ex + hr * 0.16f, eyeY + eh * 0.42f, fill)
            fill.color = Color.WHITE
            canvas.drawCircle(ex - hr * 0.06f, eyeY - eh * 0.16f, hr * 0.07f * open, fill)
          }
        }
        stroke.color = inkColor
        canvas.drawArc(-hr * 0.12f, hCy + hr * 0.46f, hr * 0.12f, hCy + hr * 0.62f, 15f, 150f, false, stroke)

        path.reset()
        path.moveTo(-hr * 1.06f, hCy + hr * 0.28f)
        path.quadTo(-hr * 1.12f, hCy - hr * 1.14f, 0f, hCy - hr * 1.12f)
        path.quadTo(hr * 1.12f, hCy - hr * 1.14f, hr * 1.06f, hCy + hr * 0.28f)
        path.lineTo(hr * 0.86f, hCy + hr * 0.42f)
        path.lineTo(hr * 0.72f, hCy - hr * 0.22f)
        path.lineTo(0f, hCy - hr * 0.30f)
        path.lineTo(-hr * 0.72f, hCy - hr * 0.22f)
        path.lineTo(-hr * 0.86f, hCy + hr * 0.42f)
        path.close()
        fill.color = if (spec.hairStyle.startsWith("hair_tint_")) spec.hairPrimaryInt else girlHair
        canvas.drawPath(path, fill)
        canvas.drawPath(path, stroke)
      }
      StreakPetCharacterId.AETHERON -> {
        path.reset()
        path.moveTo(-hr * 0.90f, hCy - hr * 0.32f)
        path.quadTo(0f, hCy - hr * 0.88f, hr * 0.90f, hCy - hr * 0.32f)
        path.lineTo(hr * 0.82f, hCy + hr * 0.48f)
        path.quadTo(0f, hCy + hr * 1.06f, -hr * 0.82f, hCy + hr * 0.48f)
        path.close()
        fill.color = stoneBase
        canvas.drawPath(path, fill)
        fill.color = 0x77AEB4BA
        canvas.drawOval(-hr * 0.62f, hCy - hr * 0.52f, hr * 0.62f, hCy + hr * 0.26f, fill)
        stroke.color = inkColor
        canvas.drawPath(path, stroke)

        val eyeY = hCy + hr * 0.04f
        for (dir in intArrayOf(-1, 1)) {
          val ex = dir * hr * 0.42f
          fill.color = 0xFF2B2E33.toInt()
          canvas.drawCircle(ex, eyeY, hr * 0.26f, fill)
          if (pose.eyeExpression == RigEyeExpression.SLEEP || pose.eyeBlink > 0.8f) {
            stroke.color = 0xFFFFB300.toInt()
            canvas.drawLine(ex - hr * 0.16f, eyeY, ex + hr * 0.16f, eyeY, stroke)
          } else {
            fill.color = if (pose.eyeExpression == RigEyeExpression.FIERCE) 0xFFFF5722.toInt() else 0xFFFF9800.toInt()
            canvas.drawOval(ex - hr * 0.19f, eyeY - hr * 0.19f * open, ex + hr * 0.19f, eyeY + hr * 0.19f * open, fill)
            fill.color = 0xFFFFEE58.toInt()
            canvas.drawOval(ex - hr * 0.11f, eyeY - hr * 0.11f * open, ex + hr * 0.11f, eyeY + hr * 0.11f * open, fill)
          }
        }
        if (pose.mouthExpression == RigMouthExpression.ROAR) {
          fill.color = 0xFFFF6D00.toInt()
          rect.set(-hr * 0.24f, hCy + hr * 0.46f, hr * 0.24f, hCy + hr * 0.68f)
          canvas.drawRoundRect(rect, 8f, 8f, fill)
        } else {
          stroke.color = stoneDark
          canvas.drawLine(-hr * 0.22f, hCy + hr * 0.56f, hr * 0.22f, hCy + hr * 0.56f, stroke)
        }

        path.reset()
        path.moveTo(-hr * 1.02f, hCy - hr * 0.22f)
        path.quadTo(-hr * 0.96f, hCy - hr * 1.08f, 0f, hCy - hr * 1.04f)
        path.quadTo(hr * 0.96f, hCy - hr * 1.08f, hr * 1.02f, hCy - hr * 0.22f)
        path.quadTo(0f, hCy - hr * 0.68f, -hr * 1.02f, hCy - hr * 0.22f)
        path.close()
        fill.color = bandanaGreen
        canvas.drawPath(path, fill)
        stroke.color = inkColor
        canvas.drawPath(path, stroke)
      }
    }
  }

  private fun drawGlasses(canvas: Canvas, spec: StreakPetVisualSpec, u: Float, ink: Float) {
    val g = spec.glassesStyle ?: return
    val eyeY = -u * 0.145f
    if (g == "glasses_visor") {
      rect.set(-u * 0.165f, eyeY - u * 0.036f, u * 0.165f, eyeY + u * 0.036f)
      fill.color = (spec.glassesAccentInt and 0x00FFFFFF) or 0x77000000
      canvas.drawRoundRect(rect, u * 0.036f, u * 0.036f, fill)
      stroke.color = spec.glassesAccentInt
      stroke.strokeWidth = ink * 0.85f
      canvas.drawRoundRect(rect, u * 0.036f, u * 0.036f, stroke)
      stroke.strokeWidth = ink
    } else if (g == "mask_cyber" || g == "mask_oni") {
      rect.set(-u * 0.115f, eyeY + u * 0.045f, u * 0.115f, eyeY + u * 0.14f)
      fill.color = spec.glassesPrimaryInt
      canvas.drawRoundRect(rect, 8f, 8f, fill)
      stroke.color = spec.glassesAccentInt
      canvas.drawLine(-u * 0.06f, eyeY + u * 0.09f, u * 0.06f, eyeY + u * 0.09f, stroke)
    } else if (g.startsWith("expr_")) {
      fill.color = spec.glassesAccentInt
      canvas.drawCircle(-u * 0.135f, eyeY + u * 0.04f, u * 0.022f, fill)
      canvas.drawCircle(u * 0.135f, eyeY + u * 0.04f, u * 0.022f, fill)
    } else {
      stroke.color = spec.glassesAccentInt
      rect.set(-u * 0.155f, eyeY - u * 0.035f, -u * 0.025f, eyeY + u * 0.035f)
      canvas.drawRoundRect(rect, 6f, 6f, stroke)
      rect.set(u * 0.025f, eyeY - u * 0.035f, u * 0.155f, eyeY + u * 0.035f)
      canvas.drawRoundRect(rect, 6f, 6f, stroke)
    }
  }

  private fun drawHat(canvas: Canvas, spec: StreakPetVisualSpec, u: Float, ink: Float) {
    val hat = spec.hatStyle ?: return
    val topY = -u * 0.365f
    when (hat) {
      "hat_cap", "hat_beanie" -> {
        fill.color = spec.hatPrimaryInt
        canvas.drawArc(-u * 0.18f, topY - u * 0.075f, u * 0.18f, topY + u * 0.065f, 180f, 180f, true, fill)
        fill.color = spec.hatAccentInt
        rect.set(if (hat == "hat_beanie") -u * 0.185f else -u * 0.04f, topY - u * 0.016f, u * 0.21f, topY + u * 0.018f)
        canvas.drawRoundRect(rect, 8f, 8f, fill)
      }
      "hat_headset" -> {
        stroke.color = spec.hatAccentInt
        stroke.strokeWidth = u * 0.026f
        canvas.drawArc(-u * 0.23f, topY - u * 0.04f, u * 0.23f, topY + u * 0.26f, 190f, 160f, false, stroke)
        stroke.strokeWidth = ink
        fill.color = spec.hatPrimaryInt
        canvas.drawCircle(-u * 0.225f, -u * 0.145f, u * 0.052f, fill)
        canvas.drawCircle(u * 0.225f, -u * 0.145f, u * 0.052f, fill)
      }
      "hat_crown" -> {
        path.reset()
        path.moveTo(-u * 0.12f, topY + u * 0.01f)
        path.lineTo(-u * 0.14f, topY - u * 0.10f)
        path.lineTo(-u * 0.055f, topY - u * 0.045f)
        path.lineTo(0f, topY - u * 0.13f)
        path.lineTo(u * 0.055f, topY - u * 0.045f)
        path.lineTo(u * 0.14f, topY - u * 0.10f)
        path.lineTo(u * 0.12f, topY + u * 0.01f)
        path.close()
        fill.color = spec.hatAccentInt
        canvas.drawPath(path, fill)
        stroke.color = inkColor
        canvas.drawPath(path, stroke)
      }
    }
  }

  private fun drawZzz(canvas: Canvas, x: Float, baseY: Float, u: Float, phase: Float) {
    val zY = baseY - phase * u * 0.14f
    val zS = u * 0.058f
    stroke.color = Color.argb(((1f - phase).coerceIn(0.28f, 0.92f) * 255).toInt(), 139, 233, 253)
    stroke.strokeWidth = u * 0.016f
    path.reset()
    path.moveTo(x, zY)
    path.lineTo(x + zS, zY)
    path.lineTo(x, zY + zS)
    path.lineTo(x + zS, zY + zS)
    canvas.drawPath(path, stroke)
  }

  private fun drawHearts(canvas: Canvas, cx: Float, topY: Float, u: Float, phase: Float) {
    fill.color = 0xDDFF5C8A.toInt()
    val s = u * 0.036f
    for (dir in intArrayOf(-1, 1)) {
      val hx = cx + dir * u * 0.28f
      val hy = topY - phase * u * 0.10f
      canvas.drawCircle(hx - s * 0.35f, hy, s * 0.45f, fill)
      canvas.drawCircle(hx + s * 0.35f, hy, s * 0.45f, fill)
      path.reset()
      path.moveTo(hx - s * 0.8f, hy + s * 0.15f)
      path.lineTo(hx, hy + s * 1.1f)
      path.lineTo(hx + s * 0.8f, hy + s * 0.15f)
      path.close()
      canvas.drawPath(path, fill)
    }
  }

  private fun drawOrbitVfx(
    canvas: Canvas,
    spec: StreakPetVisualSpec,
    cx: Float,
    cy: Float,
    u: Float,
    phase: Float,
    isLevelUp: Boolean,
  ) {
    fill.color = if (isLevelUp) 0xFFFFD54F.toInt() else spec.visualEffectPrimaryInt
    val r = u * 0.42f
    for (i in 0 until 4) {
      val ang = phase * 2f * PI + i * (PI / 2f)
      canvas.drawCircle(cx + r * cos(ang).toFloat(), cy + r * 0.72f * sin(ang).toFloat(), u * 0.022f, fill)
    }
  }
}
