package com.example.data.firestore

import android.content.Context
import com.example.data.local.LocalRecentSearchEntity
import com.example.data.local.LocalSavedPlaceEntity
import com.example.data.local.RoadPulseDao
import com.example.data.model.PlaceCategory
import com.example.data.model.RecentSearch
import com.example.data.model.SavedPlace
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
 * Dual-mode PlacesRepository:
 * - Signed-in Google user (non-blank userId & Firebase ready): syncs live with Cloud Firestore
 *   under `/users/{uid}/saved_places` and `/users/{uid}/recent_searches`.
 * - Guest user (userId == null or Firebase unconfigured): persists locally in Room with ZERO
 *   Firestore requests (no unauthenticated PERMISSION_DENIED errors).
 */
class PlacesRepository(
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

    fun observeSavedPlaces(userId: String?): Flow<List<SavedPlace>> = flow {
        if (!isCloudSession(userId)) {
            emitAll(
                localDao.observeGuestSavedPlaces().map { entities ->
                    entities.map { entity ->
                        SavedPlace(
                            id = entity.id,
                            userId = "guest",
                            label = entity.label,
                            address = entity.address,
                            category = entity.category,
                            latitude = entity.latitude,
                            longitude = entity.longitude
                        )
                    }.sortSavedPlaces()
                }
            )
            return@flow
        }

        val uid = userId!!
        val firestore = db!!
        val path = "users/$uid/saved_places"
        emitAll(
            firestore.collection("users").document(uid).collection("saved_places")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedPlace::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortSavedPlaces()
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

    fun observeRecentSearches(userId: String?): Flow<List<RecentSearch>> = flow {
        if (!isCloudSession(userId)) {
            emitAll(
                localDao.observeGuestRecentSearches().map { entities ->
                    entities.map { entity ->
                        RecentSearch(
                            id = entity.id,
                            userId = "guest",
                            queryText = entity.queryText,
                            placeName = entity.placeName,
                            address = entity.address,
                            latitude = entity.latitude,
                            longitude = entity.longitude
                        )
                    }
                }
            )
            return@flow
        }

        val uid = userId!!
        val firestore = db!!
        val path = "users/$uid/recent_searches"
        emitAll(
            firestore.collection("users").document(uid).collection("recent_searches")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(12)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RecentSearch::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    suspend fun upsertSavedPlace(
        userId: String?,
        label: String,
        address: String,
        category: PlaceCategory,
        latitude: Double,
        longitude: Double
    ): Result<Unit> {
        val cleanLabel = label.trim().take(80)
        val cleanAddress = address.trim().take(300)
        if (cleanLabel.isEmpty()) return Result.failure(IllegalArgumentException("Place label is required"))
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
            return Result.failure(IllegalArgumentException("Invalid coordinates"))
        }

        if (!isCloudSession(userId)) {
            val localId = when (category) {
                PlaceCategory.HOME -> "home"
                PlaceCategory.WORK -> "work"
                PlaceCategory.FAVORITE -> "fav_${UUID.randomUUID().toString().take(8)}"
            }
            localDao.upsertGuestSavedPlace(
                LocalSavedPlaceEntity(
                    id = localId,
                    label = cleanLabel,
                    address = cleanAddress,
                    category = category.firestoreValue,
                    latitude = latitude,
                    longitude = longitude,
                    updatedAtEpochMillis = System.currentTimeMillis()
                )
            )
            return Result.success(Unit)
        }

        val uid = userId!!
        val firestore = db!!
        var docPath = "users/$uid/saved_places"
        return try {
            val collection = firestore.collection("users").document(uid).collection("saved_places")
            val docRef = when (category) {
                PlaceCategory.HOME -> collection.document("home")
                PlaceCategory.WORK -> collection.document("work")
                PlaceCategory.FAVORITE -> collection.document()
            }
            docPath = docRef.path

            val existingDoc = if (category != PlaceCategory.FAVORITE) {
                docRef.get().await()
            } else {
                null
            }

            if (existingDoc != null && existingDoc.exists()) {
                docRef.update(
                    mapOf(
                        "label" to cleanLabel,
                        "address" to cleanAddress,
                        "category" to category.firestoreValue,
                        "latitude" to latitude,
                        "longitude" to longitude,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "label" to cleanLabel,
                        "address" to cleanAddress,
                        "category" to category.firestoreValue,
                        "latitude" to latitude,
                        "longitude" to longitude,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedPlace(userId: String?, placeId: String): Result<Unit> {
        if (placeId.isBlank()) return Result.failure(IllegalArgumentException("Place ID cannot be blank"))
        if (!isCloudSession(userId)) {
            localDao.deleteGuestSavedPlace(placeId)
            return Result.success(Unit)
        }
        val uid = userId!!
        val firestore = db!!
        val docRef = firestore.collection("users").document(uid)
            .collection("saved_places").document(placeId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordRecentSearch(
        userId: String?,
        queryText: String,
        placeName: String,
        address: String,
        latitude: Double,
        longitude: Double
    ): Result<Unit> {
        val cleanQuery = queryText.trim().ifBlank { placeName.trim() }.take(120)
        val cleanPlace = placeName.trim().take(160)
        val cleanAddress = address.trim().take(300)
        if (cleanQuery.isEmpty() || cleanPlace.isEmpty()) {
            return Result.failure(IllegalArgumentException("Search place name is required"))
        }
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
            return Result.failure(IllegalArgumentException("Invalid coordinates"))
        }

        val stableId = "loc_${((latitude * 10000).toLong()).toString().replace('-', 'm')}_${((longitude * 10000).toLong()).toString().replace('-', 'm')}"
        if (!isCloudSession(userId)) {
            localDao.upsertGuestRecentSearch(
                LocalRecentSearchEntity(
                    id = stableId,
                    queryText = cleanQuery,
                    placeName = cleanPlace,
                    address = cleanAddress,
                    latitude = latitude,
                    longitude = longitude,
                    updatedAtEpochMillis = System.currentTimeMillis()
                )
            )
            return Result.success(Unit)
        }

        val uid = userId!!
        val firestore = db!!
        val docRef = firestore.collection("users").document(uid)
            .collection("recent_searches").document(stableId)
        return try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "queryText" to cleanQuery,
                        "placeName" to cleanPlace,
                        "address" to cleanAddress,
                        "latitude" to latitude,
                        "longitude" to longitude,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "queryText" to cleanQuery,
                        "placeName" to cleanPlace,
                        "address" to cleanAddress,
                        "latitude" to latitude,
                        "longitude" to longitude,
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

    suspend fun deleteRecentSearch(userId: String?, searchId: String): Result<Unit> {
        if (searchId.isBlank()) return Result.failure(IllegalArgumentException("Search ID cannot be blank"))
        if (!isCloudSession(userId)) {
            localDao.deleteGuestRecentSearch(searchId)
            return Result.success(Unit)
        }
        val uid = userId!!
        val firestore = db!!
        val docRef = firestore.collection("users").document(uid)
            .collection("recent_searches").document(searchId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    private fun List<SavedPlace>.sortSavedPlaces(): List<SavedPlace> = sortedWith(
        compareBy<SavedPlace> {
            when (it.categoryEnum()) {
                PlaceCategory.HOME -> 0
                PlaceCategory.WORK -> 1
                PlaceCategory.FAVORITE -> 2
            }
        }.thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
    )
}
