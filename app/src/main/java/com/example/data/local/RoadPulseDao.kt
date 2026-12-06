package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RoadPulseDao {
    @Query("SELECT * FROM cached_last_route WHERE id = 1 LIMIT 1")
    fun observeLastRoute(): Flow<CachedRouteEntity?>

    @Query("SELECT * FROM cached_last_route WHERE id = 1 LIMIT 1")
    suspend fun getLastRoute(): CachedRouteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveLastRoute(route: CachedRouteEntity)

    @Query("DELETE FROM cached_last_route")
    suspend fun clearLastRoute()

    // Guest-mode local Saved Places
    @Query("SELECT * FROM guest_saved_places ORDER BY updatedAtEpochMillis DESC")
    fun observeGuestSavedPlaces(): Flow<List<LocalSavedPlaceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGuestSavedPlace(place: LocalSavedPlaceEntity)

    @Query("DELETE FROM guest_saved_places WHERE id = :id")
    suspend fun deleteGuestSavedPlace(id: String)

    // Guest-mode local Recent Searches
    @Query("SELECT * FROM guest_recent_searches ORDER BY updatedAtEpochMillis DESC LIMIT 12")
    fun observeGuestRecentSearches(): Flow<List<LocalRecentSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGuestRecentSearch(search: LocalRecentSearchEntity)

    @Query("DELETE FROM guest_recent_searches WHERE id = :id")
    suspend fun deleteGuestRecentSearch(id: String)

    // Stage 3: OSM Overpass Speed Camera Cache
    @Query(
        "SELECT * FROM cached_speed_cameras " +
            "WHERE latitude BETWEEN :minLat AND :maxLat " +
            "AND longitude BETWEEN :minLng AND :maxLng"
    )
    fun observeCamerasInBounds(
        minLat: Double,
        maxLat: Double,
        minLng: Double,
        maxLng: Double
    ): Flow<List<CachedSpeedCameraEntity>>

    @Query("SELECT * FROM cached_speed_cameras")
    fun observeAllCachedCameras(): Flow<List<CachedSpeedCameraEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSpeedCameras(cameras: List<CachedSpeedCameraEntity>)

    @Query("DELETE FROM cached_speed_cameras WHERE cachedAtEpochMillis < :cutoffEpochMillis")
    suspend fun pruneStaleCameras(cutoffEpochMillis: Long)

    // Stage 3: Guest-mode local Community Reports
    @Query("SELECT * FROM local_community_reports ORDER BY updatedAtEpochMillis DESC")
    fun observeLocalCommunityReports(): Flow<List<LocalCommunityReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalCommunityReport(report: LocalCommunityReportEntity)

    @Query("SELECT * FROM local_community_reports WHERE id = :id LIMIT 1")
    suspend fun getLocalCommunityReport(id: String): LocalCommunityReportEntity?

    @Query("DELETE FROM local_community_reports WHERE id = :id")
    suspend fun deleteLocalCommunityReport(id: String)
}
