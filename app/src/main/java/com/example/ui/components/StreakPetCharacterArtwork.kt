package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.CharacterEquippedLoadout
import com.example.data.model.PetAnimationState
import com.example.data.model.PetLivingBehaviorState
import com.example.data.model.PetMood
import com.example.data.model.StreakPetCharacterId
import com.example.system.StreakPetRigPose
import com.example.system.StreakPetVisualSpec
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun StreakPetCharacterArtwork(
  character: StreakPetCharacterId,
  loadout: CharacterEquippedLoadout,
  mood: PetMood = PetMood.HAPPY,
  animationState: PetAnimationState = PetAnimationState.IDLE,
  behaviorState: PetLivingBehaviorState = PetLivingBehaviorState.IDLE,
  animationsEnabled: Boolean = true,
  lowEndThrottle: Boolean = false,
  customPortraitPath: String? = null,
  size: Dp = 140.dp,
  modifier: Modifier = Modifier,
) {
  val spec =
    remember(character, loadout, mood, animationState, behaviorState, customPortraitPath) {
      StreakPetVisualSpec.resolve(
        character = character,
        loadout = loadout,
        mood = mood,
        animationState = animationState,
        customPortraitPath = customPortraitPath,
        behaviorState = behaviorState,
      )
    }

  val customBitmap by
    produceState<ImageBitmap?>(initialValue = null, key1 = spec.customPortraitPath) {
      val path = spec.customPortraitPath
      value =
        if (path.isNullOrBlank()) null
        else {
          withContext(Dispatchers.IO) {
            runCatching {
              val f = File(path)
              if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
            }.getOrNull()
          }
        }
    }

  // Smooth continuous LinearEasing cycle phase so limb loops never hitch or stutter
  val phase =
    if (animationsEnabled) {
      val transition = rememberInfiniteTransition(label = "pet_rig_anim")
      val p by
        transition.animateFloat(
          initialValue = 0f,
          targetValue = 1f,
          animationSpec =
            infiniteRepeatable(
              animation =
                tween(
                  durationMillis =
                    when {
                      lowEndThrottle -> 2600
                      animationState == PetAnimationState.SLEEP -> 3200
                      animationState == PetAnimationState.HAPPY -> 900
                      animationState == PetAnimationState.JUMP -> 980
                      animationState == PetAnimationState.LEVEL_UP -> 1050
                      animationState == PetAnimationState.SPECIAL -> 960
                      animationState == PetAnimationState.WALK -> 920
                      else -> 2400
                    },
                  easing = LinearEasing,
                ),
              repeatMode = RepeatMode.Restart,
            ),
          label = "pet_rig_phase",
        )
      p
    } else {
      0.18f
    }

  val pose =
    remember(character, animationState, behaviorState, phase) {
      StreakPetRigPose.evaluate(
        character = character,
        animationState = animationState,
        behaviorState = behaviorState,
        phase = phase,
      )
    }

  val semanticsLabel =
    "${character.displayName} (${character.titleEn}) • ${behaviorState.labelEn} • ${animationState.labelEn} • Outfit ${spec.outfitStyle}"

  Box(
    modifier = modifier.size(size).semantics { contentDescription = semanticsLabel },
    contentAlignment = Alignment.Center,
  ) {
    val customBmp = customBitmap
    if (customBmp != null) {
      // Preserve explicit user-uploaded custom portrait override
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = this.size.width
        val h = this.size.height
        val u = minOf(w, h)
        drawOval(
          color = Color.Black.copy(alpha = 0.30f),
          topLeft = Offset(w * 0.5f - u * 0.24f * pose.shadowScale, h * 0.88f - u * 0.03f),
          size = Size(u * 0.48f * pose.shadowScale, u * 0.06f),
        )
      }
      Image(
        bitmap = customBmp,
        contentDescription = character.displayName,
        contentScale = ContentScale.Crop,
        modifier =
          Modifier
            .fillMaxSize(0.76f)
            .graphicsLayer {
              translationX = pose.pelvisOffsetX * this.size.width
              translationY = pose.pelvisOffsetY * this.size.height
              rotationZ = pose.torsoTiltDeg + pose.headTiltDeg * 0.35f
              scaleX = pose.torsoScaleX
              scaleY = pose.torsoScaleY
            }
            .clip(CircleShape)
            .border(2.dp, Color(spec.auraAccentInt), CircleShape)
            .background(Color(spec.secondaryColorInt).copy(alpha = 0.25f)),
      )
    } else {
      // Full hierarchical articulated chibi character rig (arms, forearms, legs, knees, head, eyes, hair, wardrobe)
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawArticulatedStreakPet(
          spec = spec,
          pose = pose,
          phase = phase,
          lowEndThrottle = lowEndThrottle,
        )
      }
    }
  }
}
