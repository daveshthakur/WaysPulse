package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class EnforcementType(
    val displayName: String,
    val shortBadge: String,
    val hexColor: String,
    val color: Color,
    val isCamera: Boolean,
    val isTemporaryReport: Boolean
) {
    FIXED_CAMERA(
        displayName = "Fixed Speed Camera",
        shortBadge = "FIXED",
        hexColor = "#FFB020",
        color = Color(0xFFFFB020),
        isCamera = true,
        isTemporaryReport = false
    ),
    AVERAGE_SPEED(
        displayName = "Average Speed Zone",
        shortBadge = "AVG SPD",
        hexColor = "#A855F7",
        color = Color(0xFFA855F7),
        isCamera = true,
        isTemporaryReport = false
    ),
    RED_LIGHT_CAMERA(
        displayName = "Red-Light Camera",
        shortBadge = "RED LIGHT",
        hexColor = "#FF3B5C",
        color = Color(0xFFFF3B5C),
        isCamera = true,
        isTemporaryReport = false
    ),
    MOBILE_CAMERA(
        displayName = "Mobile Speed Trap",
        shortBadge = "MOBILE",
        hexColor = "#00D2FF",
        color = Color(0xFF00D2FF),
        isCamera = true,
        isTemporaryReport = true
    ),
    POLICE_CHECK(
        displayName = "Police Checkpoint",
        shortBadge = "POLICE",
        hexColor = "#38BDF8",
        color = Color(0xFF38BDF8),
        isCamera = true,
        isTemporaryReport = true
    ),
    HAZARD(
        displayName = "Road Hazard",
        shortBadge = "HAZARD",
        hexColor = "#FB923C",
        color = Color(0xFFFB923C),
        isCamera = false,
        isTemporaryReport = true
    ),
    ACCIDENT(
        displayName = "Crash / Accident",
        shortBadge = "CRASH",
        hexColor = "#EF4444",
        color = Color(0xFFEF4444),
        isCamera = false,
        isTemporaryReport = true
    ),
    ROAD_CLOSURE(
        displayName = "Road Closure",
        shortBadge = "CLOSED",
        hexColor = "#DC2626",
        color = Color(0xFFDC2626),
        isCamera = false,
        isTemporaryReport = true
    );

    companion object {
        val quickReportTypes: List<EnforcementType> = listOf(
            MOBILE_CAMERA,
            FIXED_CAMERA,
            RED_LIGHT_CAMERA,
            POLICE_CHECK,
            HAZARD,
            ACCIDENT,
            ROAD_CLOSURE
        )

        fun fromRaw(raw: String?): EnforcementType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FIXED_CAMERA
    }
}

enum class CameraDataSource(val label: String) {
    OSM_OVERPASS("OpenStreetMap"),
    COMMUNITY_CLOUD("Community Verified"),
    COMMUNITY_LOCAL("Saved Locally")
}

/**
 * Unified enforcement & road-hazard marker rendered on the map, inspected in detail cards,
 * and evaluated by the Pro driving alert engine.
 */
data class EnforcementMarker(
    val id: String,
    val type: EnforcementType,
    val latitude: Double,
    val longitude: Double,
    val speedLimitKmh: Int? = null,
    val directionDegrees: Float? = null,
    val roadName: String = "",
    val source: CameraDataSource = CameraDataSource.OSM_OVERPASS,
    val confirmCount: Int = 1,
    val dismissCount: Int = 0,
    val voterUids: List<String> = emptyList(),
    val reporterUid: String? = null,
    val updatedAtEpochMillis: Long = System.currentTimeMillis()
) {
    val point: LatLngPoint
        get() = LatLngPoint(latitude, longitude)

    val isCommunityReport: Boolean
        get() = source != CameraDataSource.OSM_OVERPASS

    val confidencePercent: Int
        get() = when (source) {
            CameraDataSource.OSM_OVERPASS -> 92
            CameraDataSource.COMMUNITY_LOCAL -> 70
            CameraDataSource.COMMUNITY_CLOUD -> {
                val total = (confirmCount + dismissCount).coerceAtLeast(1)
                val ratio = confirmCount.toDouble() / total.toDouble()
                val volumeBoost = ((confirmCount - 1).coerceIn(0, 5) * 4)
                ((ratio * 78.0) + volumeBoost).toInt().coerceIn(20, 99)
            }
        }

    val confidenceLabel: String
        get() = when {
            source == CameraDataSource.OSM_OVERPASS -> "Mapped (OSM)"
            confirmCount >= 3 && confirmCount > dismissCount -> "High Confidence ($confidencePercent%)"
            confirmCount >= 2 -> "Community Verified ($confidencePercent%)"
            else -> "Recent Report ($confidencePercent%)"
        }
}

/**
 * Firestore document model for `/community_reports/{reportId}`.
 * Exact 1:1 parity with `firestore.rules` and `firebase-blueprint.json`.
 */
@Keep
@IgnoreExtraProperties
data class CommunityReportDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val reportType: String = EnforcementType.MOBILE_CAMERA.name,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val speedLimitKmh: Int = 0,
    val roadName: String = "",
    val confirmCount: Int = 1,
    val dismissCount: Int = 0,
    val voterUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toMarker(): EnforcementMarker = EnforcementMarker(
        id = id,
        type = EnforcementType.fromRaw(reportType),
        latitude = latitude,
        longitude = longitude,
        speedLimitKmh = speedLimitKmh.takeIf { it > 0 },
        roadName = roadName,
        source = CameraDataSource.COMMUNITY_CLOUD,
        confirmCount = confirmCount.coerceAtLeast(1),
        dismissCount = dismissCount.coerceAtLeast(0),
        voterUids = voterUids,
        reporterUid = userId,
        updatedAtEpochMillis = (updatedAt ?: createdAt)?.toDate()?.time ?: System.currentTimeMillis()
    )
}

enum class CameraAlertStage(val thresholdMeters: Int, val spokenDistance: String, val badgeLabel: String) {
    FAR_1000M(1000, "in 1 kilometer", "1 KM AHEAD"),
    MID_500M(500, "in 500 meters", "500 M AHEAD"),
    IMMINENT_200M(200, "in 200 meters", "200 M • NOW")
}

data class ActiveCameraAlert(
    val marker: EnforcementMarker,
    val distanceMeters: Int,
    val stage: CameraAlertStage,
    val driverSpeedKmh: Int,
    val isOverspeed: Boolean,
    val overspeedDeltaKmh: Int
)
