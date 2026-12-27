package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CharacterEquippedLoadout
import com.example.data.model.CompanionRank
import com.example.data.model.LanguageMode
import com.example.data.model.PetAnimationState
import com.example.data.model.PetLivingBehaviorState
import com.example.data.model.PetSectionTab
import com.example.data.model.StreakPetCatalog
import com.example.data.model.StreakPetCharacterId
import com.example.data.model.StreakPetWardrobeItem
import com.example.data.model.WardrobeCategory
import com.example.data.model.WardrobePreviewTheme
import com.example.system.StreakPetOverlayVisibilityState
import com.example.system.TimeAndSizeFormatters
import com.example.ui.components.StreakPetCharacterArtwork
import com.example.ui.theme.DrxCustomProgressBar
import com.example.ui.theme.DrxCustomSlider
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxStreakPetViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StreakPetScreen(
  viewModel: DrxStreakPetViewModel,
  onNavigateGames: () -> Unit = {},
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val drxColors = LocalDrxColors.current
  val isIndo = uiState.userPrefs.language == LanguageMode.INDONESIAN
  val snap = uiState.snapshot
  val activeChar = snap.activeCharacter
  val activeLoadout = snap.activeLoadout
  val activeCharName = snap.resolvedCharacterName(activeChar)
  val animationsAllowed = uiState.userPrefs.streakPetAnimationsEnabled && uiState.userPrefs.animationsEnabled

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val obs =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
          viewModel.refreshPermissions()
        }
      }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
  }

  var pendingPortraitChar by remember { mutableStateOf<StreakPetCharacterId?>(null) }
  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      val target = pendingPortraitChar
      pendingPortraitChar = null
      if (uri != null && target != null) {
        viewModel.attachCustomCharacterPortrait(target, uri)
      }
    }

  val notifPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.refreshPermissions()
    }

  val exportBackupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) {
        viewModel.exportBackupToUri(uri)
      }
    }

  val importBackupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.importBackupFromUri(uri)
      }
    }

  var renameTargetChar by remember { mutableStateOf<StreakPetCharacterId?>(null) }
  var renameDraftText by remember { mutableStateOf("") }

  renameTargetChar?.let { targetChar ->
    AlertDialog(
      onDismissRequest = { renameTargetChar = null },
      title = {
        Text(
          text = if (isIndo) "Ganti Nama ${targetChar.displayName}" else "Rename ${targetChar.displayName}",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text =
              if (isIndo) "Masukkan nama kustom (maks. 18 karakter). Kosongkan untuk kembali ke nama asli."
              else "Enter a custom name (max 18 chars). Leave blank to restore default.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = renameDraftText,
            onValueChange = { renameDraftText = it.take(18) },
            singleLine = true,
            label = { Text(if (isIndo) "Nama Companion" else "Companion Name") },
            modifier = Modifier.fillMaxWidth().testTag("streak_pet_rename_input"),
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.renameCharacter(targetChar, renameDraftText)
            renameTargetChar = null
          },
          modifier = Modifier.testTag("streak_pet_rename_confirm"),
        ) {
          Text(if (isIndo) "Simpan" else "Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { renameTargetChar = null }) {
          Text(if (isIndo) "Batal" else "Cancel")
        }
      },
    )
  }

  if (uiState.selectedSection == PetSectionTab.WARDROBE) {
    val bgTheme = WardrobePreviewTheme.fromId(uiState.userPrefs.streakPetWardrobeBgId)
    val previewLoadout = uiState.draftLoadout?.takeIf { it.characterId == activeChar } ?: activeLoadout
    val hasDraftChanges = uiState.draftLoadout != null
    val categoryItems =
      remember(uiState.selectedWardrobeCategory) {
        StreakPetCatalog.wardrobeItems.filter { it.category == uiState.selectedWardrobeCategory }
      }

    Column(
      modifier = Modifier.fillMaxSize().background(Color.Transparent).padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      DrxScreenHeader(
        title = "DRX Pet Wardrobe",
        subtitle =
          if (isIndo) "$activeCharName • ${snap.unlockedItemIds.size}/${StreakPetCatalog.wardrobeItems.size} Item Terbuka"
          else "$activeCharName • ${snap.unlockedItemIds.size}/${StreakPetCatalog.wardrobeItems.size} Items Unlocked",
        onBack = onBack,
      )

      uiState.statusBanner?.let { msg ->
        DrxNotificationBanner(
          title = if (uiState.isStatusError) (if (isIndo) "Pemberitahuan" else "Notice") else "Pet Wardrobe",
          body = msg,
          accentColor = if (uiState.isStatusError) drxColors.warningAmber else drxColors.optimalGreen,
          icon = if (uiState.isStatusError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
          onDismiss = { viewModel.dismissBanner() },
        )
      }

      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().testTag("streak_pet_section_tabs"),
      ) {
        items(PetSectionTab.entries) { section ->
          DrxFilterPill(
            label = if (isIndo) section.labelId else section.labelEn,
            selected = uiState.selectedSection == section,
            onClick = { viewModel.selectSection(section) },
            modifier = Modifier.testTag("streak_pet_tab_${section.id}"),
          )
        }
      }

      // Center Showcase Studio + Preview Background Theme Selector + Apply / Reset Controls
      DrxGlassCard(
        accentColor = Color(bgTheme.accentHex),
        highlighted = true,
        cornerRadius = 22.dp,
        modifier = Modifier.testTag("streak_pet_section_wardrobe"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(126.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                  Brush.verticalGradient(
                    colors = listOf(Color(bgTheme.topColorHex), Color(bgTheme.bottomColorHex)),
                  )
                )
                .border(1.5.dp, Color(bgTheme.accentHex).copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
          ) {
            StreakPetCharacterArtwork(
              character = activeChar,
              loadout = previewLoadout,
              mood = snap.mood,
              animationState = PetAnimationState.WALK,
              behaviorState = PetLivingBehaviorState.COSTUME_PREVIEW,
              animationsEnabled = animationsAllowed,
              customPortraitPath = snap.customPortraitPaths[activeChar],
              size = 114.dp,
              modifier = Modifier.testTag("wardrobe_live_preview"),
            )
          }

          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = activeCharName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              DrxStatusPill(
                text =
                  if (hasDraftChanges) (if (isIndo) "PRATINJAU" else "PREVIEW")
                  else "${previewLoadout.equippedCount()}/10",
                color = if (hasDraftChanges) drxColors.warningAmber else drxColors.optimalGreen,
              )
            }

            // Selectable Wardrobe Preview Backgrounds
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth().testTag("wardrobe_bg_picker"),
            ) {
              items(WardrobePreviewTheme.entries, key = { it.id }) { theme ->
                val selectedBg = theme == bgTheme
                Box(
                  modifier =
                    Modifier
                      .size(26.dp)
                      .clip(CircleShape)
                      .background(Brush.linearGradient(listOf(Color(theme.topColorHex), Color(theme.accentHex))))
                      .border(
                        width = if (selectedBg) 2.dp else 1.dp,
                        color = if (selectedBg) Color.White else drxColors.glassBorderBright,
                        shape = CircleShape,
                      )
                      .clickable { viewModel.setWardrobeBgTheme(theme) }
                      .semantics { contentDescription = theme.labelEn }
                      .testTag("wardrobe_bg_${theme.id}"),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              DrxPrimaryButton(
                label = if (isIndo) "Terapkan" else "Apply",
                icon = Icons.Default.CheckCircle,
                enabled = hasDraftChanges,
                onClick = { viewModel.applyDraftLoadout() },
                modifier = Modifier.weight(1f).height(42.dp).testTag("wardrobe_apply_btn"),
              )
              DrxSecondaryButton(
                label = if (hasDraftChanges) (if (isIndo) "Batal" else "Cancel") else (if (isIndo) "Reset" else "Reset"),
                icon = Icons.Default.Refresh,
                onClick = {
                  if (hasDraftChanges) viewModel.discardDraftLoadout()
                  else viewModel.resetActiveOutfitToDefault()
                },
                modifier = Modifier.weight(1f).height(42.dp).testTag("wardrobe_reset_btn"),
              )
            }
          }
        }
      }

      // 2-Column Scrollable Grid of Items for Selected Category
      LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxWidth().weight(1f).testTag("wardrobe_item_grid"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 4.dp),
      ) {
        gridItems(categoryItems, key = { it.id }) { item ->
          val isUnlocked = snap.unlockedItemIds.contains(item.id)
          val isApplied = activeLoadout.itemForCategory(item.category) == item.id
          val isStaged = previewLoadout.itemForCategory(item.category) == item.id
          WardrobeGridTile(
            item = item,
            character = activeChar,
            previewLoadout = previewLoadout.withItem(item.category, item.id),
            isUnlocked = isUnlocked,
            isApplied = isApplied,
            isStaged = isStaged,
            isIndo = isIndo,
            onClick = { viewModel.stageWardrobeItem(item.id) },
          )
        }
      }

      // Bottom-Pinned 10-Category Selector Strip
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).testTag("wardrobe_category_chips"),
      ) {
        items(WardrobeCategory.entries) { cat ->
          DrxFilterPill(
            label = if (isIndo) cat.labelId else cat.labelEn,
            selected = uiState.selectedWardrobeCategory == cat,
            onClick = { viewModel.selectWardrobeCategory(cat) },
            modifier = Modifier.testTag("wardrobe_cat_${cat.id}"),
          )
        }
      }
    }
    return
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().background(Color.Transparent).testTag("streak_pet_screen_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = "DRX Streak Pet",
        subtitle =
          if (isIndo) "$activeCharName • Lv.${snap.level} (${snap.rank.labelId}) • ${snap.currentDailyStreak} Hari Streak"
          else "$activeCharName • Lv.${snap.level} (${snap.rank.labelEn}) • ${snap.currentDailyStreak}-Day Streak",
        onBack = onBack,
      )
    }

    uiState.statusBanner?.let { msg ->
      item {
        DrxNotificationBanner(
          title = if (uiState.isStatusError) (if (isIndo) "Pemberitahuan" else "Notice") else "DRX Streak Pet",
          body = msg,
          accentColor = if (uiState.isStatusError) drxColors.warningAmber else drxColors.optimalGreen,
          icon = if (uiState.isStatusError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
          onDismiss = { viewModel.dismissBanner() },
        )
      }
    }

    // 9-Section Navigation Strip
    item {
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().testTag("streak_pet_section_tabs"),
      ) {
        items(PetSectionTab.entries) { section ->
          DrxFilterPill(
            label = if (isIndo) section.labelId else section.labelEn,
            selected = uiState.selectedSection == section,
            onClick = { viewModel.selectSection(section) },
            modifier = Modifier.testTag("streak_pet_tab_${section.id}"),
          )
        }
      }
    }

    when (uiState.selectedSection) {
      PetSectionTab.OVERVIEW -> {
        item {
          DrxGlassCard(
            accentColor = activeChar.primaryColor,
            highlighted = true,
            cornerRadius = 24.dp,
            modifier = Modifier.testTag("streak_pet_section_overview"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = activeCharName,
                  style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                  text =
                    if (isIndo) "${activeChar.titleId} • ${snap.rank.labelId}"
                    else "${activeChar.titleEn} • ${snap.rank.labelEn}",
                  style = MaterialTheme.typography.bodySmall,
                  color = drxColors.neonCyan,
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DrxStatusPill(
                  text = if (snap.level >= StreakPetCatalog.MAX_LEVEL) "MAX Lv.50" else "Lv.${snap.level}",
                  color = drxColors.electricBlue,
                )
                DrxStatusPill(
                  text = if (isIndo) snap.statusIndicator.labelId else snap.statusIndicator.labelEn,
                  color = snap.statusIndicator.color,
                  modifier = Modifier.testTag("streak_pet_status_indicator"),
                )
              }
            }

            Spacer(Modifier.height(10.dp))

            if (uiState.userPrefs.streakPetSpeechBubblesEnabled) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = drxColors.secondaryBg.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, drxColors.neonCyan.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = "“${uiState.speechBubble}”",
                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                  color = drxColors.iceBlue,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
              }
              Spacer(Modifier.height(10.dp))
            }

            // Central Character Showcase (Living behavior is strictly autonomous — no manual animation selector)
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(20.dp))
                  .background(drxColors.secondaryBg.copy(alpha = 0.55f))
                  .border(1.dp, drxColors.glassBorder, RoundedCornerShape(20.dp))
                  .pointerInput(Unit) {
                    detectTapGestures(
                      onTap = { viewModel.triggerPetInteraction(isDoubleTap = false) },
                      onDoubleTap = { viewModel.triggerPetInteraction(isDoubleTap = true) },
                      onLongPress = { viewModel.selectSection(PetSectionTab.WARDROBE) },
                    )
                  }
                  .padding(vertical = 14.dp),
              contentAlignment = Alignment.Center,
            ) {
              StreakPetCharacterArtwork(
                character = activeChar,
                loadout = activeLoadout,
                mood = snap.mood,
                animationState = uiState.previewAnimation,
                behaviorState = snap.behaviorState,
                animationsEnabled = animationsAllowed,
                customPortraitPath = snap.customPortraitPaths[activeChar],
                size = 176.dp,
                modifier = Modifier.testTag("streak_pet_hero_artwork"),
              )
            }

            Spacer(Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text =
                  if (isIndo) "Status Hidup: ${snap.behaviorState.labelId}"
                  else "Living State: ${snap.behaviorState.labelEn}",
                style = DrxTypographyTokens.caption,
                color = snap.statusIndicator.color,
              )
              Text(
                text = if (isIndo) "Tahan lama -> Wardrobe" else "Long press -> Wardrobe",
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            Spacer(Modifier.height(14.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text =
                  if (snap.level >= StreakPetCatalog.MAX_LEVEL) {
                    if (isIndo) "Level Maksimal Tercapai (Lv.50)" else "Max Level Reached (Lv.50)"
                  } else {
                    if (isIndo) "Progres XP Level ${snap.level} -> ${snap.level + 1}" else "Level ${snap.level} -> ${snap.level + 1} XP"
                  },
                style = MaterialTheme.typography.labelLarge,
              )
              Text(
                text =
                  if (snap.level >= StreakPetCatalog.MAX_LEVEL) "${snap.totalXp} XP (MAX)"
                  else "${snap.xpIntoCurrentLevel} / ${snap.xpRequiredForNextLevel} XP",
                style = DrxTypographyTokens.numericReadout,
                color = drxColors.neonCyan,
              )
            }
            Spacer(Modifier.height(6.dp))
            DrxCustomProgressBar(
              progress = snap.xpProgressFraction,
              startColor = drxColors.electricBlue,
              endColor = drxColors.neonCyan,
              height = 10.dp,
              modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(14.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              PetMetricMiniBox(
                label = "Daily Streak",
                value = "${snap.currentDailyStreak}h",
                accent = drxColors.warningAmber,
                modifier = Modifier.weight(1f),
              )
              PetMetricMiniBox(
                label = if (isIndo) "Hari Aktif" else "Days Played",
                value = "${snap.totalDaysPlayed}h",
                accent = drxColors.neonCyan,
                modifier = Modifier.weight(1f),
              )
              PetMetricMiniBox(
                label = if (isIndo) "Total Main" else "Total Playtime",
                value = TimeAndSizeFormatters.formatDurationCompact(snap.totalActivePlaytimeMs, isIndo),
                accent = drxColors.optimalGreen,
                modifier = Modifier.weight(1f),
              )
            }

            Spacer(Modifier.height(12.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              DrxPrimaryButton(
                label = if (isIndo) "Main Lewat Booster" else "Launch Game",
                icon = Icons.Default.SportsEsports,
                onClick = onNavigateGames,
                modifier = Modifier.weight(1f).height(48.dp).testTag("streak_pet_launch_games_btn"),
              )
              DrxSecondaryButton(
                label = if (isIndo) "Buka Wardrobe" else "Wardrobe",
                icon = Icons.Default.AutoAwesome,
                onClick = { viewModel.selectSection(PetSectionTab.WARDROBE) },
                modifier = Modifier.weight(1f).height(48.dp).testTag("streak_pet_open_wardrobe_btn"),
              )
            }
          }
        }

        item {
          DrxGlassCard(cornerRadius = 20.dp) {
            DrxSectionHeader(title = if (isIndo) "Ringkasan Progres Companion" else "Companion Progress Summary")
            Spacer(Modifier.height(8.dp))
            SummaryStatLine(
              label = if (isIndo) "Progres Main Hari Ini" else "Today's Playtime",
              value = "${snap.dailyPlayedMinutesToday} / ${snap.dailyTargetMinutes} mnt (Streak min ${snap.dailyStreakMinMinutes} mnt)",
              valueColor = if (snap.dailyTargetCompletedToday) drxColors.optimalGreen else drxColors.neonCyan,
            )
            DrxHairlineDivider(modifier = Modifier.padding(vertical = 6.dp))
            SummaryStatLine(
              label = if (isIndo) "Koleksi Wardrobe Terbuka" else "Unlocked Wardrobe Items",
              value = "${snap.unlockedItemIds.size} / ${StreakPetCatalog.wardrobeItems.size}",
              valueColor = drxColors.electricBlue,
            )
            DrxHairlineDivider(modifier = Modifier.padding(vertical = 6.dp))
            SummaryStatLine(
              label = if (isIndo) "Rekor Streak & Total Sesi DRX" else "Best Streak & DRX Sessions",
              value =
                if (isIndo) "${snap.longestDailyStreak} hari • ${snap.totalLauncherSessions} sesi"
                else "${snap.longestDailyStreak} days • ${snap.totalLauncherSessions} sessions",
              valueColor = drxColors.warningAmber,
            )
          }
        }
      }

      PetSectionTab.CHARACTERS -> {
        item {
          DrxGlassCard(
            accentColor = drxColors.electricBlue,
            cornerRadius = 22.dp,
            modifier = Modifier.testTag("streak_pet_section_characters"),
          ) {
            DrxSectionHeader(
              title = if (isIndo) "3 Karakter Utama: Derrex, Nanay & DerreXSA" else "3 Companions: Derrex, Nanay & DerreXSA",
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text =
                if (isIndo) {
                  "Ketiganya memiliki identitas, animasi hidup, dan loadout wardrobe terpisah. Fitur Ganti Nama kustom otomatis terbuka saat mencapai Level 50."
                } else {
                  "Each companion keeps its own living animation style and independent wardrobe loadout. Custom character renaming unlocks at Level 50."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        items(StreakPetCharacterId.entries, key = { it.id }) { charId ->
          val isSelected = charId == activeChar
          val charLoadout = snap.loadoutsByCharacter[charId] ?: activeLoadout
          val customPath = snap.customPortraitPaths[charId]
          val resolvedName = snap.resolvedCharacterName(charId)
          DrxGlassCard(
            accentColor = charId.primaryColor,
            highlighted = isSelected,
            cornerRadius = 22.dp,
            modifier = Modifier.testTag("streak_pet_char_card_${charId.id}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              StreakPetCharacterArtwork(
                character = charId,
                loadout = charLoadout,
                animationState = if (isSelected) snap.behaviorState.toAnimationState() else PetAnimationState.IDLE,
                behaviorState = if (isSelected) snap.behaviorState else PetLivingBehaviorState.IDLE,
                animationsEnabled = animationsAllowed,
                customPortraitPath = customPath,
                size = 86.dp,
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = resolvedName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  )
                  if (isSelected) {
                    Spacer(Modifier.width(6.dp))
                    DrxStatusPill(text = if (isIndo) "AKTIF" else "ACTIVE", color = drxColors.optimalGreen)
                  }
                }
                Text(
                  text = if (isIndo) charId.titleId else charId.titleEn,
                  style = MaterialTheme.typography.bodySmall,
                  color = charId.primaryColor,
                )
                Text(
                  text = if (isIndo) charId.specialtyId else charId.specialtyEn,
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text =
                    if (isIndo) "Item dipakai: ${charLoadout.equippedCount()}/10 • ${charId.signatureAnimationLabelId}"
                    else "Equipped: ${charLoadout.equippedCount()}/10 • ${charId.signatureAnimationLabelEn}",
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Spacer(Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (isSelected) {
                DrxSecondaryButton(
                  label = if (isIndo) "Sedang Digunakan" else "Currently Active",
                  onClick = {},
                  enabled = false,
                  modifier = Modifier.weight(1f).height(48.dp),
                )
              } else {
                DrxPrimaryButton(
                  label = if (isIndo) "Pilih Karakter" else "Select Character",
                  icon = Icons.Default.Pets,
                  accentColor = charId.primaryColor,
                  onClick = { viewModel.selectCharacter(charId) },
                  modifier = Modifier.weight(1f).height(48.dp).testTag("select_char_btn_${charId.id}"),
                )
              }
              DrxSecondaryButton(
                label = if (snap.canRenameCharacters) (if (isIndo) "Ubah Nama" else "Rename") else "Lv.50",
                icon = if (snap.canRenameCharacters) Icons.Default.Edit else Icons.Default.Lock,
                onClick = {
                  if (snap.canRenameCharacters) {
                    renameDraftText = resolvedName
                    renameTargetChar = charId
                  } else {
                    viewModel.renameCharacter(charId, resolvedName)
                  }
                },
                modifier = Modifier.height(48.dp).testTag("rename_char_btn_${charId.id}"),
              )
              DrxSecondaryButton(
                label = if (customPath != null) (if (isIndo) "Reset" else "Reset") else (if (isIndo) "Art" else "Art"),
                icon = Icons.Default.PhotoLibrary,
                onClick = {
                  if (customPath != null) {
                    viewModel.clearCustomCharacterPortrait(charId)
                  } else {
                    pendingPortraitChar = charId
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                  }
                },
                modifier = Modifier.height(48.dp),
              )
            }
          }
        }
      }

      PetSectionTab.WARDROBE -> Unit

      PetSectionTab.XP_LEVEL -> {
        item {
          DrxGlassCard(
            accentColor = drxColors.neonCyan,
            highlighted = true,
            cornerRadius = 22.dp,
            modifier = Modifier.testTag("streak_pet_section_xp_level"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text(
                  text = "Level ${snap.level} / ${StreakPetCatalog.MAX_LEVEL}",
                  style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                  color = drxColors.neonCyan,
                )
                Text(
                  text =
                    if (isIndo) "${snap.rank.labelId} • Total XP: ${snap.totalXp} XP"
                    else "${snap.rank.labelEn} • Total XP: ${snap.totalXp} XP",
                  style = MaterialTheme.typography.bodySmall,
                  color = snap.rank.color,
                )
              }
              DrxStatusPill(
                text =
                  if (snap.level >= StreakPetCatalog.MAX_LEVEL) "MAX"
                  else "${snap.xpIntoCurrentLevel}/${snap.xpRequiredForNextLevel} XP",
                color = drxColors.electricBlue,
              )
            }
            Spacer(Modifier.height(10.dp))
            DrxCustomProgressBar(
              progress = snap.xpProgressFraction,
              startColor = drxColors.electricBlue,
              endColor = drxColors.neonCyan,
              height = 10.dp,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Text(
              text = if (isIndo) "Tabel Hadiah XP Resmi (Hanya via DRXGameBooster)" else "Official XP Reward Tiers (DRX Launcher Only)",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.height(6.dp))
            listOf(
              (if (isIndo) "10 menit aktif bermain" else "10 min active play") to "+10 XP",
              (if (isIndo) "30 menit aktif bermain" else "30 min active play") to "+30 XP",
              (if (isIndo) "60 menit aktif bermain" else "60 min active play") to "+70 XP",
              (if (isIndo) "Target harian (20 mnt)" else "Daily target (20 min)") to "+25 XP",
              (if (isIndo) "Target mingguan (120 mnt)" else "Weekly target (120 min)") to "+50 XP",
            ).forEach { (rule, reward) ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(rule, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(reward, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = drxColors.optimalGreen)
              }
            }
            Spacer(Modifier.height(10.dp))
            Text(
              text = if (isIndo) "Tangga Peringkat Companion (Lv 1–50)" else "Companion Rank Ladder (Lv 1–50)",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.height(4.dp))
            CompanionRank.entries.forEach { rankTier ->
              val reached = snap.level >= rankTier.minLevel
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "Lv.${rankTier.minLevel}–${rankTier.maxLevel} • ${if (isIndo) rankTier.labelId else rankTier.labelEn}",
                  style = DrxTypographyTokens.caption,
                  color = if (reached) rankTier.color else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = if (reached) (if (isIndo) "TERCAPAI" else "REACHED") else (if (isIndo) "TERKUNCI" else "LOCKED"),
                  style = MaterialTheme.typography.labelSmall,
                  color = if (reached) drxColors.optimalGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Spacer(Modifier.height(8.dp))
            Text(
              text =
                if (isIndo) {
                  "Aturan Anti-Cheat: Game di luar DRXGameBooster, waktu di background, layar mati, dan manipulasi jam sistem diblokir dari XP & Streak."
                } else {
                  "Anti-Cheat Rule: Non-DRX launches, background time, screen-off duration, and system clock rollbacks never grant XP or Streak credit."
                },
              style = DrxTypographyTokens.caption,
              color = drxColors.warningAmber,
            )
          }
        }

        item {
          DrxGlassCard(cornerRadius = 22.dp) {
            DrxSectionHeader(title = if (isIndo) "Riwayat Klaim XP Sesi" else "Session XP Claim Ledger")
            Spacer(Modifier.height(8.dp))
            if (uiState.recentSessions.isEmpty()) {
              Text(
                text =
                  if (isIndo) "Belum ada sesi bermain ber-XP. Buka game melalui DRXGameBooster untuk mulai mengumpulkan XP."
                  else "No rewarded sessions yet. Launch a game via DRXGameBooster to start earning XP.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              uiState.recentSessions.take(8).forEachIndexed { idx, entry ->
                if (idx > 0) DrxHairlineDivider(modifier = Modifier.padding(vertical = 6.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(entry.gameName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                      text = "${TimeAndSizeFormatters.formatDurationCompact(entry.activePlayMs, isIndo)} • ${TimeAndSizeFormatters.formatDateTimeWithZone(entry.endedAtMs, isIndo)}",
                      style = DrxTypographyTokens.caption,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  DrxStatusPill(
                    text = "+${entry.xpAwarded + entry.bonusXpAwarded} XP",
                    color = drxColors.optimalGreen,
                  )
                }
              }
            }
          }
        }
      }

      PetSectionTab.DAILY_STREAK -> {
        item {
          DrxGlassCard(
            accentColor = drxColors.warningAmber,
            highlighted = true,
            cornerRadius = 22.dp,
            modifier = Modifier.testTag("streak_pet_section_daily_streak"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Default.LocalFireDepartment,
                  contentDescription = null,
                  tint = drxColors.warningAmber,
                  modifier = Modifier.size(30.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                  Text(
                    text = if (isIndo) "${snap.currentDailyStreak} Hari Berturut-Turut" else "${snap.currentDailyStreak}-Day Streak",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  )
                  Text(
                    text =
                      if (isIndo) "Rekor: ${snap.longestDailyStreak} hari • Weekly: ${snap.currentWeeklyStreak} minggu • Total Hari: ${snap.totalDaysPlayed}"
                      else "Best: ${snap.longestDailyStreak}d • Weekly: ${snap.currentWeeklyStreak} wks • Total Days: ${snap.totalDaysPlayed}",
                    style = DrxTypographyTokens.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }

            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(
                text = if (isIndo) "Target Bermain Hari Ini" else "Today's Play Target",
                style = MaterialTheme.typography.labelLarge,
              )
              Text(
                text = "${snap.dailyPlayedMinutesToday} / ${snap.dailyTargetMinutes} min",
                style = DrxTypographyTokens.numericReadout,
                color = if (snap.dailyTargetCompletedToday) drxColors.optimalGreen else drxColors.neonCyan,
              )
            }
            Spacer(Modifier.height(6.dp))
            val dailyFrac =
              (snap.dailyPlayedMinutesToday.toFloat() / snap.dailyTargetMinutes.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            val dailyColor = if (snap.dailyTargetCompletedToday) drxColors.optimalGreen else drxColors.warningAmber
            DrxCustomProgressBar(
              progress = dailyFrac,
              startColor = dailyColor,
              endColor = drxColors.neonCyan,
              height = 10.dp,
              modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(14.dp))
            Text(
              text =
                if (isIndo) {
                  "Aturan Streak:\n• Main minimal ${snap.dailyStreakMinMinutes} menit aktif dalam 1 hari kalender via DRXGameBooster untuk menambah +1 Daily Streak.\n• Maksimal bertambah 1 kali per hari kalender.\n• Jika tidak bermain lebih dari 1 hari penuh, pet otomatis masuk mode Tidur dan Daily Streak kembali ke 0.\n• Capai 20 menit/hari untuk +25 XP bonus harian dan 120 menit/minggu untuk +50 XP Weekly Streak."
                } else {
                  "Streak Rules:\n• Play at least ${snap.dailyStreakMinMinutes} active min in a day via DRXGameBooster to add +1 Daily Streak.\n• Increments at most once per calendar day.\n• Missing more than 1 full day puts the pet to Auto-Sleep and resets Daily Streak to 0.\n• Hit 20 min/day for +25 bonus XP and 120 min/week for +50 XP Weekly Streak."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      PetSectionTab.WEEKLY_MISSIONS -> {
        item {
          DrxGlassCard(
            accentColor = drxColors.electricBlue,
            cornerRadius = 22.dp,
            modifier = Modifier.testTag("streak_pet_section_weekly_missions"),
          ) {
            DrxSectionHeader(title = if (isIndo) "Misi Mingguan DRX" else "DRX Weekly Missions")
            Spacer(Modifier.height(4.dp))
            Text(
              text =
                if (isIndo) "Minggu ini: ${snap.weeklyPlayedMinutesThisWeek} / ${snap.weeklyTargetMinutes} menit • ${snap.weeklySessionsCountThisWeek} sesi >=10 mnt"
                else "This week: ${snap.weeklyPlayedMinutesThisWeek} / ${snap.weeklyTargetMinutes} min • ${snap.weeklySessionsCountThisWeek} sessions >=10 min",
              style = MaterialTheme.typography.bodySmall,
              color = drxColors.neonCyan,
            )
          }
        }

        items(StreakPetCatalog.weeklyMissions, key = { it.id }) { def ->
          val row = uiState.missions.find { it.missionId == def.id }
          val progress = row?.progressValue ?: 0
          val completed = row?.completed == true
          val rewardItem = StreakPetCatalog.findItem(def.rewardItemId)
          DrxGlassCard(
            accentColor = if (completed) drxColors.optimalGreen else drxColors.electricBlue,
            highlighted = completed,
            cornerRadius = 20.dp,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (isIndo) def.titleId else def.titleEn,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                  text = if (isIndo) def.descriptionId else def.descriptionEn,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              DrxStatusPill(
                text = if (completed) (if (isIndo) "SELESAI" else "DONE") else "$progress/${def.targetValue}",
                color = if (completed) drxColors.optimalGreen else drxColors.neonCyan,
              )
            }
            Spacer(Modifier.height(8.dp))
            val missionColor = if (completed) drxColors.optimalGreen else drxColors.electricBlue
            DrxCustomProgressBar(
              progress = (progress.toFloat() / def.targetValue.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
              startColor = missionColor,
              endColor = drxColors.neonCyan,
              height = 8.dp,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            val rewardText =
              buildString {
                append("+${def.rewardXp} XP")
                if (rewardItem != null) {
                  append(" • ")
                  append(if (isIndo) rewardItem.nameId else rewardItem.nameEn)
                }
              }
            Text(
              text = if (isIndo) "Hadiah: $rewardText" else "Reward: $rewardText",
              style = DrxTypographyTokens.caption,
              color = drxColors.warningAmber,
            )
          }
        }
      }

      PetSectionTab.ACHIEVEMENTS -> {
        item {
          DrxGlassCard(
            accentColor = drxColors.neonCyan,
            cornerRadius = 22.dp,
            modifier = Modifier.testTag("streak_pet_section_achievements"),
          ) {
            val unlockedCount = uiState.achievements.count { it.unlocked }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              DrxSectionHeader(title = if (isIndo) "Achievement Streak Pet" else "Streak Pet Achievements")
              DrxStatusPill(
                text = "$unlockedCount/${StreakPetCatalog.achievements.size}",
                color = drxColors.optimalGreen,
              )
            }
          }
        }

        items(StreakPetCatalog.achievements, key = { it.id }) { def ->
          val row = uiState.achievements.find { it.achievementId == def.id }
          val unlocked = row?.unlocked == true
          val progress = row?.progressValue ?: 0
          val rewardItem = StreakPetCatalog.findItem(def.rewardItemId)
          DrxGlassCard(
            accentColor = if (unlocked) drxColors.optimalGreen else drxColors.glassBorderBright,
            highlighted = unlocked,
            cornerRadius = 20.dp,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (unlocked) Icons.Default.EmojiEvents else Icons.Default.Lock,
                contentDescription = null,
                tint = if (unlocked) Color(0xFFFFC857) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp),
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (isIndo) def.titleId else def.titleEn,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                  text = if (isIndo) def.descriptionId else def.descriptionEn,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val rewardItemLabel =
                  rewardItem?.let { if (isIndo) " + ${it.nameId}" else " + ${it.nameEn}" }.orEmpty()
                Text(
                  text = "+${def.rewardXp} XP$rewardItemLabel",
                  style = DrxTypographyTokens.caption,
                  color = drxColors.neonCyan,
                )
              }
              DrxStatusPill(
                text = if (unlocked) (if (isIndo) "TERBUKA" else "UNLOCKED") else "$progress/${def.targetValue}",
                color = if (unlocked) drxColors.optimalGreen else drxColors.mutedText,
              )
            }
          }
        }
      }

      PetSectionTab.COLLECTION -> {
        item {
          val unlockedCount = snap.unlockedItemIds.size
          val totalCount = StreakPetCatalog.wardrobeItems.size
          DrxGlassCard(
            accentColor = drxColors.electricBlue,
            highlighted = true,
            cornerRadius = 22.dp,
            modifier = Modifier.testTag("streak_pet_section_collection"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              DrxSectionHeader(title = if (isIndo) "Koleksi Item Pet" else "Pet Item Collection")
              DrxStatusPill(text = "$unlockedCount / $totalCount", color = drxColors.neonCyan)
            }
            Spacer(Modifier.height(8.dp))
            DrxCustomProgressBar(
              progress = unlockedCount.toFloat() / totalCount.coerceAtLeast(1).toFloat(),
              startColor = drxColors.electricBlue,
              endColor = drxColors.neonCyan,
              height = 9.dp,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                DrxFilterPill(
                  label = if (isIndo) "Semua" else "All",
                  selected = uiState.collectionFilterCategory == null,
                  onClick = { viewModel.selectCollectionFilter(null) },
                )
              }
              items(WardrobeCategory.entries) { cat ->
                DrxFilterPill(
                  label = if (isIndo) cat.labelId else cat.labelEn,
                  selected = uiState.collectionFilterCategory == cat,
                  onClick = { viewModel.selectCollectionFilter(cat) },
                )
              }
            }
          }
        }

        val collectionItems =
          StreakPetCatalog.wardrobeItems
            .filter { uiState.collectionFilterCategory == null || it.category == uiState.collectionFilterCategory }
            .sortedByDescending { snap.unlockedItemIds.contains(it.id) }
        items(collectionItems, key = { "col_${it.id}" }) { item ->
          val isUnlocked = snap.unlockedItemIds.contains(item.id)
          val isEquipped = activeLoadout.itemForCategory(item.category) == item.id
          WardrobeItemCard(
            item = item,
            character = activeChar,
            previewLoadout = activeLoadout.withItem(item.category, item.id),
            isUnlocked = isUnlocked,
            isEquipped = isEquipped,
            animationsEnabled = false,
            isIndo = isIndo,
            onEquip = { viewModel.equipWardrobeItem(item.id) },
            onUnequip = { viewModel.unequipWardrobeCategory(item.category) },
          )
        }
      }

      PetSectionTab.SETTINGS -> {
        item {
          DrxGlassCard(
            accentColor = drxColors.electricBlue,
            highlighted = true,
            cornerRadius = 22.dp,
            modifier = Modifier.testTag("streak_pet_section_settings"),
          ) {
            DrxSectionHeader(title = if (isIndo) "Pengaturan Floating Streak Pet" else "Floating Streak Pet Settings")
            Spacer(Modifier.height(4.dp))
            Text(
              text =
                if (isIndo) {
                  "Overlay Streak Pet berjalan terpisah dari Floating HUD Game Turbo. Mematikan Streak Pet tidak akan menghentikan Floating HUD."
                } else {
                  "Streak Pet overlay runs independently from the Game Turbo Floating HUD. Closing one will never stop the other."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(10.dp))
            SettingToggleRow(
              label = if (isIndo) "Tampilkan Floating Streak Pet" else "Show Floating Streak Pet",
              checked = uiState.userPrefs.streakPetEnabled,
              onCheckedChange = { viewModel.setPetFloatingEnabled(it) },
              modifier = Modifier.testTag("streak_pet_floating_toggle"),
            )
            DrxHairlineDivider()
            SettingToggleRow(
              label = if (isIndo) "Auto-Sembunyi Wajib Saat Main Game" else "Auto-Hide During Gameplay",
              checked = uiState.userPrefs.streakPetAutoHideInGames,
              onCheckedChange = { viewModel.setPetAutoHideInGames(it) },
              modifier = Modifier.testTag("streak_pet_autohide_toggle"),
            )
            DrxHairlineDivider()
            SettingToggleRow(
              label = if (isIndo) "Animasi Karakter Aktif" else "Character Animations",
              checked = uiState.userPrefs.streakPetAnimationsEnabled,
              onCheckedChange = { viewModel.setPetAnimationsEnabled(it) },
              modifier = Modifier.testTag("streak_pet_anim_toggle"),
            )
            DrxHairlineDivider()
            SettingToggleRow(
              label = if (isIndo) "Balon Percakapan (Speech Bubble)" else "Speech Bubbles",
              checked = uiState.userPrefs.streakPetSpeechBubblesEnabled,
              onCheckedChange = { viewModel.setPetSpeechBubblesEnabled(it) },
              modifier = Modifier.testTag("streak_pet_bubble_toggle"),
            )

            Spacer(Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (isIndo) "Ukuran Karakter Mengambang" else "Floating Character Size",
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                text = String.format(Locale.US, "%.2fx", uiState.userPrefs.streakPetSizeScale),
                style = DrxTypographyTokens.numericReadout,
                color = drxColors.neonCyan,
              )
            }
            DrxCustomSlider(
              value = uiState.userPrefs.streakPetSizeScale,
              onValueChange = { viewModel.setPetSizeScale(it) },
              valueRange = 0.65f..1.45f,
              modifier = Modifier.testTag("streak_pet_size_slider"),
            )

            Spacer(Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (isIndo) "Transparansi Floating Pet" else "Floating Pet Opacity",
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                text = "${(uiState.userPrefs.streakPetAlpha * 100f).roundToInt()}%",
                style = DrxTypographyTokens.numericReadout,
                color = drxColors.neonCyan,
              )
            }
            DrxCustomSlider(
              value = uiState.userPrefs.streakPetAlpha,
              onValueChange = { viewModel.setPetAlpha(it) },
              valueRange = 0.35f..1.0f,
              modifier = Modifier.testTag("streak_pet_alpha_slider"),
            )

            Spacer(Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (isIndo) "Syarat Durasi Minimum Streak Harian" else "Daily Streak Minimum Playtime",
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                text = "${uiState.userPrefs.streakPetDailyMinMinutes} mnt",
                style = DrxTypographyTokens.numericReadout,
                color = drxColors.warningAmber,
              )
            }
            DrxCustomSlider(
              value = uiState.userPrefs.streakPetDailyMinMinutes.toFloat(),
              onValueChange = { viewModel.setDailyStreakMinMinutes(it.roundToInt().coerceIn(1, 60)) },
              valueRange = 5f..30f,
              modifier = Modifier.testTag("streak_pet_min_minutes_slider"),
            )

            Spacer(Modifier.height(10.dp))
            DrxSecondaryButton(
              label = if (isIndo) "Reset Posisi Mengambang" else "Reset Floating Position",
              icon = Icons.Default.Refresh,
              onClick = { viewModel.resetPetOverlayPosition() },
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("streak_pet_reset_pos_btn"),
            )
          }
        }

        item {
          DrxGlassCard(
            accentColor = drxColors.neonCyan,
            cornerRadius = 22.dp,
          ) {
            DrxSectionHeader(title = if (isIndo) "Backup & Restore Data Pet" else "Pet Data Backup & Restore")
            Spacer(Modifier.height(4.dp))
            Text(
              text =
                if (isIndo) {
                  "Simpan progres Level, XP, Streak, Wardrobe, dan Loadout karakter Anda ke file JSON tanpa izin penyimpanan tambahan."
                } else {
                  "Export or restore Level, XP, Streaks, Wardrobe unlocks, and character loadouts as JSON via Android Storage Access Framework."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              DrxPrimaryButton(
                label = if (isIndo) "Ekspor Backup" else "Export Backup",
                icon = Icons.Default.Backup,
                onClick = { exportBackupLauncher.launch("drx_streak_pet_backup.json") },
                modifier = Modifier.weight(1f).height(48.dp).testTag("streak_pet_export_backup_btn"),
              )
              DrxSecondaryButton(
                label = if (isIndo) "Pulihkan Data" else "Restore Backup",
                icon = Icons.Default.Restore,
                onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                modifier = Modifier.weight(1f).height(48.dp).testTag("streak_pet_import_backup_btn"),
              )
            }
          }
        }

        item {
          DrxGlassCard(cornerRadius = 22.dp) {
            DrxSectionHeader(title = if (isIndo) "Izin & Status Overlay" else "Overlay & Detection Permissions")
            Spacer(Modifier.height(8.dp))

            val statusLabel =
              when (uiState.overlayState.visibilityState) {
                StreakPetOverlayVisibilityState.VISIBLE -> if (isIndo) "TAMPIL DI DRX" else "VISIBLE IN DRX"
                StreakPetOverlayVisibilityState.HIDDEN_IN_GAME -> if (isIndo) "SEMBUNYI SAAT GAME" else "HIDDEN IN GAME"
                StreakPetOverlayVisibilityState.HIDDEN_OTHER_APP -> if (isIndo) "SEMBUNYI DI APP LAIN" else "HIDDEN OTHER APP"
                StreakPetOverlayVisibilityState.HIDDEN_SCREEN_OFF -> if (isIndo) "LAYAR MATI" else "SCREEN OFF"
                StreakPetOverlayVisibilityState.HIDDEN_USER_MANUAL -> if (isIndo) "DISEMBUNYIKAN" else "HIDDEN BY USER"
                StreakPetOverlayVisibilityState.STOPPED -> if (isIndo) "NONAKTIF" else "STOPPED"
              }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(if (isIndo) "Status Lifecycle Overlay" else "Overlay Lifecycle State", style = MaterialTheme.typography.bodyMedium)
              DrxStatusPill(
                text = statusLabel,
                color = if (uiState.overlayState.shouldShowOverlayView) drxColors.optimalGreen else drxColors.neonCyan,
              )
            }

            Spacer(Modifier.height(12.dp))
            PermissionActionCard(
              title = if (isIndo) "Izin Overlay (Tampilkan di Atas Aplikasi)" else "Display Over Other Apps",
              description =
                if (isIndo) "Wajib agar Streak Pet dapat mengambang saat Anda membuka DRXGameBooster."
                else "Required to display the floating companion inside DRXGameBooster.",
              granted = uiState.hasOverlayPermission,
              isIndo = isIndo,
              onRequest = { viewModel.tweaksManager.openOverlayPermissionSettings() },
            )
            Spacer(Modifier.height(8.dp))
            PermissionActionCard(
              title = if (isIndo) "Akses Penggunaan (Usage Stats)" else "Usage Access (PACKAGE_USAGE_STATS)",
              description =
                if (isIndo) {
                  "Digunakan secara transparan untuk mendeteksi perpindahan aplikasi/game agar Streak Pet otomatis sembunyi selama gameplay dan tidak menghitung durasi saat game di background. Tanpa izin ini, deteksi mengandalkan siklus layar & Launcher DRX."
                } else {
                  "Used transparently to detect foreground app/game changes so Streak Pet stays hidden during gameplay and excludes background time. Without it, DRX falls back to host lifecycle & launcher tracking."
                },
              granted = uiState.hasUsageStatsPermission,
              isIndo = isIndo,
              onRequest = { viewModel.tweaksManager.openUsageAccessSettings() },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              Spacer(Modifier.height(8.dp))
              PermissionActionCard(
                title = if (isIndo) "Notifikasi Milestone Pet" else "Pet Milestone Notifications",
                description =
                  if (isIndo) "Opsional untuk memberi tahu saat pet naik level atau membuka outfit baru (maks 1 notif / 4 jam)."
                  else "Optional low-priority alerts for level ups and outfit unlocks.",
                granted = uiState.hasNotificationPermission,
                isIndo = isIndo,
                onRequest = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SummaryStatLine(
  label: String,
  value: String,
  valueColor: Color,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
      color = valueColor,
    )
  }
}

@Composable
private fun PetMetricMiniBox(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  val drxColors = LocalDrxColors.current
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(14.dp))
        .background(drxColors.secondaryBg.copy(alpha = 0.78f))
        .border(1.dp, drxColors.glassBorder, RoundedCornerShape(14.dp))
        .padding(horizontal = 10.dp, vertical = 8.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(2.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
      color = accent,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun WardrobeGridTile(
  item: StreakPetWardrobeItem,
  character: StreakPetCharacterId,
  previewLoadout: CharacterEquippedLoadout,
  isUnlocked: Boolean,
  isApplied: Boolean,
  isStaged: Boolean,
  isIndo: Boolean,
  onClick: () -> Unit,
) {
  val drxColors = LocalDrxColors.current
  val rarityColor = item.rarity.color
  val borderColor =
    when {
      isStaged -> drxColors.optimalGreen
      isApplied -> drxColors.neonCyan
      isUnlocked -> rarityColor.copy(alpha = 0.55f)
      else -> drxColors.glassBorder
    }

  DrxGlassCard(
    accentColor = if (isStaged) drxColors.optimalGreen else rarityColor,
    highlighted = isStaged || isApplied,
    cornerRadius = 18.dp,
    onClick = onClick,
    modifier = Modifier.testTag("wardrobe_item_${item.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DrxStatusPill(
        text = if (isIndo) item.rarity.labelId else item.rarity.labelEn,
        color = rarityColor,
      )
      if (!isUnlocked) {
        Icon(
          imageVector = Icons.Default.Lock,
          contentDescription = null,
          tint = drxColors.warningAmber,
          modifier = Modifier.size(16.dp),
        )
      } else if (isStaged || isApplied) {
        Icon(
          imageVector = Icons.Default.CheckCircle,
          contentDescription = null,
          tint = drxColors.optimalGreen,
          modifier = Modifier.size(16.dp),
        )
      }
    }
    Spacer(Modifier.height(6.dp))
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(74.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(drxColors.secondaryBg.copy(alpha = 0.78f))
          .border(1.dp, borderColor, RoundedCornerShape(14.dp)),
      contentAlignment = Alignment.Center,
    ) {
      StreakPetCharacterArtwork(
        character = character,
        loadout = previewLoadout,
        animationsEnabled = false,
        size = 66.dp,
      )
    }
    Spacer(Modifier.height(6.dp))
    Text(
      text = if (isIndo) item.nameId else item.nameEn,
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text =
        when {
          !isUnlocked -> if (isIndo) item.unlockRequirementId else item.unlockRequirementEn
          isStaged && !isApplied -> if (isIndo) "Pratinjau (Ketuk lepas)" else "Previewing"
          isApplied -> if (isIndo) "Sedang dipakai" else "Equipped"
          else -> if (isIndo) "Ketuk untuk preview" else "Tap to preview"
        },
      style = DrxTypographyTokens.caption,
      color =
        when {
          !isUnlocked -> drxColors.warningAmber
          isStaged || isApplied -> drxColors.optimalGreen
          else -> drxColors.neonCyan
        },
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.testTag("wardrobe_btn_${item.id}"),
    )
  }
}

@Composable
private fun WardrobeItemCard(
  item: StreakPetWardrobeItem,
  character: StreakPetCharacterId,
  previewLoadout: CharacterEquippedLoadout,
  isUnlocked: Boolean,
  isEquipped: Boolean,
  animationsEnabled: Boolean,
  isIndo: Boolean,
  onEquip: () -> Unit,
  onUnequip: () -> Unit,
) {
  val drxColors = LocalDrxColors.current
  val rarityColor = item.rarity.color
  DrxGlassCard(
    accentColor = if (isEquipped) drxColors.optimalGreen else rarityColor,
    highlighted = isEquipped,
    cornerRadius = 20.dp,
    modifier = Modifier.testTag("collection_item_${item.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier
            .size(66.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(drxColors.secondaryBg.copy(alpha = 0.8f))
            .border(1.dp, rarityColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
      ) {
        StreakPetCharacterArtwork(
          character = character,
          loadout = previewLoadout,
          animationsEnabled = animationsEnabled,
          size = 60.dp,
        )
      }
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = if (isIndo) item.nameId else item.nameEn,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          DrxStatusPill(
            text = if (isIndo) item.rarity.labelId else item.rarity.labelEn,
            color = rarityColor,
          )
        }
        Text(
          text = if (isIndo) item.descriptionId else item.descriptionEn,
          style = DrxTypographyTokens.caption,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
          text =
            when {
              isEquipped -> if (isIndo) "Status: Sedang dipakai" else "Status: Equipped"
              isUnlocked -> if (isIndo) "Status: Terbuka" else "Status: Unlocked"
              else -> if (isIndo) "Syarat: ${item.unlockRequirementId}" else "Unlock: ${item.unlockRequirementEn}"
            },
          style = MaterialTheme.typography.labelSmall,
          color =
            when {
              isEquipped -> drxColors.optimalGreen
              isUnlocked -> drxColors.neonCyan
              else -> drxColors.warningAmber
            },
        )
      }
    }
    Spacer(Modifier.height(10.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.End,
    ) {
      when {
        !isUnlocked -> {
          DrxSecondaryButton(
            label = if (isIndo) "Terkunci" else "Locked",
            icon = Icons.Default.Lock,
            onClick = onEquip,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("collection_btn_${item.id}"),
          )
        }
        isEquipped -> {
          DrxSecondaryButton(
            label = if (isIndo) "Lepas Item" else "Unequip",
            onClick = onUnequip,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("collection_btn_${item.id}"),
          )
        }
        else -> {
          DrxPrimaryButton(
            label = if (isIndo) "Pakai Item" else "Equip Item",
            icon = Icons.Default.CheckCircle,
            accentColor = rarityColor,
            onClick = onEquip,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("collection_btn_${item.id}"),
          )
        }
      }
    }
  }
}

@Composable
private fun PermissionActionCard(
  title: String,
  description: String,
  granted: Boolean,
  isIndo: Boolean,
  onRequest: () -> Unit,
) {
  val drxColors = LocalDrxColors.current
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(drxColors.secondaryBg.copy(alpha = 0.72f))
        .border(1.dp, (if (granted) drxColors.optimalGreen else drxColors.warningAmber).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
        .padding(12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
      DrxStatusPill(
        text = if (granted) (if (isIndo) "DIIZINKAN" else "GRANTED") else (if (isIndo) "BELUM" else "REQUIRED"),
        color = if (granted) drxColors.optimalGreen else drxColors.warningAmber,
      )
    }
    Spacer(Modifier.height(4.dp))
    Text(description, style = DrxTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (!granted) {
      Spacer(Modifier.height(8.dp))
      DrxPrimaryButton(
        label = if (isIndo) "Buka Setelan Izin" else "Open Permission Settings",
        onClick = onRequest,
        modifier = Modifier.fillMaxWidth().height(48.dp),
      )
    }
  }
}
