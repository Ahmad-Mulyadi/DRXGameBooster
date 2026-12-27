package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.GameEntity
import com.example.data.db.UninstallHistoryEntity
import com.example.i18n.LocalStrings
import com.example.system.TimeAndSizeFormatters
import com.example.ui.theme.DrxCustomModal
import com.example.ui.theme.DrxDangerButton
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors

@Composable
fun GamesArchiveSection(
  archivedGames: List<GameEntity>,
  isIndo: Boolean,
  onOpenGameStats: (String) -> Unit,
  onEditNotes: (GameEntity) -> Unit,
  onDeleteArchive: (GameEntity) -> Unit,
  modifier: Modifier = Modifier,
  uninstallHistory: List<UninstallHistoryEntity> = emptyList(),
  onDeleteUninstallHistory: (Long) -> Unit = {},
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  var pendingDeleteTarget by remember { mutableStateOf<GameEntity?>(null) }

  if (archivedGames.isEmpty() && uninstallHistory.isEmpty()) {
    DrxGlassCard(modifier = modifier.fillMaxWidth().testTag("archived_games_empty_card")) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(
          imageVector = Icons.Default.Archive,
          contentDescription = strings.archivedGamesTab,
          tint = drxColors.electricBlue,
          modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
          text =
            if (isIndo) "Belum ada game di Archived Games."
            else "No games in Archived Games yet.",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = strings.restoredOnReinstallHint,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  } else {
    LazyColumn(
      modifier = modifier.testTag("archived_games_list"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(bottom = 18.dp),
    ) {
      item {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(drxColors.electricBlue.copy(alpha = 0.12f))
              .border(1.dp, drxColors.electricBlue.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            tint = drxColors.neonCyan,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = strings.restoredOnReinstallHint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      items(archivedGames, key = { it.packageName }) { game ->
        DrxGlassCard(
          accentColor = drxColors.warningAmber,
          modifier = Modifier.fillMaxWidth().testTag("archived_game_card_${game.packageName}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = game.appName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = game.packageName,
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(Modifier.width(8.dp))
            DrxStatusPill(
              text = strings.uninstalledBadge,
              color = drxColors.warningAmber,
              modifier = Modifier.testTag("archived_badge_${game.packageName}"),
            )
          }

          Spacer(Modifier.height(10.dp))
          val playDuration =
            if (game.totalPlayTimeMs > 0L) TimeAndSizeFormatters.formatDurationReadable(game.totalPlayTimeMs, isIndo)
            else strings.lastPlayedNever
          val versionText =
            if (game.lastKnownVersionName.isNotBlank()) {
              val codePart = if (game.lastKnownVersionCode > 0L) " (#${game.lastKnownVersionCode})" else ""
              "v${game.lastKnownVersionName}$codePart"
            } else {
              strings.notAvailableLabel
            }
          val removedAtText =
            if (game.uninstalledAtMs > 0L) TimeAndSizeFormatters.formatDateTimeWithZone(game.uninstalledAtMs, isIndo)
            else strings.notAvailableLabel

          Text(
            text = "${strings.totalPlaytime}: $playDuration • ${game.playCount} ${strings.totalSessions}",
            style = MaterialTheme.typography.labelMedium,
            color = drxColors.neonCyan,
          )
          Spacer(Modifier.height(2.dp))
          Text(
            text =
              if (isIndo) "Versi terakhir: $versionText • Dihapus: $removedAtText"
              else "Last version: $versionText • Removed: $removedAtText",
            style = DrxTypographyTokens.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          if (game.previousNotes.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
              text = "${strings.gameNotesLabel}: ${game.previousNotes}",
              style = MaterialTheme.typography.bodySmall,
              color = drxColors.silver,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(drxColors.secondaryBg.copy(alpha = 0.72f))
                  .padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }

          Spacer(Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            DrxSecondaryButton(
              label = strings.viewGameStatsBtn,
              icon = Icons.Default.BarChart,
              onClick = { onOpenGameStats(game.packageName) },
              modifier = Modifier.weight(1f).testTag("archived_stats_${game.packageName}"),
            )
            DrxSecondaryButton(
              label = strings.gameNotesLabel,
              icon = Icons.Default.EditNote,
              onClick = { onEditNotes(game) },
              modifier = Modifier.weight(1f).testTag("archived_notes_${game.packageName}"),
            )
          }
          Spacer(Modifier.height(8.dp))
          DrxDangerButton(
            label = strings.deleteArchiveBtn,
            icon = Icons.Default.DeleteForever,
            onClick = { pendingDeleteTarget = game },
            modifier = Modifier.fillMaxWidth().testTag("archived_delete_${game.packageName}"),
          )
        }
      }

      if (uninstallHistory.isNotEmpty()) {
        item {
          Spacer(Modifier.height(6.dp))
          DrxSectionHeader(
            title = if (isIndo) "Riwayat Uninstall Permanen" else "Persistent Uninstall History",
            actionLabel = "${uninstallHistory.size}",
          )
        }
        items(uninstallHistory, key = { "hist_${it.id}" }) { entry ->
          DrxGlassCard(
            accentColor = drxColors.electricBlue,
            modifier = Modifier.fillMaxWidth().testTag("uninstall_history_card_${entry.id}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Default.History,
                  contentDescription = null,
                  tint = drxColors.neonCyan,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = entry.appName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = entry.packageName,
                    style = DrxTypographyTokens.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              IconButton(
                onClick = { onDeleteUninstallHistory(entry.id) },
                modifier = Modifier.size(48.dp).testTag("delete_uninstall_history_${entry.id}"),
              ) {
                Icon(
                  imageVector = Icons.Default.DeleteOutline,
                  contentDescription = if (isIndo) "Hapus riwayat" else "Delete history",
                  tint = drxColors.alertCrimson,
                )
              }
            }
            Spacer(Modifier.height(6.dp))
            val durationTxt =
              if (entry.totalPlayTimeMs > 0L) TimeAndSizeFormatters.formatDurationReadable(entry.totalPlayTimeMs, isIndo)
              else strings.lastPlayedNever
            val verTxt =
              if (entry.versionName.isNotBlank()) {
                val c = if (entry.versionCode > 0L) " (#${entry.versionCode})" else ""
                "v${entry.versionName}$c"
              } else {
                strings.notAvailableLabel
              }
            val dateTxt = TimeAndSizeFormatters.formatDateTimeWithZone(entry.uninstalledAtMs, isIndo)
            Text(
              text = "$verTxt • $durationTxt • ${entry.sessionCount} ${strings.totalSessions}",
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.neonCyan,
            )
            Text(
              text = if (isIndo) "Di-uninstall: $dateTxt" else "Uninstalled: $dateTxt",
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (entry.notesSnapshot.isNotBlank()) {
              Spacer(Modifier.height(6.dp))
              Text(
                text = entry.notesSnapshot,
                style = MaterialTheme.typography.bodySmall,
                color = drxColors.silver,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }

  pendingDeleteTarget?.let { target ->
    DrxCustomModal(
      title = strings.deleteArchiveBtn,
      onDismiss = { pendingDeleteTarget = null },
    ) {
      Text(
        text =
          if (isIndo) "Hapus arsip ${target.appName} secara permanen dari DRX? Riwayat catatan versi untuk paket ini akan dibersihkan."
          else "Permanently remove ${target.appName} from Archived Games? Saved archive metadata for this package will be cleared.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(14.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DrxSecondaryButton(
          label = strings.closeLabel,
          onClick = { pendingDeleteTarget = null },
          modifier = Modifier.weight(1f),
        )
        DrxDangerButton(
          label = strings.deleteArchiveBtn,
          icon = Icons.Default.DeleteForever,
          onClick = {
            onDeleteArchive(target)
            pendingDeleteTarget = null
          },
          modifier = Modifier.weight(1f).testTag("confirm_delete_archive_btn"),
        )
      }
    }
  }
}

@Composable
fun UninstallGameConfirmationModal(
  appName: String,
  packageName: String,
  onConfirmUninstall: () -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  DrxCustomModal(
    title = strings.uninstallConfirmTitle,
    onDismiss = onDismiss,
  ) {
    Text(
      text = "$appName ($packageName)",
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
      color = drxColors.neonCyan,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(8.dp))
    Text(
      text = strings.uninstallConfirmBody,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(16.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      DrxSecondaryButton(
        label = strings.closeLabel,
        onClick = onDismiss,
        modifier = Modifier.weight(1f).testTag("uninstall_cancel_btn"),
      )
      DrxDangerButton(
        label = strings.uninstallGameBtn,
        icon = Icons.Default.DeleteOutline,
        onClick = onConfirmUninstall,
        modifier = Modifier.weight(1f).testTag("uninstall_confirm_btn"),
      )
    }
  }
}

@Composable
fun GameNotesEditorModal(
  appName: String,
  initialNotes: String,
  onSave: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  var draftNotes by remember(appName, initialNotes) { mutableStateOf(initialNotes) }

  DrxCustomModal(
    title = "${strings.gameNotesLabel} • $appName",
    onDismiss = onDismiss,
  ) {
    OutlinedTextField(
      value = draftNotes,
      onValueChange = { draftNotes = it },
      placeholder = { Text(strings.gameNotesHint) },
      minLines = 3,
      maxLines = 6,
      shape = RoundedCornerShape(14.dp),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedTextColor = MaterialTheme.colorScheme.onSurface,
          unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
          focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
          unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
          focusedBorderColor = drxColors.neonCyan,
          unfocusedBorderColor = drxColors.glassBorder,
        ),
      modifier = Modifier.fillMaxWidth().testTag("game_notes_input"),
    )
    Spacer(Modifier.height(14.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      DrxSecondaryButton(
        label = strings.closeLabel,
        onClick = onDismiss,
        modifier = Modifier.weight(1f),
      )
      DrxPrimaryButton(
        label = strings.addNote,
        onClick = { onSave(draftNotes.trim()) },
        modifier = Modifier.weight(1f).testTag("game_notes_save_btn"),
      )
    }
  }
}

@Composable
fun GameNotesAndLifecycleCard(
  drxGame: GameEntity?,
  isIndo: Boolean,
  onSaveNotes: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  var showEditor by remember { mutableStateOf(false) }

  DrxGlassCard(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DrxSectionHeader(title = strings.gameNotesLabel, modifier = Modifier.weight(1f))
      if (drxGame != null) {
        DrxSecondaryButton(
          label = if (isIndo) "Ubah" else "Edit",
          icon = Icons.Default.EditNote,
          onClick = { showEditor = true },
          modifier = Modifier.testTag("detail_edit_notes_btn"),
        )
      }
    }
    Spacer(Modifier.height(8.dp))
    val noteBody =
      drxGame?.previousNotes?.takeIf { it.isNotBlank() }
        ?: strings.gameNotesHint
    Text(
      text = noteBody,
      style = MaterialTheme.typography.bodyMedium,
      color =
        if (drxGame?.previousNotes?.isNotBlank() == true) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (drxGame != null) {
      Spacer(Modifier.height(10.dp))
      val firstDetectedLabel =
        if (drxGame.firstDetectedAtMs > 0L) TimeAndSizeFormatters.formatDateTimeWithZone(drxGame.firstDetectedAtMs, isIndo)
        else strings.notAvailableLabel
      val lastKnownVer =
        if (drxGame.lastKnownVersionName.isNotBlank()) "v${drxGame.lastKnownVersionName}"
        else strings.notAvailableLabel
      Text(
        text =
          if (isIndo) "Terdeteksi di DRX: $firstDetectedLabel • Versi tersimpan: $lastKnownVer"
          else "First tracked in DRX: $firstDetectedLabel • Saved version: $lastKnownVer",
        style = DrxTypographyTokens.caption,
        color = drxColors.silver,
      )
      if (drxGame.isArchived && drxGame.uninstalledAtMs > 0L) {
        Spacer(Modifier.height(4.dp))
        Text(
          text =
            if (isIndo) "Diarsipkan (Uninstall): ${TimeAndSizeFormatters.formatDateTimeWithZone(drxGame.uninstalledAtMs, true)}"
            else "Archived (Uninstalled): ${TimeAndSizeFormatters.formatDateTimeWithZone(drxGame.uninstalledAtMs, false)}",
          style = DrxTypographyTokens.caption,
          color = drxColors.warningAmber,
        )
      }
    }
  }

  if (showEditor && drxGame != null) {
    GameNotesEditorModal(
      appName = drxGame.appName,
      initialNotes = drxGame.previousNotes,
      onSave = { updated ->
        onSaveNotes(updated)
        showEditor = false
      },
      onDismiss = { showEditor = false },
    )
  }
}
