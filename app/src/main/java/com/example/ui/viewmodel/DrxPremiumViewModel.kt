package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.AccountEntitlementRole
import com.example.data.model.PremiumAccountProfile
import com.example.data.model.PremiumPlanOption
import com.example.data.model.PremiumTier
import com.example.data.model.PremiumUiState
import com.example.data.model.PremiumUnlockSource
import com.example.data.prefs.DrxPreferences
import com.example.data.remote.GoogleSignInManager
import com.example.data.remote.PremiumRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DrxPremiumViewModel(
  private val currentUid: String?,
  private val repository: PremiumRepository,
  private val prefsStore: DrxPreferences? = null,
) : ViewModel() {

  private val _isAuthBusy = MutableStateFlow(false)
  val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

  private val _isMutationBusy = MutableStateFlow(false)
  val isMutationBusy: StateFlow<Boolean> = _isMutationBusy.asStateFlow()

  private val _feedbackBanner = MutableStateFlow<Pair<String, Boolean>?>(null)
  val feedbackBanner: StateFlow<Pair<String, Boolean>?> = _feedbackBanner.asStateFlow()

  private val _serverPolicyOverride = MutableStateFlow<PremiumRepository.AccountPolicyResolution?>(null)

  val uiState: StateFlow<PremiumUiState> =
    if (currentUid.isNullOrBlank()) {
      MutableStateFlow<PremiumUiState>(PremiumUiState.SignedOut).asStateFlow()
    } else {
      combine(
        repository.observeAccountProfile(currentUid),
        repository.observeOrderHistory(currentUid),
        _serverPolicyOverride,
      ) { profile, orders, serverPolicy ->
        val baseProfile = profile ?: buildFallbackProfileForUid(currentUid)
        val resolvedProfile =
          when {
            baseProfile.isSpecialPolicyRestricted() || serverPolicy?.specialPolicyRestricted == true ->
              baseProfile.copy(
                role = AccountEntitlementRole.SPECIAL_ACCOUNT.name,
                specialPolicyRestricted = true,
                tier = PremiumTier.FREE.name,
                premiumUnlocked = false,
                permanent = false,
                unlockSource = PremiumUnlockSource.NONE.name,
                activePlanLabel = "Special Policy Account",
                expiryEpochMs = 0L,
                policyReason =
                  serverPolicy?.reason?.takeIf { it.isNotBlank() }
                    ?: "Akun ini tunduk pada kebijakan Special Account dan tidak dapat memperoleh akses Premium.",
              )
            serverPolicy?.role == AccountEntitlementRole.ADMIN ->
              baseProfile.copy(role = AccountEntitlementRole.ADMIN.name)
            else -> baseProfile
          }
        PremiumUiState.Ready(profile = resolvedProfile, orders = orders) as PremiumUiState
      }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val rootError = firestoreError ?: error
          emit(
            PremiumUiState.Error(
              rootError.message ?: "Gagal memuat status akun DRX Premium dari Firestore."
            )
          )
        }
        .stateIn(
          scope = viewModelScope,
          started = SharingStarted.WhileSubscribed(5_000L),
          initialValue = PremiumUiState.Loading,
        )
    }

  val isPremiumUnlocked: StateFlow<Boolean> =
    uiState
      .map { state ->
        (state as? PremiumUiState.Ready)?.profile?.hasActivePremiumAccess() == true
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

  val isPermanentVip: StateFlow<Boolean> =
    uiState
      .map { state ->
        (state as? PremiumUiState.Ready)?.profile?.hasPermanentVipStatus() == true
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

  val isSpecialAccountRestricted: StateFlow<Boolean> =
    uiState
      .map { state ->
        (state as? PremiumUiState.Ready)?.profile?.isSpecialPolicyRestricted() == true
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

  val resolvedRole: StateFlow<AccountEntitlementRole> =
    uiState
      .map { state ->
        (state as? PremiumUiState.Ready)?.profile?.resolvedRole() ?: AccountEntitlementRole.FREE
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AccountEntitlementRole.FREE)

  init {
    if (!currentUid.isNullOrBlank()) {
      syncAccountProfile()
    }
  }

  private fun buildFallbackProfileForUid(uid: String): PremiumAccountProfile {
    val user = FirebaseAuth.getInstance().currentUser
    val displayName =
      user?.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "DRX Gamer"
    return PremiumAccountProfile(
      id = uid,
      userId = uid,
      email = "",
      displayName = displayName,
      tier = "FREE",
      premiumUnlocked = false,
      permanent = false,
      unlockSource = "NONE",
      activePlanLabel = "Free Tier",
    )
  }

  fun syncAccountProfile() {
    if (currentUid.isNullOrBlank()) return
    viewModelScope.launch {
      val currentPrefs = prefsStore?.prefsFlow?.firstOrNull()
      val result = repository.syncSignedInUserProfile(currentPrefs)
      result.onSuccess { profile ->
        _serverPolicyOverride.value =
          PremiumRepository.AccountPolicyResolution(
            role = profile.resolvedRole(),
            specialPolicyRestricted = profile.isSpecialPolicyRestricted(),
            reason = profile.policyReason,
          )
      }
      if (result.isFailure) {
        val msg = result.exceptionOrNull()?.localizedMessage ?: "Sinkronisasi akun gagal."
        _feedbackBanner.value = msg to true
      }
    }
  }

  fun signInWithGoogle(activityContext: Context, isIndo: Boolean) {
    if (_isAuthBusy.value) return
    _isAuthBusy.value = true
    _feedbackBanner.value = null
    GoogleSignInManager.signInInteractive(
      context = activityContext,
      scope = viewModelScope,
      onAuthSuccess = {
        _isAuthBusy.value = false
        _feedbackBanner.value =
          (if (isIndo) "Berhasil masuk dengan akun Google." else "Signed in with Google account.") to false
      },
      onAuthError = { msg ->
        _isAuthBusy.value = false
        _feedbackBanner.value = msg to true
      },
      onAuthCancelled = {
        _isAuthBusy.value = false
      },
    )
  }

  fun signOut(context: Context, isIndo: Boolean) {
    if (_isAuthBusy.value) return
    _isAuthBusy.value = true
    GoogleSignInManager.signOut(
      context = context,
      scope = viewModelScope,
      onSignOutComplete = {
        _isAuthBusy.value = false
        _serverPolicyOverride.value = null
        _feedbackBanner.value =
          (if (isIndo) "Akun Google telah keluar." else "Signed out of Google account.") to false
      },
    )
  }

  fun purchasePlan(plan: PremiumPlanOption, isIndo: Boolean) {
    if (currentUid.isNullOrBlank()) {
      _feedbackBanner.value =
        (if (isIndo) "Login dengan akun Google terlebih dahulu sebelum membeli Premium."
        else "Please sign in with a Google account before purchasing Premium.") to true
      return
    }
    if (isSpecialAccountRestricted.value) {
      _feedbackBanner.value =
        (if (isIndo) "Akun Special Account dibatasi oleh kebijakan server dan tidak dapat membuka Premium."
        else "This Special Account is restricted by server policy and cannot unlock Premium.") to true
      return
    }
    if (_isMutationBusy.value) return
    viewModelScope.launch {
      _isMutationBusy.value = true
      val currentPrefs = prefsStore?.prefsFlow?.firstOrNull()
      val res = repository.purchasePlan(plan, prefs = currentPrefs)
      _isMutationBusy.value = false
      if (res.isSuccess) {
        _feedbackBanner.value =
          (if (isIndo) "${plan.titleId} berhasil diaktifkan untuk akun Google Anda!"
          else "${plan.titleEn} activated for your Google account!") to false
      } else {
        _feedbackBanner.value =
          (res.exceptionOrNull()?.localizedMessage
            ?: if (isIndo) "Pembelian gagal diproses." else "Purchase failed.") to true
      }
    }
  }

  fun redeemPromoCode(code: String, isIndo: Boolean) {
    if (currentUid.isNullOrBlank()) {
      _feedbackBanner.value =
        (if (isIndo) "Login akun Google wajib sebelum menukar kode promo."
        else "Google Sign-In is required before redeeming a promo code.") to true
      return
    }
    if (isSpecialAccountRestricted.value) {
      _feedbackBanner.value =
        (if (isIndo) "Penukaran kode promo dinonaktifkan untuk akun Special Account."
        else "Promo code redemption is disabled for Special Account policies.") to true
      return
    }
    if (code.isBlank() || _isMutationBusy.value) return
    viewModelScope.launch {
      _isMutationBusy.value = true
      val currentPrefs = prefsStore?.prefsFlow?.firstOrNull()
      val res = repository.redeemPromoCode(code, prefs = currentPrefs)
      _isMutationBusy.value = false
      if (res.isSuccess) {
        _feedbackBanner.value =
          (if (isIndo) "Kode promo berhasil membuka DRX Pro Tahunan!"
          else "Promo code redeemed! DRX Pro Yearly is now active.") to false
      } else {
        _feedbackBanner.value =
          (res.exceptionOrNull()?.localizedMessage
            ?: if (isIndo) "Kode promo tidak valid. Coba DRXPRO2026."
            else "Invalid promo code. Try DRXPRO2026.") to true
      }
    }
  }

  fun clearFeedbackBanner() {
    _feedbackBanner.value = null
  }

  companion object {
    fun factory(context: Context, uid: String?): ViewModelProvider.Factory =
      viewModelFactory {
        initializer {
          val appCtx = context.applicationContext
          DrxPremiumViewModel(
            currentUid = uid,
            repository = PremiumRepository(appCtx),
            prefsStore = DrxPreferences(appCtx),
          )
        }
      }
  }
}
