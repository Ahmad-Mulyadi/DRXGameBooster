package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.DrxUpdateCatalog
import com.example.data.model.LanguageMode
import com.example.data.prefs.DrxUserPrefs
import com.example.data.remote.SocialLinks
import com.example.data.remote.SocialStatsState
import com.example.i18n.LocalStrings
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxMainViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun AboutScreen(
  prefs: DrxUserPrefs,
  viewModel: DrxMainViewModel,
  socialViewModel: com.example.ui.viewmodel.SocialCounterViewModel? = null,
  onOpenUpdateLog: () -> Unit = {},
  onOpenUpdateCenter: (() -> Unit)? = null,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val context = LocalContext.current
  val vmSocialStats by viewModel.socialStats.collectAsStateWithLifecycle()
  val dedicatedSocialStats = socialViewModel?.socialStats?.collectAsStateWithLifecycle()?.value
  val socialStats = dedicatedSocialStats ?: vmSocialStats
  val triggerRefresh: () -> Unit = {
    if (socialViewModel != null) {
      socialViewModel.refreshSocialStats(forceRefresh = true)
    } else {
      viewModel.refreshSocialStats()
    }
  }
  val isIndo = prefs.language == LanguageMode.INDONESIAN

  var activeModal by remember { mutableStateOf<AboutModalType?>(null) }
  var visibleStage by remember { mutableStateOf(false) }
  var aboutBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

  LaunchedEffect(Unit) {
    visibleStage = true
    if (socialViewModel != null) {
      socialViewModel.refreshSocialStats(forceRefresh = false)
    } else if (socialStats is SocialStatsState.Loading) {
      viewModel.refreshSocialStats()
    }
  }

  val copyText: (String) -> Unit = { value ->
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    if (cm != null) {
      runCatching { cm.setPrimaryClip(ClipData.newPlainText("DRX", value)) }
        .onSuccess { aboutBanner = "${strings.copiedToClipboardLabel}: $value" to false }
        .onFailure {
          aboutBanner =
            (if (isIndo) "Gagal menyalin ke clipboard." else "Unable to copy to clipboard.") to true
        }
    } else {
      aboutBanner =
        (if (isIndo) "Layanan clipboard tidak tersedia." else "Clipboard service unavailable.") to true
    }
  }

  val onExternalError: (String) -> Unit = { url ->
    aboutBanner =
      (if (isIndo) "Tidak ada aplikasi untuk membuka tautan: $url" else "No app available to open link: $url") to true
  }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .testTag("about_lazy_column"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    // HEADER
    item {
      DrxScreenHeader(
        title = strings.aboutTitle,
        subtitle = strings.aboutSubtitle,
        onBack = onBack,
      )
    }

    aboutBanner?.let { (message, isError) ->
      item {
        DrxNotificationBanner(
          title = strings.aboutTitle,
          body = message,
          accentColor = if (isError) drxColors.alertCrimson else drxColors.optimalGreen,
          icon = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
          onDismiss = { aboutBanner = null },
          modifier = Modifier.testTag("about_status_banner"),
        )
      }
    }

    // DEVELOPER PROFILE — DERREX
    item {
      AnimatedVisibility(
        visible = visibleStage,
        enter = fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 16 },
      ) {
        val cardShape = RoundedCornerShape(24.dp)
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(cardShape)
              .background(
                Brush.verticalGradient(
                  listOf(drxColors.elevatedSurface.copy(alpha = 0.94f), drxColors.cardSurface.copy(alpha = 0.88f))
                )
              )
              .border(
                1.dp,
                Brush.linearGradient(
                  listOf(drxColors.neonCyan.copy(alpha = 0.42f), drxColors.glassBorder)
                ),
                cardShape,
              )
              .padding(20.dp)
              .testTag("about_developer_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            DerrexGlowingEmblem(size = 82.dp, animationsEnabled = prefs.animationsEnabled)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                DrxStatusPill(
                  text = strings.officialDeveloperBadge,
                  color = drxColors.neonCyan,
                )
                DrxStatusPill(
                  text = "v${BuildConfig.VERSION_NAME}",
                  color = drxColors.electricBlue,
                )
              }
              Spacer(Modifier.height(6.dp))
              Text(
                text = "DERREX",
                style = MaterialTheme.typography.headlineLarge.copy(
                  fontWeight = FontWeight.SemiBold,
                  letterSpacing = 1.2.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "${strings.officialDeveloperIdentity} • ${strings.buildLabel} #${BuildConfig.VERSION_CODE}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Spacer(Modifier.height(16.dp))
          DrxHairlineDivider()
          Spacer(Modifier.height(14.dp))

          Text(
            text = strings.developerBioParagraph1,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(Modifier.height(8.dp))
          Text(
            text = strings.developerBioParagraph2,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // DRX SOCIAL COMMUNITY — HEADER + REFRESH + INDIVIDUAL LAZY ITEMS
    val loadedState = socialStats as? SocialStatsState.Loaded
    val ytStatus = loadedState?.youtubeSubscribers
    val ttStatus = loadedState?.tiktokFollowers
    val supStatus = loadedState?.supporterProfile

    val ytMetricDisplay =
      when (socialStats) {
        is SocialStatsState.Loading -> "..."
        is SocialStatsState.Loaded ->
          ytStatus?.displayMetric
            ?: if (ytStatus?.sourceBadge == "KEY MISSING" || ytStatus?.note?.contains("API Key", ignoreCase = true) == true) {
              strings.apiKeyMissingLabel
            } else {
              strings.dataUnavailableLabel
            }
        is SocialStatsState.Error -> strings.dataUnavailableLabel
      }
    val ttMetricDisplay =
      when (socialStats) {
        is SocialStatsState.Loading -> "..."
        is SocialStatsState.Loaded ->
          ttStatus?.displayMetric
            ?: ttStatus?.note?.takeIf { it.contains("API Access Required", ignoreCase = true) }
            ?: strings.apiAccessRequiredLabel
        is SocialStatsState.Error -> strings.apiAccessRequiredLabel
      }
    val supFollowerDisplay =
      when (socialStats) {
        is SocialStatsState.Loading -> "..."
        is SocialStatsState.Loaded ->
          supStatus?.displayMetric
            ?: supStatus?.note?.takeIf { it.contains("API Access Required", ignoreCase = true) }
            ?: strings.apiAccessRequiredLabel
        is SocialStatsState.Error -> strings.apiAccessRequiredLabel
      }

    val lastUpdatedMs =
      when (val st = socialStats) {
        is SocialStatsState.Loaded -> st.lastUpdatedMs
        is SocialStatsState.Loading -> st.lastUpdatedMs
        is SocialStatsState.Error -> st.lastUpdatedMs
      }
    val formattedTime =
      lastUpdatedMs?.let {
        SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault()).format(Date(it))
      } ?: "N/A"

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        DrxSectionHeader(title = strings.socialCommunityTitle, modifier = Modifier.weight(1f))
        Surface(
          onClick = triggerRefresh,
          shape = RoundedCornerShape(12.dp),
          color = drxColors.elevatedSurface,
          contentColor = MaterialTheme.colorScheme.onSurface,
          border = BorderStroke(1.dp, drxColors.glassBorder),
          modifier = Modifier.heightIn(min = 48.dp).testTag("refresh_social_stats_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (socialStats is SocialStatsState.Loading) {
              CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = drxColors.neonCyan,
              )
            } else {
              Icon(
                Icons.Default.Refresh,
                contentDescription = strings.refreshStatsBtn,
                tint = drxColors.neonCyan,
                modifier = Modifier.size(15.dp),
              )
            }
            Spacer(Modifier.width(6.dp))
            Text(
              strings.refreshStatsBtn,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }

    // Card 1: YouTube Channel (DerreXSA)
    item {
      val ytExtra =
        listOfNotNull(
          ytStatus?.viewCountText?.let { "$it views" },
          ytStatus?.videoCountText?.let { "$it videos" },
        ).joinToString(" • ").takeIf { it.isNotEmpty() }
      SocialConnectionCard(
        platformLabel = "YOUTUBE",
        accountTitle = SocialLinks.YOUTUBE_NAME,
        accountSubtitle =
          if (ytExtra != null) "${SocialLinks.YOUTUBE_HANDLE} • $ytExtra"
          else SocialLinks.YOUTUBE_HANDLE,
        metricText = ytMetricDisplay,
        badgeText = ytStatus?.sourceBadge ?: if (socialStats is SocialStatsState.Loading) "SYNC" else "UNAVAILABLE",
        ctaLabel = "Visit Channel",
        accentColor = Color(0xFFFF0033),
        iconContent = { YouTubeBrandIcon() },
        onOpenLink = { openExternalUrl(context, SocialLinks.YOUTUBE_URL, onError = onExternalError) },
        onCopyHandle = { copyText(SocialLinks.YOUTUBE_HANDLE) },
        modifier = Modifier.testTag("social_youtube_card"),
      )
    }

    // Card 2: Developer TikTok (@ahmdmlyadi_)
    item {
      SocialConnectionCard(
        platformLabel = "TIKTOK",
        accountTitle = SocialLinks.TIKTOK_USERNAME,
        accountSubtitle =
          ttStatus?.likesCountText?.let { "Official Creator • $it likes" }
            ?: "Official Creator Profile",
        metricText = ttMetricDisplay,
        badgeText = ttStatus?.sourceBadge ?: if (socialStats is SocialStatsState.Loading) "SYNC" else "API ACCESS",
        ctaLabel = "Visit Profile",
        accentColor = Color(0xFF25F4EE),
        iconContent = { TikTokBrandIcon() },
        onOpenLink = { openExternalUrl(context, SocialLinks.TIKTOK_URL, onError = onExternalError) },
        onCopyHandle = { copyText(SocialLinks.TIKTOK_USERNAME) },
        modifier = Modifier.testTag("social_tiktok_card"),
      )
    }

    // Card 3: Supported By — NANAY (@naila27302, Locked Read-Only)
    item {
      val supporterShape = RoundedCornerShape(24.dp)
      val supporterDisplayName = SocialLinks.SUPPORTER_NAME // Locked permanently to NANAY
      Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(supporterShape)
              .background(
                Brush.verticalGradient(
                  listOf(drxColors.elevatedSurface.copy(alpha = 0.94f), drxColors.cardSurface.copy(alpha = 0.88f))
                )
              )
              .border(
                1.dp,
                Brush.linearGradient(
                  listOf(drxColors.electricBlue.copy(alpha = 0.45f), drxColors.glassBorder)
                ),
                supporterShape,
              )
              .padding(20.dp)
              .testTag("about_supporter_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            SupporterAvatarBadge(
              avatarPath = prefs.supporterAvatarPath,
              size = 68.dp,
              glowAlpha = 0.5f,
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                DrxStatusPill(
                  text = strings.officialSupporterBadge,
                  color = drxColors.electricBlue,
                )
                Spacer(Modifier.width(8.dp))
                TikTokBrandIcon(modifier = Modifier.size(22.dp))
              }
              Spacer(Modifier.height(6.dp))
              Text(
                text = supporterDisplayName,
                style = MaterialTheme.typography.headlineMedium.copy(
                  fontWeight = FontWeight.SemiBold,
                  letterSpacing = 1.0.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { copyText(SocialLinks.SUPPORTER_TIKTOK) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
              ) {
                Text(
                  text = SocialLinks.SUPPORTER_TIKTOK,
                  style = MaterialTheme.typography.bodySmall,
                  color = drxColors.neonCyan,
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                  imageVector = Icons.Default.ContentCopy,
                  contentDescription = "Copy ${SocialLinks.SUPPORTER_TIKTOK}",
                  tint = drxColors.neonCyan,
                  modifier = Modifier.size(14.dp),
                )
              }
            }
          }

          Spacer(Modifier.height(10.dp))
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(drxColors.cardSurface.copy(alpha = 0.8f))
                .border(1.dp, drxColors.glassBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("supporter_tiktok_followers_box"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (isIndo) "Followers TikTok (@naila27302)" else "TikTok Followers (@naila27302)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text = supFollowerDisplay,
                style = DrxTypographyTokens.numericReadout,
                color =
                  if (supStatus?.displayMetric != null) Color(0xFF25F4EE)
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            DrxStatusPill(
              text = supStatus?.sourceBadge ?: if (socialStats is SocialStatsState.Loading) "SYNC" else "API ACCESS",
              color =
                when (supStatus?.sourceBadge) {
                  "LIVE" -> drxColors.optimalGreen
                  "CACHED" -> drxColors.warningAmber
                  else -> drxColors.electricBlue
                },
            )
          }

          Spacer(Modifier.height(12.dp))
          Text(
            text = strings.supporterDescription,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(14.dp))

          GradientActionButton(
            label = "Visit TikTok",
            gradient = Brush.horizontalGradient(listOf(drxColors.electricBlueDeep, drxColors.electricBlue)),
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            onClick = { openExternalUrl(context, SocialLinks.SUPPORTER_URL, onError = onExternalError) },
            modifier = Modifier.fillMaxWidth().testTag("visit_supporter_tiktok_button"),
          )
      }
    }

    item {
      SocialConnectionCard(
        platformLabel = "WHATSAPP CHANNEL",
        accountTitle = SocialLinks.WHATSAPP_NAME,
        accountSubtitle = "Official Updates & Releases",
        metricText = null,
        badgeText = null,
        ctaLabel = "Join Channel",
        accentColor = Color(0xFF25D366),
        iconContent = { WhatsAppBrandIcon() },
        onOpenLink = { openExternalUrl(context, SocialLinks.WHATSAPP_URL, onError = onExternalError) },
        onCopyHandle = { copyText(SocialLinks.WHATSAPP_URL) },
        modifier = Modifier.testTag("social_whatsapp_card"),
      )
    }

    // Cohesive Social Counters Summary & Last Updated Timestamp
    item {
      Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(20.dp))
              .background(drxColors.cardSurface)
              .border(1.dp, drxColors.glassBorder, RoundedCornerShape(20.dp))
              .padding(16.dp)
              .testTag("social_counters_card"),
        ) {
          if (socialStats is SocialStatsState.Error) {
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(drxColors.alertCrimson.copy(alpha = 0.12f))
                  .border(1.dp, drxColors.alertCrimson.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                  .padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = drxColors.alertCrimson,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = "${strings.dataUnavailableLabel} • ${socialStats.message}",
                style = MaterialTheme.typography.bodySmall,
                color = drxColors.alertCrimson,
              )
            }
            Spacer(Modifier.height(10.dp))
          }

          val ytBadge = ytStatus?.sourceBadge ?: if (socialStats is SocialStatsState.Loading) "SYNC" else "UNAVAILABLE"
          val ttBadge = ttStatus?.sourceBadge ?: if (socialStats is SocialStatsState.Loading) "SYNC" else "API ACCESS"
          val supBadge = supStatus?.sourceBadge ?: if (socialStats is SocialStatsState.Loading) "SYNC" else "API ACCESS"

          BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useHorizontal = maxWidth >= 340.dp
            if (useHorizontal) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                CounterTile(
                  title = "YouTube",
                  value = ytMetricDisplay,
                  sub = SocialLinks.YOUTUBE_HANDLE,
                  badge = ytBadge,
                  accent = Color(0xFFFF0033),
                  modifier = Modifier.weight(1f),
                )
                CounterTile(
                  title = "TikTok",
                  value = ttMetricDisplay,
                  sub = SocialLinks.TIKTOK_USERNAME,
                  badge = ttBadge,
                  accent = Color(0xFF25F4EE),
                  modifier = Modifier.weight(1f),
                )
                CounterTile(
                  title = "NANAY",
                  value = supFollowerDisplay,
                  sub = SocialLinks.SUPPORTER_TIKTOK,
                  badge = supBadge,
                  accent = drxColors.electricBlue,
                  modifier = Modifier.weight(1f),
                )
              }
            } else {
              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                CounterTile(
                  title = "YouTube",
                  value = ytMetricDisplay,
                  sub = SocialLinks.YOUTUBE_HANDLE,
                  badge = ytBadge,
                  accent = Color(0xFFFF0033),
                  modifier = Modifier.fillMaxWidth(),
                )
                CounterTile(
                  title = "TikTok",
                  value = ttMetricDisplay,
                  sub = SocialLinks.TIKTOK_USERNAME,
                  badge = ttBadge,
                  accent = Color(0xFF25F4EE),
                  modifier = Modifier.fillMaxWidth(),
                )
                CounterTile(
                  title = "NANAY",
                  value = supFollowerDisplay,
                  sub = SocialLinks.SUPPORTER_TIKTOK,
                  badge = supBadge,
                  accent = drxColors.electricBlue,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }

          val metricNotes = listOfNotNull(
            ytStatus?.note?.takeIf { ytStatus.displayMetric == null || ytStatus.isCachedFallback }?.let { "YouTube: $it" },
            ttStatus?.note?.takeIf { ttStatus.displayMetric == null || ttStatus.isCachedFallback }?.let { "TikTok: $it" },
            supStatus?.note?.takeIf { supStatus.displayMetric == null || supStatus.isCachedFallback }?.let { "NANAY: $it" },
          )
          if (metricNotes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
              text = metricNotes.joinToString(" • "),
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

        Spacer(Modifier.height(10.dp))
        Text(
          text = "${strings.lastUpdatedLabel}: $formattedTime${if (loadedState?.isUsingCache == true) " (Cached)" else ""}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("social_last_updated_text"),
        )
      }
    }

    // APPLICATION INFORMATION
    item {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DrxSectionHeader(title = strings.appInfoSectionTitle)

        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(20.dp))
              .background(drxColors.cardSurface)
              .border(1.dp, drxColors.glassBorder, RoundedCornerShape(20.dp))
              .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AppInfoKeyRow("Application Name", "DRX GAME TURBO PRO")
          AppInfoKeyRow("Developer", "DerreX")
          AppInfoKeyRow("Supported By", "Nanay")
          AppInfoKeyRow("Category", "Gaming Companion")
          AppInfoKeyRow("Platform", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
          AppInfoKeyRow("Version", "v${BuildConfig.VERSION_NAME}")
          AppInfoKeyRow("Build Number", "#${BuildConfig.VERSION_CODE}")
          AppInfoKeyRow("Release Date", BuildConfig.BUILD_DATE)

          DrxHairlineDivider(modifier = Modifier.padding(vertical = 6.dp))

          val hasUnreadLog =
            DrxUpdateCatalog.entries.any { !prefs.readUpdateVersions.contains(it.versionNumber) }
          ActionLinkRow(
            label = "${strings.infoLiveTitle} • ${strings.updateLogTitle}",
            icon = Icons.Default.Update,
            accent = drxColors.neonCyan,
            badgeText = if (hasUnreadLog) strings.unreadBadgeLabel else null,
            onClick = onOpenUpdateLog,
            testTag = "about_update_log_btn",
          )
          ActionLinkRow(
            label = strings.privacyPolicyBtn,
            icon = Icons.Outlined.Security,
            accent = drxColors.optimalGreen,
            onClick = { activeModal = AboutModalType.PRIVACY_POLICY },
            testTag = "about_privacy_policy_btn",
          )
          ActionLinkRow(
            label = strings.termsServiceBtn,
            icon = Icons.Outlined.Gavel,
            accent = drxColors.neonCyan,
            onClick = { activeModal = AboutModalType.TERMS_OF_SERVICE },
            testTag = "about_terms_btn",
          )
          ActionLinkRow(
            label = strings.openSourceLicensesBtn,
            icon = Icons.Outlined.Description,
            accent = drxColors.electricBlue,
            onClick = { activeModal = AboutModalType.OPEN_SOURCE_LICENSES },
            testTag = "about_licenses_btn",
          )
          ActionLinkRow(
            label = strings.checkUpdatesBtn,
            icon = Icons.Default.SystemUpdate,
            accent = drxColors.electricBlue,
            onClick = {
              if (onOpenUpdateCenter != null) onOpenUpdateCenter()
              else activeModal = AboutModalType.CHECK_UPDATES
            },
            testTag = "about_check_updates_btn",
          )
        }
      }
    }

    // FOOTER
    item {
      val currentYear = Calendar.getInstance().get(Calendar.YEAR)
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 24.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(drxColors.secondaryBg)
            .border(1.dp, drxColors.glassBorder, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 20.dp)
            .testTag("about_footer"),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = "DRX GAME TURBO PRO",
          style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
          ),
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
          text = "DEVELOPED BY DERREX • SUPPORTED BY NANAY",
          style = DrxTypographyTokens.caption,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
          text = "\"PLAY SMARTER. GAME FASTER.\"",
          style = MaterialTheme.typography.labelLarge.copy(
            fontStyle = FontStyle.Italic,
            fontWeight = FontWeight.Medium,
          ),
          color = drxColors.neonCyan,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
          text = "Copyright © $currentYear DerreX. All Rights Reserved.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
    }
  }

  activeModal?.let { modal ->
    AboutDetailModal(
      modalType = modal,
      context = context,
      onExternalError = onExternalError,
      onDismiss = { activeModal = null },
    )
  }
}

@Composable
private fun SocialConnectionCard(
  platformLabel: String,
  accountTitle: String,
  accountSubtitle: String,
  metricText: String?,
  badgeText: String? = null,
  ctaLabel: String,
  accentColor: Color,
  iconContent: @Composable () -> Unit,
  onOpenLink: () -> Unit,
  onCopyHandle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val drxColors = LocalDrxColors.current
  val shape = RoundedCornerShape(20.dp)
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(shape)
        .background(drxColors.cardSurface)
        .border(1.dp, drxColors.glassBorder, shape)
        .padding(16.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      iconContent()
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = platformLabel,
            style = MaterialTheme.typography.labelMedium,
            color = accentColor,
          )
          if (!badgeText.isNullOrBlank()) {
            val pillColor =
              when (badgeText) {
                "LIVE" -> drxColors.optimalGreen
                "CACHED" -> drxColors.warningAmber
                "SYNC" -> drxColors.neonCyan
                else -> drxColors.electricBlue
              }
            DrxStatusPill(text = badgeText, color = pillColor)
          }
        }
        Text(
          text = accountTitle,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (metricText != null) "$accountSubtitle • $metricText" else accountSubtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      IconButton(
        onClick = onCopyHandle,
        modifier = Modifier.size(48.dp),
      ) {
        Icon(
          imageVector = Icons.Default.ContentCopy,
          contentDescription = "Copy $accountTitle",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    Spacer(Modifier.height(12.dp))
    GradientActionButton(
      label = ctaLabel,
      gradient =
        Brush.horizontalGradient(
          listOf(drxColors.electricBlueDeep, drxColors.electricBlue)
        ),
      icon = Icons.AutoMirrored.Filled.OpenInNew,
      onClick = onOpenLink,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun GradientActionButton(
  label: String,
  gradient: Brush,
  icon: ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      if (pressed) 0.98f else 1f,
      animationSpec = tween(100),
      label = "about_btn_scale",
    )

  Box(
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .scale(scale)
        .clip(RoundedCornerShape(14.dp))
        .background(gradient)
        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 14.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(16.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun CounterTile(
  title: String,
  value: String,
  sub: String,
  badge: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  val drxColors = LocalDrxColors.current
  val badgeColor =
    when (badge) {
      "LIVE", "VERIFIED" -> drxColors.optimalGreen
      "CACHED" -> drxColors.warningAmber
      "SYNC" -> drxColors.neonCyan
      else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(14.dp))
        .background(drxColors.elevatedSurface)
        .border(1.dp, drxColors.glassBorder, RoundedCornerShape(14.dp))
        .padding(10.dp),
    horizontalAlignment = Alignment.Start,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = badge,
        style = DrxTypographyTokens.caption.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp),
        color = badgeColor,
        maxLines = 1,
      )
    }
    Spacer(Modifier.height(4.dp))
    Text(
      text = value,
      style = DrxTypographyTokens.numericReadout,
      color = accent,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(2.dp))
    Text(
      text = sub,
      style = DrxTypographyTokens.caption,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun AppInfoKeyRow(
  label: String,
  value: String,
) {
  val drxColors = LocalDrxColors.current
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (label == "Developer") {
        Icon(
          Icons.Default.Verified,
          contentDescription = null,
          tint = drxColors.neonCyan,
          modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(4.dp))
      }
      Text(
        text = value,
        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun ActionLinkRow(
  label: String,
  icon: ImageVector,
  accent: Color,
  onClick: () -> Unit,
  testTag: String,
  badgeText: String? = null,
) {
  val drxColors = LocalDrxColors.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(14.dp))
        .background(drxColors.elevatedSurface)
        .border(1.dp, drxColors.glassBorder, RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 14.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = accent,
      modifier = Modifier.size(18.dp),
    )
    Spacer(Modifier.width(10.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
    if (!badgeText.isNullOrBlank()) {
      DrxStatusPill(text = badgeText, color = accent)
      Spacer(Modifier.width(6.dp))
    }
    Icon(
      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
  }
}
