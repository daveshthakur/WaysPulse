package com.example.data.repository

import android.util.Log
import com.example.data.model.HighwayCorridorStop
import com.example.data.model.HighwayStopCategory
import com.example.data.model.LatLngPoint
import com.example.data.model.RouteOption
import com.example.data.network.NetworkModule
import com.example.data.network.OverpassApiService
import com.example.service.RouteMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * Fetches real highway Fuel Stations (`amenity=fuel`) and EV Chargers (`amenity=charging_station`)
 * along the active route corridor from OpenStreetMap Overpass API, snaps them to the polyline,
 * and sorts them by distance along the route. Results are cached per route signature so the
 * corridor is not re-queried unnecessarily. Never fabricates POI names or stations.
 */
class LongTripPoiRepository(
    private val primaryOverpass: OverpassApiService = NetworkModule.overpassService,
    private val mirrorOverpass: OverpassApiService = NetworkModule.overpassMirrorService
) {
    private val routePoiCache = ConcurrentHashMap<String, List<HighwayCorridorStop>>()

    suspend fun fetchCorridorStops(
        route: RouteOption,
        forceRefresh: Boolean = false
    ): Result<List<HighwayCorridorStop>> = withContext(Dispatchers.IO) {
        val pts = route.polylinePoints
        if (pts.size < 2) return@withContext Result.success(emptyList())

        val cacheKey = buildRouteSignature(route)
        if (!forceRefresh) {
            routePoiCache[cacheKey]?.let { return@withContext Result.success(it) }
        }

        val query = buildCorridorOverpassQuery(pts, route.distanceMeters)
        try {
            val rawJson = executeWithMirrorFallback(query)
            val cumulative = RouteMath.cumulativeDistancesMeters(pts)
            val stops = parseAndSnapStops(rawJson, route, cumulative)
            routePoiCache[cacheKey] = stops
            Result.success(stops)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Corridor Fuel/EV Overpass fetch failed: ${e.message}")
            Result.failure(e)
        }
    }

    private suspend fun executeWithMirrorFallback(query: String): String {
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
        throw IllegalStateException("Overpass POI lookup failed (HTTP ${mirrorResp.code()})")
    }

    /**
     * Uses Overpass `around:radius,lat1,lon1,lat2,lon2,...` along a simplified corridor polyline
     * (max 28 sampled points) so long 100–500 km highway routes stay fast and well within Overpass limits.
     */
    private fun buildCorridorOverpassQuery(points: List<LatLngPoint>, routeDistanceMeters: Int): String {
        val maxSamples = 24
        val sampled = if (points.size <= maxSamples) {
            points
        } else {
            val step = (points.size - 1).toDouble() / (maxSamples - 1)
            (0 until maxSamples).map { i ->
                val idx = (i * step).toInt().coerceIn(0, points.lastIndex)
                points[idx]
            }
        }
        val radiusMeters = if (routeDistanceMeters >= 100_000) 2200 else 1500
        val coordList = sampled.joinToString(",") { pt ->
            String.format(Locale.US, "%.4f,%.4f", pt.latitude, pt.longitude)
        }
        return """
            [out:json][timeout:18];
            (
              node["amenity"="fuel"](around:$radiusMeters,$coordList);
              way["amenity"="fuel"](around:$radiusMeters,$coordList);
              node["amenity"="charging_station"](around:$radiusMeters,$coordList);
              way["amenity"="charging_station"](around:$radiusMeters,$coordList);
            );
            out center tags 80;
        """.trimIndent()
    }

    private fun parseAndSnapStops(
        rawJson: String,
        route: RouteOption,
        cumulative: DoubleArray
    ): List<HighwayCorridorStop> {
        val root = JSONObject(rawJson)
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val seenIds = HashSet<String>()
        val collected = ArrayList<HighwayCorridorStop>(elements.length())

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val osmType = el.optString("type", "node")
            val osmId = el.optLong("id", 0L)
            if (osmId == 0L) continue
            val uniqueId = "poi_${osmType}_$osmId"
            if (!seenIds.add(uniqueId)) continue

            val center = el.optJSONObject("center")
            val lat = when {
                el.has("lat") -> el.optDouble("lat", Double.NaN)
                center != null -> center.optDouble("lat", Double.NaN)
                else -> Double.NaN
            }
            val lon = when {
                el.has("lon") -> el.optDouble("lon", Double.NaN)
                center != null -> center.optDouble("lon", Double.NaN)
                else -> Double.NaN
            }
            if (lat.isNaN() || lon.isNaN()) continue

            val tags = el.optJSONObject("tags") ?: continue
            val amenity = tags.optString("amenity", "").lowercase(Locale.US)
            val category = when (amenity) {
                "charging_station" -> HighwayStopCategory.EV_CHARGER
                "fuel" -> HighwayStopCategory.FUEL
                else -> continue
            }

            val point = LatLngPoint(lat, lon)
            val alongMeters = RouteMath.snapDistanceAlongRouteMeters(
                point = point,
                route = route,
                cumulative = cumulative,
                maxSnapDistanceMeters = 2600.0
            ) ?: continue

            // Compute detour distance from nearest sampled vertex
            val detourMeters = estimateMinDetourMeters(point, route.polylinePoints)

            val rawName = tags.optString("name", "").trim()
            val brand = tags.optString("brand", "").trim()
                .ifBlank { tags.optString("operator", "").trim() }
            val displayName = when {
                rawName.isNotBlank() -> rawName
                brand.isNotBlank() -> brand
                category == HighwayStopCategory.EV_CHARGER -> "EV Charging Station"
                else -> "Highway Fuel Station"
            }

            val detailTag = if (category == HighwayStopCategory.EV_CHARGER) {
                buildEvDetailTag(tags)
            } else {
                buildFuelDetailTag(tags)
            }

            collected.add(
                HighwayCorridorStop(
                    id = uniqueId,
                    category = category,
                    name = displayName.take(80),
                    brandOrOperator = brand.take(60),
                    latitude = lat,
                    longitude = lon,
                    distanceAlongRouteMeters = alongMeters,
                    detourMeters = detourMeters,
                    detailTag = detailTag
                )
            )
        }

        // Deduplicate stops within 300m of the same category & sort sequentially along the corridor
        val sorted = collected.sortedBy { it.distanceAlongRouteMeters }
        val deduped = ArrayList<HighwayCorridorStop>()
        for (stop in sorted) {
            val tooClose = deduped.any { prev ->
                prev.category == stop.category &&
                    kotlin.math.abs(prev.distanceAlongRouteMeters - stop.distanceAlongRouteMeters) < 350 &&
                    RouteMath.haversineMeters(prev.point, stop.point) < 300.0
            }
            if (!tooClose) {
                deduped.add(stop)
            }
            if (deduped.size >= 40) break
        }
        return deduped
    }

    private fun estimateMinDetourMeters(point: LatLngPoint, poly: List<LatLngPoint>): Int {
        if (poly.isEmpty()) return 0
        val step = max(1, poly.size / 180)
        var best = Double.MAX_VALUE
        var i = 0
        while (i < poly.size) {
            val d = RouteMath.haversineMeters(point, poly[i])
            if (d < best) best = d
            i += step
        }
        return best.toInt().coerceIn(0, 5000)
    }

    private fun buildEvDetailTag(tags: JSONObject): String {
        val parts = mutableListOf<String>()
        val capacity = tags.optString("capacity", "").trim()
        if (capacity.isNotBlank()) parts.add("$capacity bays")
        val ccs = tags.optString("socket:type2_combo:output", "").trim()
            .ifBlank { tags.optString("socket:ccs:output", "").trim() }
        if (ccs.isNotBlank()) parts.add("CCS $ccs")
        val type2 = tags.optString("socket:type2:output", "").trim()
        if (type2.isNotBlank() && ccs.isBlank()) parts.add("Type 2 $type2")
        val hours = tags.optString("opening_hours", "").trim()
        if (hours == "24/7") parts.add("24/7")
        return parts.joinToString(" • ")
    }

    private fun buildFuelDetailTag(tags: JSONObject): String {
        val parts = mutableListOf<String>()
        if (tags.optString("fuel:diesel") == "yes") parts.add("Diesel")
        if (tags.optString("fuel:octane_95") == "yes" || tags.optString("fuel:petrol") == "yes") {
            parts.add("Petrol")
        }
        if (tags.optString("fuel:cng") == "yes") parts.add("CNG")
        if (tags.optString("opening_hours") == "24/7") parts.add("24/7")
        return parts.joinToString(" • ")
    }

    private fun buildRouteSignature(route: RouteOption): String = String.format(
        Locale.US,
        "%.3f,%.3f->%.3f,%.3f_%d",
        route.origin.latitude,
        route.origin.longitude,
        route.destination.latitude,
        route.destination.longitude,
        route.distanceMeters / 1000
    )

    companion object {
        private const val TAG = "LongTripPoiRepository"
    }
}
