package com.example.service

import com.example.data.model.ActiveCameraAlert
import com.example.data.model.CameraAlertStage
import com.example.data.model.DriverLocation
import com.example.data.model.EnforcementMarker
import com.example.data.model.LatLngPoint
import com.example.data.model.RouteOption
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Evaluates upcoming speed cameras and enforcement zones along the active route
 * (or within a forward heading cone during free driving) and produces progressive
 * 1 km / 500 m / 200 m alerts with real-time overspeed comparison.
 */
object CameraAlertEngine {

    private const val MAX_ALERT_DISTANCE_METERS = 1050
    private const val MIN_ALERT_DISTANCE_METERS = 15
    private const val ROUTE_LATERAL_TOLERANCE_METERS = 85.0
    private const val FREE_DRIVE_HEADING_CONE_DEGREES = 50.0
    private const val OVERSPEED_TOLERANCE_KMH = 2

    fun evaluateUpcomingAlert(
        driverLocation: DriverLocation?,
        activeRoute: RouteOption?,
        markers: List<EnforcementMarker>
    ): ActiveCameraAlert? {
        val loc = driverLocation ?: return null
        if (markers.isEmpty()) return null

        val enforcementCameras = markers.filter { it.type.isCamera }
        if (enforcementCameras.isEmpty()) return null

        val driverPoint = loc.toLatLng()
        var bestMarker: EnforcementMarker? = null
        var bestDistanceMeters = Int.MAX_VALUE

        if (activeRoute != null && activeRoute.polylinePoints.size >= 2) {
            val cumulative = RouteMath.cumulativeDistancesMeters(activeRoute.polylinePoints)
            val driverOffset = RouteMath.snapDistanceAlongRouteMeters(
                point = driverPoint,
                route = activeRoute,
                cumulative = cumulative,
                maxSnapDistanceMeters = 180.0
            )
            if (driverOffset != null) {
                for (camera in enforcementCameras) {
                    val directDist = RouteMath.haversineMeters(driverPoint, camera.point)
                    if (directDist > 1600.0) continue
                    val camOffset = RouteMath.snapDistanceAlongRouteMeters(
                        point = camera.point,
                        route = activeRoute,
                        cumulative = cumulative,
                        maxSnapDistanceMeters = ROUTE_LATERAL_TOLERANCE_METERS
                    ) ?: continue
                    val aheadMeters = camOffset - driverOffset
                    if (aheadMeters in MIN_ALERT_DISTANCE_METERS..MAX_ALERT_DISTANCE_METERS && aheadMeters < bestDistanceMeters) {
                        bestDistanceMeters = aheadMeters
                        bestMarker = camera
                    }
                }
            }
        }

        // Free-driving fallback (or when driver is momentarily off the snapped corridor)
        if (bestMarker == null) {
            val hasReliableHeading = loc.speedKmh >= 8
            for (camera in enforcementCameras) {
                val dist = RouteMath.haversineMeters(driverPoint, camera.point).toInt()
                if (dist !in MIN_ALERT_DISTANCE_METERS..MAX_ALERT_DISTANCE_METERS) continue

                if (hasReliableHeading) {
                    val bearingToCamera = bearingDegrees(driverPoint, camera.point)
                    val angularDiff = shortestAngleDelta(loc.bearingDegrees, bearingToCamera)
                    if (angularDiff > FREE_DRIVE_HEADING_CONE_DEGREES) continue
                } else if (dist > 600) {
                    // When stationary / low-speed without reliable heading, only surface nearby cameras
                    continue
                }

                // If OSM camera specifies an enforcement direction, ensure it faces or matches driver travel
                val camDir = camera.directionDegrees
                if (camDir != null && hasReliableHeading) {
                    val forwardDiff = shortestAngleDelta(loc.bearingDegrees, camDir)
                    val oppositeDiff = shortestAngleDelta(loc.bearingDegrees, (camDir + 180f) % 360f)
                    if (forwardDiff > 65.0 && oppositeDiff > 65.0) continue
                }

                if (dist < bestDistanceMeters) {
                    bestDistanceMeters = dist
                    bestMarker = camera
                }
            }
        }

        val chosen = bestMarker ?: return null
        val stage = when {
            bestDistanceMeters <= CameraAlertStage.IMMINENT_200M.thresholdMeters -> CameraAlertStage.IMMINENT_200M
            bestDistanceMeters <= CameraAlertStage.MID_500M.thresholdMeters -> CameraAlertStage.MID_500M
            else -> CameraAlertStage.FAR_1000M
        }
        val limit = chosen.speedLimitKmh
        val delta = if (limit != null) loc.speedKmh - limit else 0
        val overspeed = limit != null && delta > OVERSPEED_TOLERANCE_KMH

        return ActiveCameraAlert(
            marker = chosen,
            distanceMeters = bestDistanceMeters,
            stage = stage,
            driverSpeedKmh = loc.speedKmh,
            isOverspeed = overspeed,
            overspeedDeltaKmh = delta.coerceAtLeast(0)
        )
    }

    private fun bearingDegrees(from: LatLngPoint, to: LatLngPoint): Float {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLng = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        val deg = Math.toDegrees(atan2(y, x)).toFloat()
        return ((deg % 360f) + 360f) % 360f
    }

    private fun shortestAngleDelta(a: Float, b: Float): Double {
        val diff = abs(((a - b + 540f) % 360f) - 180f)
        return diff.toDouble()
    }
}
