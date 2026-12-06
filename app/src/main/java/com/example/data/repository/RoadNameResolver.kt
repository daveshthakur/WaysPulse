package com.example.data.repository

import android.os.SystemClock
import com.example.data.config.TrafficCategoryConfig
import com.example.data.model.LatLngPoint
import com.example.data.model.LiveTrafficSegment
import com.example.data.model.ResolvedRoadName
import com.example.data.network.ApiKeys
import com.example.data.network.MapboxApiService
import com.example.data.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves honest road/place names for live traffic segments and community report pins:
 * 1. Uses real TomTom Incident road names immediately when present.
 * 2. Otherwise checks an aggressive rounded-coordinate cache (~11m grid) so the same segment
 *    is never reverse-geocoded twice.
 * 3. Queries Mapbox Reverse Geocoding (limit = 1) with Mutex-enforced throttling.
 * 4. Never fabricates road names: returns "Unnamed road" + nearest locality when no street exists.
 */
class RoadNameResolver(
    private val mapboxService: MapboxApiService = NetworkModule.mapboxService
) {
    private val cache = ConcurrentHashMap<String, ResolvedRoadName>()
    private val throttleMutex = Mutex()
    private var lastRequestElapsedMs: Long = 0L

    fun getCached(coordCacheKey: String): ResolvedRoadName? = cache[coordCacheKey]

    suspend fun resolvePoint(point: LatLngPoint): ResolvedRoadName {
        val key = String.format(
            Locale.US,
            TrafficCategoryConfig.CACHE_COORD_PRECISION_FORMAT,
            point.latitude,
            point.longitude
        )
        return resolveByCoordinate(point, key)
    }

    suspend fun resolveForSegment(segment: LiveTrafficSegment): ResolvedRoadName = withContext(Dispatchers.IO) {
        // 1. Prefer real TomTom incident road names directly (zero geocoding quota used)
        if (!segment.incidentRoadName.isNullOrBlank()) {
            val resolved = ResolvedRoadName(
                roadName = segment.incidentRoadName,
                locality = segment.incidentLocality.orEmpty(),
                isFromIncident = true
            )
            cache[segment.coordCacheKey] = resolved
            return@withContext resolved
        }
        resolveByCoordinate(segment.midpoint, segment.coordCacheKey)
    }

    private suspend fun resolveByCoordinate(
        point: LatLngPoint,
        coordCacheKey: String
    ): ResolvedRoadName = withContext(Dispatchers.IO) {
        // 2. Check rounded coordinate cache so the same stretch is never looked up twice
        cache[coordCacheKey]?.let { return@withContext it }

        if (!ApiKeys.isMapboxConfigured()) {
            return@withContext ResolvedRoadName(
                roadName = "Unnamed road",
                locality = "Mapbox token required for road names"
            )
        }

        // 3. Throttled Mapbox Reverse Geocoding (limit = 1)
        throttleMutex.withLock {
            // Re-check cache after acquiring lock in case another coroutine resolved this cell
            cache[coordCacheKey]?.let { return@withContext it }

            val now = SystemClock.elapsedRealtime()
            val waitMs = TrafficCategoryConfig.REVERSE_GEOCODE_THROTTLE_MS - (now - lastRequestElapsedMs)
            if (waitMs > 0L) {
                delay(waitMs)
            }
            lastRequestElapsedMs = SystemClock.elapsedRealtime()

            try {
                val response = mapboxService.reverseGeocode(
                    longitude = point.longitude,
                    latitude = point.latitude,
                    accessToken = ApiKeys.mapboxToken,
                    limit = 1
                )
                if (!response.isSuccessful) {
                    return@withContext ResolvedRoadName(
                        roadName = "Unnamed road",
                        locality = ""
                    )
                }

                val feature = response.body()?.features?.firstOrNull()
                if (feature == null) {
                    val emptyRes = ResolvedRoadName(roadName = "Unnamed road", locality = "")
                    cache[coordCacheKey] = emptyRes
                    return@withContext emptyRes
                }

                val types = feature.placeType.map { it.lowercase() }
                val isStreetOrPoi = types.any { it == "street" || it == "address" || it == "poi" }

                val localityFromContext = listOf("neighborhood", "locality", "place", "district")
                    .firstNotNullOfOrNull { prefix ->
                        feature.context.firstOrNull { it.id.startsWith("$prefix.") }?.text?.takeIf { it.isNotBlank() }
                    }
                    .orEmpty()

                val resolved = if (isStreetOrPoi && feature.text.isNotBlank()) {
                    ResolvedRoadName(
                        roadName = feature.text.trim(),
                        locality = localityFromContext
                    )
                } else {
                    // No named road at this coordinate — honestly show "Unnamed road" + nearest locality
                    val nearestLocality = feature.text.trim().ifBlank { localityFromContext }
                    ResolvedRoadName(
                        roadName = "Unnamed road",
                        locality = nearestLocality
                    )
                }

                cache[coordCacheKey] = resolved
                resolved
            } catch (_: Exception) {
                // Transient network error: do not poison cache so Retry can resolve it later
                ResolvedRoadName(roadName = "Unnamed road", locality = "")
            }
        }
    }
}
