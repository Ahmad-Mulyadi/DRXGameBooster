package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.AccountEntitlementRole
import com.example.data.model.DrxPremiumCatalog
import com.example.data.model.PremiumAccountProfile
import com.example.data.model.PremiumOrderRecord
import com.example.data.model.PremiumPlanOption
import com.example.data.model.PremiumTier
import com.example.data.model.PremiumUnlockSource
import com.example.data.prefs.DrxUserPrefs
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

open class PremiumRepository(private val db: FirebaseFirestore) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private val auth = FirebaseAuth.getInstance()

  private fun requireAuthenticatedUser(): FirebaseUser {
    return auth.currentUser
      ?: throw IllegalStateException("Silakan login dengan akun Google terlebih dahulu.")
  }

  private fun requireUserId(): String = requireAuthenticatedUser().uid

  open fun observeAccountProfile(uid: String): Flow<PremiumAccountProfile?> {
    if (uid.isBlank() || auth.currentUser?.uid != uid) {
      return flowOf(null)
    }
    return flow {
      val currentUid = requireUserId()
      val path = "users/$currentUid"
      emitAll(
        db.collection("users")
          .document(currentUid)
          .snapshots(MetadataChanges.INCLUDE)
          .map { snapshot ->
            snapshot.toObject(
              PremiumAccountProfile::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          }
          .catch { error ->
            val firestoreError =
              generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == currentUid) {
              handleFirestoreError(exceptionToLog, OperationType.GET, path)
            }
            throw error
          }
      )
    }
  }

  open fun observeOrderHistory(uid: String): Flow<List<PremiumOrderRecord>> {
    if (uid.isBlank() || auth.currentUser?.uid != uid) {
      return flowOf(emptyList())
    }
    return flow {
      val currentUid = requireUserId()
      val path = "users/$currentUid/premium_orders"
      emitAll(
        db.collection("users")
          .document(currentUid)
          .collection("premium_orders")
          .orderBy("createdAt", Query.Direction.DESCENDING)
          .snapshots(MetadataChanges.INCLUDE)
          .map { snapshot ->
            snapshot.toObjects(
              PremiumOrderRecord::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          }
          .catch { error ->
            val firestoreError =
              generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == currentUid) {
              handleFirestoreError(exceptionToLog, OperationType.LIST, path)
            }
            throw error
          }
      )
    }
  }

  suspend fun fetchServerEntitlementPolicy(
    uid: String,
    prefs: DrxUserPrefs? = null,
  ): AccountPolicyResolution {
    var policyRestricted = false
    var role = AccountEntitlementRole.FREE
    var reason = ""

    // 1. Read authoritative account_policies/{uid} (read-only by user in firestore.rules)
    val policySnap = runCatching { db.collection("account_policies").document(uid).get().await() }.getOrNull()
    if (policySnap != null && policySnap.exists()) {
      val rawRole = policySnap.getString("role")
      val restrictedFlag = policySnap.getBoolean("specialPolicyRestricted") == true
      val policyReason = policySnap.getString("reason").orEmpty().trim()
      if (restrictedFlag || rawRole.equals(AccountEntitlementRole.SPECIAL_ACCOUNT.name, ignoreCase = true)) {
        policyRestricted = true
        role = AccountEntitlementRole.SPECIAL_ACCOUNT
        reason =
          policyReason.ifBlank {
            "Special policy account restriction is active on this Google account."
          }
      }
    }

    // 2. Read admins/{uid} if not restricted
    if (!policyRestricted) {
      val adminSnap = runCatching { db.collection("admins").document(uid).get().await() }.getOrNull()
      if (adminSnap != null && adminSnap.exists()) {
        role = AccountEntitlementRole.ADMIN
      }
    }

    // 3. Consult DRX control backend /api/v1/entitlements/resolve when configured
    if (prefs != null) {
      val backendRes = DrxControlRemoteRepository.resolveBackendEntitlement(prefs, uid)
      if (backendRes != null) {
        if (backendRes.specialPolicyRestricted ||
          backendRes.role.equals(AccountEntitlementRole.SPECIAL_ACCOUNT.name, ignoreCase = true)
        ) {
          policyRestricted = true
          role = AccountEntitlementRole.SPECIAL_ACCOUNT
          if (backendRes.reason.isNotBlank()) {
            reason = backendRes.reason
          }
        } else if (!policyRestricted &&
          backendRes.role.equals(AccountEntitlementRole.ADMIN.name, ignoreCase = true)
        ) {
          role = AccountEntitlementRole.ADMIN
        }
      }
    }

    return AccountPolicyResolution(
      role = role,
      specialPolicyRestricted = policyRestricted,
      reason = reason,
    )
  }

  data class AccountPolicyResolution(
    val role: AccountEntitlementRole,
    val specialPolicyRestricted: Boolean,
    val reason: String = "",
  )

  suspend fun syncSignedInUserProfile(prefs: DrxUserPrefs? = null): Result<PremiumAccountProfile> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val user = requireAuthenticatedUser()
      val uid = user.uid
      val email = user.email.orEmpty().trim()
      val displayName =
        user.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "DRX Gamer"

      val userRef = db.collection("users").document(uid)
      docPath = userRef.path
      val existingSnap = userRef.get().await()

      if (!existingSnap.exists()) {
        // firestore.rules allows client create only with role in ['FREE','PREMIUM'] and specialPolicyRestricted == false
        val createPayload =
          mapOf(
            "userId" to uid,
            "email" to email,
            "displayName" to displayName.take(120),
            "tier" to PremiumTier.FREE.name,
            "premiumUnlocked" to false,
            "permanent" to false,
            "unlockSource" to PremiumUnlockSource.NONE.name,
            "activePlanLabel" to "Free Tier",
            "expiryEpochMs" to 0L,
            "role" to AccountEntitlementRole.FREE.name,
            "specialPolicyRestricted" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        userRef.set(createPayload).await()
      } else {
        val existingProfile =
          existingSnap.toObject(
            PremiumAccountProfile::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        if (existingProfile != null && existingProfile.displayName != displayName.take(120)) {
          userRef.update(
            mapOf(
              "displayName" to displayName.take(120),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
        }
      }

      val refreshedSnap = userRef.get().await()
      val baseProfile =
        refreshedSnap.toObject(
          PremiumAccountProfile::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
          ?: PremiumAccountProfile(
            id = uid,
            userId = uid,
            email = email,
            displayName = displayName,
            tier = PremiumTier.FREE.name,
            premiumUnlocked = false,
            permanent = false,
            unlockSource = PremiumUnlockSource.NONE.name,
            activePlanLabel = "Free Tier",
          )

      val serverPolicy = fetchServerEntitlementPolicy(uid, prefs)
      val effectiveProfile =
        when {
          baseProfile.isSpecialPolicyRestricted() || serverPolicy.specialPolicyRestricted ->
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
                serverPolicy.reason.ifBlank {
                  "Akun ini berstatus Special Account dan dibatasi dari akses DRX Premium."
                },
            )
          serverPolicy.role == AccountEntitlementRole.ADMIN ->
            baseProfile.copy(role = AccountEntitlementRole.ADMIN.name)
          else -> baseProfile
        }

      Result.success(effectiveProfile)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun purchasePlan(
    plan: PremiumPlanOption,
    unlockSource: PremiumUnlockSource = plan.defaultUnlockSource,
    customOrderRef: String? = null,
    prefs: DrxUserPrefs? = null,
  ): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val user = requireAuthenticatedUser()
      val uid = user.uid
      require(plan.tier in setOf(PremiumTier.PRO_MONTHLY, PremiumTier.PRO_YEARLY, PremiumTier.PRO_LIFETIME)) {
        "Invalid plan tier for purchase: ${plan.tier}"
      }
      require(
        unlockSource in
          setOf(
            PremiumUnlockSource.GOOGLE_PLAY_PASS,
            PremiumUnlockSource.PROMO_CODE,
            PremiumUnlockSource.TRIAL_UNLOCK,
          )
      ) {
        "Invalid unlock source: $unlockSource"
      }

      val syncRes = syncSignedInUserProfile(prefs)
      if (syncRes.isFailure) {
        return Result.failure(syncRes.exceptionOrNull() ?: IllegalStateException("Profile sync failed"))
      }
      val resolved = syncRes.getOrNull()
      if (resolved?.isSpecialPolicyRestricted() == true) {
        return Result.failure(
          IllegalStateException(
            resolved.policyReason.ifBlank {
              "Akun berstatus Special Account tunduk pada pembatasan kebijakan dan tidak dapat mengaktifkan DRX Premium."
            }
          )
        )
      }
      if (resolved?.hasPermanentVipStatus() == true) {
        return Result.success(Unit)
      }

      val nowMs = System.currentTimeMillis()
      val expiryEpochMs =
        if (plan.durationDays <= 0) 0L else nowMs + plan.durationDays.toLong() * 86_400_000L
      val displayName =
        user.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "DRX Gamer"
      val orderId = "ord_${UUID.randomUUID().toString().replace("-", "").take(16)}"
      val orderRefString =
        customOrderRef?.trim()?.takeIf { it.isNotEmpty() }?.take(80)
          ?: "DRX-${plan.id}-${nowMs.toString().takeLast(6)}"

      val userRef = db.collection("users").document(uid)
      val orderDocRef = userRef.collection("premium_orders").document(orderId)
      docPath = userRef.path

      val batch = db.batch()
      batch.update(
        userRef,
        mapOf(
          "displayName" to displayName.take(120),
          "tier" to plan.tier.name,
          "premiumUnlocked" to true,
          "permanent" to false,
          "unlockSource" to unlockSource.name,
          "activePlanLabel" to plan.titleEn.take(80),
          "expiryEpochMs" to expiryEpochMs,
          "role" to AccountEntitlementRole.PREMIUM.name,
          "specialPolicyRestricted" to false,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.set(
        orderDocRef,
        mapOf(
          "userId" to uid,
          "orderRef" to orderRefString,
          "planId" to plan.tier.name,
          "unlockMethod" to unlockSource.name,
          "amountLabel" to plan.priceLabel.take(40),
          "status" to "COMPLETED",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun redeemPromoCode(
    rawCode: String,
    prefs: DrxUserPrefs? = null,
  ): Result<Unit> {
    val cleanCode = rawCode.trim().uppercase()
    if (!DrxPremiumCatalog.isValidPromoCode(cleanCode)) {
      return Result.failure(IllegalArgumentException("Kode promo tidak valid."))
    }
    val yearlyPlan =
      DrxPremiumCatalog.plans.firstOrNull { it.tier == PremiumTier.PRO_YEARLY }
        ?: DrxPremiumCatalog.plans.first()
    return purchasePlan(
      plan = yearlyPlan,
      unlockSource = PremiumUnlockSource.PROMO_CODE,
      customOrderRef = "PROMO-$cleanCode",
      prefs = prefs,
    )
  }
}
