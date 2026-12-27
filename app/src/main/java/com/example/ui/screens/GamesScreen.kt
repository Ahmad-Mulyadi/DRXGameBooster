package com.example.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.GameEntity
import com.example.data.db.GameSessionEntity
import com.example.data.model.GameCategory
import com.example.data.model.GameSortOption
import com.example.data.model.GamingProfile
import com.example.data.model.InstalledAppItem
import com.example.data.model.LanguageMode
import com.example.data.model.SystemGameUsageSummary
import com.example.i18n.LocalStrings
import com.example.system.AutoFpsBoostTier
import com.example.system.TimeAndSizeFormatters
import com.example.ui.theme.DrxCustomModal
import com.example.ui.theme.DrxCustomSlider
import com.example.ui.theme.DrxCustomSwitch
import com.example.ui.theme.DrxDangerButton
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
import com.example.ui.viewmodel.DrxMainViewModel
import com.example.ui.viewmodel.UninstallFeedbackStatus
import kotlin.math.roundToInt

@Composable
fun GamesScreen(
  games: List<GameEntity>,
  sessions: List<GameSessionEntity>,
  installedApps: List<InstalledAppItem>,
  isScanning: Boolean,
  isGridView: Boolean,
  viewModel: DrxMainViewModel,
  systemUsageMap: Map<String, SystemGameUsageSummary> = emptyMap(),
  notificationCountsByPackage: Map<String, Int> = emptyMap(),
  onOpenGameStats: (String) -> Unit = {},
  onOpenAutomation: (String) -> Unit = {},
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val activity = LocalActivity.current
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val isIndo = strings.navSettings == "Setelan"
  val archivedGames by viewModel.archivedGames.collectAsStateWithLifecycle()
  val uninstallHistory by viewModel.uninstallHistory.collectAsStateWithLifecycle()
  val uninstallFeedbackBanner by viewModel.uninstallFeedbackBanner.collectAsStateWithLifecycle()

  var showArchivedTab by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf(GameCategory.ALL) }
  var favoritesOnly by remember { mutableStateOf(false) }
  var sortOption by remember { mutableStateOf(GameSortOption.PLAYTIME_DESC) }
  var showAddModal by remember { mutableStateOf(false) }
  var appSearchQuery by remember { mutableStateOf("") }
  var selectedGameForDetails by remember { mutableStateOf<GameEntity?>(null) }
  var pendingUninstallConfirmGame by remember { mutableStateOf<GameEntity?>(null) }
  var pendingUninstallPkg by remember { mutableStateOf<String?>(null) }
  var notesEditorGame by remember { mutableStateOf<GameEntity?>(null) }

  val uninstallLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      pendingUninstallPkg?.let { pkg ->
        viewModel.onGameUninstallReturned(pkg)
      }
      pendingUninstallPkg = null
    }

  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
          val pending = pendingUninstallPkg
          if (pending != null) {
            viewModel.onGameUninstallReturned(pending)
            pendingUninstallPkg = null
          } else {
            viewModel.reconcileInstalledPackages()
          }
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Keep selected detail game synced with DB updates
  val activeDetailGame =
    selectedGameForDetails?.let { cur ->
      games.find { it.packageName == cur.packageName }
    }

  val playtimeByPkg =
    remember(games, sessions, systemUsageMap) {
      val sessMap = sessions.groupBy { it.gamePackageName }
      games.associate { g ->
        val drxTotal = maxOf(g.totalPlayTimeMs, sessMap[g.packageName].orEmpty().sumOf { it.durationMs })
        val sysTotal = systemUsageMap[g.packageName]?.last30DaysMs ?: 0L
        g.packageName to maxOf(drxTotal, sysTotal)
      }
    }

  val lastPlayedByPkg =
    remember(games, sessions, systemUsageMap) {
      val sessMap = sessions.groupBy { it.gamePackageName }
      games.associate { g ->
        val drxLast = maxOf(g.lastPlayedAt, sessMap[g.packageName].orEmpty().maxOfOrNull { it.endedAt } ?: 0L)
        val sysLast = systemUsageMap[g.packageName]?.lastTimeUsedMs ?: 0L
        g.packageName to maxOf(drxLast, sysLast)
      }
    }

  val recentlyPlayedGames =
    remember(games, sessions, lastPlayedByPkg) {
      games
        .filter { (lastPlayedByPkg[it.packageName] ?: 0L) > 0L }
        .sortedByDescending { lastPlayedByPkg[it.packageName] ?: 0L }
        .take(6)
    }

  val filteredGames =
    remember(games, searchQuery, selectedCategory, favoritesOnly, sortOption, playtimeByPkg, lastPlayedByPkg) {
      val filtered =
        games.filter { g ->
          val matchesQuery =
            searchQuery.isBlank() ||
              g.appName.contains(searchQuery, ignoreCase = true) ||
              g.packageName.contains(searchQuery, ignoreCase = true)
          val matchesCat =
            selectedCategory == GameCategory.ALL ||
              g.category.equals(selectedCategory.id, ignoreCase = true)
          val matchesFav = !favoritesOnly || g.isFavorite
          matchesQuery && matchesCat && matchesFav
        }
      when (sortOption) {
        GameSortOption.NAME_ASC -> filtered.sortedBy { it.appName.lowercase() }
        GameSortOption.PLAYTIME_DESC ->
          filtered.sortedWith(
            compareByDescending<GameEntity> { playtimeByPkg[it.packageName] ?: 0L }
              .thenBy { it.appName.lowercase() }
          )
        GameSortOption.LAST_PLAYED_DESC ->
          filtered.sortedWith(
            compareByDescending<GameEntity> { lastPlayedByPkg[it.packageName] ?: 0L }
              .thenBy { it.appName.lowercase() }
          )
      }
    }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(horizontal = 16.dp, vertical = 14.dp)
  ) {
    DrxScreenHeader(
      title = strings.gameLibraryTitle,
      subtitle = "${games.size} Titles • DRX Aether Library",
      trailing = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = { viewModel.setGamesGridView(!isGridView) },
            modifier = Modifier.size(48.dp).testTag("toggle_games_layout_button"),
          ) {
            Icon(
              imageVector = if (isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
              contentDescription = "Toggle Grid/List",
              tint = drxColors.silver,
            )
          }
          IconButton(
            onClick = { viewModel.scanInstalledGames(autoSeed = true) },
            modifier = Modifier.size(48.dp).testTag("scan_games_button"),
          ) {
            if (isScanning) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = drxColors.neonCyan)
            } else {
              Icon(Icons.Default.Refresh, contentDescription = strings.scanGamesBtn, tint = drxColors.neonCyan)
            }
          }
          Spacer(Modifier.width(4.dp))
          DrxPrimaryButton(
            label = strings.addGameManualBtn,
            icon = Icons.Default.Add,
            onClick = {
              viewModel.scanInstalledGames(autoSeed = false)
              showAddModal = true
            },
            modifier = Modifier.height(48.dp).testTag("add_game_manual_button"),
          )
        }
      },
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      DrxFilterPill(
        label = "${strings.activeGamesTab} (${games.size})",
        selected = !showArchivedTab,
        onClick = { showArchivedTab = false },
        modifier = Modifier.weight(1f).testTag("games_tab_active"),
      )
      DrxFilterPill(
        label = "${strings.archivedGamesTab} (${archivedGames.size})",
        selected = showArchivedTab,
        onClick = { showArchivedTab = true },
        modifier = Modifier.weight(1f).testTag("games_tab_archived"),
      )
    }

    Spacer(Modifier.height(10.dp))

    uninstallFeedbackBanner?.let { banner ->
      val isSuccess = banner.status == UninstallFeedbackStatus.SUCCESS_ARCHIVED
      DrxNotificationBanner(
        title = banner.appName,
        body = banner.detail,
        accentColor = if (isSuccess) drxColors.optimalGreen else drxColors.warningAmber,
        icon = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
        onDismiss = { viewModel.dismissUninstallFeedbackBanner() },
        modifier = Modifier.padding(bottom = 10.dp).testTag("uninstall_feedback_banner"),
      )
    }

    if (showArchivedTab) {
      val filteredArchived =
        remember(archivedGames, searchQuery) {
          if (searchQuery.isBlank()) archivedGames
          else archivedGames.filter {
            it.appName.contains(searchQuery, ignoreCase = true) ||
              it.packageName.contains(searchQuery, ignoreCase = true)
          }
        }
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text(strings.searchGamesPlaceholder) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = drxColors.neonCyan) },
        singleLine = true,
        shape = RoundedCornerShape(50),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            focusedBorderColor = drxColors.neonCyan,
            unfocusedBorderColor = drxColors.glassBorder,
            focusedContainerColor = drxColors.elevatedSurface.copy(alpha = 0.85f),
            unfocusedContainerColor = drxColors.cardSurface.copy(alpha = 0.88f),
          ),
        modifier = Modifier.fillMaxWidth().testTag("search_archived_games_input"),
      )
      Spacer(Modifier.height(10.dp))
      GamesArchiveSection(
        archivedGames = filteredArchived,
        isIndo = isIndo,
        onOpenGameStats = onOpenGameStats,
        onEditNotes = { notesEditorGame = it },
        onDeleteArchive = { viewModel.deleteArchivedGame(it.packageName) },
        modifier = Modifier.fillMaxSize(),
        uninstallHistory = uninstallHistory,
        onDeleteUninstallHistory = { viewModel.deleteUninstallHistoryEntry(it) },
      )
    } else {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text(strings.searchGamesPlaceholder) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = drxColors.neonCyan) },
        singleLine = true,
        shape = RoundedCornerShape(50),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            focusedBorderColor = drxColors.neonCyan,
            unfocusedBorderColor = drxColors.glassBorder,
            focusedContainerColor = drxColors.elevatedSurface.copy(alpha = 0.85f),
            unfocusedContainerColor = drxColors.cardSurface.copy(alpha = 0.88f),
          ),
        modifier = Modifier.fillMaxWidth().testTag("search_games_input"),
      )

    Spacer(Modifier.height(10.dp))

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      item {
        DrxFilterPill(
          label = strings.favoritesOnly,
          selected = favoritesOnly,
          onClick = { favoritesOnly = !favoritesOnly },
        )
      }
      items(GameCategory.entries) { cat ->
        DrxFilterPill(
          label = cat.name.replace('_', ' '),
          selected = selectedCategory == cat,
          onClick = { selectedCategory = cat },
        )
      }
    }

    Spacer(Modifier.height(8.dp))

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      val sorts =
        listOf(
          GameSortOption.PLAYTIME_DESC to strings.sortByPlaytime,
          GameSortOption.LAST_PLAYED_DESC to strings.sortByLastPlayed,
          GameSortOption.NAME_ASC to strings.sortByName,
        )
      items(sorts) { (opt, label) ->
        DrxFilterPill(
          label = label,
          selected = sortOption == opt,
          onClick = { sortOption = opt },
          modifier = Modifier.testTag("sort_pill_${opt.id}"),
        )
      }
    }

    Spacer(Modifier.height(12.dp))

    if (recentlyPlayedGames.isNotEmpty() && searchQuery.isBlank()) {
      DrxSectionHeader(title = strings.recentlyPlayedTitle)
      Spacer(Modifier.height(8.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(recentlyPlayedGames, key = { "rec_${it.packageName}" }) { recent ->
          val iconBmp = remember(recent.packageName) { viewModel.loadAppIcon(recent.packageName) }
          DrxGlassCard(
            onClick = { selectedGameForDetails = recent },
            contentPadding = PaddingValues(10.dp),
            modifier = Modifier.width(138.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (iconBmp != null) {
                Image(
                  bitmap = iconBmp,
                  contentDescription = recent.appName,
                  modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
                )
              } else {
                Icon(Icons.Default.SportsEsports, contentDescription = recent.appName, tint = drxColors.neonCyan, modifier = Modifier.size(32.dp))
              }
              Spacer(Modifier.width(8.dp))
              Text(
                text = recent.appName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
      Spacer(Modifier.height(12.dp))
    }

    if (filteredGames.isEmpty()) {
      DrxGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Icon(
            Icons.Default.SportsEsports,
            contentDescription = null,
            tint = drxColors.electricBlue,
            modifier = Modifier.size(42.dp),
          )
          Spacer(Modifier.height(8.dp))
          Text(
            text = strings.noGamesYet,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      AnimatedContent(targetState = isGridView, label = "games_layout_switch") { grid ->
        if (grid) {
          LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 158.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
          ) {
            items(filteredGames, key = { it.packageName }) { game ->
              GameGridCard(
                game = game,
                playtimeMs = playtimeByPkg[game.packageName] ?: 0L,
                lastPlayedMs = lastPlayedByPkg[game.packageName] ?: 0L,
                notifCount = notificationCountsByPackage[game.packageName] ?: 0,
                isIndo = isIndo,
                viewModel = viewModel,
                onOpenDetails = { selectedGameForDetails = game },
                onOpenStats = { onOpenGameStats(game.packageName) },
                onPlay = { viewModel.requestLaunchWithPreGameCheck(game, activity) },
              )
            }
          }
        } else {
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
          ) {
            items(filteredGames, key = { it.packageName }) { game ->
              GameListCard(
                game = game,
                playtimeMs = playtimeByPkg[game.packageName] ?: 0L,
                lastPlayedMs = lastPlayedByPkg[game.packageName] ?: 0L,
                notifCount = notificationCountsByPackage[game.packageName] ?: 0,
                isIndo = isIndo,
                viewModel = viewModel,
                onOpenDetails = { selectedGameForDetails = game },
                onOpenStats = { onOpenGameStats(game.packageName) },
                onPlay = { viewModel.requestLaunchWithPreGameCheck(game, activity) },
              )
            }
          }
        }
      }
    }
    }
  }

  // Animated Game Details Modal
  if (activeDetailGame != null) {
    val game = activeDetailGame
    val iconBmp = remember(game.packageName) { viewModel.loadAppIcon(game.packageName) }
    val currentProf =
      GamingProfile.entries.find { it.id == game.profileName } ?: GamingProfile.BALANCED
    val currentCat =
      GameCategory.entries.find { it.id.equals(game.category, ignoreCase = true) } ?: GameCategory.CUSTOM
    val totalMins = (game.totalPlayTimeMs / 60_000L).coerceAtLeast(0L)

    var editProfile by remember(game.packageName, game.profileName) { mutableStateOf(currentProf) }
    var editTargetFps by remember(game.packageName, game.targetFpsOverride) { mutableIntStateOf(game.targetFpsOverride) }
    var editAutoFpsBoost by remember(game.packageName, game.autoFpsBoostEnabled) { mutableStateOf(game.autoFpsBoostEnabled) }
    var editBoostTier by remember(game.packageName, game.customBoostTier) { mutableStateOf(game.customBoostTier) }
    var editCustomBrightness by remember(game.packageName, game.customBrightnessPercent) { mutableIntStateOf(game.customBrightnessPercent) }
    var editCustomDnd by remember(game.packageName, game.customDndEnabled) { mutableStateOf(game.customDndEnabled) }
    var editHighRefresh by remember(game.packageName, game.customPreferHighRefresh) { mutableStateOf(game.customPreferHighRefresh) }
    var editHudStyle by remember(game.packageName, game.customHudStyle) { mutableStateOf(game.customHudStyle.ifBlank { "follow_theme" }) }
    var editVisibleStats by remember(game.packageName, game.customVisibleStatsCsv) {
      mutableStateOf(
        game.customVisibleStatsCsv
          .split(",")
          .map { it.trim() }
          .filter { it.isNotBlank() }
          .ifEmpty { listOf("FPS", "CPU", "RAM", "BATTERY", "TEMP", "NETWORK") }
          .toSet()
      )
    }
    var editHudAlpha by remember(game.packageName, game.customHudAlpha) { mutableFloatStateOf(game.customHudAlpha) }
    var editMonitoringIntensity by remember(game.packageName, game.customMonitoringIntensity) {
      mutableStateOf(game.customMonitoringIntensity.ifBlank { "balanced" })
    }
    var editNotificationsEnabled by remember(game.packageName, game.customNotificationsEnabled) {
      mutableStateOf(game.customNotificationsEnabled)
    }
    var editShortcutsCsv by remember(game.packageName, game.customShortcutPackagesCsv) {
      mutableStateOf(game.customShortcutPackagesCsv)
    }

    DrxCustomModal(
      title = strings.gameDetailsTitle,
      onDismiss = { selectedGameForDetails = null },
    ) {
      Column(
        modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (iconBmp != null) {
            Image(
              bitmap = iconBmp,
              contentDescription = game.appName,
              modifier = Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)),
            )
          } else {
            Icon(
              Icons.Default.SportsEsports,
              contentDescription = game.appName,
              tint = drxColors.electricBlue,
              modifier = Modifier.size(54.dp),
            )
          }
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              game.appName,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              game.packageName,
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            val detailNotifs = notificationCountsByPackage[game.packageName] ?: 0
            DrxStatusPill(
              text = "${game.playCount} Sessions • ${totalMins} min" + if (detailNotifs > 0) " • $detailNotifs Notifs" else "",
              color = drxColors.neonCyan,
            )
          }
        }

        Spacer(Modifier.height(14.dp))
        Text(strings.selectProfile, style = MaterialTheme.typography.titleSmall, color = drxColors.silver)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(GamingProfile.entries) { prof ->
            DrxFilterPill(
              label = strings.profileName(prof),
              selected = editProfile == prof,
              onClick = {
                editProfile = prof
                viewModel.updateGameProfile(game.packageName, prof)
              },
            )
          }
        }

        Spacer(Modifier.height(12.dp))
        Text(strings.selectCategory, style = MaterialTheme.typography.titleSmall, color = drxColors.silver)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(GameCategory.entries.filter { it != GameCategory.ALL }) { cat ->
            DrxFilterPill(
              label = cat.name.replace('_', ' '),
              selected = currentCat == cat,
              onClick = { viewModel.updateGameCategory(game.packageName, cat) },
            )
          }
        }

        Spacer(Modifier.height(14.dp))
        DrxHairlineDivider()
        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.customGameProfileTitle,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = drxColors.neonCyan,
          )
          DrxStatusPill(text = strings.autoFpsAntiCheatBadge, color = drxColors.optimalGreen)
        }
        Spacer(Modifier.height(8.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(strings.autoFpsBoosterTitle, style = MaterialTheme.typography.bodyMedium)
          DrxCustomSwitch(
            checked = editAutoFpsBoost,
            onCheckedChange = { editAutoFpsBoost = it },
            modifier = Modifier.testTag("game_profile_auto_fps_switch"),
          )
        }

        Spacer(Modifier.height(8.dp))
        Text(strings.autoFpsTargetLabel, style = MaterialTheme.typography.labelMedium, color = drxColors.silver)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          val fpsOptions = listOf(0 to "Auto", 60 to "60 FPS", 90 to "90 FPS", 120 to "120 FPS")
          items(fpsOptions) { (fpsVal, label) ->
            DrxFilterPill(
              label = label,
              selected = editTargetFps == fpsVal,
              onClick = { editTargetFps = fpsVal },
              modifier = Modifier.testTag("game_profile_fps_$fpsVal"),
            )
          }
        }

        Spacer(Modifier.height(8.dp))
        Text(strings.customBoostTierLabel, style = MaterialTheme.typography.labelMedium, color = drxColors.silver)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          val tiers =
            listOf(
              AutoFpsBoostTier.BALANCED.id to "Balanced",
              AutoFpsBoostTier.COMPETITIVE.id to "Competitive",
              AutoFpsBoostTier.MAX_STABILITY.id to "Max Stability",
            )
          items(tiers) { (tierId, tierLabel) ->
            DrxFilterPill(
              label = tierLabel,
              selected = editBoostTier == tierId,
              onClick = { editBoostTier = tierId },
              modifier = Modifier.testTag("game_profile_tier_$tierId"),
            )
          }
        }

        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(strings.customBrightnessOverrideLabel, style = MaterialTheme.typography.bodySmall)
          Text(
            text = if (editCustomBrightness in 10..100) "$editCustomBrightness%" else "Auto",
            style = DrxTypographyTokens.numericReadout,
            color = drxColors.neonCyan,
          )
        }
        DrxCustomSlider(
          value = if (editCustomBrightness in 10..100) editCustomBrightness.toFloat() else 0f,
          onValueChange = { v ->
            val rounded = v.roundToInt()
            editCustomBrightness = if (rounded < 10) -1 else rounded.coerceIn(10, 100)
          },
          valueRange = 0f..100f,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(strings.customDndLabel, style = MaterialTheme.typography.bodySmall)
          DrxCustomSwitch(checked = editCustomDnd, onCheckedChange = { editCustomDnd = it })
        }
        Spacer(Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(strings.customHighRefreshLabel, style = MaterialTheme.typography.bodySmall)
          DrxCustomSwitch(checked = editHighRefresh, onCheckedChange = { editHighRefresh = it })
        }

        Spacer(Modifier.height(8.dp))
        Text(
          text = if (isIndo) "Gaya Floating HUD Per-Game" else "Per-Game Floating HUD Style",
          style = MaterialTheme.typography.labelMedium,
          color = drxColors.silver,
        )
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          val hudStyles =
            listOf(
              "follow_theme" to (if (isIndo) "Ikuti Tema" else "Follow Theme"),
              "drx_glass" to "DRX Glass",
              "cyber_grid" to "Cyber Grid",
              "minimal_hud" to "Minimal",
            )
          items(hudStyles) { (id, lbl) ->
            DrxFilterPill(
              label = lbl,
              selected = editHudStyle == id,
              onClick = { editHudStyle = id },
              modifier = Modifier.testTag("game_profile_hud_style_$id"),
            )
          }
        }

        Spacer(Modifier.height(8.dp))
        Text(
          text = if (isIndo) "Metrik Terlihat di HUD" else "Visible HUD Metrics",
          style = MaterialTheme.typography.labelMedium,
          color = drxColors.silver,
        )
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          val allMetrics = listOf("FPS", "CPU", "RAM", "BATTERY", "TEMP", "NETWORK")
          items(allMetrics) { stat ->
            val checked = stat in editVisibleStats
            DrxFilterPill(
              label = stat,
              selected = checked,
              onClick = {
                val next = editVisibleStats.toMutableSet()
                if (checked && next.size > 1) next.remove(stat) else next.add(stat)
                editVisibleStats = next
              },
              modifier = Modifier.testTag("game_profile_stat_$stat"),
            )
          }
        }

        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (isIndo) "Transparansi HUD Kustom" else "Custom HUD Transparency",
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            text = if (editHudAlpha in 0.55f..1.0f) "${(editHudAlpha * 100f).roundToInt()}%" else "Auto",
            style = MaterialTheme.typography.labelMedium,
            color = drxColors.neonCyan,
          )
        }
        DrxCustomSlider(
          value = if (editHudAlpha in 0.55f..1.0f) editHudAlpha else 0.50f,
          onValueChange = { v ->
            editHudAlpha = if (v < 0.54f) -1f else v.coerceIn(0.55f, 1.0f)
          },
          valueRange = 0.50f..1.0f,
        )

        Spacer(Modifier.height(6.dp))
        Text(
          text = if (isIndo) "Intensitas Pemantauan" else "Monitoring Intensity",
          style = MaterialTheme.typography.labelMedium,
          color = drxColors.silver,
        )
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          val intensities =
            listOf(
              "low" to (if (isIndo) "Hemat" else "Low"),
              "balanced" to (if (isIndo) "Seimbang" else "Balanced"),
              "high" to (if (isIndo) "Tinggi" else "High"),
            )
          items(intensities) { (id, lbl) ->
            DrxFilterPill(
              label = lbl,
              selected = editMonitoringIntensity == id,
              onClick = { editMonitoringIntensity = id },
              modifier = Modifier.testTag("game_profile_intensity_$id"),
            )
          }
        }

        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (isIndo) "Notifikasi Game Saat Sesi" else "Session Notifications Toggle",
            style = MaterialTheme.typography.bodySmall,
          )
          DrxCustomSwitch(
            checked = editNotificationsEnabled,
            onCheckedChange = { editNotificationsEnabled = it },
          )
        }

        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
          value = editShortcutsCsv,
          onValueChange = { editShortcutsCsv = it },
          label = {
            Text(
              if (isIndo) "Pintasan Cepat (opsional, pisah koma)" else "Quick Shortcuts (optional comma-separated)",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("game_profile_shortcuts_input"),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = drxColors.neonCyan,
            unfocusedBorderColor = drxColors.glassBorder,
          ),
        )

        Spacer(Modifier.height(10.dp))
        DrxSecondaryButton(
          label = strings.saveGameProfileBtn,
          icon = Icons.Default.Tune,
          onClick = {
            viewModel.updateFullGameProfile(
              packageName = game.packageName,
              profile = editProfile,
              targetFpsOverride = editTargetFps,
              autoFpsBoostEnabled = editAutoFpsBoost,
              customBoostTier = editBoostTier,
              customBrightnessPercent = editCustomBrightness,
              customDndEnabled = editCustomDnd,
              customImmersiveMode = game.customImmersiveMode,
              customPreferHighRefresh = editHighRefresh,
              customHudStyle = editHudStyle,
              customVisibleStatsCsv = editVisibleStats.joinToString(","),
              customHudAlpha = editHudAlpha,
              customMonitoringIntensity = editMonitoringIntensity,
              customNotificationsEnabled = editNotificationsEnabled,
              customShortcutPackagesCsv = editShortcutsCsv.trim(),
            )
          },
          modifier = Modifier.fillMaxWidth().testTag("save_game_custom_profile_btn"),
        )

        Spacer(Modifier.height(14.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DrxSecondaryButton(
            label = if (game.isFavorite) "★ Fav" else "Fav",
            icon = if (game.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            onClick = { viewModel.toggleFavorite(game.packageName) },
            modifier = Modifier.weight(1f),
          )
          DrxSecondaryButton(
            label = strings.removeGame,
            icon = Icons.Default.DeleteOutline,
            onClick = {
              viewModel.removeGame(game.packageName)
              selectedGameForDetails = null
            },
            modifier = Modifier.weight(1f).testTag("game_details_remove_btn"),
          )
        }

        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DrxSecondaryButton(
            label = strings.gameNotesLabel,
            icon = Icons.Default.EditNote,
            onClick = { notesEditorGame = game },
            modifier = Modifier.weight(1f).testTag("game_details_notes_btn"),
          )
          DrxDangerButton(
            label = strings.uninstallGameBtn,
            icon = Icons.Default.DeleteForever,
            onClick = { pendingUninstallConfirmGame = game },
            modifier = Modifier.weight(1f).testTag("game_details_uninstall_btn"),
          )
        }

        Spacer(Modifier.height(10.dp))
        DrxSecondaryButton(
          label = strings.viewGameStatsBtn,
          icon = Icons.Default.BarChart,
          onClick = {
            selectedGameForDetails = null
            onOpenGameStats(game.packageName)
          },
          modifier = Modifier.fillMaxWidth().testTag("view_game_stats_${game.packageName}"),
        )

        Spacer(Modifier.height(10.dp))
        DrxSecondaryButton(
          label = strings.profileAutomationTitle,
          icon = Icons.Default.Tune,
          onClick = {
            selectedGameForDetails = null
            onOpenAutomation(game.packageName)
          },
          modifier = Modifier.fillMaxWidth().testTag("details_automation_${game.packageName}"),
        )

        Spacer(Modifier.height(10.dp))
        DrxPrimaryButton(
          label = strings.boostAndPlayBtn,
          icon = Icons.Default.PlayArrow,
          onClick = {
            selectedGameForDetails = null
            viewModel.requestLaunchWithPreGameCheck(game, activity)
          },
          modifier = Modifier.fillMaxWidth().testTag("details_boost_play_${game.packageName}"),
        )
      }
    }
  }

  pendingUninstallConfirmGame?.let { target ->
    UninstallGameConfirmationModal(
      appName = target.appName,
      packageName = target.packageName,
      onConfirmUninstall = {
        pendingUninstallConfirmGame = null
        selectedGameForDetails = null
        pendingUninstallPkg = target.packageName
        viewModel.markPendingUninstallLaunch(target.packageName)
        runCatching {
          val intent = viewModel.tweaksManager.buildUninstallIntent(target.packageName)
          uninstallLauncher.launch(intent)
        }.onFailure {
          val fallbackStarted =
            runCatching {
              val fallback = viewModel.tweaksManager.buildUninstallIntent(target.packageName).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
              }
              context.startActivity(fallback)
              true
            }.getOrDefault(false)
          if (!fallbackStarted) {
            pendingUninstallPkg = null
            viewModel.reportUninstallLaunchFailed(target.packageName, target.appName)
          }
        }
      },
      onDismiss = { pendingUninstallConfirmGame = null },
    )
  }

  notesEditorGame?.let { target ->
    GameNotesEditorModal(
      appName = target.appName,
      initialNotes = target.previousNotes,
      onSave = { updatedNotes ->
        viewModel.updateGameNotes(target.packageName, updatedNotes)
        notesEditorGame = null
      },
      onDismiss = { notesEditorGame = null },
    )
  }

  // Add Installed App Modal
  if (showAddModal) {
    val existingPackages = remember(games) { games.map { it.packageName }.toSet() }
    var likelyGamesOnly by remember { mutableStateOf(false) }
    val availableApps =
      remember(installedApps, existingPackages, appSearchQuery, likelyGamesOnly) {
        installedApps.filter { app ->
          !existingPackages.contains(app.packageName) &&
            (!likelyGamesOnly || app.isLikelyGame) &&
            (appSearchQuery.isBlank() ||
              app.appName.contains(appSearchQuery, ignoreCase = true) ||
              app.packageName.contains(appSearchQuery, ignoreCase = true))
        }
      }

    DrxCustomModal(
      title = strings.addAppsSheetTitle,
      onDismiss = { showAddModal = false },
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DrxFilterPill(
          label = strings.filterAllAppsLabel,
          selected = !likelyGamesOnly,
          onClick = { likelyGamesOnly = false },
        )
        DrxFilterPill(
          label = strings.filterLikelyGamesLabel,
          selected = likelyGamesOnly,
          onClick = { likelyGamesOnly = true },
        )
      }
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(
        value = appSearchQuery,
        onValueChange = { appSearchQuery = it },
        placeholder = { Text(strings.searchGamesPlaceholder) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            focusedBorderColor = drxColors.neonCyan,
            unfocusedBorderColor = drxColors.glassBorder,
          ),
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(Modifier.height(10.dp))
      LazyColumn(
        modifier = Modifier.height(320.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(availableApps, key = { it.packageName }) { app ->
          val iconBmp = remember(app.packageName) { viewModel.loadAppIcon(app.packageName) }
          DrxGlassCard(
            onClick = {
              viewModel.addGameManually(app, app.suggestedCategory)
              showAddModal = false
            },
            contentPadding = PaddingValues(12.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (iconBmp != null) {
                Image(
                  bitmap = iconBmp,
                  contentDescription = app.appName,
                  modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)),
                )
              } else {
                Icon(
                  Icons.Default.SportsEsports,
                  contentDescription = app.appName,
                  tint = drxColors.electricBlue,
                  modifier = Modifier.size(38.dp),
                )
              }
              Spacer(Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(app.appName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                  app.packageName,
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (app.isLikelyGame) {
                DrxStatusPill(text = "GAME", color = drxColors.optimalGreen)
                Spacer(Modifier.width(6.dp))
              }
              Icon(Icons.Default.Add, contentDescription = strings.addGameManualBtn, tint = drxColors.neonCyan)
            }
          }
        }
      }
    }
  }
}

@Composable
fun DrxFilterPill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val drxColors = LocalDrxColors.current
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(50),
    color =
      if (selected) drxColors.electricBlue.copy(alpha = 0.24f)
      else drxColors.secondaryBg.copy(alpha = 0.85f),
    contentColor = if (selected) drxColors.iceBlue else MaterialTheme.colorScheme.onSurfaceVariant,
    border =
      BorderStroke(
        1.dp,
        if (selected) drxColors.neonCyan.copy(alpha = 0.72f) else drxColors.glassBorder,
      ),
    modifier = modifier.height(36.dp),
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) drxColors.iceBlue else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun GameListCard(
  game: GameEntity,
  playtimeMs: Long,
  lastPlayedMs: Long,
  notifCount: Int,
  isIndo: Boolean,
  viewModel: DrxMainViewModel,
  onOpenDetails: () -> Unit,
  onOpenStats: () -> Unit,
  onPlay: () -> Unit,
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val iconBmp = remember(game.packageName) { viewModel.loadAppIcon(game.packageName) }

  DrxGlassCard(
    accentColor = drxColors.electricBlue,
    highlighted = game.isFavorite,
    onClick = onOpenDetails,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (iconBmp != null) {
        Image(
          bitmap = iconBmp,
          contentDescription = game.appName,
          modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
        )
      } else {
        Icon(
          imageVector = Icons.Default.SportsEsports,
          contentDescription = game.appName,
          tint = drxColors.electricBlue,
          modifier = Modifier.size(48.dp),
        )
      }
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = game.appName,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val prof = GamingProfile.entries.find { it.id == game.profileName } ?: GamingProfile.BALANCED
        val playtimeLabel =
          if (playtimeMs > 0L) TimeAndSizeFormatters.formatDurationReadable(playtimeMs, isIndo)
          else strings.lastPlayedNever
        val fpsTag =
          if (game.autoFpsBoostEnabled) {
            if (game.targetFpsOverride > 0) " • ${game.targetFpsOverride} FPS" else " • Auto FPS"
          } else ""
        Text(
          text = "${strings.profileName(prof)}$fpsTag • $playtimeLabel",
          style = MaterialTheme.typography.labelMedium,
          color = drxColors.neonCyan,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val lastPlayedText =
          if (lastPlayedMs > 0L) TimeAndSizeFormatters.formatDate(lastPlayedMs, isIndo)
          else strings.lastPlayedNever
        val notifSuffix = if (notifCount > 0) " • $notifCount Notifs" else ""
        Text(
          text = "${game.category.uppercase()} • $lastPlayedText$notifSuffix",
          style = DrxTypographyTokens.caption,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      IconButton(
        onClick = onOpenStats,
        modifier = Modifier.size(48.dp).testTag("card_stats_list_${game.packageName}"),
      ) {
        Icon(Icons.Default.BarChart, contentDescription = strings.viewGameStatsBtn, tint = drxColors.neonCyan)
      }
      IconButton(onClick = onOpenDetails, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Default.Tune, contentDescription = strings.gameDetailsTitle, tint = drxColors.silver)
      }
      IconButton(onClick = { viewModel.toggleFavorite(game.packageName) }, modifier = Modifier.size(48.dp)) {
        Icon(
          imageVector = if (game.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
          contentDescription = strings.favoritesOnly,
          tint = if (game.isFavorite) drxColors.alertCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(Modifier.height(10.dp))
    DrxPrimaryButton(
      label = strings.playBtn,
      icon = Icons.Default.PlayArrow,
      onClick = onPlay,
      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("play_game_${game.packageName}"),
    )
  }
}

@Composable
private fun GameGridCard(
  game: GameEntity,
  playtimeMs: Long,
  lastPlayedMs: Long,
  notifCount: Int,
  isIndo: Boolean,
  viewModel: DrxMainViewModel,
  onOpenDetails: () -> Unit,
  onOpenStats: () -> Unit,
  onPlay: () -> Unit,
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val iconBmp = remember(game.packageName) { viewModel.loadAppIcon(game.packageName) }

  DrxGlassCard(
    accentColor = drxColors.electricBlue,
    highlighted = game.isFavorite,
    onClick = onOpenDetails,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      if (iconBmp != null) {
        Image(
          bitmap = iconBmp,
          contentDescription = game.appName,
          modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
        )
      } else {
        Icon(
          imageVector = Icons.Default.SportsEsports,
          contentDescription = game.appName,
          tint = drxColors.electricBlue,
          modifier = Modifier.size(48.dp),
        )
      }
      IconButton(onClick = { viewModel.toggleFavorite(game.packageName) }, modifier = Modifier.size(42.dp)) {
        Icon(
          imageVector = if (game.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
          contentDescription = strings.favoritesOnly,
          tint = if (game.isFavorite) drxColors.alertCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
    }
    Spacer(Modifier.height(10.dp))
    Text(
      text = game.appName,
      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    val prof = GamingProfile.entries.find { it.id == game.profileName } ?: GamingProfile.BALANCED
    val playText =
      if (playtimeMs > 0L) " • ${TimeAndSizeFormatters.formatDurationReadable(playtimeMs, isIndo)}"
      else ""
    Text(
      text = "${strings.profileName(prof)}$playText",
      style = MaterialTheme.typography.labelMedium,
      color = drxColors.neonCyan,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(top = 2.dp),
    )
    val lastText =
      if (lastPlayedMs > 0L) TimeAndSizeFormatters.formatDate(lastPlayedMs, isIndo)
      else strings.lastPlayedNever
    val notifGrid = if (notifCount > 0) " • $notifCount Notifs" else ""
    Text(
      text = "$lastText$notifGrid",
      style = DrxTypographyTokens.caption,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DrxPrimaryButton(
        label = strings.playBtn,
        icon = Icons.Default.PlayArrow,
        onClick = onPlay,
        modifier = Modifier.weight(1f).height(38.dp).testTag("play_grid_${game.packageName}"),
      )
      IconButton(
        onClick = onOpenStats,
        modifier = Modifier.size(38.dp).testTag("card_stats_grid_${game.packageName}"),
      ) {
        Icon(Icons.Default.BarChart, contentDescription = strings.viewGameStatsBtn, tint = drxColors.neonCyan, modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = onOpenDetails, modifier = Modifier.size(38.dp)) {
        Icon(Icons.Default.Tune, contentDescription = strings.gameDetailsTitle, tint = drxColors.silver, modifier = Modifier.size(18.dp))
      }
    }
  }
}
