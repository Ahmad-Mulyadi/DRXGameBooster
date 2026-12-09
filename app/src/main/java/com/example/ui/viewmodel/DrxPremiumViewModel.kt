package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.DrxPremiumCatalog
import com.example.data.model.PremiumAccountProfile
import com.example.data.model.PremiumOrderRecord
import com.example.data.model.PremiumPlanOption
import com.example.data.model.PremiumUiState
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DrxPremiumViewModel(
  private val currentUid: String?,
  private val repository: PremiumRepository,
) : ViewModel() {

  private val _isAuthBusy = MutableStateFlow(false)
  val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

  private val _isMutationBusy = MutableStateFlow(false)
  val isMutationBusy: StateFlow<Boolean> = _isMutationBusy.asStateFlow()

  private val _feedbackBanner = MutableStateFlow<Pair<String, Boolean>?>(null)
  val feedbackBanner: StateFlow<Pair<String, Boolean>?> = _feedbackBanner.asStateFlow()

  val uiState: StateFlow<PremiumUiState> =
    if (currentUid.isNullOrBlank()) {
      MutableStateFlow<PremiumUiState>(PremiumUiState.SignedOut).asStateFlow()
    } else {
      combine(
        repository.observeAccountProfile(currentUid),
        repository.observeOrderHistory(currentUid),
      ) { profile, orders ->
        val resolvedProfile =
          profile
            ?: buildFallbackProfileForUid(currentUid)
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

  init {
    if (!currentUid.isNullOrBlank()) {
      syncAccountProfile()
    }
  }

  private fun buildFallbackProfileForUid(uid: String): PremiumAccountProfile {
    val user = FirebaseAuth.getInstance().currentUser
    val email = user?.email.orEmpty()
    val isVip = DrxPremiumCatalog.isPermanentVipEmail(email) && user?.isEmailVerified == true
    return PremiumAccountProfile(
      id = uid,
      userId = uid,
      email = email,
      displayName = user?.displayName ?: email.substringBefore("@"),
      tier = if (isVip) "PERMANENT_VIP" else "FREE",
      premiumUnlocked = isVip,
      permanent = isVip,
      unlockSource = if (isVip) "VIP_EMAIL" else "NONE",
      activePlanLabel = if (isVip) "DRX Permanent VIP" else "Free Tier",
    )
  }

  fun syncAccountProfile() {
    if (currentUid.isNullOrBlank()) return
    viewModelScope.launch {
      val result = repository.syncSignedInUserProfile()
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
        val email = FirebaseAuth.getInstance().currentUser?.email
        val isVip = DrxPremiumCatalog.isPermanentVipEmail(email)
        _feedbackBanner.value =
          if (isVip) {
            (if (isIndo) "Login VIP berhasil! Premium permanen aktif untuk $email."
            else "VIP sign-in succeeded! Permanent Premium unlocked for $email.") to false
          } else {
            (if (isIndo) "Berhasil masuk dengan Google ($email)."
            else "Signed in with Google ($email).") to false
          }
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
    if (_isMutationBusy.value) return
    viewModelScope.launch {
      _isMutationBusy.value = true
      val res = repository.purchasePlan(plan)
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
    if (code.isBlank() || _isMutationBusy.value) return
    viewModelScope.launch {
      _isMutationBusy.value = true
      val res = repository.redeemPromoCode(code)
      _isMutationBusy.value = false
      if (res.isSuccess) {
        _feedbackBanner.value =
          (if (isIndo) "Kode promo berhasil membuka DRX Pro Tahunan!"
          else "Promo code redeemed! DRX Pro Yearly is now active.") to false
      } else {
        _feedbackBanner.value =
          (if (isIndo) "Kode promo tidak valid. Coba DRXPRO2026."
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
          DrxPremiumViewModel(
            currentUid = uid,
            repository = PremiumRepository(context.applicationContext),
          )
        }
      }
  }
}
