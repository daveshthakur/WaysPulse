package com.example.data.config

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.TrafficBlocked
import com.example.ui.theme.TrafficFreeFlow
import com.example.ui.theme.TrafficHeavy
import com.example.ui.theme.TrafficSlow

/**
 * Single source of truth for Live Traffic Category classification thresholds,
 * display colors, and quota-friendly refresh/throttle tuning.
 * Edit these constants here to tune sensitivity across the entire app.
 */
object TrafficCategoryConfig {
    // Speed ratio thresholds: currentSpeed / freeFlowSpeed
    const val FREE_MIN_RATIO: Double = 0.75       // >= 0.75 -> Free
    const val MODERATE_MIN_RATIO: Double = 0.45   // 0.45..0.75 -> Moderate
    const val HEAVY_MIN_RATIO: Double = 0.15      // 0.15..0.45 -> Heavy
    // < 0.15 or roadClosure -> Standstill

    // Quota & cadence controls
    const val AUTO_REFRESH_INTERVAL_MS: Long = 60_000L
    const val CAMERA_IDLE_DEBOUNCE_MS: Long = 800L
    const val IDLE_POLL_CUTOFF_MS: Long = 300_000L // Stop background polling after 5 min of no map interaction
    const val INITIAL_LIST_PAGE_SIZE: Int = 15
    const val PAGE_INCREMENT_SIZE: Int = 15

    // Reverse geocoding cache & throttle controls
    const val REVERSE_GEOCODE_THROTTLE_MS: Long = 180L
    const val CACHE_COORD_PRECISION_FORMAT: String = "%.4f,%.4f" // ~11m grid

    // Default free-flow baseline speeds (km/h) by TomTom vector tile road_type
    // used only when a vector tile provides traffic_level ratio without explicit km/h fields.
    fun baselineFreeFlowKmhForRoadType(roadType: String): Int = when (roadType.lowercase()) {
        "motorway" -> 90
        "international road", "major road" -> 65
        "secondary road" -> 50
        "connecting road" -> 45
        "local road", "important local road" -> 35
        else -> 45
    }

    /**
     * Classifies a road segment strictly from `currentSpeed / freeFlowSpeed` ratio
     * and road closure flag.
     */
    fun classify(speedRatio: Double, isRoadClosure: Boolean = false): TrafficCategory {
        if (isRoadClosure) return TrafficCategory.STANDSTILL
        val ratio = speedRatio.coerceIn(0.0, 1.0)
        return when {
            ratio >= FREE_MIN_RATIO -> TrafficCategory.FREE
            ratio >= MODERATE_MIN_RATIO -> TrafficCategory.MODERATE
            ratio >= HEAVY_MIN_RATIO -> TrafficCategory.HEAVY
            else -> TrafficCategory.STANDSTILL
        }
    }

    fun classifyFromSpeeds(
        currentSpeedKmh: Int,
        freeFlowSpeedKmh: Int,
        isRoadClosure: Boolean = false
    ): TrafficCategory {
        if (isRoadClosure) return TrafficCategory.STANDSTILL
        if (freeFlowSpeedKmh <= 0) return TrafficCategory.FREE
        return classify(currentSpeedKmh.toDouble() / freeFlowSpeedKmh.toDouble(), isRoadClosure = false)
    }
}

enum class TrafficCategory(
    val label: String,
    val emptyPhrase: String,
    val color: Color,
    val hexColor: String,
    val isPulsing: Boolean = false
) {
    FREE(
        label = "Free",
        emptyPhrase = "free-flowing",
        color = TrafficFreeFlow,
        hexColor = "#00E676"
    ),
    MODERATE(
        label = "Moderate",
        emptyPhrase = "moderate",
        color = TrafficSlow,
        hexColor = "#FFB300"
    ),
    HEAVY(
        label = "Heavy",
        emptyPhrase = "heavy",
        color = TrafficHeavy,
        hexColor = "#FF3D57"
    ),
    STANDSTILL(
        label = "Standstill",
        emptyPhrase = "standstill",
        color = TrafficBlocked,
        hexColor = "#D50000",
        isPulsing = true
    )
}
