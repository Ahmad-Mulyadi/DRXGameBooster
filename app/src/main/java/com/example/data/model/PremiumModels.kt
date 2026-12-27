package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AccountEntitlementRole {
  FREE,
  PREMIUM,
  ADMIN,
  SPECIAL_ACCOUNT;

  companion object {
    fun fromRaw(raw: String?): AccountEntitlementRole =
      entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FREE
  }
}

enum class PremiumTier(val labelEn: String, val labelId: String) {
  FREE("Free Tier", "Gratis"),
  PRO_MONTHLY("DRX Pro Monthly", "DRX Pro Bulanan"),
  PRO_YEARLY("DRX Pro Yearly", "DRX Pro Tahunan"),
  PRO_LIFETIME("DRX Pro Lifetime", "DRX Pro Selamanya"),
  PERMANENT_VIP("Permanent VIP", "VIP Permanen");

  companion object {
    fun fromRaw(raw: String?): PremiumTier =
      entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FREE
  }
}

enum class PremiumUnlockSource {
  NONE,
  VIP_EMAIL,
  GOOGLE_PLAY_PASS,
  PROMO_CODE,
  TRIAL_UNLOCK;

  companion object {
    fun fromRaw(raw: String?): PremiumUnlockSource =
      entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NONE
  }
}

@Keep
@IgnoreExtraProperties
data class PremiumAccountProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val email: String = "",
  val displayName: String = "",
  val tier: String = PremiumTier.FREE.name,
  val premiumUnlocked: Boolean = false,
  val permanent: Boolean = false,
  val unlockSource: String = PremiumUnlockSource.NONE.name,
  val activePlanLabel: String = "Free Tier",
  val expiryEpochMs: Long = 0L,
  val role: String = AccountEntitlementRole.FREE.name,
  val specialPolicyRestricted: Boolean = false,
  @get:Exclude val policyReason: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun resolvedTier(): PremiumTier = PremiumTier.fromRaw(tier)

  fun resolvedSource(): PremiumUnlockSource = PremiumUnlockSource.fromRaw(unlockSource)

  fun resolvedRole(): AccountEntitlementRole = AccountEntitlementRole.fromRaw(role)

  fun isSpecialPolicyRestricted(): Boolean =
    specialPolicyRestricted || resolvedRole() == AccountEntitlementRole.SPECIAL_ACCOUNT

  fun hasActivePremiumAccess(nowMs: Long = System.currentTimeMillis()): Boolean {
    if (isSpecialPolicyRestricted()) return false
    if (resolvedRole() == AccountEntitlementRole.ADMIN && premiumUnlocked) return true
    if (resolvedTier() == PremiumTier.PERMANENT_VIP && permanent && premiumUnlocked) return true
    if (!premiumUnlocked) return false
    if (resolvedTier() == PremiumTier.FREE) return false
    return expiryEpochMs == 0L || expiryEpochMs > nowMs
  }

  fun hasPermanentVipStatus(): Boolean {
    if (isSpecialPolicyRestricted()) return false
    return resolvedTier() == PremiumTier.PERMANENT_VIP &&
      permanent &&
      premiumUnlocked &&
      resolvedSource() == PremiumUnlockSource.VIP_EMAIL
  }
}

@Keep
@IgnoreExtraProperties
data class PremiumOrderRecord(
  @DocumentId val id: String = "",
  val userId: String = "",
  val orderRef: String = "",
  val planId: String = "",
  val unlockMethod: String = "",
  val amountLabel: String = "",
  val status: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class PremiumPlanOption(
  val id: String,
  val tier: PremiumTier,
  val titleId: String,
  val titleEn: String,
  val subtitleId: String,
  val subtitleEn: String,
  val priceLabel: String,
  val durationDays: Int,
  val defaultUnlockSource: PremiumUnlockSource,
)

data class PremiumFeatureBenefit(
  val key: String,
  val titleId: String,
  val titleEn: String,
  val detailId: String,
  val detailEn: String,
)

sealed interface PremiumUiState {
  data object SignedOut : PremiumUiState

  data object Loading : PremiumUiState

  data class Ready(
    val profile: PremiumAccountProfile,
    val orders: List<PremiumOrderRecord>,
  ) : PremiumUiState

  data class Error(val message: String) : PremiumUiState
}

object DrxPremiumCatalog {
  private val validPromoCodes = setOf("DRXPRO2026", "DERREXVIP", "DRXTURBO", "NANAYPRO")

  fun isValidPromoCode(code: String): Boolean =
    validPromoCodes.contains(code.trim().uppercase())

  val plans: List<PremiumPlanOption> =
    listOf(
      PremiumPlanOption(
        id = "PRO_MONTHLY",
        tier = PremiumTier.PRO_MONTHLY,
        titleId = "DRX Pro Bulanan",
        titleEn = "DRX Pro Monthly",
        subtitleId = "Buka semua otomasi profil & rekaman sidebar selama 30 hari",
        subtitleEn = "Unlock full profile automation & sidebar recording for 30 days",
        priceLabel = "Rp 29.000 / bln",
        durationDays = 30,
        defaultUnlockSource = PremiumUnlockSource.GOOGLE_PLAY_PASS,
      ),
      PremiumPlanOption(
        id = "PRO_YEARLY",
        tier = PremiumTier.PRO_YEARLY,
        titleId = "DRX Pro Tahunan",
        titleEn = "DRX Pro Yearly",
        subtitleId = "Hemat 45% + prioritas AI DRXBOT & backup profil",
        subtitleEn = "Save 45% + priority DRXBOT AI & profile sync",
        priceLabel = "Rp 189.000 / thn",
        durationDays = 365,
        defaultUnlockSource = PremiumUnlockSource.GOOGLE_PLAY_PASS,
      ),
      PremiumPlanOption(
        id = "PRO_LIFETIME",
        tier = PremiumTier.PRO_LIFETIME,
        titleId = "DRX Pro Lifetime",
        titleEn = "DRX Pro Lifetime",
        subtitleId = "Aktif permanen untuk akun Google Anda tanpa perpanjangan",
        subtitleEn = "Permanent Pro unlock tied to your signed-in Google account",
        priceLabel = "Rp 399.000 Sekali Bayar",
        durationDays = 0,
        defaultUnlockSource = PremiumUnlockSource.GOOGLE_PLAY_PASS,
      ),
    )

  val benefits: List<PremiumFeatureBenefit> =
    listOf(
      PremiumFeatureBenefit(
        key = "auto_profile",
        titleId = "Otomasi Profil Per-Game Tanpa Batas",
        titleEn = "Unlimited Per-Game Auto Profiles",
        detailId = "Terapkan kecerahan layar, volume media/dering & DND otomatis saat game diluncurkan",
        detailEn = "Auto-apply display brightness, media/ring volume & DND on game launch",
      ),
      PremiumFeatureBenefit(
        key = "floating_pro",
        titleId = "Floating Sidebar & Quick-Launch Pro",
        titleEn = "Floating Sidebar & Quick-Launch Pro",
        detailId = "Kontrol volume instan, rekam layar HD & timer taktis langsung di atas game",
        detailEn = "Instant volume mixer, HD screen recording & tactical timer overlay in-game",
      ),
      PremiumFeatureBenefit(
        key = "ai_image",
        titleId = "DRXBOT AI & Foto Fitur Update Otomatis",
        titleEn = "DRXBOT AI & Auto Feature Artwork",
        detailId = "Generasi ilustrasi fitur rilis otomatis dan konsultasi performa dengan Gemini",
        detailEn = "Automatic release feature artwork generation and Gemini performance advice",
      ),
      PremiumFeatureBenefit(
        key = "cloud_entitlement",
        titleId = "Sinkronisasi Lisensi Akun Google",
        titleEn = "Google Account License Sync",
        detailId = "Status Premium & riwayat aktivasi tersimpan aman di Firestore untuk akun Anda",
        detailEn = "Premium status & activation records safely synced to your Google account",
      ),
    )
}
