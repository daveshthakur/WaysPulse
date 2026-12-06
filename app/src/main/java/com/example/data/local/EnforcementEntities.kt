package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local Room cache of real OpenStreetMap Overpass speed cameras & enforcement points.
 */
@Entity(
    tableName = "cached_speed_cameras",
    indices = [Index(value = ["latitude", "longitude"])]
)
data class CachedSpeedCameraEntity(
    @PrimaryKey val id: String,
    val cameraType: String,
    val latitude: Double,
    val longitude: Double,
    val speedLimitKmh: Int? = null,
    val directionDegrees: Float? = null,
    val roadName: String = "",
    val cachedAtEpochMillis: Long = System.currentTimeMillis()
)

/**
 * Guest-mode local fallback table for community reports when signed out or Firebase is unavailable.
 * Keeps report submission and confirmation 100% functional for Free guest users with zero
 * unauthenticated Firestore traffic.
 */
@Entity(tableName = "local_community_reports")
data class LocalCommunityReportEntity(
    @PrimaryKey val id: String,
    val reportType: String,
    val latitude: Double,
    val longitude: Double,
    val speedLimitKmh: Int = 0,
    val roadName: String = "",
    val confirmCount: Int = 1,
    val dismissCount: Int = 0,
    val hasLocalVoted: Boolean = true,
    val createdAtEpochMillis: Long = System.currentTimeMillis(),
    val updatedAtEpochMillis: Long = System.currentTimeMillis()
)
