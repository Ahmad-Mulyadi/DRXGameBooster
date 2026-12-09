package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.example.data.db.GameProfileAutomationEntity
import com.example.data.model.GamingProfile
import com.example.data.model.LanguageMode
import com.example.i18n.LocalStrings
import com.example.system.safeRoundToInt
import kotlinx.coroutines.launch
import com.example.ui.theme.DrxCustomModal
import com.example.ui.theme.DrxCustomSlider
import com.example.ui.theme.DrxCustomSwitch
import com.example.ui.theme.DrxDangerButton
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxMainViewModel

@Composable
fun GameProfileAutomationScreen(
  viewModel: DrxMainViewModel,
  onBack: () -> Unit,
  initialPackageName: String? = null,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val activity = LocalActivity.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
  val automations by viewModel.gameProfileAutomations.collectAsStateWithLifecycle()
  val games by viewModel.games.collectAsStateWithLifecycle()
  val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
  val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
  val banner by viewModel.lastAutoAppliedProfileBanner.collectAsStateWithLifecycle()
  val isIndo = prefs.language == LanguageMode.INDONESIAN

  val candidateApps =
    remember(games, installedApps) {
      val map = linkedMapOf<String, String>()
      games.forEach { map[it.packageName] = it.appName }
      installedApps.forEach { if (!map.containsKey(it.packageName)) map[it.packageName] = it.appName }
      map.entries.map { it.key to it.value }.sortedBy { it.second.lowercase() }
    }

  var editingEntity by remember(initialPackageName, automations, candidateApps) {
    val existing =
      initialPackageName?.let { pkg -> automations.find { it.packageName == pkg } }
        ?: initialPackageName?.let { pkg ->
          val name = candidateApps.find { it.first == pkg }?.second ?: pkg.substringAfterLast('.')
          GameProfileAutomationEntity(packageName = pkg, appName = name)
        }
    mutableStateOf(existing)
  }
  var duplicateSource by remember { mutableStateOf<GameProfileAutomationEntity?>(null) }
  var pendingDeleteAutomation by remember { mutableStateOf<GameProfileAutomationEntity?>(null) }
  var showBackupDialog by remember { mutableStateOf(false) }
  var backupJsonInput by remember { mutableStateOf("") }
  var backupStatusText by remember { mutableStateOf<String?>(null) }
  var confirmResetAll by remember { mutableStateOf(false) }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .testTag("automation_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.profileAutomationTitle,
        subtitle = strings.profileAutomationSub,
        onBack = onBack,
        trailing = {
          DrxPrimaryButton(
            label = if (isIndo) "Tambah" else "New",
            icon = Icons.Default.Add,
            onClick = {
              val firstUnconfigured =
                candidateApps.firstOrNull { (pkg, _) -> automations.none { it.packageName == pkg } }
                  ?: candidateApps.firstOrNull()
              editingEntity =
                GameProfileAutomationEntity(
                  packageName = firstUnconfigured?.first ?: "",
                  appName = firstUnconfigured?.second ?: "",
                )
            },
            modifier = Modifier.height(48.dp).testTag("automation_add_button"),
          )
        },
      )
    }

    if (!banner.isNullOrBlank()) {
      item {
        DrxGlassCard(accentColor = drxColors.optimalGreen, highlighted = true) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = banner.orEmpty(),
              style = MaterialTheme.typography.bodyMedium,
              color = drxColors.optimalGreen,
              modifier = Modifier.weight(1f),
            )
            DrxSecondaryButton(
              label = strings.closeLabel,
              onClick = { viewModel.dismissAutoAppliedBanner() },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }
      }
    }

    item {
      DrxGlassCard(accentColor = drxColors.electricBlue, cornerRadius = 18.dp) {
        Text(
          text =
            if (isIndo) {
              "Profil otomatis diterapkan saat meluncurkan game dari DRX atau saat game terdeteksi di latar depan (jika Usage Access aktif). Tidak mengubah file internal game."
            } else {
              "Game profiles auto-apply when launching from DRX or when foregrounded (with Usage Access). Never alters game files or anti-cheat."
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DrxSecondaryButton(
            label = if (isIndo) "Backup / Pulihkan" else "Backup / Restore",
            icon = Icons.Default.Download,
            onClick = {
              scope.launch {
                backupJsonInput = viewModel.exportProfileAutomationsJson()
                backupStatusText = null
                showBackupDialog = true
              }
            },
            modifier = Modifier.weight(1f).testTag("automation_backup_btn"),
          )
          if (automations.isNotEmpty()) {
            DrxDangerButton(
              label = if (isIndo) "Reset Semua" else "Reset All",
              icon = Icons.Default.Restore,
              onClick = { confirmResetAll = true },
              modifier = Modifier.testTag("automation_reset_all_btn"),
            )
          }
        }
      }
    }

    if (automations.isEmpty()) {
      item {
        DrxGlassCard {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Icon(
              Icons.Default.AutoAwesome,
              contentDescription = null,
              tint = drxColors.neonCyan,
              modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
              text = if (isIndo) "Belum ada profil game otomatis" else "No Game Profile Automations Yet",
              style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text =
                if (isIndo) "Buat aturan profil HUD, sidebar, & mode layar khusus tiap game."
                else "Create per-game presets for profile, HUD layout, floating sidebar & session timer.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    } else {
      items(automations, key = { it.packageName }) { item ->
        val prof = GamingProfile.entries.find { it.id == item.gamingProfileId } ?: GamingProfile.BALANCED
        DrxGlassCard(
          accentColor = if (item.enabled) drxColors.electricBlue else drxColors.glassBorder,
          highlighted = item.enabled,
          cornerRadius = 22.dp,
          modifier = Modifier.testTag("automation_card_${item.packageName}"),
          onClick = { editingEntity = item },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier
                  .size(40.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(drxColors.elevatedSurface),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                Icons.Default.SportsEsports,
                contentDescription = item.appName,
                tint = drxColors.neonCyan,
                modifier = Modifier.size(20.dp),
              )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = item.appName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${strings.profileName(prof)} • HUD: ${item.hudLayoutId.uppercase()}",
                style = DrxTypographyTokens.caption,
                color = drxColors.neonCyan,
              )
            }
            DrxCustomSwitch(
              checked = item.enabled,
              onCheckedChange = { checked ->
                viewModel.upsertGameProfileAutomation(item.copy(enabled = checked))
              },
            )
          }

          Spacer(Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (item.fpsMonitorEnabled) DrxStatusPill("HUD FPS", drxColors.neonCyan)
            if (item.floatingSidebarEnabled) DrxStatusPill("Sidebar", drxColors.electricBlue)
            if (item.sessionTimerEnabled) DrxStatusPill("Timer", drxColors.optimalGreen)
            if (item.brightnessPercent in 5..100) DrxStatusPill("Bright ${item.brightnessPercent}%", drxColors.warningAmber)
            if (item.mediaVolumePercent in 0..100) DrxStatusPill("Vol ${item.mediaVolumePercent}%", drxColors.neonCyan)
            if (item.enableDnd || item.muteNotificationsDuringGame) DrxStatusPill("DND", drxColors.alertCrimson)
          }

          Spacer(Modifier.height(12.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DrxPrimaryButton(
              label = if (isIndo) "Terapkan" else "Apply",
              icon = Icons.Default.PlayArrow,
              onClick = { viewModel.applyGameProfileAutomation(item, activity) },
              modifier = Modifier.weight(1f).height(48.dp),
            )
            DrxSecondaryButton(
              label = if (isIndo) "Duplikat" else "Duplicate",
              icon = Icons.Default.ContentCopy,
              onClick = { duplicateSource = item },
              modifier = Modifier.weight(1f).height(48.dp),
            )
            IconButton(
              onClick = { pendingDeleteAutomation = item },
              modifier = Modifier.size(48.dp),
            ) {
              Icon(
                Icons.Default.DeleteOutline,
                contentDescription = strings.removeGame,
                tint = drxColors.alertCrimson,
              )
            }
          }
        }
      }
    }
  }

  // Add / Edit Modal
  val draftInit = editingEntity
  if (draftInit != null) {
    var selectedPkg by remember(draftInit) { mutableStateOf(draftInit.packageName) }
    var selectedAppName by remember(draftInit) { mutableStateOf(draftInit.appName) }
    var enabled by remember(draftInit) { mutableStateOf(draftInit.enabled) }
    var autoApplyFg by remember(draftInit) { mutableStateOf(draftInit.autoApplyOnForeground) }
    var profileId by remember(draftInit) { mutableStateOf(draftInit.gamingProfileId) }
    var hudLayoutId by remember(draftInit) { mutableStateOf(draftInit.hudLayoutId) }
    var fpsEnabled by remember(draftInit) { mutableStateOf(draftInit.fpsMonitorEnabled) }
    var sidebarEnabled by remember(draftInit) { mutableStateOf(draftInit.floatingSidebarEnabled) }
    var netEnabled by remember(draftInit) { mutableStateOf(draftInit.networkMonitorEnabled) }
    var quickToolsEnabled by remember(draftInit) { mutableStateOf(draftInit.quickToolsEnabled) }
    var recorderEnabled by remember(draftInit) { mutableStateOf(draftInit.recorderShortcutEnabled) }
    var screenshotEnabled by remember(draftInit) { mutableStateOf(draftInit.screenshotShortcutEnabled) }
    var timerEnabled by remember(draftInit) { mutableStateOf(draftInit.sessionTimerEnabled) }
    var displayModeId by remember(draftInit) { mutableIntStateOf(draftInit.performanceDisplayModeId) }
    var muteNotifs by remember(draftInit) { mutableStateOf(draftInit.muteNotificationsDuringGame) }
    var autoRestoreExit by remember(draftInit) { mutableStateOf(draftInit.autoRestoreOnExit) }
    var brightnessPct by remember(draftInit) { mutableIntStateOf(draftInit.brightnessPercent) }
    var mediaVolPct by remember(draftInit) { mutableIntStateOf(draftInit.mediaVolumePercent) }
    var ringVolPct by remember(draftInit) { mutableIntStateOf(draftInit.ringVolumePercent) }
    var enableDnd by remember(draftInit) { mutableStateOf(draftInit.enableDnd) }
    var shortcutTools by remember(draftInit) {
      mutableStateOf(
        draftInit.shortcutToolsCsv.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()
      )
    }

    DrxCustomModal(
      title = if (isIndo) "Atur Otomatisasi Game" else "Configure Game Profile",
      onDismiss = { editingEntity = null },
    ) {
      Column(
        modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (candidateApps.isNotEmpty()) {
          Text(
            text = if (isIndo) "Pilih Game / Aplikasi" else "Target Game / App",
            style = MaterialTheme.typography.labelLarge,
            color = drxColors.neonCyan,
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(candidateApps, key = { it.first }) { (pkg, name) ->
              DrxFilterPill(
                label = name,
                selected = selectedPkg == pkg,
                onClick = {
                  selectedPkg = pkg
                  selectedAppName = name
                },
              )
            }
          }
        }

        Text(
          text = strings.selectProfile,
          style = MaterialTheme.typography.labelLarge,
          color = drxColors.neonCyan,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          listOf(GamingProfile.PERFORMANCE, GamingProfile.BALANCED, GamingProfile.BATTERY_SAVER).forEach { p ->
            DrxFilterPill(
              label = strings.profileName(p),
              selected = profileId == p.id,
              onClick = { profileId = p.id },
              modifier = Modifier.weight(1f),
            )
          }
        }

        Text(
          text = if (isIndo) "Tata Letak HUD" else "HUD Layout",
          style = MaterialTheme.typography.labelLarge,
          color = drxColors.neonCyan,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          listOf("mini" to "Mini", "standard" to "Standard", "full" to "Full").forEach { (id, label) ->
            DrxFilterPill(
              label = label,
              selected = hudLayoutId == id,
              onClick = { hudLayoutId = id },
              modifier = Modifier.weight(1f),
            )
          }
        }

        val modes = telemetry.displayInfo.supportedModes
        if (modes.isNotEmpty()) {
          Text(
            text = if (isIndo) "Mode Refresh Rate Layar" else "Display Refresh Mode",
            style = MaterialTheme.typography.labelLarge,
            color = drxColors.neonCyan,
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
              DrxFilterPill(
                label = if (isIndo) "Default OS" else "OS Default",
                selected = displayModeId <= 0,
                onClick = { displayModeId = 0 },
              )
            }
            items(modes, key = { it.modeId }) { mode ->
              DrxFilterPill(
                label = "${mode.refreshRateHz.safeRoundToInt(60)} Hz",
                selected = displayModeId == mode.modeId,
                onClick = { displayModeId = mode.modeId },
              )
            }
          }
        }

        AutomationToggleRow(if (isIndo) "Aktifkan Profil Ini" else "Rule Enabled", enabled) { enabled = it }
        AutomationToggleRow(if (isIndo) "Otomatis Saat Game Foreground" else "Auto-Apply on Foreground", autoApplyFg) { autoApplyFg = it }
        AutomationToggleRow(if (isIndo) "HUD FPS Monitor" else "HUD FPS Monitor", fpsEnabled) { fpsEnabled = it }
        AutomationToggleRow(if (isIndo) "Floating Sidebar Otomatis" else "Floating Sidebar", sidebarEnabled) { sidebarEnabled = it }
        AutomationToggleRow(if (isIndo) "Monitor Jaringan" else "Network Monitor", netEnabled) { netEnabled = it }
        AutomationToggleRow(if (isIndo) "Pintasan Quick Tools" else "Quick Tools", quickToolsEnabled) { quickToolsEnabled = it }
        AutomationToggleRow(if (isIndo) "Pintasan Perekam Layar" else "Recorder Shortcut", recorderEnabled) { recorderEnabled = it }
        AutomationToggleRow(if (isIndo) "Pintasan Screenshot" else "Screenshot Shortcut", screenshotEnabled) { screenshotEnabled = it }
        AutomationToggleRow(if (isIndo) "Timer Sesi Gaming" else "Session Timer", timerEnabled) { timerEnabled = it }
        AutomationToggleRow(if (isIndo) "Bisukan Notifikasi Saat Bermain" else "Mute Notifications During Game", muteNotifs) { muteNotifs = it }
        AutomationToggleRow(if (isIndo) "Aktifkan Do Not Disturb (DND)" else "Enable Do Not Disturb (DND)", enableDnd) { enableDnd = it }
        AutomationToggleRow(if (isIndo) "Pulihkan Profil Saat Keluar" else "Auto-Restore Profile on Exit", autoRestoreExit) { autoRestoreExit = it }

        // Per-Game System Overrides (Brightness, Media Volume, Ring Volume)
        Text(
          text = if (isIndo) "Kecerahan Layar Game" else "Game Screen Brightness",
          style = MaterialTheme.typography.labelLarge,
          color = drxColors.neonCyan,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (brightnessPct < 0) (if (isIndo) "Default Sistem" else "System Default") else "$brightnessPct%",
            style = DrxTypographyTokens.numericReadout,
            color = MaterialTheme.colorScheme.onSurface,
          )
          DrxCustomSwitch(
            checked = brightnessPct >= 0,
            onCheckedChange = { overrideOn -> brightnessPct = if (overrideOn) 80 else -1 },
          )
        }
        if (brightnessPct >= 0) {
          DrxCustomSlider(
            value = brightnessPct.toFloat(),
            onValueChange = { brightnessPct = it.safeRoundToInt(80).coerceIn(10, 100) },
            valueRange = 10f..100f,
          )
        }

        Text(
          text = if (isIndo) "Volume Media Game" else "Game Media Volume",
          style = MaterialTheme.typography.labelLarge,
          color = drxColors.neonCyan,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (mediaVolPct < 0) (if (isIndo) "Tidak Diubah" else "Keep Current") else "$mediaVolPct%",
            style = DrxTypographyTokens.numericReadout,
            color = MaterialTheme.colorScheme.onSurface,
          )
          DrxCustomSwitch(
            checked = mediaVolPct >= 0,
            onCheckedChange = { overrideOn -> mediaVolPct = if (overrideOn) 75 else -1 },
          )
        }
        if (mediaVolPct >= 0) {
          DrxCustomSlider(
            value = mediaVolPct.toFloat(),
            onValueChange = { mediaVolPct = it.safeRoundToInt(75).coerceIn(0, 100) },
            valueRange = 0f..100f,
          )
        }

        Text(
          text = if (isIndo) "Volume Dering Saat Bermain" else "In-Game Ring Volume",
          style = MaterialTheme.typography.labelLarge,
          color = drxColors.neonCyan,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (ringVolPct < 0) (if (isIndo) "Tidak Diubah" else "Keep Current") else "$ringVolPct%",
            style = DrxTypographyTokens.numericReadout,
            color = MaterialTheme.colorScheme.onSurface,
          )
          DrxCustomSwitch(
            checked = ringVolPct >= 0,
            onCheckedChange = { overrideOn -> ringVolPct = if (overrideOn) 20 else -1 },
          )
        }
        if (ringVolPct >= 0) {
          DrxCustomSlider(
            value = ringVolPct.toFloat(),
            onValueChange = { ringVolPct = it.safeRoundToInt(20).coerceIn(0, 100) },
            valueRange = 0f..100f,
          )
        }

        Text(
          text = if (isIndo) "Alat Cepat HUD Terpilih" else "Quick HUD Tool Shortcuts",
          style = MaterialTheme.typography.labelLarge,
          color = drxColors.neonCyan,
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf("screenshot", "recorder", "notes", "calculator").forEach { toolKey ->
            val selected = toolKey in shortcutTools
            FilterChip(
              selected = selected,
              onClick = {
                shortcutTools = if (selected) shortcutTools - toolKey else shortcutTools + toolKey
              },
              label = { Text(toolKey.replaceFirstChar { it.uppercase() }) },
            )
          }
        }

        Spacer(Modifier.height(6.dp))
        DrxPrimaryButton(
          label = if (isIndo) "Simpan Otomatisasi" else "Save Automation",
          enabled = selectedPkg.isNotBlank(),
          onClick = {
            viewModel.upsertGameProfileAutomation(
              GameProfileAutomationEntity(
                packageName = selectedPkg,
                appName = selectedAppName.ifBlank { selectedPkg.substringAfterLast('.') },
                enabled = enabled,
                gamingProfileId = profileId,
                hudLayoutId = hudLayoutId,
                fpsMonitorEnabled = fpsEnabled,
                floatingSidebarEnabled = sidebarEnabled,
                networkMonitorEnabled = netEnabled,
                quickToolsEnabled = quickToolsEnabled,
                recorderShortcutEnabled = recorderEnabled,
                screenshotShortcutEnabled = screenshotEnabled,
                sessionTimerEnabled = timerEnabled,
                performanceDisplayModeId = displayModeId,
                autoApplyOnForeground = autoApplyFg,
                muteNotificationsDuringGame = muteNotifs,
                shortcutToolsCsv = shortcutTools.joinToString(","),
                autoRestoreOnExit = autoRestoreExit,
                brightnessPercent = brightnessPct,
                mediaVolumePercent = mediaVolPct,
                ringVolumePercent = ringVolPct,
                enableDnd = enableDnd,
              )
            )
            editingEntity = null
          },
          modifier = Modifier.fillMaxWidth().testTag("automation_save_button"),
        )
      }
    }
  }

  // Duplicate Target Picker Modal
  val dupSrc = duplicateSource
  if (dupSrc != null) {
    val otherApps = remember(candidateApps, dupSrc) { candidateApps.filter { it.first != dupSrc.packageName } }
    DrxCustomModal(
      title = if (isIndo) "Duplikat ke Game Lain" else "Duplicate Profile To",
      onDismiss = { duplicateSource = null },
    ) {
      if (otherApps.isEmpty()) {
        Text(
          text = if (isIndo) "Tidak ada game lain terdeteksi." else "No other detected games available.",
          style = MaterialTheme.typography.bodyMedium,
        )
      } else {
        Column(
          modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          otherApps.forEach { (pkg, name) ->
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = drxColors.elevatedSurface,
              contentColor = MaterialTheme.colorScheme.onSurface,
              border = BorderStroke(1.dp, drxColors.glassBorder),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(14.dp))
                  .clickable {
                    viewModel.duplicateGameProfileAutomation(dupSrc, pkg, name)
                    duplicateSource = null
                  },
            ) {
              Text(
                text = "$name ($pkg)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(14.dp),
              )
            }
          }
        }
      }
    }
  }

  pendingDeleteAutomation?.let { target ->
    DrxCustomModal(
      title = strings.removeGame,
      onDismiss = { pendingDeleteAutomation = null },
    ) {
      Text(
        text =
          if (isIndo) "Hapus aturan otomatisasi profil untuk ${target.appName}?"
          else "Remove automatic game profile rule for ${target.appName}?",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(14.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DrxSecondaryButton(
          label = if (isIndo) "Batal" else "Cancel",
          onClick = { pendingDeleteAutomation = null },
          modifier = Modifier.weight(1f),
        )
        DrxDangerButton(
          label = if (isIndo) "Hapus" else "Delete",
          onClick = {
            viewModel.deleteGameProfileAutomation(target.packageName)
            pendingDeleteAutomation = null
          },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }

  if (showBackupDialog) {
    DrxCustomModal(
      title = if (isIndo) "Backup & Impor Profil JSON" else "Backup & Restore JSON Profiles",
      onDismiss = { showBackupDialog = false },
    ) {
      OutlinedTextField(
        value = backupJsonInput,
        onValueChange = { backupJsonInput = it },
        label = { Text("JSON Payload") },
        minLines = 4,
        maxLines = 8,
        modifier = Modifier.fillMaxWidth().testTag("automation_backup_json_input"),
      )
      backupStatusText?.let { st ->
        Spacer(Modifier.height(6.dp))
        Text(text = st, style = DrxTypographyTokens.caption, color = drxColors.neonCyan)
      }
      Spacer(Modifier.height(10.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DrxSecondaryButton(
          label = if (isIndo) "Salin" else "Copy",
          icon = Icons.Default.ContentCopy,
          onClick = {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cb?.setPrimaryClip(ClipData.newPlainText("DRX Profiles", backupJsonInput))
            backupStatusText = if (isIndo) "Disalin ke clipboard" else "Copied to clipboard"
          },
          modifier = Modifier.weight(1f),
        )
        DrxPrimaryButton(
          label = if (isIndo) "Impor" else "Import",
          icon = Icons.Default.Upload,
          onClick = {
            viewModel.importProfileAutomationsJson(backupJsonInput) { count, err ->
              backupStatusText =
                err ?: if (isIndo) "$count profil dipulihkan" else "$count profile(s) imported"
            }
          },
          modifier = Modifier.weight(1f).testTag("automation_import_json_btn"),
        )
      }
    }
  }

  if (confirmResetAll) {
    DrxCustomModal(
      title = if (isIndo) "Reset Semua Otomatisasi" else "Reset All Automations",
      onDismiss = { confirmResetAll = false },
    ) {
      Text(
        text =
          if (isIndo) "Hapus seluruh aturan profil game otomatis? Tindakan ini tidak bisa dibatalkan."
          else "Delete all saved per-game profile automations? This cannot be undone.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(12.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DrxSecondaryButton(
          label = if (isIndo) "Batal" else "Cancel",
          onClick = { confirmResetAll = false },
          modifier = Modifier.weight(1f),
        )
        DrxDangerButton(
          label = if (isIndo) "Reset" else "Reset",
          onClick = {
            viewModel.resetAllProfileAutomations()
            confirmResetAll = false
          },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun AutomationToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
    DrxCustomSwitch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
