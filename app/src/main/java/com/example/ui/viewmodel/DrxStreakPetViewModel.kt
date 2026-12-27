package com.example.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.DrxDatabase
import com.example.data.db.DrxRepository
import com.example.data.db.StreakPetAchievementEntity
import com.example.data.db.StreakPetMissionEntity
import com.example.data.db.StreakPetProfileEntity
import com.example.data.db.StreakPetSessionLedgerEntity
import com.example.data.model.CharacterEquippedLoadout
import com.example.data.model.LanguageMode
import com.example.data.model.PetAnimationState
import com.example.data.model.PetLivingBehaviorState
import com.example.data.model.PetSectionTab
import com.example.data.model.StreakPetCatalog
import com.example.data.model.StreakPetCharacterId
import com.example.data.model.StreakPetStateSnapshot
import com.example.data.model.WardrobeCategory
import com.example.data.model.WardrobePreviewTheme
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.system.StreakPetBackupCodec
import com.example.system.StreakPetEngine
import com.example.system.StreakPetLifecycleCoordinator
import com.example.system.StreakPetOverlayState
import com.example.system.StreakPetPlaySessionTracker
import com.example.system.SystemTweaksManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StreakPetUiState(
  val isLoading: Boolean = true,
  val snapshot: StreakPetStateSnapshot = StreakPetStateSnapshot(),
  val missions: List<StreakPetMissionEntity> = emptyList(),
  val achievements: List<StreakPetAchievementEntity> = emptyList(),
  val recentSessions: List<StreakPetSessionLedgerEntity> = emptyList(),
  val selectedSection: PetSectionTab = PetSectionTab.OVERVIEW,
  val selectedWardrobeCategory: WardrobeCategory = WardrobeCategory.OUTFIT,
  val collectionFilterCategory: WardrobeCategory? = null,
  val draftLoadout: CharacterEquippedLoadout? = null,
  val previewAnimation: PetAnimationState = PetAnimationState.IDLE,
  val speechBubble: String = "Ayo mulai bermain!",
  val statusBanner: String? = null,
  val isStatusError: Boolean = false,
  val userPrefs: DrxUserPrefs = DrxUserPrefs(),
  val hasOverlayPermission: Boolean = false,
  val hasUsageStatsPermission: Boolean = false,
  val hasNotificationPermission: Boolean = true,
  val overlayState: StreakPetOverlayState = StreakPetOverlayState(),
)

class DrxStreakPetViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext = application.applicationContext
  private val database = DrxDatabase.getInstance(appContext)
  private val repository = DrxRepository(database)
  private val prefs = DrxPreferences(appContext)
  val tweaksManager = SystemTweaksManager(appContext)

  private val _uiState = MutableStateFlow(StreakPetUiState())
  val uiState: StateFlow<StreakPetUiState> = _uiState.asStateFlow()

  private var lastBubbleSpeechAtMs = 0L
  private var latestProfileEntity: StreakPetProfileEntity? = null
  private val openedAtMs = System.currentTimeMillis()
  private var wakeUpUntilMs = 0L
  private var celebratingUntilMs = 0L
  private var lastHandledRewardSessionId: String? = null
  private val behaviorTick = MutableStateFlow(0L)

  init {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching { StreakPetEngine.ensureSeeded(repository) }
      refreshPermissions()
    }
    viewModelScope.launch {
      delay(3_600L)
      behaviorTick.value = System.currentTimeMillis()
    }
    observeData()
  }

  private fun observeData() {
    viewModelScope.launch {
      val baseFlow =
        combine(
          repository.streakPetProfile,
          repository.streakPetWardrobe,
          repository.streakPetLoadouts,
          repository.streakPetMissions,
          repository.streakPetAchievements,
        ) { profile, wardrobe, loadouts, missions, achievements ->
          PetDbSlice(profile, wardrobe, loadouts, missions, achievements)
        }

      val runtimeFlow =
        combine(
          repository.streakPetSessionLedger,
          prefs.prefsFlow,
          StreakPetLifecycleCoordinator.state,
          StreakPetPlaySessionTracker.latestRewardEvent,
          behaviorTick,
        ) { ledger, userPrefs, overlay, rewardEvent, _ ->
          PetRuntimeSlice(ledger, userPrefs, overlay, rewardEvent)
        }

      combine(baseFlow, runtimeFlow) { dbSlice, runtime ->
        val now = System.currentTimeMillis()
        val reward = runtime.rewardEvent
        if (reward != null && reward.applied && reward.sessionId != lastHandledRewardSessionId) {
          lastHandledRewardSessionId = reward.sessionId
          celebratingUntilMs = now + 6_000L
          if (dbSlice.profile?.lastBehaviorState == PetLivingBehaviorState.WAKE_UP.id) {
            wakeUpUntilMs = now + 4_500L
          }
        }
        val currentUi = _uiState.value
        val snap =
          StreakPetEngine.buildStateSnapshot(
            profile = dbSlice.profile,
            wardrobe = dbSlice.wardrobe,
            loadouts = dbSlice.loadouts,
            nowMs = now,
            appJustOpened = (now - openedAtMs) < 3_500L,
            isInWardrobe = currentUi.selectedSection == PetSectionTab.WARDROBE,
            wakeUpUntilMs = wakeUpUntilMs,
            lastReward = reward,
            celebratingUntilMs = celebratingUntilMs,
            dailyMinMinutes = runtime.userPrefs.streakPetDailyMinMinutes,
          )
        val isIndo = runtime.userPrefs.language == LanguageMode.INDONESIAN
        val bubble =
          StreakPetEngine.resolveSpeechBubble(
            reward = reward,
            profile = dbSlice.profile,
            isIndo = isIndo,
            behaviorState = snap.behaviorState,
          )
        Triple(snap to dbSlice, runtime, bubble)
      }.collect { (snapAndSlice, runtime, bubble) ->
        val (snap, dbSlice) = snapAndSlice
        latestProfileEntity = dbSlice.profile
        val hasOverlay = runCatching { tweaksManager.canDrawOverlays() }.getOrDefault(false)
        val hasUsage = runCatching { tweaksManager.hasUsageStatsPermission() }.getOrDefault(false)
        val hasNotif =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
              PackageManager.PERMISSION_GRANTED
          } else {
            true
          }
        _uiState.update { prev ->
          val resolvedAnim =
            if (prev.selectedSection == PetSectionTab.WARDROBE) {
              PetLivingBehaviorState.COSTUME_PREVIEW.toAnimationState()
            } else {
              snap.behaviorState.toAnimationState()
            }
          prev.copy(
            isLoading = false,
            snapshot = snap,
            missions = dbSlice.missions,
            achievements = dbSlice.achievements,
            recentSessions = runtime.ledger,
            userPrefs = runtime.userPrefs,
            previewAnimation = resolvedAnim,
            speechBubble = if (prev.statusBanner != null) prev.speechBubble else bubble,
            hasOverlayPermission = hasOverlay,
            hasUsageStatsPermission = hasUsage,
            hasNotificationPermission = hasNotif,
            overlayState = runtime.overlay,
          )
        }
      }
    }
  }

  fun refreshPermissions() {
    val hasOverlay = runCatching { tweaksManager.canDrawOverlays() }.getOrDefault(false)
    val hasUsage = runCatching { tweaksManager.hasUsageStatsPermission() }.getOrDefault(false)
    val hasNotif =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    _uiState.update {
      it.copy(
        hasOverlayPermission = hasOverlay,
        hasUsageStatsPermission = hasUsage,
        hasNotificationPermission = hasNotif,
      )
    }
    StreakPetLifecycleCoordinator.updatePreferences(
      context = appContext,
      petEnabled = _uiState.value.userPrefs.streakPetEnabled,
      hasOverlayPermission = hasOverlay,
    )
  }

  fun selectSection(section: PetSectionTab) {
    _uiState.update { prev ->
      val nextDraft = if (section == PetSectionTab.WARDROBE) prev.draftLoadout else null
      prev.copy(selectedSection = section, statusBanner = null, draftLoadout = nextDraft)
    }
    behaviorTick.value = System.currentTimeMillis()
  }

  fun selectWardrobeCategory(category: WardrobeCategory) {
    _uiState.update { it.copy(selectedWardrobeCategory = category) }
  }

  fun selectCollectionFilter(category: WardrobeCategory?) {
    _uiState.update { it.copy(collectionFilterCategory = category) }
  }

  fun triggerPetInteraction(isDoubleTap: Boolean = false) {
    val now = System.currentTimeMillis()
    val state = _uiState.value
    val isIndo = state.userPrefs.language == LanguageMode.INDONESIAN
    val charName = state.snapshot.resolvedCharacterName()

    // Anti-bypass / faithful living rule: tapping does NOT wake a sleeping pet
    if (state.snapshot.behaviorState == PetLivingBehaviorState.SLEEPING) {
      _uiState.update {
        it.copy(
          previewAnimation = PetAnimationState.SLEEP,
          speechBubble =
            StreakPetEngine.resolveSpeechBubble(
              profile = latestProfileEntity,
              isIndo = isIndo,
              behaviorState = PetLivingBehaviorState.SLEEPING,
            ),
        )
      }
      return
    }

    val anim = if (isDoubleTap) PetAnimationState.SPECIAL else PetAnimationState.HAPPY
    val bubble =
      if (now - lastBubbleSpeechAtMs < 1_500L && !isDoubleTap) {
        state.speechBubble
      } else {
        lastBubbleSpeechAtMs = now
        if (isDoubleTap) {
          if (isIndo) "$charName menyapa dengan pose spesial!" else "$charName strikes a special pose!"
        } else {
          StreakPetEngine.resolveSpeechBubble(
            profile = latestProfileEntity,
            isIndo = isIndo,
            behaviorState = PetLivingBehaviorState.HAPPY,
          )
        }
      }
    _uiState.update {
      it.copy(
        previewAnimation = anim,
        speechBubble = bubble,
      )
    }
    viewModelScope.launch {
      delay(2_600L)
      behaviorTick.value = System.currentTimeMillis()
    }
  }

  fun selectCharacter(characterId: StreakPetCharacterId) {
    viewModelScope.launch(Dispatchers.IO) {
      val current = repository.getStreakPetProfileSnapshot() ?: StreakPetEngine.ensureSeeded(repository)
      repository.upsertStreakPetProfile(current.copy(activeCharacterId = characterId.id))
      if (repository.getStreakPetLoadout(characterId.id) == null) {
        repository.upsertStreakPetLoadout(
          StreakPetEngine.toEntity(CharacterEquippedLoadout(characterId = characterId))
        )
      }
      val isIndo = _uiState.value.userPrefs.language == LanguageMode.INDONESIAN
      val resolvedName = _uiState.value.snapshot.resolvedCharacterName(characterId)
      _uiState.update {
        it.copy(
          draftLoadout = null,
          previewAnimation = PetAnimationState.HAPPY,
          speechBubble =
            if (isIndo) "Halo! Saya $resolvedName. Ayo mulai bermain!"
            else "Hi! I'm $resolvedName. Let's play!",
          statusBanner =
            if (isIndo) "$resolvedName dipilih sebagai pendamping aktif."
            else "$resolvedName selected as active companion.",
          isStatusError = false,
        )
      }
    }
  }

  fun stageWardrobeItem(itemId: String) {
    val item = StreakPetCatalog.findItem(itemId) ?: return
    val state = _uiState.value
    val isIndo = state.userPrefs.language == LanguageMode.INDONESIAN
    if (!state.snapshot.unlockedItemIds.contains(itemId)) {
      val req = if (isIndo) item.unlockRequirementId else item.unlockRequirementEn
      _uiState.update {
        it.copy(
          statusBanner =
            if (isIndo) "Item masih terkunci: $req"
            else "Item locked: $req",
          isStatusError = true,
        )
      }
      return
    }
    val base = state.draftLoadout?.takeIf { it.characterId == state.snapshot.activeCharacter } ?: state.snapshot.activeLoadout
    val alreadyStaged = base.itemForCategory(item.category) == item.id
    val updatedDraft =
      if (alreadyStaged) base.withItem(item.category, null)
      else base.withItem(item.category, item.id)
    _uiState.update {
      it.copy(
        draftLoadout = if (updatedDraft == state.snapshot.activeLoadout) null else updatedDraft,
        statusBanner = null,
        isStatusError = false,
      )
    }
  }

  fun stageUnequipCategory(category: WardrobeCategory) {
    val state = _uiState.value
    val base = state.draftLoadout?.takeIf { it.characterId == state.snapshot.activeCharacter } ?: state.snapshot.activeLoadout
    val updatedDraft = base.withItem(category, null)
    _uiState.update {
      it.copy(
        draftLoadout = if (updatedDraft == state.snapshot.activeLoadout) null else updatedDraft,
        statusBanner = null,
      )
    }
  }

  fun discardDraftLoadout() {
    _uiState.update { it.copy(draftLoadout = null, statusBanner = null) }
  }

  fun applyDraftLoadout() {
    val state = _uiState.value
    val draft = state.draftLoadout ?: return
    val isIndo = state.userPrefs.language == LanguageMode.INDONESIAN
    val lockedAttempt =
      draft.equippedIds().firstOrNull { !state.snapshot.unlockedItemIds.contains(it) }
    if (lockedAttempt != null) {
      _uiState.update {
        it.copy(
          statusBanner = if (isIndo) "Ada item terkunci di setelan." else "Cannot apply locked items.",
          isStatusError = true,
        )
      }
      return
    }
    viewModelScope.launch(Dispatchers.IO) {
      repository.upsertStreakPetLoadout(StreakPetEngine.toEntity(draft))
      val name = state.snapshot.resolvedCharacterName(draft.characterId)
      _uiState.update {
        it.copy(
          draftLoadout = null,
          statusBanner =
            if (isIndo) "Setelan $name berhasil diterapkan!"
            else "$name's outfit applied!",
          isStatusError = false,
        )
      }
    }
  }

  fun resetActiveOutfitToDefault() {
    val state = _uiState.value
    val charId = state.snapshot.activeCharacter
    val isIndo = state.userPrefs.language == LanguageMode.INDONESIAN
    viewModelScope.launch(Dispatchers.IO) {
      val defaultLoadout = CharacterEquippedLoadout(characterId = charId)
      repository.upsertStreakPetLoadout(StreakPetEngine.toEntity(defaultLoadout))
      _uiState.update {
        it.copy(
          draftLoadout = null,
          statusBanner =
            if (isIndo) "Outfit ${state.snapshot.resolvedCharacterName(charId)} dikembalikan ke bawaan."
            else "${state.snapshot.resolvedCharacterName(charId)}'s outfit reset to default.",
          isStatusError = false,
        )
      }
    }
  }

  fun equipWardrobeItem(itemId: String) {
    val item = StreakPetCatalog.findItem(itemId) ?: return
    val isIndo = _uiState.value.userPrefs.language == LanguageMode.INDONESIAN
    if (!_uiState.value.snapshot.unlockedItemIds.contains(itemId)) {
      val req = if (isIndo) item.unlockRequirementId else item.unlockRequirementEn
      _uiState.update {
        it.copy(
          statusBanner =
            if (isIndo) "Item masih terkunci: $req"
            else "Item locked: $req",
          isStatusError = true,
        )
      }
      return
    }
    viewModelScope.launch(Dispatchers.IO) {
      val charId = _uiState.value.snapshot.activeCharacter
      val existingEntity = repository.getStreakPetLoadout(charId.id)
      val currentLoadout = existingEntity?.let(StreakPetEngine::toLoadout) ?: CharacterEquippedLoadout(charId)
      val updatedLoadout = currentLoadout.withItem(item.category, item.id)
      repository.upsertStreakPetLoadout(StreakPetEngine.toEntity(updatedLoadout))
      val charName = _uiState.value.snapshot.resolvedCharacterName(charId)
      _uiState.update {
        it.copy(
          draftLoadout = null,
          previewAnimation = PetAnimationState.HAPPY,
          statusBanner =
            if (isIndo) "${item.nameId} dipasang pada $charName."
            else "${item.nameEn} equipped on $charName.",
          isStatusError = false,
        )
      }
    }
  }

  fun unequipWardrobeCategory(category: WardrobeCategory) {
    viewModelScope.launch(Dispatchers.IO) {
      val charId = _uiState.value.snapshot.activeCharacter
      val existingEntity = repository.getStreakPetLoadout(charId.id)
      val currentLoadout = existingEntity?.let(StreakPetEngine::toLoadout) ?: CharacterEquippedLoadout(charId)
      val updatedLoadout = currentLoadout.withItem(category, null)
      repository.upsertStreakPetLoadout(StreakPetEngine.toEntity(updatedLoadout))
      val isIndo = _uiState.value.userPrefs.language == LanguageMode.INDONESIAN
      _uiState.update {
        it.copy(
          draftLoadout = null,
          statusBanner =
            if (isIndo) "Slot ${category.labelId} dilepas."
            else "${category.labelEn} unequipped.",
          isStatusError = false,
        )
      }
    }
  }

  fun renameCharacter(characterId: StreakPetCharacterId, newName: String) {
    val isIndo = _uiState.value.userPrefs.language == LanguageMode.INDONESIAN
    viewModelScope.launch(Dispatchers.IO) {
      val ok = StreakPetEngine.renameCharacter(repository, characterId, newName)
      _uiState.update {
        if (ok) {
          val shown = newName.trim().ifBlank { characterId.displayName }
          it.copy(
            statusBanner =
              if (isIndo) "Nama karakter diperbarui menjadi $shown."
              else "Character renamed to $shown.",
            isStatusError = false,
          )
        } else {
          it.copy(
            statusBanner =
              if (isIndo) "Ganti nama karakter hanya terbuka setelah mencapai Level 50."
              else "Character renaming unlocks at Level 50.",
            isStatusError = true,
          )
        }
      }
    }
  }

  fun setPetFloatingEnabled(enabled: Boolean) {
    viewModelScope.launch {
      prefs.setStreakPetEnabled(enabled)
      val hasOverlay = runCatching { tweaksManager.canDrawOverlays() }.getOrDefault(false)
      StreakPetLifecycleCoordinator.updatePreferences(
        context = appContext,
        petEnabled = enabled,
        hasOverlayPermission = hasOverlay,
      )
      if (enabled && hasOverlay) {
        StreakPetLifecycleCoordinator.onHostAppResumed(
          context = appContext,
          petEnabled = true,
          hasOverlayPermission = true,
        )
      }
    }
  }

  fun setPetSizeScale(scale: Float) {
    viewModelScope.launch { prefs.setStreakPetSizeScale(scale) }
  }

  fun setPetAlpha(alpha: Float) {
    viewModelScope.launch { prefs.setStreakPetAlpha(alpha) }
  }

  fun setWardrobeBgTheme(theme: WardrobePreviewTheme) {
    viewModelScope.launch { prefs.setStreakPetWardrobeBgId(theme.id) }
  }

  fun setDailyStreakMinMinutes(minutes: Int) {
    viewModelScope.launch { prefs.setStreakPetDailyMinMinutes(minutes) }
  }

  fun setPetAnimationsEnabled(enabled: Boolean) {
    viewModelScope.launch { prefs.setStreakPetAnimationsEnabled(enabled) }
  }

  fun setPetAutoHideInGames(enabled: Boolean) {
    viewModelScope.launch { prefs.setStreakPetAutoHideInGames(enabled) }
  }

  fun setPetSpeechBubblesEnabled(enabled: Boolean) {
    viewModelScope.launch { prefs.setStreakPetSpeechBubblesEnabled(enabled) }
  }

  fun resetPetOverlayPosition() {
    viewModelScope.launch {
      prefs.resetStreakPetPosition()
      val isIndo = _uiState.value.userPrefs.language == LanguageMode.INDONESIAN
      _uiState.update {
        it.copy(
          statusBanner =
            if (isIndo) "Posisi Streak Pet direset ke sudut aman bawaan."
            else "Streak Pet position reset to default safe corner.",
          isStatusError = false,
        )
      }
    }
  }

  fun exportBackupToUri(uri: Uri) {
    val isIndo = _uiState.value.userPrefs.language == LanguageMode.INDONESIAN
    viewModelScope.launch(Dispatchers.IO) {
      val result =
        runCatching {
          val json = StreakPetBackupCodec.exportJson(repository)
          appContext.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(json.toByteArray(Charsets.UTF_8))
          } ?: error("Output stream unavailable")
        }
      _uiState.update {
        if (result.isSuccess) {
          it.copy(
            statusBanner =
              if (isIndo) "Backup data DRX Streak Pet berhasil diekspor!"
              else "DRX Streak Pet backup exported successfully!",
            isStatusError = false,
          )
        } else {
          it.copy(
            statusBanner =
              if (isIndo) "Gagal mengekspor backup data pet."
              else "Failed to export pet backup.",
            isStatusError = true,
          )
        }
      }
    }
  }

  fun importBackupFromUri(uri: Uri) {
    val isIndo = _uiState.value.userPrefs.language == LanguageMode.INDONESIAN
    viewModelScope.launch(Dispatchers.IO) {
      val result =
        runCatching {
          val raw =
            appContext.contentResolver.openInputStream(uri)?.use { input ->
              input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Input stream unavailable")
          StreakPetBackupCodec.importJson(repository, raw).getOrThrow()
        }
      _uiState.update {
        if (result.isSuccess) {
          val count = result.getOrDefault(0)
          it.copy(
            draftLoadout = null,
            statusBanner =
              if (isIndo) "Data Streak Pet berhasil dipulihkan ($count item wardrobe)."
              else "Streak Pet backup restored ($count wardrobe items).",
            isStatusError = false,
          )
        } else {
          it.copy(
            statusBanner =
              if (isIndo) "File backup tidak valid atau gagal dipulihkan."
              else "Invalid backup file or restore failed.",
            isStatusError = true,
          )
        }
      }
    }
  }

  fun attachCustomCharacterPortrait(characterId: StreakPetCharacterId, uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      val destDir = File(appContext.filesDir, "streak_pet_portraits").apply { mkdirs() }
      val destFile = File(destDir, "${characterId.id}_${System.currentTimeMillis()}.png")
      val copied =
        runCatching {
          appContext.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output -> input.copyTo(output) }
          }
          destFile.exists() && destFile.length() > 0L
        }.getOrDefault(false)

      val isIndo = _uiState.value.userPrefs.language == LanguageMode.INDONESIAN
      if (!copied) {
        _uiState.update {
          it.copy(
            statusBanner = if (isIndo) "Gagal memuat gambar karakter." else "Failed to load character image.",
            isStatusError = true,
          )
        }
        return@launch
      }

      val profile = repository.getStreakPetProfileSnapshot() ?: StreakPetEngine.ensureSeeded(repository)
      val map = StreakPetEngine.parsePortraitPaths(profile.customPortraitUrisJson).toMutableMap()
      map[characterId]?.let { oldPath ->
        runCatching { File(oldPath).delete() }
      }
      map[characterId] = destFile.absolutePath
      repository.upsertStreakPetProfile(
        profile.copy(customPortraitUrisJson = StreakPetEngine.serializePortraitPaths(map))
      )
      val charName = _uiState.value.snapshot.resolvedCharacterName(characterId)
      _uiState.update {
        it.copy(
          statusBanner =
            if (isIndo) "Gambar referensi $charName disimpan!"
            else "$charName reference image saved!",
          isStatusError = false,
        )
      }
    }
  }

  fun clearCustomCharacterPortrait(characterId: StreakPetCharacterId) {
    viewModelScope.launch(Dispatchers.IO) {
      val profile = repository.getStreakPetProfileSnapshot() ?: return@launch
      val map = StreakPetEngine.parsePortraitPaths(profile.customPortraitUrisJson).toMutableMap()
      map.remove(characterId)?.let { oldPath -> runCatching { File(oldPath).delete() } }
      repository.upsertStreakPetProfile(
        profile.copy(customPortraitUrisJson = StreakPetEngine.serializePortraitPaths(map))
      )
    }
  }

  fun dismissBanner() {
    _uiState.update { it.copy(statusBanner = null) }
  }

  private data class PetDbSlice(
    val profile: StreakPetProfileEntity?,
    val wardrobe: List<com.example.data.db.StreakPetWardrobeEntity>,
    val loadouts: List<com.example.data.db.StreakPetLoadoutEntity>,
    val missions: List<StreakPetMissionEntity>,
    val achievements: List<StreakPetAchievementEntity>,
  )

  private data class PetRuntimeSlice(
    val ledger: List<StreakPetSessionLedgerEntity>,
    val userPrefs: DrxUserPrefs,
    val overlay: StreakPetOverlayState,
    val rewardEvent: com.example.system.StreakPetRewardResult?,
  )
}
