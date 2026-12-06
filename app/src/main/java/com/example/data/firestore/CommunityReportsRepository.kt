package com.example.data.firestore

import android.content.Context
import com.example.data.local.LocalCommunityReportEntity
import com.example.data.local.RoadPulseDao
import com.example.data.model.CameraDataSource
import com.example.data.model.CommunityReportDoc
import com.example.data.model.EnforcementMarker
import com.example.data.model.EnforcementType
import com.example.data.model.LatLngPoint
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Dual-mode CommunityReportsRepository (100% Free feature):
 * - Signed-in Google user & Firebase configured: real-time Firestore `/community_reports`
 *   collection with single-vote integrity enforced by `firestore.rules`.
 * - Guest user or Firebase unconfigured: persists locally in Room (`local_community_reports`)
 *   with ZERO unauthenticated Firestore traffic.
 */
class CommunityReportsRepository(
    private val db: FirebaseFirestore?,
    private val localDao: RoadPulseDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context, localDao: RoadPulseDao) : this(
        db = FirebaseConfigGuard.getFirestoreOrNull(context),
        localDao = localDao
    )

    private fun isCloudSession(userId: String?): Boolean =
        db != null && !userId.isNullOrBlank() && auth.currentUser?.uid == userId

    fun observeActiveReports(userId: String?): Flow<List<EnforcementMarker>> = flow {
        if (!isCloudSession(userId)) {
            emitAll(
                localDao.observeLocalCommunityReports().map { entities ->
                    entities.map { it.toEnforcementMarker() }.filterActiveReports()
                }
            )
            return@flow
        }

        val uid = userId!!
        val firestore = db!!
        val path = COLLECTION_REPORTS
        emitAll(
            firestore.collection(COLLECTION_REPORTS)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(MAX_REPORTS_QUERY_LIMIT)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CommunityReportDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toMarker() }.filterActiveReports()
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun submitReport(
        userId: String?,
        type: EnforcementType,
        location: LatLngPoint,
        speedLimitKmh: Int?,
        roadName: String
    ): Result<EnforcementMarker> {
        val safeSpeed = (speedLimitKmh ?: 0).coerceIn(0, 200)
        val safeRoad = roadName.trim().take(160)
        val safeLat = location.latitude.coerceIn(-90.0, 90.0)
        val safeLng = location.longitude.coerceIn(-180.0, 180.0)
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val now = System.currentTimeMillis()

        if (!isCloudSession(userId)) {
            val entity = LocalCommunityReportEntity(
                id = reportId,
                reportType = type.name,
                latitude = safeLat,
                longitude = safeLng,
                speedLimitKmh = safeSpeed,
                roadName = safeRoad,
                confirmCount = 1,
                dismissCount = 0,
                hasLocalVoted = true,
                createdAtEpochMillis = now,
                updatedAtEpochMillis = now
            )
            return try {
                localDao.upsertLocalCommunityReport(entity)
                Result.success(entity.toEnforcementMarker())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val uid = userId!!
        val firestore = db!!
        val docPath = "$COLLECTION_REPORTS/$reportId"
        val payload = hashMapOf<String, Any>(
            "userId" to uid,
            "reportType" to type.name,
            "latitude" to safeLat,
            "longitude" to safeLng,
            "speedLimitKmh" to safeSpeed,
            "roadName" to safeRoad,
            "confirmCount" to 1,
            "dismissCount" to 0,
            "voterUids" to listOf(uid),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            firestore.collection(COLLECTION_REPORTS)
                .document(reportId)
                .set(payload)
                .await()
            Result.success(
                EnforcementMarker(
                    id = reportId,
                    type = type,
                    latitude = safeLat,
                    longitude = safeLng,
                    speedLimitKmh = safeSpeed.takeIf { it > 0 },
                    roadName = safeRoad,
                    source = CameraDataSource.COMMUNITY_CLOUD,
                    confirmCount = 1,
                    dismissCount = 0,
                    voterUids = listOf(uid),
                    reporterUid = uid,
                    updatedAtEpochMillis = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Submits a peer vote ("Still there" if [confirm] = true, "Not there" if false).
     * Strictly adheres to `firestore.rules` single-vote update contract.
     */
    suspend fun voteReport(
        userId: String?,
        marker: EnforcementMarker,
        confirm: Boolean
    ): Result<Unit> {
        if (!marker.isCommunityReport) {
            return Result.failure(IllegalArgumentException("Only community reports accept votes."))
        }

        if (!isCloudSession(userId) || marker.source == CameraDataSource.COMMUNITY_LOCAL) {
            return try {
                val existing = localDao.getLocalCommunityReport(marker.id)
                    ?: return Result.failure(IllegalStateException("Local report not found."))
                val updated = existing.copy(
                    confirmCount = if (confirm) existing.confirmCount + 1 else existing.confirmCount,
                    dismissCount = if (!confirm) existing.dismissCount + 1 else existing.dismissCount,
                    hasLocalVoted = true,
                    updatedAtEpochMillis = System.currentTimeMillis()
                )
                localDao.upsertLocalCommunityReport(updated)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val uid = userId!!
        if (uid in marker.voterUids) {
            return Result.failure(IllegalStateException("You have already voted on this report."))
        }
        val firestore = db!!
        val docRef = firestore.collection(COLLECTION_REPORTS).document(marker.id)
        val docPath = "$COLLECTION_REPORTS/${marker.id}"

        return try {
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    throw IllegalStateException("This report is no longer active.")
                }
                val currentVoters = (snap.get("voterUids") as? List<*>)
                    ?.mapNotNull { it as? String }
                    .orEmpty()
                if (uid in currentVoters) {
                    throw IllegalStateException("You have already voted on this report.")
                }
                if (currentVoters.size >= 100) {
                    throw IllegalStateException("This report has reached maximum confirmations.")
                }
                val currentConfirm = (snap.get("confirmCount") as? Number)?.toInt() ?: 1
                val currentDismiss = (snap.get("dismissCount") as? Number)?.toInt() ?: 0

                val updates = hashMapOf<String, Any>(
                    "confirmCount" to if (confirm) currentConfirm + 1 else currentConfirm,
                    "dismissCount" to if (!confirm) currentDismiss + 1 else currentDismiss,
                    "voterUids" to (currentVoters + uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.update(docRef, updates)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteOwnReport(userId: String?, marker: EnforcementMarker): Result<Unit> {
        if (!isCloudSession(userId) || marker.source == CameraDataSource.COMMUNITY_LOCAL) {
            return try {
                localDao.deleteLocalCommunityReport(marker.id)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val uid = userId!!
        if (marker.reporterUid != uid) {
            return Result.failure(IllegalStateException("Only the original reporter can remove this report."))
        }
        val firestore = db!!
        val docPath = "$COLLECTION_REPORTS/${marker.id}"
        return try {
            firestore.collection(COLLECTION_REPORTS)
                .document(marker.id)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun LocalCommunityReportEntity.toEnforcementMarker(): EnforcementMarker =
        EnforcementMarker(
            id = id,
            type = EnforcementType.fromRaw(reportType),
            latitude = latitude,
            longitude = longitude,
            speedLimitKmh = speedLimitKmh.takeIf { it > 0 },
            roadName = roadName,
            source = CameraDataSource.COMMUNITY_LOCAL,
            confirmCount = confirmCount.coerceAtLeast(1),
            dismissCount = dismissCount.coerceAtLeast(0),
            voterUids = if (hasLocalVoted) listOf("guest") else emptyList(),
            reporterUid = "guest",
            updatedAtEpochMillis = updatedAtEpochMillis
        )

    private fun List<EnforcementMarker>.filterActiveReports(): List<EnforcementMarker> {
        val now = System.currentTimeMillis()
        return filter { marker ->
            val dismissedOut = marker.dismissCount >= marker.confirmCount + 2
            val expiredTemp = marker.type.isTemporaryReport &&
                (now - marker.updatedAtEpochMillis) > TEMPORARY_REPORT_TTL_MS
            !dismissedOut && !expiredTemp
        }
    }

    companion object {
        private const val COLLECTION_REPORTS = "community_reports"
        private const val MAX_REPORTS_QUERY_LIMIT = 120L
        private const val TEMPORARY_REPORT_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours for mobile traps & hazards
    }
}
