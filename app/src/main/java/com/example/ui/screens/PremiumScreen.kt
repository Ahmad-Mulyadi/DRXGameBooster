package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DrxPremiumCatalog
import com.example.data.model.LanguageMode
import com.example.data.model.PremiumAccountProfile
import com.example.data.model.PremiumUiState
import com.example.data.prefs.DrxUserPrefs
import com.example.i18n.LocalStrings
import com.example.ui.theme.DrxDangerButton
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxGroupedCard
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxPremiumViewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun PremiumScreen(
  prefs: DrxUserPrefs,
  premiumViewModel: DrxPremiumViewModel,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val isIndo = prefs.language == LanguageMode.INDONESIAN
  val activity = LocalActivity.current
  val context = LocalContext.current
  val authContext = activity ?: context

  val uiState by premiumViewModel.uiState.collectAsStateWithLifecycle()
  val isAuthBusy by premiumViewModel.isAuthBusy.collectAsStateWithLifecycle()
  val isMutationBusy by premiumViewModel.isMutationBusy.collectAsStateWithLifecycle()
  val feedbackBanner by premiumViewModel.feedbackBanner.collectAsStateWithLifecycle()
  val isSpecialPolicyRestrictedFlow by premiumViewModel.isSpecialAccountRestricted.collectAsStateWithLifecycle()

  var promoInput by remember { mutableStateOf("") }

  val readyState = uiState as? PremiumUiState.Ready
  val activeProfile = readyState?.profile
  val isSignedIn = readyState != null || uiState is PremiumUiState.Loading || uiState is PremiumUiState.Error
  val isSpecialRestricted = activeProfile?.isSpecialPolicyRestricted() == true || isSpecialPolicyRestrictedFlow
  val isVip = !isSpecialRestricted && activeProfile?.hasPermanentVipStatus() == true
  val isProActive = !isSpecialRestricted && activeProfile?.hasActivePremiumAccess() == true

  LazyColumn(
    modifier = Modifier.fillMaxSize().background(Color.Transparent).testTag("premium_screen_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.premiumTitle,
        subtitle = strings.premiumSub,
        onBack = onBack,
      )
    }

    feedbackBanner?.let { (message, isError) ->
      item {
        DrxNotificationBanner(
          title = if (isError) (if (isIndo) "Pemberitahuan" else "Notice") else strings.premiumTitle,
          body = message,
          accentColor = if (isError) drxColors.warningAmber else drxColors.optimalGreen,
          icon = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
          onDismiss = { premiumViewModel.clearFeedbackBanner() },
        )
      }
    }

    // Google Account & Entitlement Card
    item {
      val cardAccent =
        when {
          isSpecialRestricted -> drxColors.warningAmber
          isVip -> drxColors.neonCyan
          isProActive -> drxColors.optimalGreen
          else -> drxColors.electricBlue
        }
      DrxGlassCard(
        accentColor = cardAccent,
        highlighted = isVip || isProActive || isSpecialRestricted,
        cornerRadius = 22.dp,
      ) {
        when (val state = uiState) {
          PremiumUiState.SignedOut -> {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Default.AccountCircle,
                contentDescription = strings.premiumGoogleRequiredTitle,
                tint = drxColors.electricBlue,
                modifier = Modifier.size(40.dp),
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = strings.premiumGoogleRequiredTitle,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(4.dp))
                DrxStatusPill(text = strings.premiumFreeBadge, color = drxColors.warningAmber)
              }
            }
            Spacer(Modifier.height(10.dp))
            Text(
              text = strings.premiumGoogleRequiredBody,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            DrxPrimaryButton(
              label =
                if (isAuthBusy) (if (isIndo) "Menghubungkan Google..." else "Signing in...")
                else strings.premiumSignInGoogleBtn,
              icon = Icons.Default.AccountCircle,
              enabled = !isAuthBusy,
              onClick = { premiumViewModel.signInWithGoogle(authContext, isIndo) },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("premium_google_signin_button"),
            )
          }

          PremiumUiState.Loading -> {
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = drxColors.neonCyan,
                strokeWidth = 2.5.dp,
              )
              Text(
                text = if (isIndo) "Memeriksa status Google & lisensi Firestore..." else "Checking Google account & Firestore license...",
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }

          is PremiumUiState.Error -> {
            Text(
              text = if (isIndo) "Gagal Memuat Status Premium" else "Failed to Load Premium Status",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
              color = drxColors.alertCrimson,
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text = state.message,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              DrxSecondaryButton(
                label = if (isIndo) "Muat Ulang" else "Retry",
                icon = Icons.Default.Refresh,
                onClick = { premiumViewModel.syncAccountProfile() },
                modifier = Modifier.weight(1f).testTag("premium_refresh_button"),
              )
              DrxDangerButton(
                label = strings.premiumSignOutBtn,
                onClick = { premiumViewModel.signOut(authContext, isIndo) },
                modifier = Modifier.weight(1f).testTag("premium_google_signout_button"),
              )
            }
          }

          is PremiumUiState.Ready -> {
            AccountReadyHeader(
              profile = state.profile,
              isIndo = isIndo,
              isAuthBusy = isAuthBusy,
              onRefresh = { premiumViewModel.syncAccountProfile() },
              onSignOut = { premiumViewModel.signOut(authContext, isIndo) },
            )
          }
        }
      }
    }

    // Pro Features Entitlement Status
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(
          title = if (isIndo) "Fitur DRX Premium" else "DRX Premium Features",
          actionLabel =
            when {
              isVip -> strings.premiumVipBadge
              isProActive -> strings.premiumActiveBadge
              else -> strings.premiumFreeBadge
            },
        )
        DrxGroupedCard(cornerRadius = 20.dp) {
          DrxPremiumCatalog.benefits.forEachIndexed { idx, benefit ->
            if (idx > 0) {
              DrxHairlineDivider(modifier = Modifier.padding(start = 52.dp, end = 16.dp))
            }
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (isProActive) Icons.Default.CheckCircle else Icons.Default.Lock,
                contentDescription = if (isIndo) benefit.titleId else benefit.titleEn,
                tint = if (isProActive) drxColors.optimalGreen else drxColors.warningAmber,
                modifier = Modifier.size(22.dp),
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (isIndo) benefit.titleId else benefit.titleEn,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                  text = if (isIndo) benefit.detailId else benefit.detailEn,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(Modifier.width(8.dp))
              DrxStatusPill(
                text =
                  if (isProActive) (if (isIndo) "TERBUKA" else "UNLOCKED")
                  else (if (isIndo) "TERKUNCI" else "LOCKED"),
                color = if (isProActive) drxColors.optimalGreen else drxColors.warningAmber,
              )
            }
          }
        }
      }
    }

    if (isSpecialRestricted) {
      item {
        DrxGlassCard(
          accentColor = drxColors.warningAmber,
          highlighted = true,
          cornerRadius = 20.dp,
          modifier = Modifier.fillMaxWidth().testTag("premium_special_policy_card"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Lock,
              contentDescription = "SPECIAL_ACCOUNT",
              tint = drxColors.warningAmber,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (isIndo) "Kebijakan Akun Khusus (SPECIAL_ACCOUNT)" else "Special Policy Restriction (SPECIAL_ACCOUNT)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text =
                  activeProfile?.policyReason?.takeIf { it.isNotBlank() }
                    ?: if (isIndo) {
                      "Akun ini berstatus SPECIAL_ACCOUNT berdasarkan aturan kebijakan server dan tidak dapat melakukan upgrade atau klaim Premium."
                    } else {
                      "This account carries a server-enforced SPECIAL_ACCOUNT policy and cannot upgrade or claim Premium benefits."
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    // Upgrade Plans & Promo Redemption (requires Google Login first; VIP & Special Policy accounts don't buy)
    if (!isVip && !isSpecialRestricted) {
      item {
        DrxSectionHeader(
          title = if (isIndo) "Paket Upgrade & Aktivasi" else "Upgrade Plans & Activation",
        )
      }

      items(DrxPremiumCatalog.plans, key = { it.id }) { plan ->
        val isCurrentPlan = activeProfile?.resolvedTier() == plan.tier && isProActive
        DrxGlassCard(
          accentColor = if (isCurrentPlan) drxColors.optimalGreen else drxColors.electricBlue,
          highlighted = isCurrentPlan,
          cornerRadius = 20.dp,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (isIndo) plan.titleId else plan.titleEn,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text = if (isIndo) plan.subtitleId else plan.subtitleEn,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(Modifier.width(10.dp))
            DrxStatusPill(
              text = plan.priceLabel,
              color = if (isCurrentPlan) drxColors.optimalGreen else drxColors.neonCyan,
            )
          }
          Spacer(Modifier.height(12.dp))
          if (isSignedIn && uiState is PremiumUiState.Ready) {
            DrxPrimaryButton(
              label =
                when {
                  isCurrentPlan -> (if (isIndo) "Paket Aktif" else "Current Plan")
                  isMutationBusy -> (if (isIndo) "Memproses..." else "Processing...")
                  else -> (if (isIndo) "Aktifkan ${plan.titleId}" else "Unlock ${plan.titleEn}")
                },
              icon = Icons.Default.Star,
              enabled = !isMutationBusy && !isCurrentPlan,
              onClick = { premiumViewModel.purchasePlan(plan, isIndo) },
              modifier =
                Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("premium_plan_${plan.id}_button"),
            )
          } else {
            DrxSecondaryButton(
              label =
                if (isIndo) "Masuk Google untuk Membeli" else "Sign in with Google to Buy",
              icon = Icons.Default.AccountCircle,
              enabled = !isAuthBusy,
              onClick = { premiumViewModel.signInWithGoogle(authContext, isIndo) },
              modifier =
                Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("premium_plan_${plan.id}_login_button"),
            )
          }
        }
      }

      // Promo Code Card
      item {
        DrxGlassCard(cornerRadius = 20.dp) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.AutoAwesome,
              contentDescription = strings.premiumPromoBtn,
              tint = drxColors.neonCyan,
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (isIndo) "Buka dengan Kode Promo" else "Unlock with Promo Code",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
          }
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = promoInput,
            onValueChange = { promoInput = it },
            singleLine = true,
            label = { Text(strings.premiumPromoHint) },
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = drxColors.neonCyan,
                unfocusedBorderColor = drxColors.glassBorder,
              ),
            modifier = Modifier.fillMaxWidth().testTag("premium_promo_input"),
          )
          Spacer(Modifier.height(10.dp))
          DrxSecondaryButton(
            label =
              if (isSignedIn && uiState is PremiumUiState.Ready) strings.premiumPromoBtn
              else strings.premiumSignInGoogleBtn,
            enabled = !isMutationBusy && !isAuthBusy && (if (isSignedIn) promoInput.isNotBlank() else true),
            onClick = {
              if (isSignedIn && uiState is PremiumUiState.Ready) {
                premiumViewModel.redeemPromoCode(promoInput, isIndo)
              } else {
                premiumViewModel.signInWithGoogle(authContext, isIndo)
              }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("premium_promo_redeem_button"),
          )
        }
      }
    }

    // Order / VIP Activation History from Firestore
    if (readyState != null && readyState.orders.isNotEmpty()) {
      item {
        DrxSectionHeader(title = strings.premiumOrderHistoryTitle)
      }
      items(readyState.orders, key = { it.id.ifBlank { it.orderRef } }) { order ->
        DrxGlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = order.planId,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              )
              Text(
                text = "${order.orderRef} • ${order.unlockMethod}",
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              val tsMs = order.createdAt?.toDate()?.time
              if (tsMs != null) {
                Text(
                  text = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(tsMs)),
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
              DrxStatusPill(
                text = order.status,
                color = if (order.planId == "PERMANENT_VIP") drxColors.neonCyan else drxColors.optimalGreen,
              )
              Spacer(Modifier.height(4.dp))
              Text(
                text = order.amountLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AccountReadyHeader(
  profile: PremiumAccountProfile,
  isIndo: Boolean,
  isAuthBusy: Boolean,
  onRefresh: () -> Unit,
  onSignOut: () -> Unit,
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val isRestricted = profile.isSpecialPolicyRestricted()
  val isVip = !isRestricted && profile.hasPermanentVipStatus()
  val isPro = !isRestricted && profile.hasActivePremiumAccess()

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = if (isVip) Icons.Default.VerifiedUser else Icons.Default.AccountCircle,
      contentDescription = profile.displayName.ifBlank { "DRX Gamer" },
      tint =
        when {
          isRestricted -> drxColors.warningAmber
          isVip -> drxColors.neonCyan
          isPro -> drxColors.optimalGreen
          else -> drxColors.electricBlue
        },
      modifier = Modifier.size(42.dp),
    )
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = profile.displayName.ifBlank { "DRX Gamer" },
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text =
          when {
            isRestricted -> if (isIndo) "Akun Kebijakan Khusus" else "Special Policy Account"
            isVip -> if (isIndo) "Akun VIP Terverifikasi" else "Verified VIP Account"
            isPro -> if (isIndo) "Akun Google Pro Terhubung" else "Pro Google Account Linked"
            else -> if (isIndo) "Akun Google Terhubung" else "Google Account Linked"
          },
        style = DrxTypographyTokens.caption,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(Modifier.width(8.dp))
    DrxStatusPill(
      text =
        when {
          isRestricted -> "SPECIAL_ACCOUNT"
          isVip -> strings.premiumVipBadge
          isPro -> strings.premiumActiveBadge
          else -> strings.premiumFreeBadge
        },
      color =
        when {
          isRestricted -> drxColors.warningAmber
          isVip -> drxColors.neonCyan
          isPro -> drxColors.optimalGreen
          else -> drxColors.warningAmber
        },
    )
  }

  Spacer(Modifier.height(10.dp))
  Text(
    text =
      when {
        isRestricted ->
          profile.policyReason.ifBlank {
            if (isIndo) "Akses Premium dibatasi oleh kebijakan akun khusus."
            else "Premium upgrades are disabled under Special Account policy."
          }
        isVip -> strings.premiumPermanentVipDesc
        isPro && profile.expiryEpochMs > 0L -> {
          val dateStr = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(profile.expiryEpochMs))
          if (isIndo) "${profile.activePlanLabel} aktif hingga $dateStr."
          else "${profile.activePlanLabel} active until $dateStr."
        }
        isPro -> {
          if (isIndo) "${profile.activePlanLabel} aktif permanen di akun Google Anda."
          else "${profile.activePlanLabel} permanently active on your Google account."
        }
        else -> {
          if (isIndo) "Akun Google terhubung (${profile.activePlanLabel}). Pilih paket di bawah atau tukarkan kode promo."
          else "Google account linked (${profile.activePlanLabel}). Choose a plan below or redeem a promo code."
        }
      },
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )

  Spacer(Modifier.height(12.dp))
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    DrxSecondaryButton(
      label = if (isIndo) "Sinkronkan" else "Sync",
      icon = Icons.Default.Refresh,
      enabled = !isAuthBusy,
      onClick = onRefresh,
      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("premium_refresh_button"),
    )
    DrxDangerButton(
      label = strings.premiumSignOutBtn,
      enabled = !isAuthBusy,
      onClick = onSignOut,
      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("premium_google_signout_button"),
    )
  }
}
