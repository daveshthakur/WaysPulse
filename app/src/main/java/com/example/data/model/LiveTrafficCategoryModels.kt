package com.example.data.model

import com.example.data.config.TrafficCategory
import com.example.data.config.TrafficCategoryConfig

data class VisibleMapBounds(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val zoom: Double
) {
    fun center(): LatLngPoint = LatLngPoint(
        latitude = (minLat + maxLat) / 2.0,
        longitude = (minLon + maxLon) / 2.0
    )

    fun toTomTomBbox(): String {
        val clampedMaxLat = minOf(maxLat, minLat + 0.85)
        val clampedMaxLon = minOf(maxLon, minLon + 0.85)
        return String.format(
            java.util.Locale.US,
            "%.5f,%.5f,%.5f,%.5f",
            minLon.coerceIn(-180.0, 180.0),
            minLat.coerceIn(-85.0, 85.0),
            clampedMaxLon.coerceIn(-180.0, 180.0),
            clampedMaxLat.coerceIn(-85.0, 85.0)
        )
    }

    fun isSignificantlyDifferentFrom(other: VisibleMapBounds?): Boolean {
        if (other == null) return true
        val latSpan = (maxLat - minLat).coerceAtLeast(0.005)
        val lonSpan = (maxLon - minLon).coerceAtLeast(0.005)
        val dCenterLat = kotlin.math.abs(center().latitude - other.center().latitude)
        val dCenterLon = kotlin.math.abs(center().longitude - other.center().longitude)
        val dZoom = kotlin.math.abs(zoom - other.zoom)
        return dCenterLat > latSpan * 0.12 || dCenterLon > lonSpan * 0.12 || dZoom >= 0.45
    }
}

/**
 * Raw feature extracted directly from TomTom Traffic Flow vector tiles rendered in the visible viewport.
 */
data class RawVectorFlowFeature(
    val id: String,
    val speedRatio: Double,          // currentSpeed / freeFlowSpeed (0.0..1.0)
    val explicitCurrentSpeedKmh: Int?,
    val explicitFreeFlowSpeedKmh: Int?,
    val isRoadClosure: Boolean,
    val roadType: String,
    val points: List<LatLngPoint>,
    val lengthMeters: Int
)

/**
 * Cached reverse-geocoded road/place identity (never fabricated).
 */
data class ResolvedRoadName(
    val roadName: String,
    val locality: String,
    val isFromIncident: Boolean = false
)

/**
 * Unified road stretch in the current map view classified into Free / Moderate / Heavy / Standstill.
 */
data class LiveTrafficSegment(
    val id: String,
    val category: TrafficCategory,
    val speedRatio: Double,
    val currentSpeedKmh: Int,
    val normalSpeedKmh: Int,
    val estimatedDelaySeconds: Int,
    val lengthMeters: Int,
    val isRoadClosure: Boolean,
    val midpoint: LatLngPoint,
    val polyline: List<LatLngPoint>,
    val incidentRoadName: String? = null,
    val incidentLocality: String? = null,
    val incidentDescription: String? = null,
    val resolvedName: ResolvedRoadName? = null,
    val isResolvingName: Boolean = false,
    val updatedAtEpochMillis: Long
) {
    val coordCacheKey: String
        get() = String.format(
            java.util.Locale.US,
            TrafficCategoryConfig.CACHE_COORD_PRECISION_FORMAT,
            midpoint.latitude,
            midpoint.longitude
        )

    val hasIncidentName: Boolean
        get() = !incidentRoadName.isNullOrBlank()

    val displayRoadName: String
        get() = incidentRoadName?.takeIf { it.isNotBlank() }
            ?: resolvedName?.roadName
            ?: "Unnamed road"

    val displayLocality: String
        get() = incidentLocality?.takeIf { it.isNotBlank() }
            ?: resolvedName?.locality
            ?: ""

    /**
     * Worst-first priority score: closures first, then largest delay, then longest affected stretch.
     */
    val worstFirstScore: Long
        get() = (if (isRoadClosure) 1_000_000L else 0L) +
            (estimatedDelaySeconds.toLong() * 100L) +
            lengthMeters.toLong()
}
