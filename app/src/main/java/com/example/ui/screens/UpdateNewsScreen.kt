package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.DrxUpdateCatalog
import com.example.data.model.DrxUpdateHeroRegistry
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.InfoLiveFeedBuilder
import com.example.data.model.InfoLiveFilter
import com.example.data.model.InfoLiveItem
import com.example.data.model.LanguageMode
import com.example.i18n.LocalStrings
import com.example.system.TimeAndSizeFormatters
import com.example.system.UpdatePolicyEngine
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxAiViewModel
import com.example.ui.viewmodel.DrxMainViewModel
import com.example.ui.viewmodel.DrxUpdateViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateNewsScreen(
  updateViewModel: DrxUpdateViewModel,
  mainViewModel: DrxMainViewModel? = null,
  aiViewModel: DrxAiViewModel? = null,
  initialFilter: InfoLiveFilter = InfoLiveFilter.ALL,
  onOpenUpdateCenter: () -> Unit = {},
  onOpenAnnouncementSettings: (() -> Unit)? = null,
  onOpenRoute: (String) -> Unit = {},
  onOpenExternalUrl: (String) -> Unit = {},
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val scope = rememberCoroutineScope()

  val prefs by updateViewModel.userPrefs.collectAsStateWithLifecycle()
  val uiState by updateViewModel.uiState.collectAsStateWithLifecycle()
  val isIndo = prefs.language == LanguageMode.INDONESIAN

  val telemetryState = mainViewModel?.telemetry?.collectAsStateWithLifecycle()?.value
  val permissionStates = mainViewModel?.permissionStates?.collectAsStateWithLifecycle()?.value.orEmpty()
  val overlayStatus = mainViewModel?.floatingOverlayStatus?.collectAsStateWithLifecycle()?.value
  val sessions = mainViewModel?.allSessions?.collectAsStateWithLifecycle()?.value.orEmpty()
  val remoteAnnouncements = mainViewModel?.remoteAnnouncements?.collectAsStateWithLifecycle()?.value.orEmpty()
  val announcementHistory = mainViewModel?.announcementHistory?.collectAsStateWithLifecycle()?.value.orEmpty()
  val infoLiveStates = mainViewModel?.infoLiveStates?.collectAsStateWithLifecycle()?.value.orEmpty()
  val aiImageStates = aiViewModel?.liveInfoImages?.collectAsStateWithLifecycle()?.value.orEmpty()

  var searchQuery by remember { mutableStateOf("") }
  var selectedFilter by remember(initialFilter) { mutableStateOf(initialFilter) }
  var isRefreshing by remember { mutableStateOf(false) }
  var selectionMode by remember { mutableStateOf(false) }
  var selectedKeys by remember { mutableStateOf(emptySet<String>()) }
  var pageLimit by remember { mutableIntStateOf(8) }
  var detailItem by remember { mutableStateOf<InfoLiveItem?>(null) }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    updateViewModel.refreshInstallPermissionState()
    updateViewModel.checkForUpdatesAuto(forceRefresh = false)
    mainViewModel?.refreshSystemStates()
  }

  val statesByKey = remember(infoLiveStates) { infoLiveStates.associateBy { it.itemKey } }

  val fullFeed =
    remember(
      isIndo,
      telemetryState,
      permissionStates,
      overlayStatus,
      sessions,
      remoteAnnouncements,
      announcementHistory,
      statesByKey,
      prefs.readUpdateVersions,
    ) {
      InfoLiveFeedBuilder.buildFeed(
        isIndo = isIndo,
        telemetry = telemetryState,
        permissionStates = permissionStates,
        overlayStatus = overlayStatus,
        sessions = sessions,
        crashReports = emptyList(),
        remoteAnnouncements = remoteAnnouncements,
        announcementHistory = announcementHistory,
        statesByKey = statesByKey,
        readUpdateVersions = prefs.readUpdateVersions,
      )
    }

  val unreadCount = remember(fullFeed) { fullFeed.count { !it.isRead } }

  val filteredFeed =
    remember(fullFeed, selectedFilter, searchQuery) {
      fullFeed.filter { item ->
        item.matchesFilter(selectedFilter) && item.matchesQuery(searchQuery)
      }
    }

  val visibleItems = remember(filteredFeed, pageLimit) { filteredFeed.take(pageLimit) }

  androidx.compose.runtime.LaunchedEffect(visibleItems, aiViewModel) {
    if (aiViewModel != null && visibleItems.isNotEmpty()) {
      aiViewModel.ensureUpdateImagesGenerated(visibleItems)
    }
  }

  val triggerRefresh: () -> Unit = {
    if (!isRefreshing) {
      isRefreshing = true
      scope.launch {
        updateViewModel.checkForUpdatesAuto(forceRefresh = true)
        mainViewModel?.refreshSystemStates()
        mainViewModel?.syncRemoteControl(forcePopupCheck = false)
        delay(450L)
        isRefreshing = false
      }
    }
  }

  val target = uiState.selectedManifest
  val statusLabel =
    when (uiState.pipelineState) {
      DrxUpdatePipelineState.UP_TO_DATE -> if (isIndo) "VERSI TERBARU" else "UP TO DATE"
      DrxUpdatePipelineState.AVAILABLE -> if (isIndo) "UPDATE TERSEDIA" else "UPDATE AVAILABLE"
      DrxUpdatePipelineState.READY_TO_INSTALL -> if (isIndo) "SIAP PASANG" else "READY TO INSTALL"
      DrxUpdatePipelineState.DOWNLOADING -> if (isIndo) "MENGUNDUH" else "DOWNLOADING"
      DrxUpdatePipelineState.VERIFYING -> if (isIndo) "MEMVERIFIKASI" else "VERIFYING"
      DrxUpdatePipelineState.REJECTED_WARNING -> if (isIndo) "DIBLOKIR" else "BLOCKED"
      DrxUpdatePipelineState.OFFLINE -> "OFFLINE"
      DrxUpdatePipelineState.SOURCE_NOT_CONFIGURED -> if (isIndo) "TERHUBUNG" else "CONNECTED"
      DrxUpdatePipelineState.FAILED -> if (isIndo) "KONEKSI GAGAL" else "ERROR"
      else -> uiState.pipelineState.name
    }
  val statusColor =
    when (uiState.pipelineState) {
      DrxUpdatePipelineState.UP_TO_DATE,
      DrxUpdatePipelineState.READY_TO_INSTALL -> drxColors.optimalGreen
      DrxUpdatePipelineState.AVAILABLE -> drxColors.neonCyan
      DrxUpdatePipelineState.REJECTED_WARNING,
      DrxUpdatePipelineState.FAILED -> drxColors.alertCrimson
      else -> drxColors.warningAmber
    }

  val installedVc = remember { updateViewModel.updateManager.getInstalledVersionCode() }
  val installedVn = remember { updateViewModel.updateManager.getInstalledVersionName() }
  val latestCatalogEntry = DrxUpdateCatalog.entries.firstOrNull()
  val displayVersionName = target?.versionName ?: latestCatalogEntry?.versionNumber ?: installedVn
  val displayVersionCode = target?.versionCode ?: installedVc
  val displayReleaseDate = target?.releaseDate?.ifBlank { BuildConfig.BUILD_DATE } ?: BuildConfig.BUILD_DATE
  val displayChannel = target?.releaseChannel?.ifBlank { target.apkType } ?: "release"
  val displaySize =
    target?.fileSizeBytes?.takeIf { it > 0L }?.let { TimeAndSizeFormatters.formatBytesAuto(it) } ?: "N/A"
  val whatsNewHeroRes = remember(displayVersionName) { DrxUpdateHeroRegistry.drawableForVersion(displayVersionName) }
  val remoteWhatsNewLines =
    remember(target?.releaseNotes) {
      UpdatePolicyEngine.parseReleaseNotesLines(target?.releaseNotes.orEmpty())
    }
  val displayWhatsNewLines =
    remember(target, installedVc, remoteWhatsNewLines, latestCatalogEntry) {
      if (target != null && target.versionCode > installedVc && remoteWhatsNewLines.isNotEmpty()) {
        remoteWhatsNewLines
      } else {
        (latestCatalogEntry?.newFeatures.orEmpty() + latestCatalogEntry?.bugFixes.orEmpty()).ifEmpty {
          remoteWhatsNewLines
        }
      }
    }

  PullToRefreshBox(
    isRefreshing = isRefreshing,
    onRefresh = triggerRefresh,
    modifier = Modifier.fillMaxSize(),
  ) {
    LazyColumn(
      modifier =
        Modifier
          .fillMaxSize()
          .background(Color.Transparent)
          .testTag("update_news_list"),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        DrxScreenHeader(
          title = strings.infoLiveTitle,
          subtitle = strings.infoLiveSub,
          onBack = onBack,
          trailing =
            if (onOpenAnnouncementSettings != null) {
              {
                IconButton(
                  onClick = onOpenAnnouncementSettings,
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("info_live_notif_settings_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = strings.announcementCenterTitle,
                    tint = drxColors.neonCyan,
                  )
                }
              }
            } else {
              null
            },
        )
      }

      // Search Bar
      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = {
            searchQuery = it
            pageLimit = 8
          },
          placeholder = { Text(strings.infoLiveSearchPlaceholder) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Default.Close, contentDescription = "Clear")
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedTextColor = MaterialTheme.colorScheme.onSurface,
              unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
              focusedBorderColor = drxColors.neonCyan,
              unfocusedBorderColor = drxColors.glassBorder,
            ),
          modifier = Modifier.fillMaxWidth().testTag("info_live_search_input"),
        )
      }

      // Category Filter Chips
      item {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          items(InfoLiveFilter.entries, key = { it.id }) { filter ->
            val selected = selectedFilter == filter
            FilterChip(
              selected = selected,
              onClick = {
                selectedFilter = filter
                pageLimit = 8
              },
              label = { Text(if (isIndo) filter.labelId else filter.labelEn) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = drxColors.electricBlue.copy(alpha = 0.24f),
                  selectedLabelColor = drxColors.neonCyan,
                ),
              modifier = Modifier.testTag("info_live_filter_${filter.id}"),
            )
          }
        }
      }

      // Unread Counter + Mark All Read + Multi-select Delete Actions
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DrxStatusPill(
            text = if (isIndo) "$unreadCount BELUM DIBACA" else "$unreadCount UNREAD",
            color = if (unreadCount > 0) drxColors.neonCyan else drxColors.optimalGreen,
            modifier = Modifier.testTag("info_live_unread_badge"),
          )
          Spacer(Modifier.weight(1f))
          if (unreadCount > 0 && !selectionMode) {
            DrxSecondaryButton(
              label = strings.markAllReadBtn,
              icon = Icons.Default.DoneAll,
              onClick = {
                val keys = fullFeed.filter { !it.isRead }.map { it.key }
                mainViewModel?.markAllInfoLiveRead(keys)
                mainViewModel?.markAllUpdatesRead()
              },
              modifier = Modifier.testTag("info_live_mark_all_read_btn"),
            )
          }
          DrxSecondaryButton(
            label = if (selectionMode) strings.closeLabel else strings.infoLiveSelectModeBtn,
            icon = Icons.Default.SelectAll,
            onClick = {
              selectionMode = !selectionMode
              if (!selectionMode) selectedKeys = emptySet()
            },
            modifier = Modifier.testTag("info_live_select_mode_btn"),
          )
        }
        if (selectionMode && selectedKeys.isNotEmpty()) {
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            DrxSecondaryButton(
              label = "${strings.infoLiveMarkReadBtn} (${selectedKeys.size})",
              icon = Icons.Default.DoneAll,
              onClick = {
                mainViewModel?.markInfoLiveItemsRead(selectedKeys.toList())
                selectedKeys = emptySet()
                selectionMode = false
              },
              modifier = Modifier.weight(1f).testTag("info_live_mark_selected_read_btn"),
            )
            DrxPrimaryButton(
              label = "${strings.infoLiveDeleteSelectedBtn} (${selectedKeys.size})",
              icon = Icons.Default.Delete,
              accentColor = drxColors.alertCrimson,
              onClick = {
                mainViewModel?.deleteInfoLiveItems(selectedKeys.toList())
                selectedKeys = emptySet()
                selectionMode = false
              },
              modifier = Modifier.weight(1f).testTag("info_live_delete_selected_btn"),
            )
          }
        }
      }

      // Latest OTA Release Metadata Card (shown when on ALL or LATEST_UPDATES)
      if ((selectedFilter == InfoLiveFilter.ALL || selectedFilter == InfoLiveFilter.LATEST_UPDATES) && searchQuery.isBlank()) {
        item {
          DrxGlassCard(
            accentColor = statusColor,
            highlighted = uiState.isUpdateAvailable,
            cornerRadius = 22.dp,
            modifier = Modifier.testTag("update_news_latest_card"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                  imageVector = Icons.Default.NewReleases,
                  contentDescription = null,
                  tint = statusColor,
                  modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                  text = if (isIndo) "Rilis Terbaru" else "Latest Release",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              DrxStatusPill(text = statusLabel, color = statusColor)
            }

            Spacer(Modifier.height(10.dp))
            UpdateNewsMetaRow(if (isIndo) "Versi Terbaru" else "Latest Version", "v$displayVersionName (#$displayVersionCode)")
            UpdateNewsMetaRow(if (isIndo) "Terpasang" else "Installed", "v$installedVn (#$installedVc)")
            UpdateNewsMetaRow(if (isIndo) "Tanggal Rilis" else "Release Date", displayReleaseDate)
            UpdateNewsMetaRow(if (isIndo) "Kanal & Ukuran" else "Channel & Size", "${displayChannel.uppercase()} • $displaySize")

            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              DrxSecondaryButton(
                label = if (isIndo) "Periksa Update" else "Check Updates",
                icon = Icons.Default.Refresh,
                onClick = triggerRefresh,
                modifier = Modifier.weight(1f).testTag("update_news_check_btn"),
              )
              if (uiState.isUpdateAvailable &&
                target != null &&
                target.versionCode > installedVc &&
                (target.downloadUrl.isNotBlank() || uiState.stagedApkFile != null) &&
                uiState.pipelineState != DrxUpdatePipelineState.REJECTED_WARNING
              ) {
                val actionLabel =
                  if (uiState.pipelineState == DrxUpdatePipelineState.READY_TO_INSTALL) {
                    if (isIndo) "Pasang Update" else "Install Update"
                  } else {
                    if (isIndo) "Unduh Update" else "Download Update"
                  }
                DrxPrimaryButton(
                  label = actionLabel,
                  icon =
                    if (uiState.pipelineState == DrxUpdatePipelineState.READY_TO_INSTALL) {
                      Icons.Default.SystemUpdate
                    } else {
                      Icons.Default.Download
                    },
                  accentColor = drxColors.optimalGreen,
                  onClick = {
                    if (uiState.pipelineState == DrxUpdatePipelineState.READY_TO_INSTALL) {
                      updateViewModel.installVerifiedApk()
                    } else {
                      updateViewModel.startDownloadAndVerify()
                    }
                    onOpenUpdateCenter()
                  },
                  modifier = Modifier.weight(1f).testTag("update_news_download_btn"),
                )
              } else {
                DrxPrimaryButton(
                  label = strings.updateCenterTitle,
                  icon = Icons.Default.SystemUpdate,
                  onClick = onOpenUpdateCenter,
                  modifier = Modifier.weight(1f).testTag("update_news_open_center_btn"),
                )
              }
            }
          }
        }

        if (displayWhatsNewLines.isNotEmpty()) {
          item {
            val whatsNewKey = "changelog_${displayVersionName.trim().removePrefix("v").removePrefix("V")}"
            val whatsNewAiItem = fullFeed.firstOrNull { it.key == whatsNewKey }
            val whatsNewAiState = aiImageStates[whatsNewKey]
            DrxGlassCard(
              accentColor = drxColors.neonCyan,
              modifier = Modifier.testTag("update_news_whats_new_card"),
            ) {
              InfoLiveFeatureBanner(
                itemKey = "whats_new_$displayVersionName",
                title = "DRX v$displayVersionName hero illustration",
                imageUrl = "",
                bannerDrawableRes = whatsNewHeroRes,
                aiImageState = whatsNewAiState,
                onRetryAiImage = whatsNewAiItem?.let { item -> { aiViewModel?.retryOrRegenerateUpdateImage(item, true) } },
                aspectRatio = 16f / 9f,
                modifier = Modifier.testTag("update_news_hero_image"),
              )
              Spacer(Modifier.height(10.dp))
              Text(
                text = if (isIndo) "Apa yang Baru (v$displayVersionName)" else "What's New (v$displayVersionName)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = drxColors.neonCyan,
              )
              Spacer(Modifier.height(6.dp))
              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                displayWhatsNewLines.forEach { note ->
                  Text(
                    text = "• $note",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    softWrap = true,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
              }
            }
          }
        }

        if (target != null && target.versionCode > installedVc) {
          if (target.bugFixes.isNotEmpty()) {
            item {
              DrxGlassCard(
                accentColor = drxColors.optimalGreen,
                modifier = Modifier.testTag("update_news_bug_fixes_card"),
              ) {
                Text(
                  text = if (isIndo) "Perbaikan Bug" else "Bug Fixes",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = drxColors.optimalGreen,
                )
                Spacer(Modifier.height(6.dp))
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  target.bugFixes.forEach { fix ->
                    Text(
                      text = "• $fix",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurface,
                      softWrap = true,
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                }
              }
            }
          }
          if (target.improvements.isNotEmpty()) {
            item {
              DrxGlassCard(
                accentColor = drxColors.electricBlue,
                modifier = Modifier.testTag("update_news_improvements_card"),
              ) {
                Text(
                  text = if (isIndo) "Peningkatan" else "Improvements",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = drxColors.electricBlue,
                )
                Spacer(Modifier.height(6.dp))
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  target.improvements.forEach { imp ->
                    Text(
                      text = "• $imp",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurface,
                      softWrap = true,
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                }
              }
            }
          }
        }
      }

      if (isRefreshing) {
        item {
          InfoLiveShimmerSkeletonList(animationsEnabled = prefs.animationsEnabled, count = 2)
        }
      } else if (visibleItems.isEmpty()) {
        item {
          DrxGlassCard(
            accentColor = drxColors.electricBlue,
            modifier = Modifier.testTag("info_live_empty_card"),
          ) {
            Text(
              text = strings.infoLiveEmptyTitle,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text = strings.infoLiveEmptyBody,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        items(visibleItems, key = { it.key }) { item ->
          InfoLiveArticleCard(
            item = item,
            selectionMode = selectionMode,
            isSelected = selectedKeys.contains(item.key),
            aiImageState = aiImageStates[item.key],
            onRetryAiImage = { aiViewModel?.retryOrRegenerateUpdateImage(item, forceRegenerate = true) },
            onCardClick = {
              mainViewModel?.markInfoLiveItemsRead(listOf(item.key))
              if (item.key.startsWith("changelog_")) {
                mainViewModel?.markUpdateRead(item.key.removePrefix("changelog_"))
              }
              detailItem = item.copy(isRead = true)
            },
            onToggleSelect = {
              selectedKeys =
                if (selectedKeys.contains(item.key)) selectedKeys - item.key
                else selectedKeys + item.key
            },
            onQuickMarkRead = {
              mainViewModel?.markInfoLiveItemsRead(listOf(item.key))
              if (item.key.startsWith("changelog_")) {
                mainViewModel?.markUpdateRead(item.key.removePrefix("changelog_"))
              }
            },
          )
        }

        if (filteredFeed.size > visibleItems.size) {
          item {
            DrxSecondaryButton(
              label = "${strings.infoLiveLoadMoreBtn} (${filteredFeed.size - visibleItems.size})",
              onClick = { pageLimit += 6 },
              modifier = Modifier.fillMaxWidth().testTag("info_live_load_more_btn"),
            )
          }
        }
      }
    }
  }

  detailItem?.let { item ->
    InfoLiveDetailModal(
      item = item,
      isIndo = isIndo,
      aiImageState = aiImageStates[item.key],
      onRegenerateAiImage =
        if (aiViewModel != null) {
          { aiViewModel.retryOrRegenerateUpdateImage(item, forceRegenerate = true) }
        } else {
          null
        },
      onActionClick = { routeOrUrl ->
        if (routeOrUrl.startsWith("https://", ignoreCase = true)) {
          onOpenExternalUrl(routeOrUrl)
        } else {
          onOpenRoute(routeOrUrl)
        }
      },
      onDismiss = { detailItem = null },
    )
  }
}

@Composable
private fun UpdateNewsMetaRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.width(12.dp))
    Text(
      text = value,
      style = DrxTypographyTokens.numericReadout.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
