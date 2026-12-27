package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.data.model.PetAnimationState
import com.example.data.model.StreakPetCharacterId
import com.example.system.RigEyeExpression
import com.example.system.RigMouthExpression
import com.example.system.StreakPetRigPose
import com.example.system.StreakPetVisualSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val InkColor = Color(0xFF15131B)
private val BoySkin = Color(0xFFFAD7C2)
private val GirlSkin = Color(0xFFFCE1D4)
private val TribalSkin = Color(0xFFE7B89A)
private val JerseyBlue = Color(0xFF34A2F0)
private val JerseyWhite = Color(0xFFF6F9FD)
private val BoyShorts = Color(0xFF232936)
private val GirlJeans = Color(0xFF6BA3D6)
private val TribalFur = Color(0xFFE0A44E)
private val TribalSpot = Color(0xFF3A2314)
private val TribalWrap = Color(0xFF6A4226)
private val BandanaGreen = Color(0xFF61962B)
private val BandanaLight = Color(0xFF83C43E)
private val StoneBase = Color(0xFF82888E)
private val StoneLight = Color(0xFFAEB4BA)
private val StoneDark = Color(0xFF4F555B)
private val BoyHair = Color(0xFF352B2D)
private val GirlHair = Color(0xFF3A2628)

/**
 * Renders an authentic chibi articulated DRX Streak Pet with hierarchical limb joints
 * (torso, head, blinking eyes, hair/bandana sway, upper arms, forearms, hands, thighs,
 * shins, sneakers) and all 10 wardrobe categories attached directly to the moving skeleton.
 */
fun DrawScope.drawArticulatedStreakPet(
  spec: StreakPetVisualSpec,
  pose: StreakPetRigPose,
  phase: Float,
  lowEndThrottle: Boolean = false,
) {
  val w = size.width
  val h = size.height
  val u = minOf(w, h)
  val ink = (u * 0.014f).coerceAtLeast(1.4f)
  val cx = w * 0.5f
  val groundY = h * 0.89f
  val charId = spec.character

  // 1. Back Background Aura
  drawBackAura(spec = spec, cx = cx, cy = h * 0.52f, u = u, phase = phase, lowEndThrottle = lowEndThrottle)

  // 2. Ground Shadow (scales dynamically with height!)
  drawOval(
    color = Color.Black.copy(alpha = 0.34f),
    topLeft = Offset(cx - u * 0.24f * pose.shadowScale, groundY - u * 0.032f),
    size = Size(u * 0.48f * pose.shadowScale, u * 0.064f),
  )

  // 3. Sleep Pillow behind sleeping body
  if (pose.showPillow) {
    drawRoundRect(
      color = Color(0xFFEAF1F8),
      topLeft = Offset(cx - u * 0.34f, h * 0.60f),
      size = Size(u * 0.68f, u * 0.22f),
      cornerRadius = CornerRadius(u * 0.09f, u * 0.09f),
    )
    drawRoundRect(
      color = InkColor,
      topLeft = Offset(cx - u * 0.34f, h * 0.60f),
      size = Size(u * 0.68f, u * 0.22f),
      cornerRadius = CornerRadius(u * 0.09f, u * 0.09f),
      style = Stroke(width = ink),
    )
  }

  // Root Pelvis pivot
  val rootX = cx + pose.pelvisOffsetX * u
  val rootY = h * 0.66f + pose.pelvisOffsetY * u

  // 4. Back Special Flame Aura
  if (pose.showFlames || pose.showLevelUpBurst) {
    drawEnergyFlames(
      cx = rootX,
      cy = rootY - u * 0.08f,
      u = u,
      phase = phase,
      isGold = pose.showLevelUpBurst,
    )
  }

  withTransform({
    translate(left = rootX, top = rootY)
    rotate(degrees = pose.bodyRotationDeg, pivot = Offset.Zero)
  }) {
    // 5. Back Wings (flaps with wingFlapDeg!)
    if (spec.accessoryStyle == "acc_wings") {
      drawArticulatedWings(spec = spec, u = u, ink = ink, flapDeg = pose.wingFlapDeg)
    }

    // 6. Back Long Hair (Nanay) or Bandana Tails (DerreXSA)
    if (charId == StreakPetCharacterId.VESPERA) {
      drawGirlBackHair(spec = spec, u = u, ink = ink, swayDeg = pose.hairSwayDeg, secondaryDeg = pose.secondarySwayDeg)
    } else if (charId == StreakPetCharacterId.AETHERON) {
      drawTribalBandanaTails(u = u, ink = ink, swayDeg = pose.secondarySwayDeg)
    }

    // 7. Back Legs (right leg slightly behind on walk/idle depth)
    drawArticulatedLeg(
      spec = spec,
      isLeft = false,
      hipOffset = Offset(u * 0.072f, u * 0.028f),
      thighDeg = -pose.rightThighDeg * 0.65f,
      shinDeg = pose.rightShinDeg,
      u = u,
      ink = ink,
      skin = skinFor(charId),
    )

    // 8. Front-Left Leg
    drawArticulatedLeg(
      spec = spec,
      isLeft = true,
      hipOffset = Offset(-u * 0.072f, u * 0.028f),
      thighDeg = pose.leftThighDeg * 0.65f,
      shinDeg = pose.leftShinDeg,
      u = u,
      ink = ink,
      skin = skinFor(charId),
    )

    // 9. Articulated Torso + Attached Arms + Attached Head
    withTransform({
      rotate(degrees = pose.torsoTiltDeg, pivot = Offset.Zero)
      scale(scaleX = pose.torsoScaleX, scaleY = pose.torsoScaleY, pivot = Offset.Zero)
    }) {
      // Left (Back) Arm behind torso edge
      drawArticulatedArm(
        spec = spec,
        isLeft = true,
        shoulderOffset = Offset(-u * 0.132f, -u * 0.135f),
        upperDeg = pose.leftUpperArmDeg,
        forearmDeg = pose.leftForearmDeg,
        u = u,
        ink = ink,
        skin = skinFor(charId),
        holdPhone = false,
      )

      // Torso + Outfit / Shirt + Pelvis / Skirt
      drawTorsoAndOutfit(spec = spec, u = u, ink = ink)

      // Right (Front) Arm in front of torso edge
      drawArticulatedArm(
        spec = spec,
        isLeft = false,
        shoulderOffset = Offset(u * 0.132f, -u * 0.135f),
        upperDeg = pose.rightUpperArmDeg,
        forearmDeg = pose.rightForearmDeg,
        u = u,
        ink = ink,
        skin = skinFor(charId),
        holdPhone = pose.showPhone,
      )

      // Head Assembly (pivoted at neck)
      withTransform({
        translate(left = 0f, top = -u * 0.185f + pose.headBobY * u)
        rotate(degrees = pose.headTiltDeg, pivot = Offset.Zero)
      }) {
        drawHeadAndFace(spec = spec, pose = pose, u = u, ink = ink)
        drawGlassesOrMask(spec = spec, u = u, ink = ink)
        drawHatLayer(spec = spec, u = u, ink = ink)
      }
    }
  }

  // 10. Floating Drone Companion (acc_drone)
  if (spec.accessoryStyle == "acc_drone") {
    val droneX = rootX - u * 0.32f
    val droneY = rootY - u * 0.34f + pose.droneOffsetY * u
    drawRoundRect(
      color = Color(spec.accessoryPrimaryInt),
      topLeft = Offset(droneX - u * 0.068f, droneY - u * 0.038f),
      size = Size(u * 0.136f, u * 0.076f),
      cornerRadius = CornerRadius(u * 0.024f, u * 0.024f),
    )
    drawRoundRect(
      color = Color(spec.accessoryAccentInt),
      topLeft = Offset(droneX - u * 0.068f, droneY - u * 0.038f),
      size = Size(u * 0.136f, u * 0.076f),
      cornerRadius = CornerRadius(u * 0.024f, u * 0.024f),
      style = Stroke(width = ink * 0.7f),
    )
    drawCircle(Color(spec.accessoryAccentInt), u * 0.014f, Offset(droneX - u * 0.026f, droneY))
    drawCircle(Color(spec.accessoryAccentInt), u * 0.014f, Offset(droneX + u * 0.026f, droneY))
  }

  // 11. Living Mood Indicators: Zzz, Hearts, Sparks, VFX Orbit
  if (pose.showZzz) {
    drawFloatingZzz(x = rootX + u * 0.25f, baseY = rootY - u * 0.42f, u = u, phase = phase)
  }
  if (pose.showHearts) {
    drawFloatingHearts(cx = rootX, topY = rootY - u * 0.48f, u = u, phase = phase)
  }
  if (spec.visualEffectStyle != null || pose.showSparks || pose.showLevelUpBurst) {
    drawOrbitVfx(spec = spec, cx = rootX, cy = rootY - u * 0.12f, u = u, phase = phase, isLevelUp = pose.showLevelUpBurst)
  }
}

private fun skinFor(charId: StreakPetCharacterId): Color =
  when (charId) {
    StreakPetCharacterId.KAELEN -> BoySkin
    StreakPetCharacterId.VESPERA -> GirlSkin
    StreakPetCharacterId.AETHERON -> TribalSkin
  }

private fun DrawScope.drawBackAura(
  spec: StreakPetVisualSpec,
  cx: Float,
  cy: Float,
  u: Float,
  phase: Float,
  lowEndThrottle: Boolean,
) {
  if (spec.backgroundAuraStyle == null) return
  val pCol = Color(spec.auraPrimaryInt)
  val aCol = Color(spec.auraAccentInt)
  val r = u * 0.44f

  if (!lowEndThrottle) {
    drawCircle(
      brush = Brush.radialGradient(listOf(pCol.copy(alpha = 0.34f), aCol.copy(alpha = 0.12f), Color.Transparent)),
      radius = r * 1.15f,
      center = Offset(cx, cy),
    )
  }
  when (spec.backgroundAuraStyle) {
    "aura_hex" -> {
      rotate(phase * 90f, pivot = Offset(cx, cy)) {
        val hex = Path()
        for (i in 0 until 6) {
          val ang = (i * 60.0) * (PI / 180.0)
          val px = cx + r * 0.92f * cos(ang).toFloat()
          val py = cy + r * 0.92f * sin(ang).toFloat()
          if (i == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
        }
        hex.close()
        drawPath(hex, color = aCol.copy(alpha = 0.68f), style = Stroke(width = u * 0.016f))
      }
    }
    else -> {
      drawCircle(
        color = aCol.copy(alpha = 0.48f),
        radius = r * 0.90f,
        center = Offset(cx, cy),
        style = Stroke(width = u * 0.015f),
      )
    }
  }
}

private fun DrawScope.drawEnergyFlames(cx: Float, cy: Float, u: Float, phase: Float, isGold: Boolean) {
  val flicker = sin(phase * 4f * PI).toFloat() * u * 0.03f
  val outerCol = if (isGold) Color(0xFFFFD54F) else Color(0xFFFF5722)
  val innerCol = if (isGold) Color(0xFFFFF8E1) else Color(0xFFFFC107)
  val pOuter = Path().apply {
    moveTo(cx - u * 0.28f, cy + u * 0.22f)
    quadraticTo(cx - u * 0.36f, cy - u * 0.06f, cx - u * 0.16f, cy - u * 0.34f + flicker)
    lineTo(cx - u * 0.06f, cy - u * 0.20f)
    lineTo(cx, cy - u * 0.44f - flicker)
    lineTo(cx + u * 0.08f, cy - u * 0.22f)
    lineTo(cx + u * 0.18f, cy - u * 0.36f + flicker)
    quadraticTo(cx + u * 0.36f, cy - u * 0.04f, cx + u * 0.28f, cy + u * 0.22f)
    close()
  }
  drawPath(pOuter, color = outerCol.copy(alpha = 0.52f))
  val pInner = Path().apply {
    moveTo(cx - u * 0.18f, cy + u * 0.20f)
    quadraticTo(cx - u * 0.22f, cy - u * 0.02f, cx, cy - u * 0.30f - flicker * 0.7f)
    quadraticTo(cx + u * 0.22f, cy - u * 0.02f, cx + u * 0.18f, cy + u * 0.20f)
    close()
  }
  drawPath(pInner, color = innerCol.copy(alpha = 0.62f))
}

private fun DrawScope.drawArticulatedWings(spec: StreakPetVisualSpec, u: Float, ink: Float, flapDeg: Float) {
  val inner = Color(spec.accessoryPrimaryInt)
  val edge = Color(spec.accessoryAccentInt)
  listOf(-1f, 1f).forEach { dir ->
    withTransform({
      translate(left = dir * u * 0.08f, top = -u * 0.10f)
      rotate(degrees = dir * flapDeg, pivot = Offset.Zero)
    }) {
      val wing = Path().apply {
        moveTo(0f, 0f)
        lineTo(dir * u * 0.30f, -u * 0.16f)
        lineTo(dir * u * 0.24f, u * 0.02f)
        lineTo(dir * u * 0.28f, u * 0.10f)
        lineTo(0f, u * 0.07f)
        close()
      }
      drawPath(wing, color = inner.copy(alpha = 0.85f))
      drawPath(wing, color = edge, style = Stroke(width = ink * 0.85f, join = StrokeJoin.Round))
    }
  }
}

private fun DrawScope.drawGirlBackHair(spec: StreakPetVisualSpec, u: Float, ink: Float, swayDeg: Float, secondaryDeg: Float) {
  val hairBase =
    if (spec.hairStyle.startsWith("hair_tint_")) Color(spec.hairPrimaryInt) else GirlHair
  withTransform({
    translate(left = 0f, top = -u * 0.28f)
    rotate(degrees = swayDeg * 0.65f, pivot = Offset.Zero)
  }) {
    val mass = Path().apply {
      moveTo(-u * 0.20f, -u * 0.04f)
      quadraticTo(-u * 0.26f, u * 0.22f, -u * 0.20f + secondaryDeg * u * 0.004f, u * 0.38f)
      quadraticTo(-u * 0.08f, u * 0.44f, 0f, u * 0.38f)
      quadraticTo(u * 0.10f, u * 0.44f, u * 0.20f + secondaryDeg * u * 0.004f, u * 0.38f)
      quadraticTo(u * 0.26f, u * 0.22f, u * 0.20f, -u * 0.04f)
      close()
    }
    drawPath(mass, color = hairBase)
    drawPath(mass, color = InkColor, style = Stroke(width = ink, join = StrokeJoin.Round))
  }
}

private fun DrawScope.drawTribalBandanaTails(u: Float, ink: Float, swayDeg: Float) {
  withTransform({
    translate(left = -u * 0.19f, top = -u * 0.36f)
    rotate(degrees = swayDeg, pivot = Offset.Zero)
  }) {
    val t1 = Path().apply {
      moveTo(0f, 0f)
      lineTo(-u * 0.11f, -u * 0.04f)
      lineTo(-u * 0.09f, u * 0.03f)
      close()
    }
    val t2 = Path().apply {
      moveTo(0f, u * 0.01f)
      lineTo(-u * 0.10f, u * 0.08f)
      lineTo(-u * 0.04f, u * 0.10f)
      close()
    }
    drawPath(t1, color = BandanaGreen)
    drawPath(t1, color = InkColor, style = Stroke(width = ink * 0.85f, join = StrokeJoin.Round))
    drawPath(t2, color = BandanaLight)
    drawPath(t2, color = InkColor, style = Stroke(width = ink * 0.85f, join = StrokeJoin.Round))
  }
}

private fun DrawScope.drawArticulatedLeg(
  spec: StreakPetVisualSpec,
  isLeft: Boolean,
  hipOffset: Offset,
  thighDeg: Float,
  shinDeg: Float,
  u: Float,
  ink: Float,
  skin: Color,
) {
  val dir = if (isLeft) -1f else 1f
  val charId = spec.character
  val thighLen = u * 0.095f
  val shinLen = u * 0.090f
  val legW = u * 0.084f

  val hasCustomPants = spec.pantsStyle != "none" && spec.pantsStyle != "skirt_pleated"
  val pantColor = when {
    hasCustomPants -> Color(spec.pantsPrimaryInt)
    charId == StreakPetCharacterId.KAELEN -> BoyShorts
    charId == StreakPetCharacterId.VESPERA -> GirlJeans
    else -> TribalFur
  }
  val shoeMain = if (spec.shoesStyle != "none") Color(spec.shoesPrimaryInt) else if (charId == StreakPetCharacterId.AETHERON) TribalWrap else JerseyWhite
  val shoeAccent = if (spec.shoesStyle != "none") Color(spec.shoesAccentInt) else if (charId == StreakPetCharacterId.AETHERON) TribalFur else Color(0xFFB8C4D4)

  withTransform({
    translate(left = hipOffset.x, top = hipOffset.y)
    rotate(degrees = dir * thighDeg, pivot = Offset.Zero)
  }) {
    // Thigh
    val isBareThigh = charId == StreakPetCharacterId.AETHERON && !hasCustomPants
    drawRoundRect(
      color = if (isBareThigh) skin else pantColor,
      topLeft = Offset(-legW / 2f, -u * 0.01f),
      size = Size(legW, thighLen + u * 0.018f),
      cornerRadius = CornerRadius(legW * 0.4f, legW * 0.4f),
    )
    if (isBareThigh) {
      drawRoundRect(
        color = TribalFur,
        topLeft = Offset(-legW * 0.56f, -u * 0.01f),
        size = Size(legW * 1.12f, thighLen * 0.65f),
        cornerRadius = CornerRadius(u * 0.02f, u * 0.02f),
      )
      drawCircle(TribalSpot, u * 0.012f, Offset(0f, thighLen * 0.25f))
    }
    drawRoundRect(
      color = InkColor,
      topLeft = Offset(-legW / 2f, -u * 0.01f),
      size = Size(legW, thighLen + u * 0.018f),
      cornerRadius = CornerRadius(legW * 0.4f, legW * 0.4f),
      style = Stroke(width = ink),
    )

    // Knee -> Shin -> Sneaker
    withTransform({
      translate(left = 0f, top = thighLen * 0.88f)
      rotate(degrees = -dir * shinDeg * 0.42f, pivot = Offset.Zero)
    }) {
      val longPants = (charId == StreakPetCharacterId.VESPERA && spec.pantsStyle != "pants_shorts" && spec.pantsStyle != "skirt_pleated") ||
        spec.pantsStyle == "pants_jeans" || spec.pantsStyle == "pants_jogger" || spec.pantsStyle == "pants_cargo" || spec.pantsStyle == "pants_formal"
      val shinColor = if (longPants) pantColor else skin
      drawRoundRect(
        color = shinColor,
        topLeft = Offset(-legW * 0.44f, 0f),
        size = Size(legW * 0.88f, shinLen),
        cornerRadius = CornerRadius(legW * 0.36f, legW * 0.36f),
      )
      // Girl ripped denim detail!
      if (charId == StreakPetCharacterId.VESPERA && longPants && !hasCustomPants) {
        drawRoundRect(
          color = skin,
          topLeft = Offset(-legW * 0.30f, shinLen * 0.16f),
          size = Size(legW * 0.60f, shinLen * 0.22f),
          cornerRadius = CornerRadius(4f, 4f),
        )
      }
      // Tribal ankle wrap
      if (charId == StreakPetCharacterId.AETHERON) {
        drawRoundRect(
          color = TribalWrap,
          topLeft = Offset(-legW * 0.47f, shinLen * 0.56f),
          size = Size(legW * 0.94f, shinLen * 0.34f),
          cornerRadius = CornerRadius(6f, 6f),
        )
      }
      drawRoundRect(
        color = InkColor,
        topLeft = Offset(-legW * 0.44f, 0f),
        size = Size(legW * 0.88f, shinLen),
        cornerRadius = CornerRadius(legW * 0.36f, legW * 0.36f),
        style = Stroke(width = ink),
      )

      // Sneaker / Foot
      val footW = u * 0.125f
      val footH = u * 0.068f
      val footShiftX = dir * u * 0.015f
      drawRoundRect(
        color = shoeMain,
        topLeft = Offset(footShiftX - footW * 0.5f, shinLen - footH * 0.35f),
        size = Size(footW, footH),
        cornerRadius = CornerRadius(footH * 0.48f, footH * 0.48f),
      )
      // Sole stripe
      drawLine(
        color = shoeAccent,
        start = Offset(footShiftX - footW * 0.42f, shinLen + footH * 0.42f),
        end = Offset(footShiftX + footW * 0.42f, shinLen + footH * 0.42f),
        strokeWidth = u * 0.014f,
        cap = StrokeCap.Round,
      )
      drawRoundRect(
        color = InkColor,
        topLeft = Offset(footShiftX - footW * 0.5f, shinLen - footH * 0.35f),
        size = Size(footW, footH),
        cornerRadius = CornerRadius(footH * 0.48f, footH * 0.48f),
        style = Stroke(width = ink),
      )
    }
  }
}

private fun DrawScope.drawTorsoAndOutfit(spec: StreakPetVisualSpec, u: Float, ink: Float) {
  val charId = spec.character
  val tw = u * 0.255f
  val th = u * 0.205f
  val left = -tw / 2f
  val top = -th + u * 0.032f

  val hasCustomShirt = spec.shirtStyle != "none"
  val hasCustomOutfit = spec.outfitStyle != "none" && spec.outfitStyle != "beginner_set"
  val baseColor = when {
    hasCustomShirt -> Color(spec.shirtPrimaryInt)
    hasCustomOutfit -> Color(spec.outfitPrimaryInt)
    charId == StreakPetCharacterId.AETHERON -> TribalSkin
    else -> JerseyWhite
  }

  // Torso body shape
  drawRoundRect(
    color = baseColor,
    topLeft = Offset(left, top),
    size = Size(tw, th),
    cornerRadius = CornerRadius(u * 0.065f, u * 0.065f),
  )

  if (!hasCustomShirt && !hasCustomOutfit) {
    if (charId == StreakPetCharacterId.KAELEN || charId == StreakPetCharacterId.VESPERA) {
      // Authentic vertical light-blue & white football jersey stripes!
      val stripeW = tw / 5f
      drawRoundRect(JerseyBlue, Offset(left + stripeW * 0.1f, top + ink * 0.5f), Size(stripeW * 0.9f, th - ink), CornerRadius(6f, 6f))
      drawRect(JerseyBlue, Offset(left + stripeW * 2.0f, top + ink * 0.5f), Size(stripeW * 1.0f, th - ink))
      drawRoundRect(JerseyBlue, Offset(left + stripeW * 4.0f, top + ink * 0.5f), Size(stripeW * 0.9f, th - ink), CornerRadius(6f, 6f))
      // Collar trim + tiny gold crest
      drawArc(JerseyBlue, 0f, 180f, false, Offset(-u * 0.055f, top - u * 0.012f), Size(u * 0.11f, u * 0.045f), style = Stroke(width = u * 0.018f, cap = StrokeCap.Round))
      drawCircle(Color(0xFFFFD54F), u * 0.018f, Offset(u * 0.055f, top + th * 0.34f))
    } else {
      // DerreXSA diagonal leopard tribal sash!
      val sash = Path().apply {
        moveTo(left + tw * 0.05f, top + th * 0.08f)
        lineTo(left + tw * 0.42f, top + th * 0.08f)
        lineTo(left + tw * 0.95f, top + th * 0.92f)
        lineTo(left + tw * 0.10f, top + th * 0.95f)
        close()
      }
      drawPath(sash, color = TribalFur)
      drawCircle(TribalSpot, u * 0.014f, Offset(left + tw * 0.25f, top + th * 0.32f))
      drawCircle(TribalSpot, u * 0.016f, Offset(left + tw * 0.45f, top + th * 0.62f))
      drawCircle(TribalSpot, u * 0.012f, Offset(left + tw * 0.68f, top + th * 0.78f))
    }
  } else {
    val accCol = Color(if (hasCustomShirt) spec.shirtAccentInt else spec.outfitAccentInt)
    drawLine(accCol, Offset(left + tw * 0.18f, top + th * 0.12f), Offset(0f, top + th * 0.56f), u * 0.018f, StrokeCap.Round)
    drawLine(accCol, Offset(left + tw * 0.82f, top + th * 0.12f), Offset(0f, top + th * 0.56f), u * 0.018f, StrokeCap.Round)
  }

  // Torso outline
  drawRoundRect(
    color = InkColor,
    topLeft = Offset(left, top),
    size = Size(tw, th),
    cornerRadius = CornerRadius(u * 0.065f, u * 0.065f),
    style = Stroke(width = ink),
  )

  // Skirt layer (moves naturally on pelvis!)
  if (spec.pantsStyle == "skirt_pleated") {
    val skirt = Path().apply {
      moveTo(-tw * 0.52f, u * 0.004f)
      lineTo(tw * 0.52f, u * 0.004f)
      lineTo(tw * 0.68f, u * 0.092f)
      lineTo(-tw * 0.68f, u * 0.092f)
      close()
    }
    drawPath(skirt, color = Color(spec.pantsPrimaryInt))
    drawLine(Color(spec.pantsAccentInt), Offset(-tw * 0.64f, u * 0.080f), Offset(tw * 0.64f, u * 0.080f), u * 0.014f, StrokeCap.Round)
    drawPath(skirt, color = InkColor, style = Stroke(width = ink, join = StrokeJoin.Round))
  }

  // Necklace / Crossbody Bag
  if (spec.accessoryStyle == "acc_necklace") {
    drawArc(Color(spec.accessoryAccentInt), 15f, 150f, false, Offset(-u * 0.07f, top + u * 0.01f), Size(u * 0.14f, u * 0.045f), style = Stroke(width = u * 0.012f))
    drawCircle(Color(spec.accessoryAccentInt), u * 0.018f, Offset(0f, top + u * 0.065f))
  } else if (spec.accessoryStyle == "acc_bag") {
    drawLine(Color(spec.accessoryAccentInt), Offset(left + tw * 0.15f, top + u * 0.01f), Offset(tw * 0.42f, u * 0.02f), u * 0.018f, StrokeCap.Round)
    drawRoundRect(Color(spec.accessoryPrimaryInt), Offset(tw * 0.25f, -u * 0.01f), Size(u * 0.075f, u * 0.068f), CornerRadius(6f, 6f))
  }
}

private fun DrawScope.drawArticulatedArm(
  spec: StreakPetVisualSpec,
  isLeft: Boolean,
  shoulderOffset: Offset,
  upperDeg: Float,
  forearmDeg: Float,
  u: Float,
  ink: Float,
  skin: Color,
  holdPhone: Boolean,
) {
  val dir = if (isLeft) -1f else 1f
  val charId = spec.character
  val upperLen = u * 0.095f
  val foreLen = u * 0.088f
  val armW = u * 0.068f

  val sleeveColor = when {
    spec.shirtStyle != "none" -> Color(spec.shirtPrimaryInt)
    spec.outfitStyle != "none" && spec.outfitStyle != "beginner_set" -> Color(spec.outfitPrimaryInt)
    charId == StreakPetCharacterId.AETHERON -> skin
    else -> JerseyBlue
  }

  // Note: upperDeg > 0 raises arm outward away from torso!
  // On left arm (dir=-1), raising outward rotates clockwise (+deg).
  // On right arm (dir=+1), raising outward rotates counter-clockwise (-deg).
  withTransform({
    translate(left = shoulderOffset.x, top = shoulderOffset.y)
    rotate(degrees = -dir * upperDeg, pivot = Offset.Zero)
  }) {
    // Upper arm + short sleeve
    drawRoundRect(
      color = skin,
      topLeft = Offset(-armW / 2f, -armW * 0.35f),
      size = Size(armW, upperLen + armW * 0.35f),
      cornerRadius = CornerRadius(armW * 0.48f, armW * 0.48f),
    )
    if (charId != StreakPetCharacterId.AETHERON || spec.shirtStyle != "none") {
      drawRoundRect(
        color = sleeveColor,
        topLeft = Offset(-armW * 0.56f, -armW * 0.35f),
        size = Size(armW * 1.12f, upperLen * 0.65f),
        cornerRadius = CornerRadius(armW * 0.42f, armW * 0.42f),
      )
    }
    drawRoundRect(
      color = InkColor,
      topLeft = Offset(-armW / 2f, -armW * 0.35f),
      size = Size(armW, upperLen + armW * 0.35f),
      cornerRadius = CornerRadius(armW * 0.48f, armW * 0.48f),
      style = Stroke(width = ink),
    )

    // Elbow -> Forearm -> Hand
    withTransform({
      translate(left = 0f, top = upperLen * 0.85f)
      rotate(degrees = dir * forearmDeg, pivot = Offset.Zero)
    }) {
      drawRoundRect(
        color = skin,
        topLeft = Offset(-armW * 0.45f, -armW * 0.25f),
        size = Size(armW * 0.90f, foreLen + armW * 0.25f),
        cornerRadius = CornerRadius(armW * 0.42f, armW * 0.42f),
      )
      // Tribal brown arm wrap
      if (charId == StreakPetCharacterId.AETHERON) {
        drawRoundRect(
          color = TribalWrap,
          topLeft = Offset(-armW * 0.48f, foreLen * 0.38f),
          size = Size(armW * 0.96f, foreLen * 0.44f),
          cornerRadius = CornerRadius(6f, 6f),
        )
      }
      // Watch / Wristband accessory attached to moving forearm!
      if ((spec.accessoryStyle == "acc_watch" || spec.accessoryStyle == "acc_band") && isLeft) {
        drawRoundRect(
          color = Color(spec.accessoryAccentInt),
          topLeft = Offset(-armW * 0.50f, foreLen * 0.56f),
          size = Size(armW, u * 0.024f),
          cornerRadius = CornerRadius(4f, 4f),
        )
      }
      drawRoundRect(
        color = InkColor,
        topLeft = Offset(-armW * 0.45f, -armW * 0.25f),
        size = Size(armW * 0.90f, foreLen + armW * 0.25f),
        cornerRadius = CornerRadius(armW * 0.42f, armW * 0.42f),
        style = Stroke(width = ink),
      )

      // Hand
      val handR = armW * 0.52f
      val handCenter = Offset(0f, foreLen + handR * 0.22f)
      drawCircle(color = skin, radius = handR, center = handCenter)
      drawCircle(color = InkColor, radius = handR, center = handCenter, style = Stroke(width = ink))

      // Nanay SPECIAL: Mini phone held right in the moving hand!
      if (holdPhone) {
        drawRoundRect(
          color = Color(0xFF1F2430),
          topLeft = Offset(handCenter.x - u * 0.032f, handCenter.y - u * 0.088f),
          size = Size(u * 0.064f, u * 0.105f),
          cornerRadius = CornerRadius(u * 0.012f, u * 0.012f),
        )
        drawRoundRect(
          color = Color(0xFF72DDF7),
          topLeft = Offset(handCenter.x - u * 0.023f, handCenter.y - u * 0.076f),
          size = Size(u * 0.046f, u * 0.078f),
          cornerRadius = CornerRadius(u * 0.008f, u * 0.008f),
        )
      }
    }
  }
}

private fun DrawScope.drawHeadAndFace(
  spec: StreakPetVisualSpec,
  pose: StreakPetRigPose,
  u: Float,
  ink: Float,
) {
  val charId = spec.character
  val hr = u * 0.215f
  val hCy = -hr * 0.78f
  val skin = skinFor(charId)

  // Ears
  drawCircle(skin, hr * 0.22f, Offset(-hr * 0.94f, hCy + hr * 0.14f))
  drawCircle(InkColor, hr * 0.22f, Offset(-hr * 0.94f, hCy + hr * 0.14f), style = Stroke(width = ink))
  drawCircle(skin, hr * 0.22f, Offset(hr * 0.94f, hCy + hr * 0.14f))
  drawCircle(InkColor, hr * 0.22f, Offset(hr * 0.94f, hCy + hr * 0.14f), style = Stroke(width = ink))

  // Head Base
  drawOval(
    color = skin,
    topLeft = Offset(-hr, hCy - hr * 0.92f),
    size = Size(hr * 2f, hr * 1.84f),
  )
  drawOval(
    color = InkColor,
    topLeft = Offset(-hr, hCy - hr * 0.92f),
    size = Size(hr * 2f, hr * 1.84f),
    style = Stroke(width = ink),
  )

  when (charId) {
    StreakPetCharacterId.KAELEN -> drawDerrexFaceAndHair(spec, pose, hr, hCy, u, ink)
    StreakPetCharacterId.VESPERA -> drawNanayFaceAndHair(spec, pose, hr, hCy, u, ink)
    StreakPetCharacterId.AETHERON -> drawDerrexsMaskAndBandana(pose, hr, hCy, u, ink)
  }
}

private fun DrawScope.drawDerrexFaceAndHair(
  spec: StreakPetVisualSpec,
  pose: StreakPetRigPose,
  hr: Float,
  hCy: Float,
  u: Float,
  ink: Float,
) {
  // Iconic Jagged Obsidian Visor Mask with Glowing Magma Cracks
  val mask = Path().apply {
    moveTo(-hr * 0.88f, hCy - hr * 0.25f)
    lineTo(0f, hCy - hr * 0.62f)
    lineTo(hr * 0.88f, hCy - hr * 0.25f)
    lineTo(hr * 0.72f, hCy + hr * 0.62f)
    lineTo(0f, hCy + hr * 0.95f)
    lineTo(-hr * 0.72f, hCy + hr * 0.62f)
    close()
  }
  drawPath(mask, color = Color(0xFF1A1821))
  drawPath(mask, color = InkColor, style = Stroke(width = ink))

  // Glowing Magma Cracks across the visor!
  val crackCol = if (pose.showFlames || pose.showLevelUpBurst) Color(0xFFFFD54F) else Color(0xFFFF6D00)
  drawLine(crackCol, Offset(-hr * 0.04f, hCy - hr * 0.56f), Offset(-hr * 0.16f, hCy - hr * 0.12f), u * 0.015f, StrokeCap.Round)
  drawLine(crackCol, Offset(hr * 0.18f, hCy - hr * 0.42f), Offset(hr * 0.06f, hCy - hr * 0.04f), u * 0.014f, StrokeCap.Round)
  drawLine(crackCol, Offset(-hr * 0.58f, hCy + hr * 0.16f), Offset(-hr * 0.22f, hCy + hr * 0.42f), u * 0.012f, StrokeCap.Round)
  drawLine(crackCol, Offset(hr * 0.58f, hCy + hr * 0.16f), Offset(hr * 0.22f, hCy + hr * 0.42f), u * 0.012f, StrokeCap.Round)

  // Glowing Fierce Amber Eyes (animate blink & sleep!)
  val eyeY = hCy + hr * 0.08f
  val openScale = (1f - pose.eyeBlink).coerceIn(0.08f, 1f)
  if (pose.eyeExpression == RigEyeExpression.SLEEP || pose.eyeBlink > 0.8f) {
    drawLine(Color(0xFFFF9100), Offset(-hr * 0.52f, eyeY), Offset(-hr * 0.16f, eyeY + hr * 0.04f), u * 0.018f, StrokeCap.Round)
    drawLine(Color(0xFFFF9100), Offset(hr * 0.16f, eyeY + hr * 0.04f), Offset(hr * 0.52f, eyeY), u * 0.018f, StrokeCap.Round)
  } else {
    val lEye = Path().apply {
      moveTo(-hr * 0.56f, eyeY - hr * 0.18f * openScale)
      lineTo(-hr * 0.10f, eyeY + hr * 0.10f * openScale)
      lineTo(-hr * 0.28f, eyeY + hr * 0.22f * openScale)
      close()
    }
    val rEye = Path().apply {
      moveTo(hr * 0.56f, eyeY - hr * 0.18f * openScale)
      lineTo(hr * 0.10f, eyeY + hr * 0.10f * openScale)
      lineTo(hr * 0.28f, eyeY + hr * 0.22f * openScale)
      close()
    }
    drawPath(lEye, color = Color(0xFFFF9800))
    drawPath(rEye, color = Color(0xFFFF9800))
    drawCircle(Color(0xFFFFF59D), hr * 0.08f * openScale, Offset(-hr * 0.28f, eyeY + hr * 0.05f * openScale))
    drawCircle(Color(0xFFFFF59D), hr * 0.08f * openScale, Offset(hr * 0.28f, eyeY + hr * 0.05f * openScale))
  }

  // Thick Layered Spiky Hair
  val hairCol = if (spec.hairStyle.startsWith("hair_tint_")) Color(spec.hairPrimaryInt) else BoyHair
  val tipCol = if (spec.hairStyle == "hair_spiky_neon" || spec.hairStyle.startsWith("hair_tint_")) Color(spec.hairAccentInt) else Color(0xFFFF6D00)
  val spikes = Path().apply {
    moveTo(-hr * 0.96f, hCy - hr * 0.10f)
    lineTo(-hr * 1.24f, hCy - hr * 0.42f)
    lineTo(-hr * 0.88f, hCy - hr * 0.62f)
    lineTo(-hr * 1.06f, hCy - hr * 1.08f)
    lineTo(-hr * 0.52f, hCy - hr * 0.98f)
    lineTo(-hr * 0.30f, hCy - hr * 1.46f)
    lineTo(hr * 0.04f, hCy - hr * 1.12f)
    lineTo(hr * 0.38f, hCy - hr * 1.48f)
    lineTo(hr * 0.56f, hCy - hr * 0.98f)
    lineTo(hr * 1.06f, hCy - hr * 1.05f)
    lineTo(hr * 0.88f, hCy - hr * 0.62f)
    lineTo(hr * 1.24f, hCy - hr * 0.38f)
    lineTo(hr * 0.96f, hCy - hr * 0.10f)
    quadraticTo(0f, hCy - hr * 0.52f, -hr * 0.96f, hCy - hr * 0.10f)
    close()
  }
  drawPath(spikes, color = hairCol)
  drawPath(spikes, color = InkColor, style = Stroke(width = ink, join = StrokeJoin.Round))
  // Glowing neon/magma tip highlights
  drawCircle(tipCol.copy(alpha = 0.72f), hr * 0.09f, Offset(-hr * 0.28f, hCy - hr * 1.26f))
  drawCircle(tipCol.copy(alpha = 0.72f), hr * 0.09f, Offset(hr * 0.36f, hCy - hr * 1.28f))
}

private fun DrawScope.drawNanayFaceAndHair(
  spec: StreakPetVisualSpec,
  pose: StreakPetRigPose,
  hr: Float,
  hCy: Float,
  u: Float,
  ink: Float,
) {
  val eyeY = hCy + hr * 0.10f
  val openScale = (1f - pose.eyeBlink).coerceIn(0.06f, 1f)

  // Soft rosy anime blush
  if (pose.blushAlpha > 0f) {
    drawOval(Color(0xFFFF7AA2).copy(alpha = pose.blushAlpha * 0.55f), Offset(-hr * 0.72f, eyeY + hr * 0.24f), Size(hr * 0.34f, hr * 0.16f))
    drawOval(Color(0xFFFF7AA2).copy(alpha = pose.blushAlpha * 0.55f), Offset(hr * 0.38f, eyeY + hr * 0.24f), Size(hr * 0.34f, hr * 0.16f))
  }

  // Expressive Magenta-Pink Chibi Eyes!
  listOf(-1f, 1f).forEach { dir ->
    val ex = dir * hr * 0.42f
    val closed = pose.eyeExpression == RigEyeExpression.SLEEP || pose.eyeBlink > 0.78f ||
      (pose.eyeExpression == RigEyeExpression.WINK && dir > 0f)
    if (closed) {
      drawArc(
        color = InkColor,
        startAngle = 10f,
        sweepAngle = 160f,
        useCenter = false,
        topLeft = Offset(ex - hr * 0.20f, eyeY - hr * 0.04f),
        size = Size(hr * 0.40f, hr * 0.18f),
        style = Stroke(width = u * 0.017f, cap = StrokeCap.Round),
      )
    } else if (pose.eyeExpression == RigEyeExpression.HAPPY) {
      drawArc(
        color = InkColor,
        startAngle = 195f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = Offset(ex - hr * 0.20f, eyeY - hr * 0.08f),
        size = Size(hr * 0.40f, hr * 0.24f),
        style = Stroke(width = u * 0.018f, cap = StrokeCap.Round),
      )
    } else {
      val eh = hr * 0.44f * openScale
      drawOval(Color(0xFF281922), Offset(ex - hr * 0.20f, eyeY - eh * 0.5f), Size(hr * 0.40f, eh))
      drawOval(Color(0xFFD63384), Offset(ex - hr * 0.16f, eyeY - eh * 0.36f), Size(hr * 0.32f, eh * 0.78f))
      drawOval(Color(0xFFFF85C0), Offset(ex - hr * 0.10f, eyeY + eh * 0.04f), Size(hr * 0.20f, eh * 0.32f))
      // Crisp sparkle highlights
      drawCircle(Color.White, hr * 0.075f * openScale, Offset(ex - hr * 0.06f, eyeY - eh * 0.18f))
      drawCircle(Color.White.copy(alpha = 0.85f), hr * 0.04f * openScale, Offset(ex + hr * 0.08f, eyeY + eh * 0.12f))
      // Upper lash arc
      drawArc(InkColor, 195f, 150f, false, Offset(ex - hr * 0.22f, eyeY - eh * 0.58f), Size(hr * 0.44f, hr * 0.26f), style = Stroke(width = u * 0.016f, cap = StrokeCap.Round))
    }
  }

  // Cute mouth
  val mY = hCy + hr * 0.52f
  when (pose.mouthExpression) {
    RigMouthExpression.OPEN_HAPPY -> {
      drawArc(Color(0xFFE0577A), 0f, 180f, true, Offset(-hr * 0.16f, mY - hr * 0.06f), Size(hr * 0.32f, hr * 0.24f))
      drawArc(InkColor, 0f, 180f, true, Offset(-hr * 0.16f, mY - hr * 0.06f), Size(hr * 0.32f, hr * 0.24f), style = Stroke(width = ink * 0.65f))
    }
    RigMouthExpression.SLEEP -> {
      drawCircle(Color(0xFFE0577A).copy(alpha = 0.65f), hr * 0.055f, Offset(0f, mY + hr * 0.04f))
    }
    else -> {
      drawArc(InkColor, 15f, 150f, false, Offset(-hr * 0.12f, mY - hr * 0.04f), Size(hr * 0.24f, hr * 0.14f), style = Stroke(width = ink * 0.72f, cap = StrokeCap.Round))
    }
  }

  // Front Bangs + Side Locks
  val hairCol = if (spec.hairStyle.startsWith("hair_tint_")) Color(spec.hairPrimaryInt) else GirlHair
  val bangs = Path().apply {
    moveTo(-hr * 1.06f, hCy + hr * 0.28f)
    quadraticTo(-hr * 1.12f, hCy - hr * 1.14f, 0f, hCy - hr * 1.12f)
    quadraticTo(hr * 1.12f, hCy - hr * 1.14f, hr * 1.06f, hCy + hr * 0.28f)
    lineTo(hr * 0.86f, hCy + hr * 0.42f)
    lineTo(hr * 0.72f, hCy - hr * 0.22f)
    lineTo(hr * 0.24f, hCy - hr * 0.16f)
    lineTo(0f, hCy - hr * 0.32f)
    lineTo(-hr * 0.24f, hCy - hr * 0.16f)
    lineTo(-hr * 0.72f, hCy - hr * 0.22f)
    lineTo(-hr * 0.86f, hCy + hr * 0.42f)
    close()
  }
  drawPath(bangs, color = hairCol)
  drawPath(bangs, color = InkColor, style = Stroke(width = ink, join = StrokeJoin.Round))
  // Glossy hair highlight arc
  drawArc(
    color = Color(0xFF8C6367).copy(alpha = 0.65f),
    startAngle = 210f,
    sweepAngle = 120f,
    useCenter = false,
    topLeft = Offset(-hr * 0.74f, hCy - hr * 0.86f),
    size = Size(hr * 1.48f, hr * 0.72f),
    style = Stroke(width = u * 0.024f, cap = StrokeCap.Round),
  )
}

private fun DrawScope.drawDerrexsMaskAndBandana(
  pose: StreakPetRigPose,
  hr: Float,
  hCy: Float,
  u: Float,
  ink: Float,
) {
  // Iconic Carved Grey Stone Tribal Mask
  val mask = Path().apply {
    moveTo(-hr * 0.90f, hCy - hr * 0.32f)
    quadraticTo(0f, hCy - hr * 0.88f, hr * 0.90f, hCy - hr * 0.32f)
    lineTo(hr * 0.82f, hCy + hr * 0.48f)
    quadraticTo(0f, hCy + hr * 1.06f, -hr * 0.82f, hCy + hr * 0.48f)
    close()
  }
  drawPath(mask, color = StoneBase)
  // Upper highlight ridge + carved notches
  drawOval(StoneLight.copy(alpha = 0.48f), Offset(-hr * 0.62f, hCy - hr * 0.52f), Size(hr * 1.24f, hr * 0.78f))
  drawLine(StoneDark, Offset(0f, hCy - hr * 0.62f), Offset(0f, hCy - hr * 0.24f), u * 0.014f, StrokeCap.Round)
  drawLine(StoneDark, Offset(-hr * 0.42f, hCy + hr * 0.48f), Offset(-hr * 0.26f, hCy + hr * 0.82f), u * 0.012f, StrokeCap.Round)
  drawLine(StoneDark, Offset(hr * 0.42f, hCy + hr * 0.48f), Offset(hr * 0.26f, hCy + hr * 0.82f), u * 0.012f, StrokeCap.Round)
  drawPath(mask, color = InkColor, style = Stroke(width = ink, join = StrokeJoin.Round))

  // Glowing Round Amber Eyes (animate blink & roar!)
  val eyeY = hCy + hr * 0.04f
  val openScale = (1f - pose.eyeBlink).coerceIn(0.10f, 1f)
  listOf(-1f, 1f).forEach { dir ->
    val ex = dir * hr * 0.42f
    drawCircle(Color(0xFF2B2E33), hr * 0.26f, Offset(ex, eyeY))
    if (pose.eyeExpression == RigEyeExpression.SLEEP || pose.eyeBlink > 0.8f) {
      drawLine(Color(0xFFFFB300), Offset(ex - hr * 0.16f, eyeY), Offset(ex + hr * 0.16f, eyeY), u * 0.018f, StrokeCap.Round)
    } else {
      val glowColor = if (pose.eyeExpression == RigEyeExpression.FIERCE) Color(0xFFFF5722) else Color(0xFFFF9800)
      drawOval(glowColor, Offset(ex - hr * 0.19f, eyeY - hr * 0.19f * openScale), Size(hr * 0.38f, hr * 0.38f * openScale))
      drawOval(Color(0xFFFFEE58), Offset(ex - hr * 0.11f, eyeY - hr * 0.11f * openScale), Size(hr * 0.22f, hr * 0.22f * openScale))
    }
  }

  // Carved stone mouth notch / roar glow
  if (pose.mouthExpression == RigMouthExpression.ROAR) {
    drawRoundRect(Color(0xFFFF6D00), Offset(-hr * 0.24f, hCy + hr * 0.46f), Size(hr * 0.48f, hr * 0.22f), CornerRadius(8f, 8f))
  } else {
    drawLine(StoneDark, Offset(-hr * 0.22f, hCy + hr * 0.56f), Offset(hr * 0.22f, hCy + hr * 0.56f), u * 0.018f, StrokeCap.Round)
  }

  // Olive-Green Tied Bandana Cap + Braided Ridge
  val bandana = Path().apply {
    moveTo(-hr * 1.02f, hCy - hr * 0.22f)
    quadraticTo(-hr * 0.96f, hCy - hr * 1.08f, 0f, hCy - hr * 1.04f)
    quadraticTo(hr * 0.96f, hCy - hr * 1.08f, hr * 1.02f, hCy - hr * 0.22f)
    quadraticTo(0f, hCy - hr * 0.68f, -hr * 1.02f, hCy - hr * 0.22f)
    close()
  }
  drawPath(bandana, color = BandanaGreen)
  drawArc(BandanaLight, 200f, 140f, false, Offset(-hr * 0.78f, hCy - hr * 0.92f), Size(hr * 1.56f, hr * 0.52f), style = Stroke(width = u * 0.022f, cap = StrokeCap.Round))
  drawPath(bandana, color = InkColor, style = Stroke(width = ink, join = StrokeJoin.Round))
}

private fun DrawScope.drawGlassesOrMask(spec: StreakPetVisualSpec, u: Float, ink: Float) {
  val gStyle = spec.glassesStyle ?: return
  val gCol = Color(spec.glassesAccentInt)
  val gPrim = Color(spec.glassesPrimaryInt)
  val eyeY = -u * 0.145f
  when (gStyle) {
    "glasses_visor" -> {
      drawRoundRect(gCol.copy(alpha = 0.48f), Offset(-u * 0.165f, eyeY - u * 0.036f), Size(u * 0.33f, u * 0.072f), CornerRadius(u * 0.036f, u * 0.036f))
      drawRoundRect(gCol, Offset(-u * 0.165f, eyeY - u * 0.036f), Size(u * 0.33f, u * 0.072f), CornerRadius(u * 0.036f, u * 0.036f), Stroke(width = ink * 0.85f))
    }
    "mask_cyber", "mask_oni" -> {
      drawRoundRect(gPrim.copy(alpha = 0.92f), Offset(-u * 0.115f, eyeY + u * 0.045f), Size(u * 0.23f, u * 0.095f), CornerRadius(8f, 8f))
      drawLine(gCol, Offset(-u * 0.06f, eyeY + u * 0.09f), Offset(u * 0.06f, eyeY + u * 0.09f), u * 0.014f, StrokeCap.Round)
    }
    "expr_starlight", "expr_focus", "expr_hearts" -> {
      drawCircle(gCol, u * 0.022f, Offset(-u * 0.135f, eyeY + u * 0.04f))
      drawCircle(gCol, u * 0.022f, Offset(u * 0.135f, eyeY + u * 0.04f))
    }
    else -> {
      drawRoundRect(gPrim.copy(alpha = 0.52f), Offset(-u * 0.155f, eyeY - u * 0.035f), Size(u * 0.13f, u * 0.07f), CornerRadius(6f, 6f))
      drawRoundRect(gPrim.copy(alpha = 0.52f), Offset(u * 0.025f, eyeY - u * 0.035f), Size(u * 0.13f, u * 0.07f), CornerRadius(6f, 6f))
      drawRoundRect(gCol, Offset(-u * 0.155f, eyeY - u * 0.035f), Size(u * 0.13f, u * 0.07f), CornerRadius(6f, 6f), Stroke(width = ink * 0.7f))
      drawRoundRect(gCol, Offset(u * 0.025f, eyeY - u * 0.035f), Size(u * 0.13f, u * 0.07f), CornerRadius(6f, 6f), Stroke(width = ink * 0.7f))
      drawLine(gCol, Offset(-u * 0.025f, eyeY), Offset(u * 0.025f, eyeY), ink * 0.7f)
    }
  }
}

private fun DrawScope.drawHatLayer(spec: StreakPetVisualSpec, u: Float, ink: Float) {
  val hat = spec.hatStyle ?: return
  val hPrimary = Color(spec.hatPrimaryInt)
  val hAccent = Color(spec.hatAccentInt)
  val topY = -u * 0.365f
  when (hat) {
    "hat_cap" -> {
      drawArc(hPrimary, 180f, 180f, true, Offset(-u * 0.18f, topY - u * 0.07f), Size(u * 0.36f, u * 0.14f))
      drawRoundRect(hAccent, Offset(-u * 0.04f, topY - u * 0.015f), Size(u * 0.25f, u * 0.032f), CornerRadius(8f, 8f))
    }
    "hat_beanie" -> {
      drawArc(hPrimary, 180f, 180f, true, Offset(-u * 0.18f, topY - u * 0.08f), Size(u * 0.36f, u * 0.15f))
      drawRoundRect(hAccent, Offset(-u * 0.185f, topY - u * 0.016f), Size(u * 0.37f, u * 0.034f), CornerRadius(8f, 8f))
    }
    "hat_headset" -> {
      drawArc(hAccent, 190f, 160f, false, Offset(-u * 0.23f, topY - u * 0.04f), Size(u * 0.46f, u * 0.30f), style = Stroke(width = u * 0.026f, cap = StrokeCap.Round))
      drawCircle(hPrimary, u * 0.052f, Offset(-u * 0.225f, -u * 0.145f))
      drawCircle(hAccent, u * 0.024f, Offset(-u * 0.225f, -u * 0.145f))
      drawCircle(hPrimary, u * 0.052f, Offset(u * 0.225f, -u * 0.145f))
      drawCircle(hAccent, u * 0.024f, Offset(u * 0.225f, -u * 0.145f))
    }
    "hat_crown" -> {
      val crown = Path().apply {
        moveTo(-u * 0.12f, topY + u * 0.01f)
        lineTo(-u * 0.14f, topY - u * 0.10f)
        lineTo(-u * 0.055f, topY - u * 0.045f)
        lineTo(0f, topY - u * 0.13f)
        lineTo(u * 0.055f, topY - u * 0.045f)
        lineTo(u * 0.14f, topY - u * 0.10f)
        lineTo(u * 0.12f, topY + u * 0.01f)
        close()
      }
      drawPath(crown, color = hAccent)
      drawPath(crown, color = InkColor, style = Stroke(width = ink * 0.75f, join = StrokeJoin.Round))
    }
  }
}

private fun DrawScope.drawFloatingZzz(x: Float, baseY: Float, u: Float, phase: Float) {
  val zY = baseY - phase * u * 0.14f
  val zS = u * 0.058f
  val alpha = (1f - phase).coerceIn(0.28f, 0.92f)
  val path = Path().apply {
    moveTo(x, zY)
    lineTo(x + zS, zY)
    lineTo(x, zY + zS)
    lineTo(x + zS, zY + zS)
  }
  drawPath(path, color = Color(0xFF8BE9FD).copy(alpha = alpha), style = Stroke(width = u * 0.016f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawFloatingHearts(cx: Float, topY: Float, u: Float, phase: Float) {
  listOf(-1f to 0f, 1f to 0.35f).forEach { (dir, shift) ->
    val p = (phase + shift) % 1f
    val hx = cx + dir * u * 0.28f + sin(p * 2f * PI).toFloat() * u * 0.025f
    val hy = topY - p * u * 0.12f
    val hs = u * 0.040f
    val heart = Path().apply {
      moveTo(hx, hy + hs * 0.45f)
      cubicTo(hx - hs, hy - hs * 0.35f, hx - hs * 0.5f, hy - hs, hx, hy - hs * 0.35f)
      cubicTo(hx + hs * 0.5f, hy - hs, hx + hs, hy - hs * 0.35f, hx, hy + hs * 0.45f)
      close()
    }
    drawPath(heart, color = Color(0xFFFF5C8A).copy(alpha = (1f - p * 0.6f).coerceIn(0.3f, 0.95f)))
  }
}

private fun DrawScope.drawOrbitVfx(
  spec: StreakPetVisualSpec,
  cx: Float,
  cy: Float,
  u: Float,
  phase: Float,
  isLevelUp: Boolean,
) {
  val col = if (isLevelUp) Color(0xFFFFD54F) else Color(spec.visualEffectPrimaryInt)
  val count = if (spec.visualEffectStyle == "vfx_orbit" || isLevelUp) 6 else 4
  val r = u * 0.42f
  for (i in 0 until count) {
    val ang = phase * 2f * PI + i * (2f * PI / count)
    val px = cx + r * cos(ang).toFloat()
    val py = cy + r * 0.72f * sin(ang).toFloat()
    drawCircle(col.copy(alpha = 0.9f), u * 0.022f, Offset(px, py))
    drawCircle(Color.White.copy(alpha = 0.85f), u * 0.009f, Offset(px, py))
  }
}
