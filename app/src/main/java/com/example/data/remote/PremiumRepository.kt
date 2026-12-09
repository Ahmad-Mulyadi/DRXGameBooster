package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.DrxPremiumCatalog
import com.example.data.model.PremiumAccountProfile
import com.example.data.model.PremiumOrderRecord
import com.example.data.model.PremiumPlanOption
import com.example.data.model.PremiumTier
import com.example.data.model.PremiumUnlockSource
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

class PremiumRepository(private val db: FirebaseFirestore) {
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

  fun observeAccountProfile(uid: String): Flow<PremiumAccountProfile?> {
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

  fun observeOrderHistory(uid: String): Flow<List<PremiumOrderRecord>> {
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

  suspend fun syncSignedInUserProfile(): Result<PremiumAccountProfile> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val user = requireAuthenticatedUser()
      val uid = user.uid
      val email = user.email.orEmpty().trim()
      val displayName =
        user.displayName?.trim()?.takeIf { it.isNotEmpty() }
          ?: email.substringBefore("@").ifBlank { "DRX Gamer" }
      val isPermanentVip = DrxPremiumCatalog.isPermanentVipEmail(email) && user.isEmailVerified

      val userRef = db.collection("users").document(uid)
      docPath = userRef.path
      val existingSnap = userRef.get().await()

      if (!existingSnap.exists()) {
        val createPayload =
          mapOf(
            "userId" to uid,
            "email" to email,
            "displayName" to displayName.take(120),
            "tier" to if (isPermanentVip) PremiumTier.PERMANENT_VIP.name else PremiumTier.FREE.name,
            "premiumUnlocked" to isPermanentVip,
            "permanent" to isPermanentVip,
            "unlockSource" to
              if (isPermanentVip) PremiumUnlockSource.VIP_EMAIL.name
              else PremiumUnlockSource.NONE.name,
            "activePlanLabel" to if (isPermanentVip) "DRX Permanent VIP" else "Free Tier",
            "expiryEpochMs" to 0L,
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
        if (isPermanentVip && existingProfile?.hasPermanentVipStatus() != true) {
          val vipUpgradePayload =
            mapOf(
              "displayName" to displayName.take(120),
              "tier" to PremiumTier.PERMANENT_VIP.name,
              "premiumUnlocked" to true,
              "permanent" to true,
              "unlockSource" to PremiumUnlockSource.VIP_EMAIL.name,
              "activePlanLabel" to "DRX Permanent VIP",
              "expiryEpochMs" to 0L,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          userRef.update(vipUpgradePayload).await()
        } else if (existingProfile != null && existingProfile.displayName != displayName.take(120)) {
          userRef.update(
            mapOf(
              "displayName" to displayName.take(120),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
        }
      }

      if (isPermanentVip) {
        ensurePermanentVipOrderRecord(uid)
      }

      val refreshedSnap = userRef.get().await()
      val profile =
        refreshedSnap.toObject(
          PremiumAccountProfile::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
          ?: PremiumAccountProfile(
            id = uid,
            userId = uid,
            email = email,
            displayName = displayName,
            tier = if (isPermanentVip) PremiumTier.PERMANENT_VIP.name else PremiumTier.FREE.name,
            premiumUnlocked = isPermanentVip,
            permanent = isPermanentVip,
            unlockSource =
              if (isPermanentVip) PremiumUnlockSource.VIP_EMAIL.name
              else PremiumUnlockSource.NONE.name,
            activePlanLabel = if (isPermanentVip) "DRX Permanent VIP" else "Free Tier",
          )
      Result.success(profile)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  private suspend fun ensurePermanentVipOrderRecord(uid: String) {
    val vipOrderRef = db.collection("users").document(uid).collection("premium_orders").document("vip_permanent_yadi")
    val snap = vipOrderRef.get().await()
    if (!snap.exists()) {
      val orderPayload =
        mapOf(
          "userId" to uid,
          "orderRef" to "VIP-PERMANENT-YADI",
          "planId" to PremiumTier.PERMANENT_VIP.name,
          "unlockMethod" to PremiumUnlockSource.VIP_EMAIL.name,
          "amountLabel" to "VIP Permanent",
          "status" to "VERIFIED",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      vipOrderRef.set(orderPayload).await()
    }
  }

  suspend fun purchasePlan(
    plan: PremiumPlanOption,
    unlockSource: PremiumUnlockSource = plan.defaultUnlockSource,
    customOrderRef: String? = null,
  ): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val user = requireAuthenticatedUser()
      val uid = user.uid
      if (DrxPremiumCatalog.isPermanentVipEmail(user.email) && user.isEmailVerified) {
        syncSignedInUserProfile()
        return Result.success(Unit)
      }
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

      val syncRes = syncSignedInUserProfile()
      if (syncRes.isFailure) {
        return Result.failure(syncRes.exceptionOrNull() ?: IllegalStateException("Profile sync failed"))
      }

      val nowMs = System.currentTimeMillis()
      val expiryEpochMs =
        if (plan.durationDays <= 0) 0L else nowMs + plan.durationDays.toLong() * 86_400_000L
      val displayName =
        user.displayName?.trim()?.takeIf { it.isNotEmpty() }
          ?: user.email?.substringBefore("@").orEmpty().ifBlank { "DRX Gamer" }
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

  suspend fun redeemPromoCode(rawCode: String): Result<Unit> {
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
    )
  }
}
