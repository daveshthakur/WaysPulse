package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_last_route")
data class CachedRouteEntity(
    @PrimaryKey val id: Int = 1,
    val destinationName: String,
    val destinationAddress: String,
    val originLat: Double,
    val originLng: Double,
    val destinationLat: Double,
    val destinationLng: Double,
    val distanceMeters: Int,
    val travelTimeSeconds: Int,
    val trafficDelaySeconds: Int,
    val arrivalTimeIso: String,
    val trafficLevelName: String,
    val polylineJson: String,
    val instructionsJson: String,
    val cachedAtEpochMillis: Long
)

@Entity(tableName = "guest_saved_places")
data class LocalSavedPlaceEntity(
    @PrimaryKey val id: String,
    val label: String,
    val address: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val updatedAtEpochMillis: Long
)

@Entity(tableName = "guest_recent_searches")
data class LocalRecentSearchEntity(
    @PrimaryKey val id: String,
    val queryText: String,
    val placeName: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val updatedAtEpochMillis: Long
)
