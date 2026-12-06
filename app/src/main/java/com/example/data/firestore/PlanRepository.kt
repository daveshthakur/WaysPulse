package com.example.data.firestore

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.billing.BillingConfig
import com.example.data.billing.PricingTier
import com.example.data.model.PlanTier
import com.example.data.model.UserPlanDocument
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.ceil

data class PlanSnapshot(
    val plan: PlanTier = PlanTier.FREE,
    val isPro: Boolean = false,
    val trialDaysLeft: Int = 0,
    val hasUsedTrial: Boolean = false,
    val trialEnded: Boolean = false,
    val isFirebaseReady: Boolean = true,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

object FirebaseConfigGuard {
    fun isFirebaseConfigured(context: Context): Boolean {
        return runCatching {
            val apps = FirebaseApp.getApps(context.applicationContext)
            if (apps.isEmpty()) return false
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            val webClientId = context.applicationContext.getString(R.string.default_web_client_id)
            dbId.isNotBlank() && webClientId.isNotBlank()
        }.getOrDefault(false)
    }

    fun getFirestoreOrNull(context: Context): FirebaseFirestore? {
        if (!isFirebaseConfigured(context)) return null
        return runCatching {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.getOrNull()
    }
}

class PlanRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseConfigGuard.getFirestoreOrNull(context)
    )

    val isFirebaseReady: Boolean
        get() = db != null

    /**
     * Observes `users/{uid}` and computes trial/pro status strictly from Firestore server timestamps
     * (`trialStart`, `trialEnds`, `proUntil`, and server-resolved `updatedAt`) — NEVER from device clock.
     */
    fun observeUserPlan(userId: String?): Flow<PlanSnapshot> = flow {
        val firestore = db
        if (firestore == null) {
            emit(PlanSnapshot(plan = PlanTier.FREE, isPro = false, isFirebaseReady = false))
            return@flow
        }
        if (userId.isNullOrBlank() || auth.currentUser?.uid != userId) {
            emit(PlanSnapshot(plan = PlanTier.FREE, isPro = false, isFirebaseReady = true))
            return@flow
        }

        val docRef = firestore.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot -> computePlanFromServerSnapshot(snapshot) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    emit(
                        PlanSnapshot(
                            plan = PlanTier.FREE,
                            isPro = false,
                            isFirebaseReady = true,
                            errorMessage = (firestoreError ?: error).localizedMessage
                        )
                    )
                }
        )
    }

    /**
     * Touches `updatedAt` with `FieldValue.serverTimestamp()` on an existing `users/{uid}` doc
     * so Firestore resolves the authoritative server clock (avoiding any reliance on device clock).
     */
    suspend fun syncServerClock(userId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Firebase not configured"))
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || uid != userId) {
            return Result.failure(IllegalStateException("Not signed in"))
        }
        val docRef = firestore.collection("users").document(uid)
        return try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(mapOf("updatedAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    /**
     * Starts the one-time 7-day free trial for a signed-in Google user by writing `trialStart`
     * with `FieldValue.serverTimestamp()` and `plan = "trial"`.
     * Enforced both here and strictly in `firestore.rules` (create-only, no delete, no reset).
     */
    suspend fun startFreeTrial(userId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Firebase setup needed"))
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || uid != userId) {
            return Result.failure(IllegalStateException("Sign in with Google first to start your trial."))
        }
        val docRef = firestore.collection("users").document(uid)
        return try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                return Result.failure(IllegalStateException("Free trial already used on this Google account."))
            }
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "plan" to PlanTier.TRIAL.firestoreValue,
                    "trialStart" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun joinProWaitlist(
        userId: String,
        email: String,
        tier: PricingTier
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Firebase setup needed"))
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || uid != userId) {
            return Result.failure(IllegalStateException("Sign in with Google to join the Pro waitlist."))
        }
        val cleanEmail = email.trim().take(160)
        val docRef = firestore.collection("pro_waitlist").document(uid)
        return try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "email" to cleanEmail,
                        "selectedTier" to tier.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "email" to cleanEmail,
                        "selectedTier" to tier.id,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeWaitlistStatus(userId: String?): Flow<Boolean> = flow {
        val firestore = db
        if (firestore == null || userId.isNullOrBlank() || auth.currentUser?.uid != userId) {
            emit(false)
            return@flow
        }
        val docRef = firestore.collection("pro_waitlist").document(userId)
        emitAll(
            docRef.snapshots()
                .map { it.exists() }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w("PlanRepo", "Waitlist observe error", firestoreError ?: error)
                    emit(false)
                }
        )
    }

    private fun computePlanFromServerSnapshot(snapshot: DocumentSnapshot): PlanSnapshot {
        if (!snapshot.exists()) {
            return PlanSnapshot(
                plan = PlanTier.FREE,
                isPro = false,
                trialDaysLeft = 0,
                hasUsedTrial = false,
                trialEnded = false,
                isFirebaseReady = true
            )
        }

        // Read strictly server-resolved timestamps when available; estimate only while write is pending confirmation
        val behavior = if (snapshot.metadata.hasPendingWrites()) {
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        } else {
            DocumentSnapshot.ServerTimestampBehavior.NONE
        }
        val doc = snapshot.toObject(UserPlanDocument::class.java, behavior)
            ?: return PlanSnapshot(plan = PlanTier.FREE, isPro = false, isFirebaseReady = true)

        val trialStart = doc.trialStart
        val hasUsedTrial = trialStart != null || doc.trialEnds != null
        val serverNowSec = doc.updatedAt?.seconds ?: trialStart?.seconds

        // 1. Server-managed paid Pro takes priority
        if (doc.planTier() == PlanTier.PRO) {
            val proUntilSec = doc.proUntil?.seconds
            val isProActive = proUntilSec == null || (serverNowSec != null && proUntilSec > serverNowSec)
            if (isProActive) {
                return PlanSnapshot(
                    plan = PlanTier.PRO,
                    isPro = true,
                    trialDaysLeft = 0,
                    hasUsedTrial = hasUsedTrial,
                    trialEnded = false,
                    isFirebaseReady = true
                )
            }
        }

        // 2. Active 7-day trial calculated strictly from server timestamps (`trialEnds` or `trialStart + 7d`) vs server `updatedAt`
        if (trialStart != null && serverNowSec != null) {
            val trialEndSec = doc.trialEnds?.seconds
                ?: (trialStart.seconds + BillingConfig.TRIAL_DURATION_DAYS * SECONDS_PER_DAY)
            val remainingSec = trialEndSec - serverNowSec
            if (remainingSec > 0L && doc.planTier() == PlanTier.TRIAL) {
                val daysLeft = ceil(remainingSec.toDouble() / SECONDS_PER_DAY.toDouble())
                    .toInt()
                    .coerceIn(1, BillingConfig.TRIAL_DURATION_DAYS)
                return PlanSnapshot(
                    plan = PlanTier.TRIAL,
                    isPro = true,
                    trialDaysLeft = daysLeft,
                    hasUsedTrial = true,
                    trialEnded = false,
                    isFirebaseReady = true
                )
            }
            // Trial existed on server and has now expired
            return PlanSnapshot(
                plan = PlanTier.FREE,
                isPro = false,
                trialDaysLeft = 0,
                hasUsedTrial = true,
                trialEnded = true,
                isFirebaseReady = true
            )
        }

        return PlanSnapshot(
            plan = PlanTier.FREE,
            isPro = false,
            trialDaysLeft = 0,
            hasUsedTrial = hasUsedTrial,
            trialEnded = hasUsedTrial,
            isFirebaseReady = true
        )
    }

    private companion object {
        const val SECONDS_PER_DAY = 86_400L
    }
}
