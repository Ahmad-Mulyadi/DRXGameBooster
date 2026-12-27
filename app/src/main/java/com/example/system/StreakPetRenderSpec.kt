package com.example.system

import androidx.annotation.DrawableRes
import com.example.R
import com.example.data.model.CharacterEquippedLoadout
import com.example.data.model.PetAnimationState
import com.example.data.model.PetLivingBehaviorState
import com.example.data.model.PetMood
import com.example.data.model.StreakPetCatalog
import com.example.data.model.StreakPetCharacterId
import com.example.data.model.WardrobeCategory

/**
 * Shared pure-Kotlin visual descriptor used identically by both the Jetpack Compose
 * in-app Pet renderer and the lightweight native Android Canvas Floating Overlay View.
 * Resolves the bundled reference character sprite drawable for the character + animation pose,
 * along with layered cosmetic styles across all 10 wardrobe categories and living behavior state.
 */
data class StreakPetVisualSpec(
  val character: StreakPetCharacterId,
  val loadout: CharacterEquippedLoadout,
  val mood: PetMood,
  val animationState: PetAnimationState,
  val behaviorState: PetLivingBehaviorState = PetLivingBehaviorState.IDLE,
  @DrawableRes val spriteResId: Int,
  val customPortraitPath: String? = null,
  val primaryColorInt: Int,
  val secondaryColorInt: Int,
  val accentColorInt: Int,
  val outfitStyle: String,
  val outfitPrimaryInt: Int,
  val outfitAccentInt: Int,
  val shirtStyle: String,
  val shirtPrimaryInt: Int,
  val shirtAccentInt: Int,
  val pantsStyle: String,
  val pantsPrimaryInt: Int,
  val pantsAccentInt: Int,
  val shoesStyle: String,
  val shoesPrimaryInt: Int,
  val shoesAccentInt: Int,
  val hairStyle: String,
  val hairPrimaryInt: Int,
  val hairAccentInt: Int,
  val hatStyle: String?,
  val hatPrimaryInt: Int,
  val hatAccentInt: Int,
  val glassesStyle: String?,
  val glassesPrimaryInt: Int,
  val glassesAccentInt: Int,
  val accessoryStyle: String?,
  val accessoryPrimaryInt: Int,
  val accessoryAccentInt: Int,
  val visualEffectStyle: String?,
  val visualEffectPrimaryInt: Int,
  val visualEffectAccentInt: Int,
  val backgroundAuraStyle: String?,
  val auraPrimaryInt: Int,
  val auraAccentInt: Int,
) {
  companion object {
    @DrawableRes
    fun spriteDrawableFor(
      character: StreakPetCharacterId,
      animationState: PetAnimationState,
    ): Int =
      when (character) {
        StreakPetCharacterId.KAELEN ->
          when (animationState) {
            PetAnimationState.IDLE -> R.drawable.pet_boy_idle
            PetAnimationState.WALK -> R.drawable.pet_boy_walk
            PetAnimationState.JUMP -> R.drawable.pet_boy_jump
            PetAnimationState.HAPPY -> R.drawable.pet_boy_happy
            PetAnimationState.SLEEP -> R.drawable.pet_boy_sleep
            PetAnimationState.LEVEL_UP,
            PetAnimationState.SPECIAL -> R.drawable.pet_boy_special
          }
        StreakPetCharacterId.VESPERA ->
          when (animationState) {
            PetAnimationState.IDLE -> R.drawable.pet_girl_idle
            PetAnimationState.WALK -> R.drawable.pet_girl_walk
            PetAnimationState.JUMP,
            PetAnimationState.LEVEL_UP -> R.drawable.pet_girl_jump
            PetAnimationState.HAPPY -> R.drawable.pet_girl_happy
            PetAnimationState.SLEEP -> R.drawable.pet_girl_sleep
            PetAnimationState.SPECIAL -> R.drawable.pet_girl_special
          }
        StreakPetCharacterId.AETHERON ->
          when (animationState) {
            PetAnimationState.IDLE -> R.drawable.pet_tribal_idle
            PetAnimationState.WALK -> R.drawable.pet_tribal_walk
            PetAnimationState.JUMP -> R.drawable.pet_tribal_jump
            PetAnimationState.HAPPY,
            PetAnimationState.LEVEL_UP -> R.drawable.pet_tribal_happy
            PetAnimationState.SLEEP -> R.drawable.pet_tribal_sleep
            PetAnimationState.SPECIAL -> R.drawable.pet_tribal_special
          }
      }

    fun resolve(
      character: StreakPetCharacterId,
      loadout: CharacterEquippedLoadout,
      mood: PetMood = PetMood.HAPPY,
      animationState: PetAnimationState = PetAnimationState.IDLE,
      customPortraitPath: String? = null,
      behaviorState: PetLivingBehaviorState = PetLivingBehaviorState.IDLE,
    ): StreakPetVisualSpec {
      val outfit = StreakPetCatalog.findItem(loadout.itemForCategory(WardrobeCategory.OUTFIT))
      val shirt = StreakPetCatalog.findItem(loadout.itemForCategory(WardrobeCategory.SHIRT))
      val pants = StreakPetCatalog.findItem(loadout.itemForCategory(WardrobeCategory.PANTS_SKIRT))
      val shoes = StreakPetCatalog.findItem(loadout.itemForCategory(WardrobeCategory.SHOES))
      val hair = StreakPetCatalog.findItem(loadout.itemForCategory(WardrobeCategory.HAIR))
      val hat = StreakPetCatalog.findItem(loadout.itemForCategory(WardrobeCategory.HAT))
      val glasses = StreakPetCatalog.findItem(loadout.itemForCategory(WardrobeCategory.GLASSES))
      val accessory = StreakPetCatalog.findItem(loadout.itemForCategory(WardrobeCategory.ACCESSORY))
      val vfx = StreakPetCatalog.findItem(loadout.itemForCategory(WardrobeCategory.VISUAL_EFFECT))
      val aura = StreakPetCatalog.findItem(loadout.itemForCategory(WardrobeCategory.BACKGROUND_AURA))

      val charPrimary = character.primaryHex.toInt()
      val charSecondary = character.secondaryHex.toInt()
      val charAccent = character.accentHex.toInt()

      val outfitPrimary = (outfit?.primaryColorHex ?: character.secondaryHex).toInt()
      val outfitAccent = (outfit?.accentColorHex ?: character.primaryHex).toInt()

      return StreakPetVisualSpec(
        character = character,
        loadout = loadout,
        mood = mood,
        animationState = animationState,
        behaviorState = behaviorState,
        spriteResId = spriteDrawableFor(character, animationState),
        customPortraitPath = customPortraitPath?.takeIf { it.isNotBlank() },
        primaryColorInt = charPrimary,
        secondaryColorInt = charSecondary,
        accentColorInt = charAccent,
        outfitStyle = outfit?.visualStyleKey ?: "none",
        outfitPrimaryInt = outfitPrimary,
        outfitAccentInt = outfitAccent,
        shirtStyle = shirt?.visualStyleKey ?: "none",
        shirtPrimaryInt = (shirt?.primaryColorHex ?: outfit?.primaryColorHex ?: 0xFF1A2940L).toInt(),
        shirtAccentInt = (shirt?.accentColorHex ?: outfit?.accentColorHex ?: character.primaryHex).toInt(),
        pantsStyle = pants?.visualStyleKey ?: "none",
        pantsPrimaryInt = (pants?.primaryColorHex ?: outfit?.primaryColorHex ?: 0xFF152238L).toInt(),
        pantsAccentInt = (pants?.accentColorHex ?: outfit?.accentColorHex ?: character.primaryHex).toInt(),
        shoesStyle = shoes?.visualStyleKey ?: "none",
        shoesPrimaryInt = (shoes?.primaryColorHex ?: 0xFF23354FL).toInt(),
        shoesAccentInt = (shoes?.accentColorHex ?: character.primaryHex).toInt(),
        hairStyle = hair?.visualStyleKey ?: "hair_signature",
        hairPrimaryInt = (hair?.primaryColorHex ?: character.secondaryHex).toInt(),
        hairAccentInt = (hair?.accentColorHex ?: character.primaryHex).toInt(),
        hatStyle = hat?.visualStyleKey,
        hatPrimaryInt = (hat?.primaryColorHex ?: 0xFF0C223FL).toInt(),
        hatAccentInt = (hat?.accentColorHex ?: character.primaryHex).toInt(),
        glassesStyle = glasses?.visualStyleKey,
        glassesPrimaryInt = (glasses?.primaryColorHex ?: 0xFF042A49L).toInt(),
        glassesAccentInt = (glasses?.accentColorHex ?: character.primaryHex).toInt(),
        accessoryStyle = accessory?.visualStyleKey,
        accessoryPrimaryInt = (accessory?.primaryColorHex ?: 0xFF0B3954L).toInt(),
        accessoryAccentInt = (accessory?.accentColorHex ?: character.primaryHex).toInt(),
        visualEffectStyle = vfx?.visualStyleKey,
        visualEffectPrimaryInt = (vfx?.primaryColorHex ?: character.primaryHex).toInt(),
        visualEffectAccentInt = (vfx?.accentColorHex ?: character.accentHex).toInt(),
        backgroundAuraStyle = aura?.visualStyleKey,
        auraPrimaryInt = (aura?.primaryColorHex ?: character.secondaryHex).toInt(),
        auraAccentInt = (aura?.accentColorHex ?: character.primaryHex).toInt(),
      )
    }
  }
}
