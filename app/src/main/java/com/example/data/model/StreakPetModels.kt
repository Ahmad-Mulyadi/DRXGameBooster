package com.example.data.model

import androidx.compose.ui.graphics.Color

enum class StreakPetCharacterId(
  val id: String,
  val displayName: String,
  val titleId: String,
  val titleEn: String,
  val specialtyId: String,
  val specialtyEn: String,
  val primaryHex: Long,
  val secondaryHex: Long,
  val accentHex: Long,
  val signatureAnimationId: String,
  val signatureAnimationLabelId: String,
  val signatureAnimationLabelEn: String,
  val baseStatsBoostLabel: String,
) {
  KAELEN(
    id = "kaelen",
    displayName = "Derrex",
    titleId = "Character 1 — Main Boy",
    titleEn = "Character 1 — Main Boy",
    specialtyId = "Visor Magma Hitam, Rambut Spiky & Jersey Biru-Putih",
    specialtyEn = "Dark Magma Visor, Spiky Hair & Striped Jersey",
    primaryHex = 0xFFFF8C24L,
    secondaryHex = 0xFF1E88E5L,
    accentHex = 0xFFFFD166L,
    signatureAnimationId = "magma_flame_surge",
    signatureAnimationLabelId = "Magma Flame Surge",
    signatureAnimationLabelEn = "Magma Flame Surge",
    baseStatsBoostLabel = "Burst +12% • Magma Visor",
  ),
  VESPERA(
    id = "vespera",
    displayName = "Nanay",
    titleId = "Character 2 — Girl",
    titleEn = "Character 2 — Girl",
    specialtyId = "Rambut Panjang Poni, Mata Pink & Jersey Biru-Putih",
    specialtyEn = "Long Bangs Hair, Pink Eyes & Striped Jersey",
    primaryHex = 0xFFFF5CA8L,
    secondaryHex = 0xFF2196F3L,
    accentHex = 0xFFFF9ECBL,
    signatureAnimationId = "starlight_selfie_spark",
    signatureAnimationLabelId = "Selfie Spark Pose",
    signatureAnimationLabelEn = "Selfie Spark Pose",
    baseStatsBoostLabel = "Precision +12% • Heart Glow",
  ),
  AETHERON(
    id = "aetheron",
    displayName = "DerreXSA",
    titleId = "Character 3 — Tribal Pet",
    titleEn = "Character 3 — Tribal Pet",
    specialtyId = "Topeng Batu Mata Amber, Bandana Hijau & Corak Tribal",
    specialtyEn = "Stone Mask Amber Eyes, Green Bandana & Tribal Spirit",
    primaryHex = 0xFFFFAA1DL,
    secondaryHex = 0xFF4F9D24L,
    accentHex = 0xFFFF5252L,
    signatureAnimationId = "tribal_flame_roar",
    signatureAnimationLabelId = "Tribal Flame Roar",
    signatureAnimationLabelEn = "Tribal Flame Roar",
    baseStatsBoostLabel = "Endurance +12% • Tribal Flame",
  );

  val primaryColor: Color
    get() = Color(primaryHex)
  val secondaryColor: Color
    get() = Color(secondaryHex)
  val accentColor: Color
    get() = Color(accentHex)

  companion object {
    fun fromId(raw: String?): StreakPetCharacterId {
      val cleaned = raw?.trim()?.lowercase().orEmpty()
      return when (cleaned) {
        "kaelen", "derrex" -> KAELEN
        "vespera", "nanay" -> VESPERA
        "aetheron", "derrexsa" -> AETHERON
        else -> entries.find { it.id == cleaned } ?: KAELEN
      }
    }
  }
}

enum class WardrobeCategory(
  val id: String,
  val labelId: String,
  val labelEn: String,
) {
  OUTFIT("outfit", "Outfit", "Outfit"),
  SHIRT("shirt", "Baju", "Shirt"),
  PANTS_SKIRT("pants_skirt", "Celana", "Pants"),
  SHOES("shoes", "Sepatu", "Shoes"),
  HAIR("hair", "Rambut", "Hair"),
  HAT("hat", "Topi", "Hat"),
  GLASSES("glasses", "Kacamata & Ekspresi", "Glasses & Expr"),
  ACCESSORY("accessory", "Aksesori", "Accessory"),
  VISUAL_EFFECT("visual_effect", "Efek Visual", "Visual Effect"),
  BACKGROUND_AURA("background_aura", "Aura", "Aura");

  companion object {
    fun fromId(raw: String?): WardrobeCategory =
      entries.find { it.id == raw } ?: OUTFIT
  }
}

enum class ItemRarity(
  val id: String,
  val labelId: String,
  val labelEn: String,
  val colorHex: Long,
) {
  COMMON("common", "Umum", "Common", 0xFF9FB4C7L),
  UNCOMMON("uncommon", "Tidak Umum", "Uncommon", 0xFF2ED573L),
  RARE("rare", "Langka", "Rare", 0xFF12D9FFL),
  EPIC("epic", "Epik", "Epic", 0xFF7B61FFL),
  LEGENDARY("legendary", "Legendaris", "Legendary", 0xFFFFB703L),
  MYTHIC("mythic", "Mitik", "Mythic", 0xFFFF4D8DL);

  val color: Color
    get() = Color(colorHex)
}

enum class CompanionRank(
  val minLevel: Int,
  val maxLevel: Int,
  val labelId: String,
  val labelEn: String,
  val colorHex: Long,
) {
  BEGINNER(1, 5, "Beginner Companion", "Beginner Companion", 0xFF9FB4C7L),
  GROWING(6, 10, "Growing Companion", "Growing Companion", 0xFF2ED573L),
  LOYAL(11, 20, "Loyal Companion", "Loyal Companion", 0xFF12D9FFL),
  ELITE(21, 30, "Elite Companion", "Elite Companion", 0xFF7B61FFL),
  LEGENDARY(31, 40, "Legendary Companion", "Legendary Companion", 0xFFFFB703L),
  MAXIMUM(41, 50, "Maximum Companion", "Maximum Companion", 0xFFFF4D8DL);

  val color: Color
    get() = Color(colorHex)

  companion object {
    fun forLevel(level: Int): CompanionRank {
      val clamped = level.coerceIn(1, StreakPetCatalog.MAX_LEVEL)
      return entries.find { clamped in it.minLevel..it.maxLevel } ?: BEGINNER
    }
  }
}

enum class UnlockConditionType {
  STARTER,
  PLAYTIME_MINUTES,
  DAILY_STREAK_DAYS,
  WEEKLY_STREAK_WEEKS,
  WEEKLY_MISSION,
  LEVEL_REACHED,
  ACHIEVEMENT,
  DRX_EVENT,
}

enum class PetMood(
  val id: String,
  val labelId: String,
  val labelEn: String,
  val colorHex: Long,
) {
  ENERGETIC("energetic", "Bersemangat", "Energetic", 0xFF00E5FFL),
  HAPPY("happy", "Senang", "Happy", 0xFF00E676L),
  FOCUSED("focused", "Fokus Gaming", "Focused", 0xFF3A86FFL),
  RESTING("resting", "Istirahat", "Resting", 0xFF90A4AEL),
  SLEEPY("sleepy", "Mengantuk", "Sleepy", 0xFFFFB703L);

  val color: Color
    get() = Color(colorHex)
}

enum class PetStatusIndicator(
  val id: String,
  val labelId: String,
  val labelEn: String,
  val colorHex: Long,
) {
  ACTIVE("active", "Active", "Active", 0xFF00E5FFL),
  HAPPY("happy", "Happy", "Happy", 0xFF00E676L),
  SLEEPY("sleepy", "Sleepy", "Sleepy", 0xFFFFB703L),
  SLEEPING("sleeping", "Sleeping", "Sleeping", 0xFF8B9DC3L),
  CELEBRATING("celebrating", "Celebrating", "Celebrating", 0xFFFF59B4L);

  val color: Color
    get() = Color(colorHex)
}

enum class PetLivingBehaviorState(
  val id: String,
  val labelId: String,
  val labelEn: String,
) {
  IDLE("idle", "Idle Hidup", "Living Idle"),
  GREETING("greeting", "Menyambut Pengguna", "Greeting User"),
  ACTIVE("active", "Aktif", "Active"),
  HAPPY("happy", "Senang", "Happy"),
  CELEBRATING("celebrating", "Merayakan Streak", "Celebrating"),
  SLEEPY("sleepy", "Mengantuk", "Sleepy"),
  SLEEPING("sleeping", "Tidur Otomatis", "Auto Sleeping"),
  WAKE_UP("wake_up", "Bangun Kembali", "Waking Up"),
  COSTUME_PREVIEW("costume_preview", "Pratinjau Kostum", "Costume Preview"),
  LEVEL_UP("level_up", "Naik Level", "Level Up");

  fun toAnimationState(): PetAnimationState =
    when (this) {
      IDLE, ACTIVE -> PetAnimationState.IDLE
      GREETING, COSTUME_PREVIEW -> PetAnimationState.WALK
      HAPPY -> PetAnimationState.HAPPY
      CELEBRATING -> PetAnimationState.JUMP
      SLEEPY, SLEEPING -> PetAnimationState.SLEEP
      WAKE_UP -> PetAnimationState.SPECIAL
      LEVEL_UP -> PetAnimationState.LEVEL_UP
    }

  fun toStatusIndicator(): PetStatusIndicator =
    when (this) {
      HAPPY, GREETING -> PetStatusIndicator.HAPPY
      CELEBRATING, LEVEL_UP -> PetStatusIndicator.CELEBRATING
      SLEEPY -> PetStatusIndicator.SLEEPY
      SLEEPING -> PetStatusIndicator.SLEEPING
      IDLE, ACTIVE, WAKE_UP, COSTUME_PREVIEW -> PetStatusIndicator.ACTIVE
    }

  companion object {
    fun fromId(raw: String?): PetLivingBehaviorState =
      entries.find { it.id == raw } ?: IDLE
  }
}

enum class PetAnimationState(
  val id: String,
  val labelId: String,
  val labelEn: String,
) {
  IDLE("idle", "Idle", "Idle"),
  WALK("walk", "Berjalan", "Walk"),
  JUMP("jump", "Melompat", "Jump"),
  HAPPY("happy", "Senang", "Happy"),
  SLEEP("sleep", "Tidur", "Sleep"),
  LEVEL_UP("level_up", "Naik Level", "Level Up"),
  SPECIAL("special", "Spesial", "Special"),
}

enum class WardrobePreviewTheme(
  val id: String,
  val labelId: String,
  val labelEn: String,
  val topColorHex: Long,
  val bottomColorHex: Long,
  val accentHex: Long,
) {
  DRX_NEON_GRID("drx_neon", "Neon Grid", "Neon Grid", 0xFF071324L, 0xFF0E294BL, 0xFF00E5FFL),
  CYBER_ARENA("cyber_arena", "Cyber Arena", "Cyber Arena", 0xFF140D2EL, 0xFF28194FL, 0xFF7B61FFL),
  MIDNIGHT_DOJO("midnight_dojo", "Midnight Dojo", "Midnight Dojo", 0xFF101824L, 0xFF1F2B3DL, 0xFFFF59B4L),
  SOLAR_FORGE("solar_forge", "Solar Forge", "Solar Forge", 0xFF1F120CL, 0xFF3A1F0FL, 0xFFFF9F1CL),
  EMERALD_SANCTUARY("emerald_sanctuary", "Emerald Haven", "Emerald Haven", 0xFF081F19L, 0xFF103C31L, 0xFF2ED573L);

  companion object {
    fun fromId(raw: String?): WardrobePreviewTheme =
      entries.find { it.id == raw } ?: DRX_NEON_GRID
  }
}

enum class PetSectionTab(
  val id: String,
  val labelId: String,
  val labelEn: String,
) {
  OVERVIEW("overview", "Pet Overview", "Pet Overview"),
  CHARACTERS("characters", "Karakter", "Characters"),
  WARDROBE("wardrobe", "Wardrobe", "Wardrobe"),
  XP_LEVEL("xp_level", "XP & Level", "XP & Level"),
  DAILY_STREAK("daily_streak", "Daily Streak", "Daily Streak"),
  WEEKLY_MISSIONS("weekly_missions", "Misi Mingguan", "Weekly Missions"),
  ACHIEVEMENTS("achievements", "Achievement", "Achievements"),
  COLLECTION("collection", "Koleksi", "Collection"),
  SETTINGS("settings", "Pengaturan", "Settings"),
}

data class StreakPetWardrobeItem(
  val id: String,
  val nameId: String,
  val nameEn: String,
  val category: WardrobeCategory,
  val rarity: ItemRarity,
  val descriptionId: String,
  val descriptionEn: String,
  val unlockConditionType: UnlockConditionType,
  val unlockTargetValue: Int,
  val unlockRuleId: String = "",
  val unlockRequirementId: String,
  val unlockRequirementEn: String,
  val primaryColorHex: Long,
  val accentColorHex: Long,
  val visualStyleKey: String,
)

data class CharacterEquippedLoadout(
  val characterId: StreakPetCharacterId = StreakPetCharacterId.KAELEN,
  val outfitId: String? = "outfit_beginner",
  val shirtId: String? = "shirt_starter_tee",
  val pantsSkirtId: String? = "pants_runner_shorts",
  val shoesId: String? = "shoes_classic_sneakers",
  val hairId: String? = "hair_signature",
  val hatId: String? = null,
  val glassesId: String? = null,
  val accessoryId: String? = "acc_drx_wristband",
  val visualEffectId: String? = null,
  val backgroundAuraId: String? = "aura_drx_core",
) {
  fun itemForCategory(category: WardrobeCategory): String? =
    when (category) {
      WardrobeCategory.OUTFIT -> outfitId
      WardrobeCategory.SHIRT -> shirtId
      WardrobeCategory.PANTS_SKIRT -> pantsSkirtId
      WardrobeCategory.SHOES -> shoesId
      WardrobeCategory.HAIR -> hairId
      WardrobeCategory.HAT -> hatId
      WardrobeCategory.GLASSES -> glassesId
      WardrobeCategory.ACCESSORY -> accessoryId
      WardrobeCategory.VISUAL_EFFECT -> visualEffectId
      WardrobeCategory.BACKGROUND_AURA -> backgroundAuraId
    }

  fun withItem(category: WardrobeCategory, itemId: String?): CharacterEquippedLoadout =
    when (category) {
      WardrobeCategory.OUTFIT -> copy(outfitId = itemId)
      WardrobeCategory.SHIRT -> copy(shirtId = itemId)
      WardrobeCategory.PANTS_SKIRT -> copy(pantsSkirtId = itemId)
      WardrobeCategory.SHOES -> copy(shoesId = itemId)
      WardrobeCategory.HAIR -> copy(hairId = itemId)
      WardrobeCategory.HAT -> copy(hatId = itemId)
      WardrobeCategory.GLASSES -> copy(glassesId = itemId)
      WardrobeCategory.ACCESSORY -> copy(accessoryId = itemId)
      WardrobeCategory.VISUAL_EFFECT -> copy(visualEffectId = itemId)
      WardrobeCategory.BACKGROUND_AURA -> copy(backgroundAuraId = itemId)
    }

  fun equippedCount(): Int =
    WardrobeCategory.entries.count { !itemForCategory(it).isNullOrBlank() }

  fun equippedIds(): Set<String> =
    WardrobeCategory.entries.mapNotNull { itemForCategory(it)?.takeIf { id -> id.isNotBlank() } }.toSet()
}

data class WeeklyMissionDefinition(
  val id: String,
  val titleId: String,
  val titleEn: String,
  val descriptionId: String,
  val descriptionEn: String,
  val metricType: String, // LAUNCHER_SESSIONS_10M, LAUNCHER_MINUTES, DAILY_STREAK_DAYS
  val targetValue: Int,
  val rewardXp: Int,
  val rewardItemId: String?,
)

data class PetAchievementDefinition(
  val id: String,
  val titleId: String,
  val titleEn: String,
  val descriptionId: String,
  val descriptionEn: String,
  val metricType: String, // LAUNCHER_SESSIONS, TOTAL_MINUTES, DAILY_STREAK, WEEKLY_STREAK, LEVEL, WARDROBE_COUNT
  val targetValue: Int,
  val rewardXp: Int,
  val rewardItemId: String?,
)

data class StreakPetStateSnapshot(
  val activeCharacter: StreakPetCharacterId = StreakPetCharacterId.KAELEN,
  val level: Int = 1,
  val totalXp: Int = 0,
  val xpIntoCurrentLevel: Int = 0,
  val xpRequiredForNextLevel: Int = 50,
  val rank: CompanionRank = CompanionRank.BEGINNER,
  val currentDailyStreak: Int = 0,
  val longestDailyStreak: Int = 0,
  val currentWeeklyStreak: Int = 0,
  val longestWeeklyStreak: Int = 0,
  val dailyPlayedMinutesToday: Int = 0,
  val dailyTargetMinutes: Int = 20,
  val dailyStreakMinMinutes: Int = StreakPetCatalog.DAILY_STREAK_MIN_MINUTES,
  val dailyTargetCompletedToday: Boolean = false,
  val weeklyPlayedMinutesThisWeek: Int = 0,
  val weeklyTargetMinutes: Int = 120,
  val weeklySessionsCountThisWeek: Int = 0,
  val totalActivePlaytimeMs: Long = 0L,
  val totalLauncherSessions: Int = 0,
  val totalDaysPlayed: Int = 0,
  val mood: PetMood = PetMood.HAPPY,
  val behaviorState: PetLivingBehaviorState = PetLivingBehaviorState.IDLE,
  val statusIndicator: PetStatusIndicator = PetStatusIndicator.ACTIVE,
  val unlockedItemIds: Set<String> = emptySet(),
  val loadoutsByCharacter: Map<StreakPetCharacterId, CharacterEquippedLoadout> = emptyMap(),
  val customPortraitPaths: Map<StreakPetCharacterId, String> = emptyMap(),
  val customNamesByCharacter: Map<StreakPetCharacterId, String> = emptyMap(),
) {
  val activeLoadout: CharacterEquippedLoadout
    get() = loadoutsByCharacter[activeCharacter] ?: CharacterEquippedLoadout(characterId = activeCharacter)

  val canRenameCharacters: Boolean
    get() = level >= StreakPetCatalog.RENAME_UNLOCK_LEVEL

  fun resolvedCharacterName(characterId: StreakPetCharacterId = activeCharacter): String {
    val custom = if (canRenameCharacters) customNamesByCharacter[characterId]?.trim() else null
    return custom?.takeIf { it.isNotBlank() } ?: characterId.displayName
  }

  val xpProgressFraction: Float
    get() =
      if (level >= StreakPetCatalog.MAX_LEVEL) 1f
      else if (xpRequiredForNextLevel <= 0) 1f
      else (xpIntoCurrentLevel.toFloat() / xpRequiredForNextLevel.toFloat()).coerceIn(0f, 1f)
}

object StreakPetCatalog {
  const val MAX_LEVEL = 50
  const val RENAME_UNLOCK_LEVEL = 50
  const val DAILY_TARGET_MINUTES = 20
  const val DAILY_STREAK_MIN_MINUTES = 10
  const val DAILY_TARGET_BONUS_XP = 25
  const val WEEKLY_TARGET_MINUTES = 120
  const val WEEKLY_TARGET_BONUS_XP = 50

  val wardrobeItems: List<StreakPetWardrobeItem> by lazy {
    StreakPetWardrobeCatalogData.items
  }

  val weeklyMissions: List<WeeklyMissionDefinition> =
    listOf(
      WeeklyMissionDefinition(
        id = "weekly_3_sessions",
        titleId = "Pemburu Kemenangan",
        titleEn = "Launcher Striker",
        descriptionId = "Mainkan 3 sesi (>=10 menit) lewat DRXGameBooster minggu ini.",
        descriptionEn = "Complete 3 sessions (>=10 min each) via DRXGameBooster this week.",
        metricType = "LAUNCHER_SESSIONS_10M",
        targetValue = 3,
        rewardXp = 60,
        rewardItemId = "outfit_anime_cyber",
      ),
      WeeklyMissionDefinition(
        id = "weekly_120m_play",
        titleId = "Maraton Booster",
        titleEn = "Booster Marathon",
        descriptionId = "Kumpulkan 120 menit waktu bermain aktif via DRXGameBooster.",
        descriptionEn = "Accumulate 120 active playtime minutes via DRXGameBooster.",
        metricType = "LAUNCHER_MINUTES",
        targetValue = 120,
        rewardXp = 85,
        rewardItemId = "hat_holo_headset",
      ),
      WeeklyMissionDefinition(
        id = "weekly_3_streak_days",
        titleId = "Penjaga Konsistensi",
        titleEn = "Streak Keeper",
        descriptionId = "Capai 3 hari Daily Streak aktif dalam minggu ini.",
        descriptionEn = "Hit 3 active Daily Streak days this week.",
        metricType = "DAILY_STREAK_DAYS",
        targetValue = 3,
        rewardXp = 50,
        rewardItemId = "aura_cyber_grid",
      ),
    )

  val achievements: List<PetAchievementDefinition> =
    listOf(
      PetAchievementDefinition(
        id = "ach_first_launch",
        titleId = "Langkah Pertama Booster",
        titleEn = "First Booster Launch",
        descriptionId = "Selesaikan 1 sesi bermain game melalui DRXGameBooster.",
        descriptionEn = "Complete 1 game session launched through DRXGameBooster.",
        metricType = "LAUNCHER_SESSIONS",
        targetValue = 1,
        rewardXp = 25,
        rewardItemId = "vfx_electric_sparks",
      ),
      PetAchievementDefinition(
        id = "ach_streak_champion",
        titleId = "Juara Streak 7 Hari",
        titleEn = "7-Day Streak Champion",
        descriptionId = "Pertahankan Daily Streak selama 7 hari berturut-turut.",
        descriptionEn = "Maintain a 7-day Daily Streak.",
        metricType = "DAILY_STREAK",
        targetValue = 7,
        rewardXp = 120,
        rewardItemId = "outfit_drx_elite",
      ),
      PetAchievementDefinition(
        id = "ach_weekly_guardian",
        titleId = "Penjaga Mingguan",
        titleEn = "Weekly Guardian",
        descriptionId = "Capai Weekly Streak 2 minggu berturut-turut.",
        descriptionEn = "Reach a 2-week consecutive Weekly Streak.",
        metricType = "WEEKLY_STREAK",
        targetValue = 2,
        rewardXp = 100,
        rewardItemId = null,
      ),
      PetAchievementDefinition(
        id = "ach_level_10",
        titleId = "Komandan Level 10",
        titleEn = "Level 10 Commander",
        descriptionId = "Naikkan level DRX Streak Pet hingga Level 10.",
        descriptionEn = "Level up your DRX Streak Pet to Level 10.",
        metricType = "LEVEL",
        targetValue = 10,
        rewardXp = 150,
        rewardItemId = "hat_cyber_crown",
      ),
      PetAchievementDefinition(
        id = "ach_wardrobe_collector",
        titleId = "Kolektor Wardrobe",
        titleEn = "Wardrobe Collector",
        descriptionId = "Buka minimal 12 item kosmetik Streak Pet.",
        descriptionEn = "Unlock at least 12 Streak Pet cosmetic items.",
        metricType = "WARDROBE_COUNT",
        targetValue = 12,
        rewardXp = 110,
        rewardItemId = "aura_nova_mythic",
      ),
      PetAchievementDefinition(
        id = "ach_10_hours",
        titleId = "Veteran 10 Jam",
        titleEn = "10-Hour Veteran",
        descriptionId = "Kumpulkan total 10 jam (600 menit) waktu bermain via DRXGameBooster.",
        descriptionEn = "Accumulate 10 hours (600 min) total playtime via DRXGameBooster.",
        metricType = "TOTAL_MINUTES",
        targetValue = 600,
        rewardXp = 220,
        rewardItemId = "outfit_drx_apex_exclusive",
      ),
      PetAchievementDefinition(
        id = "ach_30_day_streak",
        titleId = "Legenda 30 Hari",
        titleEn = "30-Day Streak Legend",
        descriptionId = "Pertahankan Daily Streak selama 30 hari penuh.",
        descriptionEn = "Maintain a 30-day Daily Streak.",
        metricType = "DAILY_STREAK",
        targetValue = 30,
        rewardXp = 350,
        rewardItemId = "aura_solar_eclipse",
      ),
      PetAchievementDefinition(
        id = "ach_fashion_master",
        titleId = "Kurator 50 Kostum",
        titleEn = "50-Item Fashion Master",
        descriptionId = "Koleksi 50 item kosmetik di Pet Wardrobe.",
        descriptionEn = "Collect 50 cosmetic items in Pet Wardrobe.",
        metricType = "WARDROBE_COUNT",
        targetValue = 50,
        rewardXp = 280,
        rewardItemId = "acc_seraph_wings",
      ),
      PetAchievementDefinition(
        id = "ach_level_50",
        titleId = "Maximum Companion Lv.50",
        titleEn = "Maximum Companion Lv.50",
        descriptionId = "Capai level maksimal (Lv.50) untuk membuka fitur ganti nama karakter.",
        descriptionEn = "Reach max Level 50 to unlock custom character renaming.",
        metricType = "LEVEL",
        targetValue = MAX_LEVEL,
        rewardXp = 500,
        rewardItemId = "vfx_mythic_prismatic",
      ),
    )

  fun findItem(itemId: String?): StreakPetWardrobeItem? =
    itemId?.let { id -> wardrobeItems.find { it.id == id } }

  fun starterUnlockedIds(): Set<String> =
    wardrobeItems.filter { it.unlockConditionType == UnlockConditionType.STARTER }.map { it.id }.toSet()

  fun xpRequiredForNextLevel(level: Int): Int =
    (50 + (level.coerceIn(1, MAX_LEVEL) - 1) * 35).coerceAtLeast(50)

  fun computeLevelProgress(totalXp: Int): Triple<Int, Int, Int> {
    var remaining = totalXp.coerceAtLeast(0)
    var level = 1
    while (level < MAX_LEVEL) {
      val needed = xpRequiredForNextLevel(level)
      if (remaining < needed) {
        return Triple(level, remaining, needed)
      }
      remaining -= needed
      level += 1
    }
    val maxCapNeed = xpRequiredForNextLevel(MAX_LEVEL)
    return Triple(MAX_LEVEL, maxCapNeed, maxCapNeed)
  }
}
