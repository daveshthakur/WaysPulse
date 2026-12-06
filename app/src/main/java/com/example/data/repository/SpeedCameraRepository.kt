package com.example.data.repository

import android.util.Log
import com.example.data.local.CachedSpeedCameraEntity
import com.example.data.local.RoadPulseDao
import com.example.data.model.CameraDataSource
import com.example.data.model.EnforcementMarker
import com.example.data.model.EnforcementType
import com.example.data.model.LatLngPoint
import com.example.data.model.VisibleMapBounds
import com.example.data.network.NetworkModule
import com.example.data.network.OverpassApiService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fetches real speed camera & enforcement nodes/relations from OpenStreetMap Overpass API
 * and caches them locally in Room (`cached_speed_cameras`) for offline availability and
 * zero redundant network polling. Never fabricates camera locations or speed limits.
 */
class SpeedCameraRepository(
    private val dao: RoadPulseDao,
    private val primaryOverpass: OverpassApiService = NetworkModule.overpassService,
    private val mirrorOverpass: OverpassApiService = NetworkModule.overpassMirrorService
) {
    private val fetchedCellTimestamps = ConcurrentHashMap<String, Long>()
    private val syncMutex = Mutex()

    fun observeCachedCameras(): Flow<List<EnforcementMarker>> =
        dao.observeAllCachedCameras().map { entities ->
            entities.map { it.toEnforcementMarker() }
        }

    /**
     * Refreshes OSM speed cameras for the given area (padded visible bounds or ~18 km radius
     * around [center]). Respects a 6-hour per-grid-cell cooldown so Overpass fair-use quotas
     * are never exceeded.
     */
    suspend fun syncCamerasForArea(
        center: LatLngPoint,
        visibleBounds: VisibleMapBounds? = null,
        forceRefresh: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        val (south, west, north, east) = computeOverpassBbox(center, visibleBounds)
        val cellKey = String.format(
            Locale.US,
            "%.1f,%.1f",
            (south + north) / 2.0,
            (west + east) / 2.0
        )

        val now = System.currentTimeMillis()
        val lastFetched = fetchedCellTimestamps[cellKey]
        if (!forceRefresh && lastFetched != null && (now - lastFetched) < CELL_COOLDOWN_MS) {
            return@withContext Result.success(0)
        }

        syncMutex.withLock {
            val rechecked = fetchedCellTimestamps[cellKey]
            if (!forceRefresh && rechecked != null && (System.currentTimeMillis() - rechecked) < CELL_COOLDOWN_MS) {
                return@withContext Result.success(0)
            }

            val query = buildOverpassQuery(south, west, north, east)
            try {
                val rawBody = executeOverpassWithFallback(query)
                val parsed = parseOverpassResponse(rawBody, System.currentTimeMillis())
                if (parsed.isNotEmpty()) {
                    dao.upsertSpeedCameras(parsed)
                }
                // Prune entries older than 14 days
                dao.pruneStaleCameras(System.currentTimeMillis() - STALE_CAMERA_TTL_MS)
                fetchedCellTimestamps[cellKey] = System.currentTimeMillis()
                Result.success(parsed.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Overpass speed camera sync failed: ${e.message}")
                Result.failure(e)
            }
        }
    }

    private suspend fun executeOverpassWithFallback(query: String): String {
        val primaryResp = runCatching { primaryOverpass.queryOverpass(query) }.getOrNull()
        if (primaryResp != null && primaryResp.isSuccessful) {
            val body = primaryResp.body()?.string().orEmpty()
            if (body.isNotBlank()) return body
        }

        val mirrorResp = mirrorOverpass.queryOverpass(query)
        if (mirrorResp.isSuccessful) {
            val body = mirrorResp.body()?.string().orEmpty()
            if (body.isNotBlank()) return body
        }
        val code = mirrorResp.code()
        throw IllegalStateException("Overpass API unavailable (HTTP $code)")
    }

    private fun buildOverpassQuery(south: Double, west: Double, north: Double, east: Double): String {
        val bbox = String.format(Locale.US, "%.4f,%.4f,%.4f,%.4f", south, west, north, east)
        return """
            [out:json][timeout:18];
            (
              node["highway"="speed_camera"]($bbox);
              node["enforcement"="maxspeed"]($bbox);
              node["enforcement"="average_speed"]($bbox);
              node["enforcement"="traffic_signals"]($bbox);
              relation["type"="enforcement"]["enforcement"~"maxspeed|average_speed|traffic_signals"]($bbox);
            );
            out center tags;
        """.trimIndent()
    }

    private fun computeOverpassBbox(
        center: LatLngPoint,
        bounds: VisibleMapBounds?
    ): QuadBounds {
        val south: Double
        val west: Double
        val north: Double
        val east: Double
        if (bounds != null) {
            val pad = 0.04
            val latSpan = (bounds.maxLat - bounds.minLat).coerceAtMost(MAX_BBOX_SPAN_DEG)
            val lonSpan = (bounds.maxLon - bounds.minLon).coerceAtMost(MAX_BBOX_SPAN_DEG)
            val midLat = (bounds.minLat + bounds.maxLat) / 2.0
            val midLon = (bounds.minLon + bounds.maxLon) / 2.0
            south = (midLat - latSpan / 2.0 - pad).coerceIn(-85.0, 85.0)
            north = (midLat + latSpan / 2.0 + pad).coerceIn(-85.0, 85.0)
            west = (midLon - lonSpan / 2.0 - pad).coerceIn(-180.0, 180.0)
            east = (midLon + lonSpan / 2.0 + pad).coerceIn(-180.0, 180.0)
        } else {
            val delta = 0.16 // ~18 km around map/GPS center
            south = (center.latitude - delta).coerceIn(-85.0, 85.0)
            north = (center.latitude + delta).coerceIn(-85.0, 85.0)
            west = (center.longitude - delta).coerceIn(-180.0, 180.0)
            east = (center.longitude + delta).coerceIn(-180.0, 180.0)
        }
        return QuadBounds(
            south = min(south, north),
            west = min(west, east),
            north = max(south, north),
            east = max(west, east)
        )
    }

    private fun parseOverpassResponse(rawJson: String, nowMillis: Long): List<CachedSpeedCameraEntity> {
        val root = JSONObject(rawJson)
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val result = ArrayList<CachedSpeedCameraEntity>(elements.length())

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val osmType = el.optString("type", "node")
            val osmId = el.optLong("id", 0L)
            if (osmId == 0L) continue

            val centerObj = el.optJSONObject("center")
            val lat = when {
                el.has("lat") -> el.optDouble("lat", Double.NaN)
                centerObj != null -> centerObj.optDouble("lat", Double.NaN)
                else -> Double.NaN
            }
            val lon = when {
                el.has("lon") -> el.optDouble("lon", Double.NaN)
                centerObj != null -> centerObj.optDouble("lon", Double.NaN)
                else -> Double.NaN
            }
            if (lat.isNaN() || lon.isNaN() || lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) {
                continue
            }

            val tags = el.optJSONObject("tags")
            val enforcementTag = tags?.optString("enforcement", "")?.lowercase(Locale.US).orEmpty()
            val cameraType = when {
                enforcementTag.contains("average") -> EnforcementType.AVERAGE_SPEED
                enforcementTag.contains("traffic_signals") || enforcementTag.contains("red_light") ->
                    EnforcementType.RED_LIGHT_CAMERA
                else -> EnforcementType.FIXED_CAMERA
            }

            val speedLimitKmh = parseMaxSpeedKmh(tags?.optString("maxspeed", ""))
            val directionDeg = parseDirectionDegrees(tags?.optString("direction", ""))
            val roadName = listOf(
                tags?.optString("name", "").orEmpty(),
                tags?.optString("ref", "").orEmpty(),
                tags?.optString("addr:street", "").orEmpty()
            ).firstOrNull { it.isNotBlank() }.orEmpty().take(120)

            result.add(
                CachedSpeedCameraEntity(
                    id = "osm_${osmType}_$osmId",
                    cameraType = cameraType.name,
                    latitude = lat,
                    longitude = lon,
                    speedLimitKmh = speedLimitKmh,
                    directionDegrees = directionDeg,
                    roadName = roadName,
                    cachedAtEpochMillis = nowMillis
                )
            )
        }
        return result
    }

    private fun parseMaxSpeedKmh(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim().lowercase(Locale.US)
        val match = Regex("""(\d{2,3})""").find(trimmed) ?: return null
        val number = match.groupValues[1].toIntOrNull() ?: return null
        val kmh = if (trimmed.contains("mph")) {
            (number * 1.60934).roundToInt()
        } else {
            number
        }
        return kmh.takeIf { it in 15..200 }
    }

    private fun parseDirectionDegrees(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim().uppercase(Locale.US)
        trimmed.toFloatOrNull()?.let { deg ->
            return ((deg % 360f) + 360f) % 360f
        }
        return when (trimmed) {
            "N" -> 0f
            "NE" -> 45f
            "E" -> 90f
            "SE" -> 135f
            "S" -> 180f
            "SW" -> 225f
            "W" -> 270f
            "NW" -> 315f
            else -> null
        }
    }

    private fun CachedSpeedCameraEntity.toEnforcementMarker(): EnforcementMarker =
        EnforcementMarker(
            id = id,
            type = EnforcementType.fromRaw(cameraType),
            latitude = latitude,
            longitude = longitude,
            speedLimitKmh = speedLimitKmh,
            directionDegrees = directionDegrees,
            roadName = roadName,
            source = CameraDataSource.OSM_OVERPASS,
            confirmCount = 1,
            dismissCount = 0,
            updatedAtEpochMillis = cachedAtEpochMillis
        )

    private data class QuadBounds(
        val south: Double,
        val west: Double,
        val north: Double,
        val east: Double
    )

    companion object {
        private const val TAG = "SpeedCameraRepository"
        private const val CELL_COOLDOWN_MS = 6L * 60L * 60L * 1000L // 6 hours per ~11 km grid cell
        private const val STALE_CAMERA_TTL_MS = 14L * 24L * 60L * 60L * 1000L // 14 days
        private const val MAX_BBOX_SPAN_DEG = 0.65
    }
}
