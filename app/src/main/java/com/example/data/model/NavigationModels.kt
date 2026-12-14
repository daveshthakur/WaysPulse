package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.TrafficBlocked
import com.example.ui.theme.TrafficFreeFlow
import com.example.ui.theme.TrafficHeavy
import com.example.ui.theme.TrafficSlow

data class LatLngPoint(
    val latitude: Double,
    val longitude: Double
) {
    companion object {
        val DELHI_CENTER = LatLngPoint(28.6139, 77.2090)
        val GURUGRAM_CENTER = LatLngPoint(28.4595, 77.0266)
    }
}

enum class MapStyleOption(val label: String) {
    MAP("Map"),
    SATELLITE("Satellite"),
    TERRAIN("Terrain")
}

enum class TrafficLevel(
    val label: String,
    val color: Color,
    val hexColor: String,
    val isPulsing: Boolean = false
) {
    FREE_FLOW("Free flow", TrafficFreeFlow, "#00E676"),
    SLOW("Slow", TrafficSlow, "#FFB300"),
    HEAVY("Heavy", TrafficHeavy, "#FF3D57"),
    BLOCKED("Blocked", TrafficBlocked, "#D50000", isPulsing = true);

    companion object {
        fun fromDelay(travelTimeSeconds: Int, trafficDelaySeconds: Int): TrafficLevel {
            if (travelTimeSeconds <= 0) return FREE_FLOW
            val baseTime = (travelTimeSeconds - trafficDelaySeconds).coerceAtLeast(1)
            val delayRatio = trafficDelaySeconds.toDouble() / baseTime.toDouble()
            return when {
                trafficDelaySeconds >= 1200 || delayRatio >= 0.70 -> BLOCKED
                trafficDelaySeconds >= 420 || delayRatio >= 0.35 -> HEAVY
                trafficDelaySeconds >= 120 || delayRatio >= 0.12 -> SLOW
                else -> FREE_FLOW
            }
        }
    }
}

data class ManeuverInstruction(
    val routeOffsetMeters: Int,
    val travelTimeSeconds: Int,
    val maneuver: String,
    val message: String,
    val street: String,
    val point: LatLngPoint
)

data class RouteOption(
    val index: Int,
    val label: String,
    val destinationName: String,
    val destinationAddress: String,
    val origin: LatLngPoint,
    val destination: LatLngPoint,
    val distanceMeters: Int,
    val travelTimeSeconds: Int,
    val trafficDelaySeconds: Int,
    val noTrafficTravelTimeSeconds: Int = (travelTimeSeconds - trafficDelaySeconds).coerceAtLeast(0),
    val arrivalTimeIso: String,
    val trafficLevel: TrafficLevel,
    val polylinePoints: List<LatLngPoint>,
    val instructions: List<ManeuverInstruction>,
    val trafficSegments: List<RouteTrafficSegment> = emptyList(),
    val highwayPercent: Int = 0,
    val cityPercent: Int = 100,
    val hasTollRoad: Boolean = false,
    val tollDistanceMeters: Int = 0,
    val signalTurnCount: Int = 0,
    val whyHeadline: String = "",
    val whyVerdict: String = "",
    val fetchedAtEpochMillis: Long,
    val fromOfflineCache: Boolean = false
)

enum class PlaceKind(val defaultLabel: String) {
    COMPANY("Company / Office"),
    MALL("Mall & Shopping"),
    HOSPITAL("Hospital & Health"),
    TRANSIT("Metro & Transit"),
    FOOD("Dining & Cafe"),
    FUEL("Fuel & EV"),
    PARKING("Parking"),
    LANDMARK("Landmark"),
    ADDRESS("Street / Address")
}

enum class PlaceSearchProvider(val badge: String) {
    TOMTOM_POI("TomTom POI"),
    MAPBOX_SEARCHBOX("Mapbox Search"),
    SAVED("Saved"),
    RECENT("Recent")
}

enum class QuickExploreCategory(
    val label: String,
    val queryTerm: String,
    val placeKind: PlaceKind
) {
    MALLS("Malls", "shopping mall", PlaceKind.MALL),
    OFFICES("Offices", "company office tech park", PlaceKind.COMPANY),
    HOSPITALS("Hospitals", "hospital", PlaceKind.HOSPITAL),
    METRO("Metro", "metro station", PlaceKind.TRANSIT),
    FUEL("Fuel & EV", "petrol pump charging station", PlaceKind.FUEL),
    FOOD("Food", "restaurant cafe", PlaceKind.FOOD),
    PARKING("Parking", "parking", PlaceKind.PARKING)
}

data class GeocodingPlace(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val categoryLabel: String = "",
    val placeKind: PlaceKind = PlaceKind.ADDRESS,
    val distanceMeters: Int? = null,
    val phoneNumber: String? = null,
    val provider: PlaceSearchProvider = PlaceSearchProvider.TOMTOM_POI,
    val mapboxRetrieveId: String? = null,
    val hasCoordinates: Boolean = true
)

data class DriverLocation(
    val latitude: Double,
    val longitude: Double,
    val speedMetersPerSecond: Float,
    val bearingDegrees: Float,
    val accuracyMeters: Float,
    val timestampMillis: Long
) {
    val speedKmh: Int
        get() = if (speedMetersPerSecond > 0.3f) (speedMetersPerSecond * 3.6f).toInt() else 0

    fun toLatLng(): LatLngPoint = LatLngPoint(latitude, longitude)
}

enum class DiagnosticStatus {
    PENDING,
    RUNNING,
    PASSED,
    FAILED
}

data class DiagnosticCheckItem(
    val id: String,
    val title: String,
    val endpoint: String,
    val status: DiagnosticStatus = DiagnosticStatus.PENDING,
    val httpCode: Int? = null,
    val latencyMs: Long? = null,
    val detail: String = "Waiting…"
)

data class OfflineRegionStatus(
    val cachedRegionCount: Int = 0,
    val lastRegionName: String? = null,
    val downloadProgressPercent: Int? = null,
    val isDownloading: Boolean = false,
    val statusMessage: String? = null
)
