package com.example.system

import com.example.data.model.PetAnimationState
import com.example.data.model.PetLivingBehaviorState
import com.example.data.model.StreakPetCharacterId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class RigEyeExpression {
  NORMAL,
  HAPPY,
  SLEEP,
  FIERCE,
  WINK,
  SLEEPY,
}

enum class RigMouthExpression {
  SMILE,
  OPEN_HAPPY,
  SLEEP,
  SERIOUS,
  ROAR,
  GRIN,
}

/**
 * Pure-Kotlin hierarchical kinematic pose for the articulated DRX Streak Pet rig.
 * Shared identically by the Jetpack Compose renderer and the native Canvas Floating Overlay View.
 *
 * Angles are in degrees:
 * - Positive arm angle rotates clockwise in screen space (left arm outward/up is negative?
 *   We define local convention explicitly per limb:
 *   - Upper arms: 0° = straight down, positive = raised outward away from torso, negative = swung inward/across.
 *   - Forearms: relative to upper arm, 0° = straight continuation, positive = bent inward/upward toward chest/face.
 *   - Thighs: 0° = straight down, positive = lifted forward/outward, negative = swung back.
 *   - Shins: relative to thigh, positive = bent backward at the knee.)
 */
data class StreakPetRigPose(
  val pelvisOffsetX: Float = 0f,
  val pelvisOffsetY: Float = 0f,
  val bodyRotationDeg: Float = 0f,
  val torsoTiltDeg: Float = 0f,
  val torsoScaleX: Float = 1f,
  val torsoScaleY: Float = 1f,
  val headTiltDeg: Float = 0f,
  val headBobY: Float = 0f,
  val eyeBlink: Float = 0f,
  val eyeExpression: RigEyeExpression = RigEyeExpression.NORMAL,
  val mouthExpression: RigMouthExpression = RigMouthExpression.SMILE,
  val blushAlpha: Float = 0.25f,
  val leftUpperArmDeg: Float = 14f,
  val leftForearmDeg: Float = 22f,
  val rightUpperArmDeg: Float = 14f,
  val rightForearmDeg: Float = 22f,
  val leftThighDeg: Float = 6f,
  val leftShinDeg: Float = 4f,
  val rightThighDeg: Float = 6f,
  val rightShinDeg: Float = 4f,
  val hairSwayDeg: Float = 0f,
  val secondarySwayDeg: Float = 0f,
  val wingFlapDeg: Float = 0f,
  val droneOffsetY: Float = 0f,
  val shadowScale: Float = 1f,
  val fxIntensity: Float = 0f,
  val showZzz: Boolean = false,
  val showHearts: Boolean = false,
  val showFlames: Boolean = false,
  val showPhone: Boolean = false,
  val showSparks: Boolean = false,
  val showLevelUpBurst: Boolean = false,
  val showPillow: Boolean = false,
) {
  companion object {
    private const val TWO_PI = (2.0 * PI).toFloat()

    /**
     * Evaluates a smooth, looping multi-limb animation pose for the given character,
     * animation state, autonomous living behavior, and normalized cycle phase in [0f, 1f).
     */
    fun evaluate(
      character: StreakPetCharacterId,
      animationState: PetAnimationState,
      behaviorState: PetLivingBehaviorState = PetLivingBehaviorState.IDLE,
      phase: Float,
    ): StreakPetRigPose {
      val p = ((phase % 1f) + 1f) % 1f
      val w1 = sin(p * TWO_PI)
      val c1 = cos(p * TWO_PI)
      val w2 = sin(p * TWO_PI * 2f)
      val c2 = cos(p * TWO_PI * 2f)

      // Natural quick double-ease eye blink near the end of idle/walk cycles
      val blinkRaw =
        when {
          p in 0.84f..0.90f -> sin(((p - 0.84f) / 0.06f) * PI).toFloat()
          else -> 0f
        }

      // Character personality flavor offsets so Derrex, Nanay, and DerreXSA move distinctly
      val isBoy = character == StreakPetCharacterId.KAELEN
      val isGirl = character == StreakPetCharacterId.VESPERA
      val isTribal = character == StreakPetCharacterId.AETHERON

      return when (animationState) {
        PetAnimationState.IDLE -> evaluateIdle(
          isBoy = isBoy,
          isGirl = isGirl,
          isTribal = isTribal,
          behaviorState = behaviorState,
          p = p,
          w1 = w1,
          c1 = c1,
          w2 = w2,
          blink = blinkRaw,
        )
        PetAnimationState.WALK -> evaluateWalk(
          isBoy = isBoy,
          isGirl = isGirl,
          isTribal = isTribal,
          p = p,
          w1 = w1,
          c1 = c1,
          w2 = w2,
          c2 = c2,
          blink = blinkRaw * 0.85f,
        )
        PetAnimationState.JUMP -> evaluateJump(
          isBoy = isBoy,
          isGirl = isGirl,
          isTribal = isTribal,
          p = p,
          w1 = w1,
          c1 = c1,
        )
        PetAnimationState.HAPPY -> evaluateHappy(
          isBoy = isBoy,
          isGirl = isGirl,
          isTribal = isTribal,
          p = p,
          w1 = w1,
          c1 = c1,
          w2 = w2,
        )
        PetAnimationState.SLEEP -> evaluateSleep(
          isGirl = isGirl,
          w1 = w1,
          c1 = c1,
        )
        PetAnimationState.LEVEL_UP -> evaluateLevelUp(
          isBoy = isBoy,
          isGirl = isGirl,
          p = p,
          w1 = w1,
          c1 = c1,
          w2 = w2,
        )
        PetAnimationState.SPECIAL -> evaluateSpecial(
          isBoy = isBoy,
          isGirl = isGirl,
          isTribal = isTribal,
          p = p,
          w1 = w1,
          c1 = c1,
          w2 = w2,
        )
      }
    }

    private fun evaluateIdle(
      isBoy: Boolean,
      isGirl: Boolean,
      isTribal: Boolean,
      behaviorState: PetLivingBehaviorState,
      p: Float,
      w1: Float,
      c1: Float,
      w2: Float,
      blink: Float,
    ): StreakPetRigPose {
      val sleepy = behaviorState == PetLivingBehaviorState.SLEEPY ||
        behaviorState == PetLivingBehaviorState.SLEEPING
      val waving = behaviorState == PetLivingBehaviorState.GREETING ||
        behaviorState == PetLivingBehaviorState.COSTUME_PREVIEW
      val excited = behaviorState == PetLivingBehaviorState.HAPPY ||
        behaviorState == PetLivingBehaviorState.CELEBRATING ||
        behaviorState == PetLivingBehaviorState.LEVEL_UP ||
        behaviorState == PetLivingBehaviorState.ACTIVE
      val looking = behaviorState == PetLivingBehaviorState.WAKE_UP

      val breath = w2 * 0.5f + 0.5f
      val bob = if (excited) -abs(w2) * 0.025f else -breath * 0.014f

      // Distinct arm resting choreography per character
      val baseLeftArm = when {
        isBoy -> 24f + w1 * 7f
        isGirl -> 16f + w1 * 8f
        else -> 28f + w1 * 9f
      }
      val baseLeftForearm = when {
        isBoy -> 52f + w1 * 8f
        isGirl -> 34f + w2 * 9f
        else -> 64f + c1 * 9f
      }
      val baseRightArm = when {
        waving -> 108f + sin(p * TWO_PI * 3f) * 18f
        isBoy -> 22f - w1 * 8f
        isGirl -> 26f - w1 * 10f
        else -> 26f - w1 * 9f
      }
      val baseRightForearm = when {
        waving -> 42f + cos(p * TWO_PI * 3f) * 24f
        isBoy -> 46f - w1 * 10f
        isGirl -> 48f + w1 * 12f
        else -> 58f - w1 * 10f
      }

      // Subtle living leg weight shift and foot tap
      val leftThigh = when {
        isTribal -> 10f + w1 * 5f
        else -> 5f + w1 * 4.5f
      }
      val rightThigh = when {
        isTribal -> 10f - w1 * 5f
        else -> 6f - w1 * 4.5f
      }
      val leftShin = if (isGirl) 6f + max(0f, w2) * 10f else 4f + max(0f, w1) * 8f
      val rightShin = if (isGirl) 6f + max(0f, -w2) * 10f else 4f + max(0f, -w1) * 8f

      val headTilt = when {
        sleepy -> 10f + w1 * 5f
        looking -> w1 * 11f
        isGirl -> 3f + w1 * 5.5f
        else -> w1 * 4f
      }

      val eyeExpr = when {
        sleepy -> RigEyeExpression.SLEEPY
        waving || excited -> RigEyeExpression.HAPPY
        isBoy && behaviorState == PetLivingBehaviorState.ACTIVE -> RigEyeExpression.FIERCE
        else -> RigEyeExpression.NORMAL
      }

      return StreakPetRigPose(
        pelvisOffsetX = w1 * (if (excited) 0.018f else 0.010f),
        pelvisOffsetY = bob,
        torsoTiltDeg = w1 * (if (isGirl) 3.5f else 2.2f),
        torsoScaleX = 1f - breath * 0.015f,
        torsoScaleY = 1f + breath * 0.028f,
        headTiltDeg = headTilt,
        headBobY = -breath * 0.010f + (if (sleepy) 0.016f else 0f),
        eyeBlink = if (sleepy) 0.55f + 0.35f * (w1 * 0.5f + 0.5f) else blink,
        eyeExpression = eyeExpr,
        mouthExpression = if (waving || excited) RigMouthExpression.OPEN_HAPPY else if (sleepy) RigMouthExpression.SLEEP else RigMouthExpression.SMILE,
        blushAlpha = if (isGirl) 0.55f else if (waving) 0.4f else 0.16f,
        leftUpperArmDeg = if (sleepy) 10f + w1 * 3f else baseLeftArm,
        leftForearmDeg = if (sleepy) 24f + w1 * 4f else baseLeftForearm,
        rightUpperArmDeg = if (sleepy) 12f - w1 * 3f else baseRightArm,
        rightForearmDeg = if (sleepy) 26f - w1 * 4f else baseRightForearm,
        leftThighDeg = leftThigh,
        leftShinDeg = leftShin,
        rightThighDeg = rightThigh,
        rightShinDeg = rightShin,
        hairSwayDeg = c1 * (if (isGirl) 6.5f else 4f),
        secondarySwayDeg = sin((p - 0.12f) * TWO_PI) * (if (isGirl) 11f else 12f),
        wingFlapDeg = w2 * 10f,
        droneOffsetY = w1 * 0.032f,
        shadowScale = 1f - abs(bob) * 2.2f,
        fxIntensity = if (excited) 0.5f else 0.2f,
        showZzz = sleepy,
        showHearts = isGirl && (waving || excited),
        showSparks = excited,
      )
    }

    private fun evaluateWalk(
      isBoy: Boolean,
      isGirl: Boolean,
      isTribal: Boolean,
      p: Float,
      w1: Float,
      c1: Float,
      w2: Float,
      c2: Float,
      blink: Float,
    ): StreakPetRigPose {
      val bounce = abs(w1)
      val strideAmp = if (isTribal) 38f else if (isBoy) 35f else 31f
      val armAmp = if (isGirl) 34f else 42f

      val lThigh = w1 * strideAmp
      val rThigh = -w1 * strideAmp
      // Knee bends smoothly during swing-forward phase
      val lShin = 8f + max(0f, c1) * 38f
      val rShin = 8f + max(0f, -c1) * 38f

      // Arms swing opposite to legs with natural elbow flexion
      val lArm = 20f - w1 * armAmp
      val rArm = 20f + w1 * armAmp
      val lForearm = 32f + max(0f, -w1) * 38f
      val rForearm = 32f + max(0f, w1) * 38f

      return StreakPetRigPose(
        pelvisOffsetX = w1 * 0.024f,
        pelvisOffsetY = -bounce * 0.052f,
        torsoTiltDeg = 4.5f + w1 * 4.5f,
        torsoScaleX = 1f + c2 * 0.018f,
        torsoScaleY = 1f - c2 * 0.022f,
        headTiltDeg = -3f + c1 * 4.5f,
        headBobY = -abs(c1) * 0.018f,
        eyeBlink = blink,
        eyeExpression = if (isGirl) RigEyeExpression.HAPPY else RigEyeExpression.NORMAL,
        mouthExpression = if (isBoy) RigMouthExpression.GRIN else RigMouthExpression.SMILE,
        blushAlpha = if (isGirl) 0.58f else 0.22f,
        leftUpperArmDeg = lArm,
        leftForearmDeg = lForearm,
        rightUpperArmDeg = rArm,
        rightForearmDeg = rForearm,
        leftThighDeg = lThigh,
        leftShinDeg = lShin,
        rightThighDeg = rThigh,
        rightShinDeg = rShin,
        hairSwayDeg = -7f + c1 * (if (isGirl) 12f else 7f),
        secondarySwayDeg = -10f + sin((p - 0.16f) * TWO_PI) * 18f,
        wingFlapDeg = w2 * 18f,
        droneOffsetY = w2 * 0.028f,
        shadowScale = 1f - bounce * 0.22f,
        fxIntensity = 0.28f,
        showSparks = isBoy,
      )
    }

    private fun evaluateJump(
      isBoy: Boolean,
      isGirl: Boolean,
      isTribal: Boolean,
      p: Float,
      w1: Float,
      c1: Float,
    ): StreakPetRigPose {
      // 0..0.22 crouch anticipation, 0.22..0.78 airborne arc, 0.78..1.0 landing cushion
      val frame =
        when {
          p < 0.22f -> {
            val t = p / 0.22f
            val crouch = sin(t * PI).toFloat()
            JumpFrame(
              yOff = 0.05f * crouch,
              armUp = 12f - 28f * crouch,
              elbow = 30f + 22f * crouch,
              lThigh = 28f * crouch,
              rThigh = 26f * crouch,
              kneeBend = 58f * crouch,
              stretchY = 1f - 0.12f * crouch,
              tilt = 6f * crouch,
            )
          }
          p < 0.78f -> {
            val t = (p - 0.22f) / 0.56f
            val air = sin(t * PI).toFloat()
            val tuck = sin(t * PI).toFloat()
            JumpFrame(
              yOff = -0.16f * air,
              armUp = 32f + 108f * air,
              elbow = 24f + 24f * air,
              lThigh = (if (isGirl) 38f else 28f) * tuck,
              rThigh = (if (isTribal) 44f else 18f) * tuck,
              kneeBend = (if (isGirl) 52f else 42f) * tuck,
              stretchY = 1f + 0.09f * sin(t * TWO_PI).toFloat(),
              tilt = -5f * air,
            )
          }
          else -> {
            val t = (p - 0.78f) / 0.22f
            val land = sin(t * PI).toFloat()
            JumpFrame(
              yOff = 0.045f * land,
              armUp = 48f * (1f - t),
              elbow = 34f,
              lThigh = 22f * land,
              rThigh = 22f * land,
              kneeBend = 48f * land,
              stretchY = 1f - 0.10f * land,
              tilt = 4f * land,
            )
          }
        }
      val yOff = frame.yOff
      val armUp = frame.armUp
      val elbow = frame.elbow
      val lThigh = frame.lThigh
      val rThigh = frame.rThigh
      val kneeBend = frame.kneeBend
      val stretchY = frame.stretchY
      val tilt = frame.tilt

      return StreakPetRigPose(
        pelvisOffsetX = 0f,
        pelvisOffsetY = yOff,
        torsoTiltDeg = tilt + w1 * 2f,
        torsoScaleX = 1f / stretchY.coerceIn(0.88f, 1.12f),
        torsoScaleY = stretchY,
        headTiltDeg = -tilt * 0.7f,
        headBobY = -abs(yOff) * 0.12f,
        eyeExpression = if (isBoy) RigEyeExpression.FIERCE else RigEyeExpression.HAPPY,
        mouthExpression = RigMouthExpression.OPEN_HAPPY,
        blushAlpha = if (isGirl) 0.65f else 0.25f,
        leftUpperArmDeg = armUp + (if (isGirl) 12f else 0f),
        leftForearmDeg = elbow,
        rightUpperArmDeg = armUp + (if (isBoy) 8f else 0f),
        rightForearmDeg = elbow,
        leftThighDeg = lThigh,
        leftShinDeg = kneeBend,
        rightThighDeg = -rThigh * 0.35f + (if (isGirl) 16f else 8f),
        rightShinDeg = kneeBend * 0.9f,
        hairSwayDeg = yOff * -68f + c1 * 5f,
        secondarySwayDeg = yOff * -105f,
        wingFlapDeg = -28f + abs(yOff) * 180f,
        droneOffsetY = -0.02f + w1 * 0.03f,
        shadowScale = (1f + yOff * 2.2f).coerceIn(0.55f, 1.12f),
        fxIntensity = 0.62f,
        showSparks = true,
        showHearts = isGirl,
      )
    }

    private fun evaluateHappy(
      isBoy: Boolean,
      isGirl: Boolean,
      isTribal: Boolean,
      p: Float,
      w1: Float,
      c1: Float,
      w2: Float,
    ): StreakPetRigPose {
      val hop = abs(w1)
      val waveFast = sin(p * TWO_PI * 2f)
      val leftArm = if (isTribal) 126f + w2 * 22f else 112f + waveFast * 20f
      val rightArm = if (isTribal) 126f - w2 * 22f else 112f - waveFast * 20f
      return StreakPetRigPose(
        pelvisOffsetX = w1 * 0.028f,
        pelvisOffsetY = -hop * 0.095f,
        torsoTiltDeg = w1 * 7f,
        torsoScaleX = 1f + (1f - hop) * 0.04f,
        torsoScaleY = 1f + hop * 0.045f,
        headTiltDeg = -w1 * 8.5f,
        headBobY = -hop * 0.015f,
        eyeExpression = if (isGirl && p > 0.5f) RigEyeExpression.WINK else RigEyeExpression.HAPPY,
        mouthExpression = RigMouthExpression.OPEN_HAPPY,
        blushAlpha = if (isGirl) 0.78f else 0.45f,
        leftUpperArmDeg = leftArm,
        leftForearmDeg = 32f + c1 * 28f,
        rightUpperArmDeg = rightArm,
        rightForearmDeg = 32f - c1 * 28f,
        leftThighDeg = 18f + w1 * 24f,
        leftShinDeg = 16f + max(0f, w1) * 32f,
        rightThighDeg = 18f - w1 * 24f,
        rightShinDeg = 16f + max(0f, -w1) * 32f,
        hairSwayDeg = -w1 * (if (isGirl) 16f else 9f),
        secondarySwayDeg = -c1 * 22f,
        wingFlapDeg = w2 * 26f,
        droneOffsetY = -0.02f + w2 * 0.03f,
        shadowScale = 1f - hop * 0.25f,
        fxIntensity = 0.72f,
        showHearts = isGirl || isTribal,
        showSparks = true,
      )
    }

    private fun evaluateSleep(
      isGirl: Boolean,
      w1: Float,
      c1: Float,
    ): StreakPetRigPose {
      val breath = w1 * 0.5f + 0.5f
      return StreakPetRigPose(
        pelvisOffsetX = 0f,
        pelvisOffsetY = 0.10f + breath * 0.010f,
        // Gently curled / reclined sideways onto the pillow
        bodyRotationDeg = if (isGirl) -10f else -14f,
        torsoTiltDeg = 6f + breath * 2f,
        torsoScaleX = 1f + breath * 0.035f,
        torsoScaleY = 0.96f - breath * 0.02f,
        headTiltDeg = 16f + breath * 2.5f,
        headBobY = 0.03f + breath * 0.008f,
        eyeBlink = 1f,
        eyeExpression = RigEyeExpression.SLEEP,
        mouthExpression = RigMouthExpression.SLEEP,
        blushAlpha = if (isGirl) 0.52f else 0.18f,
        // Hands tucked warmly under cheek/chest
        leftUpperArmDeg = 34f + breath * 4f,
        leftForearmDeg = 82f + breath * 5f,
        rightUpperArmDeg = 42f + breath * 4f,
        rightForearmDeg = 88f + breath * 5f,
        // Legs comfortably curled up
        leftThighDeg = 54f,
        leftShinDeg = 74f,
        rightThighDeg = 48f,
        rightShinDeg = 78f,
        hairSwayDeg = 6f + c1 * 2f,
        secondarySwayDeg = 10f + breath * 4f,
        wingFlapDeg = -18f + breath * 4f,
        droneOffsetY = w1 * 0.015f,
        shadowScale = 1.18f,
        fxIntensity = 0.15f,
        showZzz = true,
        showPillow = true,
      )
    }

    private fun evaluateLevelUp(
      isBoy: Boolean,
      isGirl: Boolean,
      p: Float,
      w1: Float,
      c1: Float,
      w2: Float,
    ): StreakPetRigPose {
      val rise = abs(sin(p * PI).toFloat())
      val charge = p < 0.2f
      return StreakPetRigPose(
        pelvisOffsetX = 0f,
        pelvisOffsetY = if (charge) 0.04f else -0.14f * rise,
        torsoTiltDeg = w2 * 3.5f,
        torsoScaleX = if (charge) 1.07f else 0.97f + rise * 0.04f,
        torsoScaleY = if (charge) 0.91f else 1.06f,
        headTiltDeg = -4f + w1 * 4f,
        headBobY = -0.02f * rise,
        eyeExpression = if (isGirl) RigEyeExpression.HAPPY else RigEyeExpression.FIERCE,
        mouthExpression = RigMouthExpression.ROAR,
        blushAlpha = if (isGirl) 0.65f else 0.25f,
        leftUpperArmDeg = if (charge) 18f else 148f + w2 * 14f,
        leftForearmDeg = if (charge) 84f else 22f + c1 * 18f,
        rightUpperArmDeg = if (charge) 18f else 148f - w2 * 14f,
        rightForearmDeg = if (charge) 84f else 22f - c1 * 18f,
        leftThighDeg = if (charge) 30f else 26f * rise,
        leftShinDeg = if (charge) 56f else 40f * rise,
        rightThighDeg = if (charge) 30f else 14f * rise,
        rightShinDeg = if (charge) 56f else 24f * rise,
        hairSwayDeg = -10f + w2 * 12f,
        secondarySwayDeg = -14f + c1 * 18f,
        wingFlapDeg = 32f + w2 * 22f,
        droneOffsetY = -0.04f + w2 * 0.03f,
        shadowScale = (1f - rise * 0.35f).coerceIn(0.6f, 1.1f),
        fxIntensity = 1f,
        showFlames = isBoy || !isGirl,
        showHearts = isGirl,
        showSparks = true,
        showLevelUpBurst = true,
      )
    }

    private fun evaluateSpecial(
      isBoy: Boolean,
      isGirl: Boolean,
      isTribal: Boolean,
      p: Float,
      w1: Float,
      c1: Float,
      w2: Float,
    ): StreakPetRigPose {
      return when {
        isBoy -> {
          // Derrex: Magma Surge! Wide power stance, fists surging upward with fierce flame aura
          val pulse = abs(w2)
          StreakPetRigPose(
            pelvisOffsetX = w2 * 0.014f,
            pelvisOffsetY = 0.01f - pulse * 0.04f,
            torsoTiltDeg = w1 * 3f,
            torsoScaleX = 1.03f + pulse * 0.03f,
            torsoScaleY = 1.01f + pulse * 0.03f,
            headTiltDeg = -2f + w2 * 3f,
            headBobY = -pulse * 0.015f,
            eyeExpression = RigEyeExpression.FIERCE,
            mouthExpression = RigMouthExpression.ROAR,
            blushAlpha = 0.1f,
            leftUpperArmDeg = 68f + w2 * 22f,
            leftForearmDeg = 56f + c1 * 20f,
            rightUpperArmDeg = 72f - w2 * 22f,
            rightForearmDeg = 62f - c1 * 20f,
            leftThighDeg = 22f + pulse * 6f,
            leftShinDeg = 18f + pulse * 8f,
            rightThighDeg = 22f + pulse * 6f,
            rightShinDeg = 18f + pulse * 8f,
            hairSwayDeg = w2 * 10f,
            secondarySwayDeg = -c1 * 18f,
            wingFlapDeg = 26f + pulse * 18f,
            droneOffsetY = w2 * 0.03f,
            shadowScale = 1.06f,
            fxIntensity = 0.96f,
            showFlames = true,
            showSparks = true,
          )
        }
        isGirl -> {
          // Nanay: Cute Selfie / Spark Wave! Right arm holds phone steady up-front, left arm waves peace
          val hop = abs(w1)
          StreakPetRigPose(
            pelvisOffsetX = w1 * 0.018f,
            pelvisOffsetY = -hop * 0.042f,
            torsoTiltDeg = -5f + w1 * 4f,
            torsoScaleX = 1f,
            torsoScaleY = 1f + hop * 0.025f,
            headTiltDeg = 9f + w1 * 5f,
            headBobY = -hop * 0.012f,
            eyeExpression = RigEyeExpression.WINK,
            mouthExpression = RigMouthExpression.OPEN_HAPPY,
            blushAlpha = 0.85f,
            leftUpperArmDeg = 104f + w2 * 18f,
            leftForearmDeg = 46f + c1 * 18f,
            rightUpperArmDeg = 82f + w1 * 6f,
            rightForearmDeg = 66f - w1 * 5f,
            leftThighDeg = 22f + w1 * 12f,
            leftShinDeg = 32f + max(0f, w1) * 14f,
            rightThighDeg = 18f - w1 * 10f,
            rightShinDeg = 26f + max(0f, -w1) * 14f,
            hairSwayDeg = 6f + c1 * 12f,
            secondarySwayDeg = -8f + w1 * 18f,
            wingFlapDeg = w2 * 16f,
            droneOffsetY = w1 * 0.025f,
            shadowScale = 0.96f,
            fxIntensity = 0.84f,
            showHearts = true,
            showPhone = true,
            showSparks = true,
          )
        }
        else -> {
          // DerreXSA: Tribal Flame Roar! Stomp bounce, arms pumping overhead, amber mask roaring
          val stomp = abs(w2)
          StreakPetRigPose(
            pelvisOffsetX = w1 * 0.024f,
            pelvisOffsetY = -stomp * 0.068f,
            torsoTiltDeg = w1 * 6f,
            torsoScaleX = 1.04f + stomp * 0.03f,
            torsoScaleY = 1.0f + stomp * 0.04f,
            headTiltDeg = -w1 * 6f,
            headBobY = -stomp * 0.018f,
            eyeExpression = RigEyeExpression.FIERCE,
            mouthExpression = RigMouthExpression.ROAR,
            blushAlpha = 0f,
            leftUpperArmDeg = 132f + w2 * 24f,
            leftForearmDeg = 34f + c1 * 22f,
            rightUpperArmDeg = 112f - w2 * 24f,
            rightForearmDeg = 52f - c1 * 24f,
            leftThighDeg = 24f + max(0f, w1) * 20f,
            leftShinDeg = 22f + max(0f, w1) * 26f,
            rightThighDeg = 24f + max(0f, -w1) * 20f,
            rightShinDeg = 22f + max(0f, -w1) * 26f,
            hairSwayDeg = w2 * 10f,
            secondarySwayDeg = -12f + w2 * 24f,
            wingFlapDeg = 22f + stomp * 20f,
            droneOffsetY = w2 * 0.03f,
            shadowScale = 1f - stomp * 0.18f,
            fxIntensity = 0.96f,
            showFlames = true,
            showSparks = true,
          )
        }
      }
    }
  }
}

private data class JumpFrame(
  val yOff: Float,
  val armUp: Float,
  val elbow: Float,
  val lThigh: Float,
  val rThigh: Float,
  val kneeBend: Float,
  val stretchY: Float,
  val tilt: Float,
)
