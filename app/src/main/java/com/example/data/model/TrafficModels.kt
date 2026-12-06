package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.TrafficBlocked
import com.example.ui.theme.TrafficFreeFlow
import com.example.ui.theme.TrafficHeavy
import com.example.ui.theme.TrafficSlow

enum class IncidentCategory(
    val code: Int,
    val label: String,
    val shortBadge: String
) {
    UNKNOWN(0, "Traffic Alert", "Alert"),
    ACCIDENT(1, "Accident", "Crash"),
    FOG(2, "Fog", "Fog"),
    DANGEROUS_CONDITIONS(3, "Hazard", "Hazard"),
    RAIN(4, "Heavy Rain", "Rain"),
    ICE(5, "Icy Road", "Ice"),
    JAM(6, "Traffic Jam", "Jam"),
    LANE_CLOSED(7, "Lane Closed", "Lane"),
    ROAD_CLOSED(8, "Road Closed", "Closed"),
    ROAD_WORKS(9, "Road Works", "Works"),
    WIND(10, "High Wind", "Wind"),
    FLOODING(11, "Flooding", "Flood"),
    BROKEN_DOWN_VEHICLE(14, "Stalled Vehicle", "Stalled");

    companion object {
        fun fromCode(code: Int): IncidentCategory =
            entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

data class TrafficIncident(
    val id: String,
    val category: IncidentCategory,
    val magnitudeOfDelay: Int, // 0=Unknown, 1=Minor, 2=Moderate, 3=Major, 4=Undefined/Road Closed
    val trafficLevel: TrafficLevel,
    val description: String,
    val fromRoad: String,
    val toRoad: String,
    val roadNumbers: List<String>,
    val delaySeconds: Int,
    val lengthMeters: Int,
    val startTimeIso: String,
    val endTimeIso: String,
    val position: LatLngPoint,
    val polyline: List<LatLngPoint> = listOf(position),
    val distanceAlongRouteMeters: Int? = null
) {
    val corridorLabel: String
        get() = when {
            fromRoad.isNotBlank() && toRoad.isNotBlank() -> "$fromRoad → $toRoad"
            fromRoad.isNotBlank() -> fromRoad
            toRoad.isNotBlank() -> toRoad
            roadNumbers.isNotEmpty() -> roadNumbers.joinToString(" / ")
            else -> "Nearby corridor"
        }

    val severityColor: Color
        get() = trafficLevel.color

    companion object {
        fun levelFromMagnitude(magnitude: Int, category: IncidentCategory, delaySeconds: Int): TrafficLevel {
            if (category == IncidentCategory.ROAD_CLOSED || magnitude >= 4) return TrafficLevel.BLOCKED
            return when {
                magnitude == 3 || delaySeconds >= 480 -> TrafficLevel.HEAVY
                magnitude == 2 || delaySeconds >= 180 -> TrafficLevel.SLOW
                magnitude == 1 -> TrafficLevel.SLOW
                delaySeconds >= 60 -> TrafficLevel.SLOW
                else -> TrafficLevel.FREE_FLOW
            }
        }
    }
}

data class RouteTrafficSegment(
    val startDistanceMeters: Int,
    val endDistanceMeters: Int,
    val trafficLevel: TrafficLevel,
    val delaySeconds: Int,
    val effectiveSpeedKmh: Int?,
    val categoryLabel: String
)

enum class TrafficAheadHorizon(val km: Int, val label: String) {
    KM_10(10, "10 km"),
    KM_20(20, "20 km"),
    KM_30(30, "30 km");

    val meters: Int get() = km * 1000
}

data class DepartureSlotEstimate(
    val offsetMinutes: Int,
    val departAtIso: String,
    val departureClockLabel: String,
    val arrivalClockLabel: String,
    val travelTimeSeconds: Int,
    val trafficDelaySeconds: Int,
    val trafficLevel: TrafficLevel,
    val deltaVsNowSeconds: Int
)
