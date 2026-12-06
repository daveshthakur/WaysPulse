package com.example.service

import com.example.data.model.LatLngPoint
import com.example.data.model.ManeuverInstruction
import com.example.data.model.RouteOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class NavigationProgress(
    val distanceOffRouteMeters: Double,
    val remainingDistanceMeters: Int,
    val remainingTimeSeconds: Int,
    val nextInstruction: ManeuverInstruction?,
    val distanceToNextTurnMeters: Int,
    val arrived: Boolean
)

object RouteMath {
    private const val EARTH_RADIUS_METERS = 6371000.0

    fun haversineMeters(a: LatLngPoint, b: LatLngPoint): Double {
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLng / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * atan2(sqrt(h), sqrt(1 - h))
    }

    fun computeProgress(currentLocation: LatLngPoint, route: RouteOption): NavigationProgress {
        val points = route.polylinePoints
        if (points.isEmpty()) {
            return NavigationProgress(
                distanceOffRouteMeters = 0.0,
                remainingDistanceMeters = route.distanceMeters,
                remainingTimeSeconds = route.travelTimeSeconds,
                nextInstruction = route.instructions.firstOrNull(),
                distanceToNextTurnMeters = route.distanceMeters,
                arrived = false
            )
        }

        // Find closest vertex and cumulative traveled meters along polyline
        var bestIdx = 0
        var minDist = Double.MAX_VALUE
        var cumulativeAtBest = 0.0
        var runningCumulative = 0.0
        for (i in points.indices) {
            if (i > 0) {
                runningCumulative += haversineMeters(points[i - 1], points[i])
            }
            val d = haversineMeters(currentLocation, points[i])
            if (d < minDist) {
                minDist = d
                bestIdx = i
                cumulativeAtBest = runningCumulative
            }
        }

        var totalPolylineMeters = runningCumulative
        if (totalPolylineMeters < 1.0) totalPolylineMeters = route.distanceMeters.toDouble().coerceAtLeast(1.0)
        val traveledFraction = (cumulativeAtBest / totalPolylineMeters).coerceIn(0.0, 1.0)
        val remainingMeters = max(0, ((1.0 - traveledFraction) * route.distanceMeters).toInt())
        val remainingSeconds = max(0, ((1.0 - traveledFraction) * route.travelTimeSeconds).toInt())

        val distToDest = haversineMeters(currentLocation, route.destination)
        val arrived = distToDest < 45.0 && bestIdx >= (points.size - 4).coerceAtLeast(0)

        val traveledMeters = (traveledFraction * route.distanceMeters).toInt()
        val nextInst = route.instructions.firstOrNull { it.routeOffsetMeters > traveledMeters + 15 }
            ?: route.instructions.lastOrNull()

        val distToNext = if (nextInst != null) {
            max(0, nextInst.routeOffsetMeters - traveledMeters)
        } else {
            remainingMeters
        }

        return NavigationProgress(
            distanceOffRouteMeters = minDist,
            remainingDistanceMeters = remainingMeters,
            remainingTimeSeconds = remainingSeconds,
            nextInstruction = nextInst,
            distanceToNextTurnMeters = distToNext,
            arrived = arrived
        )
    }

    fun formatDistance(meters: Int): String {
        return when {
            meters >= 10000 -> String.format(Locale.US, "%.0f km", meters / 1000.0)
            meters >= 1000 -> String.format(Locale.US, "%.1f km", meters / 1000.0)
            meters >= 100 -> "${(meters / 10) * 10} m"
            else -> "${max(0, meters)} m"
        }
    }

    fun formatDuration(seconds: Int): String {
        val totalMinutes = max(1, (seconds + 30) / 60)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return if (hours > 0) "${hours}h ${mins}m" else "${mins} min"
    }

    fun formatEtaClock(remainingSeconds: Int): String {
        val etaMillis = System.currentTimeMillis() + remainingSeconds * 1000L
        return SimpleDateFormat("hh:mm a", Locale.US).format(Date(etaMillis))
    }

    fun formatDelayBadge(delaySeconds: Int): String {
        val mins = delaySeconds / 60
        return if (mins > 0) "+${mins}m delay" else "On time"
    }

    fun compassLabel(bearingDegrees: Float): String {
        val normalized = ((bearingDegrees % 360f) + 360f) % 360f
        val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val index = (((normalized + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
        return dirs[index]
    }

    /**
     * Returns cumulative haversine distances (in meters) at each vertex of the polyline.
     */
    fun cumulativeDistancesMeters(points: List<LatLngPoint>): DoubleArray {
        if (points.isEmpty()) return DoubleArray(0)
        val out = DoubleArray(points.size)
        var acc = 0.0
        for (i in 1 until points.size) {
            acc += haversineMeters(points[i - 1], points[i])
            out[i] = acc
        }
        return out
    }

    /**
     * Computes TomTom-compatible bbox string "minLon,minLat,maxLon,maxLat" around a center point
     * or a list of route points with padding (clamped within TomTom's 10,000 km^2 limit).
     */
    fun computeTomTomBbox(points: List<LatLngPoint>, fallbackCenter: LatLngPoint): String {
        val minLat: Double
        val maxLat: Double
        val minLon: Double
        val maxLon: Double

        if (points.size >= 2) {
            var loLat = Double.POSITIVE_INFINITY
            var hiLat = Double.NEGATIVE_INFINITY
            var loLon = Double.POSITIVE_INFINITY
            var hiLon = Double.NEGATIVE_INFINITY
            points.forEach { pt ->
                if (pt.latitude < loLat) loLat = pt.latitude
                if (pt.latitude > hiLat) hiLat = pt.latitude
                if (pt.longitude < loLon) loLon = pt.longitude
                if (pt.longitude > hiLon) hiLon = pt.longitude
            }
            val pad = 0.04 // ~4.4 km buffer around route corridor
            minLat = (loLat - pad).coerceIn(-85.0, 85.0)
            maxLat = (hiLat + pad).coerceIn(-85.0, 85.0)
            minLon = (loLon - pad).coerceIn(-180.0, 180.0)
            maxLon = (hiLon + pad).coerceIn(-180.0, 180.0)
        } else {
            val delta = 0.14 // ~15 km radius around current view/GPS center
            minLat = (fallbackCenter.latitude - delta).coerceIn(-85.0, 85.0)
            maxLat = (fallbackCenter.latitude + delta).coerceIn(-85.0, 85.0)
            minLon = (fallbackCenter.longitude - delta).coerceIn(-180.0, 180.0)
            maxLon = (fallbackCenter.longitude + delta).coerceIn(-180.0, 180.0)
        }

        // Clamp span to max ~0.85 deg (~90 km) so TomTom Incident Details v5 never rejects oversized bbox
        val clampedMaxLat = min(maxLat, minLat + 0.85)
        val clampedMaxLon = min(maxLon, minLon + 0.85)
        return String.format(
            Locale.US,
            "%.5f,%.5f,%.5f,%.5f",
            minLon,
            minLat,
            clampedMaxLon,
            clampedMaxLat
        )
    }

    /**
     * Snaps a point to the nearest route vertex and returns distance along route in meters
     * if within [maxSnapDistanceMeters], otherwise null.
     */
    fun snapDistanceAlongRouteMeters(
        point: LatLngPoint,
        route: RouteOption,
        cumulative: DoubleArray,
        maxSnapDistanceMeters: Double = 320.0
    ): Int? {
        val pts = route.polylinePoints
        if (pts.isEmpty() || cumulative.isEmpty()) return null
        val step = max(1, pts.size / 250) // fast uniform sampling for long polylines
        var bestDist = Double.MAX_VALUE
        var bestIdx = -1
        var i = 0
        while (i < pts.size) {
            val d = haversineMeters(point, pts[i])
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
            i += step
        }
        // Refine around bestIdx
        if (bestIdx >= 0 && step > 1) {
            val lo = max(0, bestIdx - step)
            val hi = min(pts.lastIndex, bestIdx + step)
            for (j in lo..hi) {
                val d = haversineMeters(point, pts[j])
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = j
                }
            }
        }
        if (bestIdx < 0 || bestDist > maxSnapDistanceMeters) return null
        val totalPoly = cumulative.lastOrNull()?.coerceAtLeast(1.0) ?: 1.0
        val fraction = (cumulative[bestIdx] / totalPoly).coerceIn(0.0, 1.0)
        return (fraction * route.distanceMeters).toInt()
    }

    fun formatIsoUtcForOffsetMinutes(offsetMinutes: Int): String {
        val targetMillis = System.currentTimeMillis() + offsetMinutes * 60_000L
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(targetMillis))
    }

    fun formatClockForEpoch(epochMillis: Long): String =
        SimpleDateFormat("hh:mm a", Locale.US).format(Date(epochMillis))

    fun formatSignedDeltaMinutes(deltaSeconds: Int): String {
        val mins = deltaSeconds / 60
        return when {
            mins > 0 -> "+${mins} min slower"
            mins < 0 -> "${-mins} min faster"
            else -> "Same as now"
        }
    }
}
