package com.example.data.model

import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

enum class VehiclePowertrain(
    val displayName: String,
    val efficiencyUnit: String,
    val energyUnit: String,
    val defaultEfficiency: Double,
    val defaultUnitPriceInr: Double
) {
    PETROL(
        displayName = "Petrol",
        efficiencyUnit = "km/L",
        energyUnit = "L",
        defaultEfficiency = 15.0,
        defaultUnitPriceInr = 96.0
    ),
    DIESEL(
        displayName = "Diesel",
        efficiencyUnit = "km/L",
        energyUnit = "L",
        defaultEfficiency = 19.0,
        defaultUnitPriceInr = 89.0
    ),
    EV(
        displayName = "Electric (EV)",
        efficiencyUnit = "km/kWh",
        energyUnit = "kWh",
        defaultEfficiency = 6.5,
        defaultUnitPriceInr = 18.0
    );

    companion object {
        fun fromRaw(raw: String?): VehiclePowertrain =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PETROL
    }
}

data class VehicleCostProfile(
    val powertrain: VehiclePowertrain = VehiclePowertrain.PETROL,
    val efficiencyKmPerUnit: Double = VehiclePowertrain.PETROL.defaultEfficiency,
    val unitPriceInr: Double = VehiclePowertrain.PETROL.defaultUnitPriceInr,
    val tollRateInrPerKm: Double = 2.20,
    val fatigueIntervalMinutes: Int = 120
)

data class TripCostBreakdown(
    val totalDistanceKm: Double,
    val tollDistanceKm: Double,
    val energyUnitsNeeded: Double,
    val energyCostInr: Int,
    val tollCostInr: Int,
    val totalCostInr: Int,
    val hasTollRoad: Boolean
) {
    companion object {
        fun compute(route: RouteOption, profile: VehicleCostProfile): TripCostBreakdown {
            val totalKm = (route.distanceMeters / 1000.0).coerceAtLeast(0.0)
            val tollKm = when {
                route.tollDistanceMeters > 0 -> route.tollDistanceMeters / 1000.0
                route.hasTollRoad -> totalKm * (route.highwayPercent.coerceIn(10, 90) / 100.0)
                else -> 0.0
            }
            val safeEfficiency = profile.efficiencyKmPerUnit.coerceAtLeast(1.0)
            val unitsNeeded = totalKm / safeEfficiency
            val energyCost = (unitsNeeded * profile.unitPriceInr.coerceAtLeast(0.0)).roundToInt()
            val tollCost = if (route.hasTollRoad || tollKm > 0.0) {
                (tollKm * profile.tollRateInrPerKm.coerceAtLeast(0.0)).roundToInt()
            } else {
                0
            }
            return TripCostBreakdown(
                totalDistanceKm = totalKm,
                tollDistanceKm = tollKm,
                energyUnitsNeeded = unitsNeeded,
                energyCostInr = energyCost,
                tollCostInr = tollCost,
                totalCostInr = energyCost + tollCost,
                hasTollRoad = route.hasTollRoad || tollKm > 0.0
            )
        }
    }
}

enum class HighwayStopCategory(
    val label: String,
    val hexColor: String,
    val color: Color
) {
    FUEL("Fuel Station", "#FFB020", Color(0xFFFFB020)),
    EV_CHARGER("EV Fast Charger", "#00E676", Color(0xFF00E676))
}

data class HighwayCorridorStop(
    val id: String,
    val category: HighwayStopCategory,
    val name: String,
    val brandOrOperator: String,
    val latitude: Double,
    val longitude: Double,
    val distanceAlongRouteMeters: Int,
    val detourMeters: Int,
    val detailTag: String = ""
) {
    val point: LatLngPoint
        get() = LatLngPoint(latitude, longitude)
}

data class FatigueBreakState(
    val drivingElapsedMinutes: Int = 0,
    val intervalMinutes: Int = 120,
    val isBreakDue: Boolean = false,
    val isDismissedForCurrentInterval: Boolean = false
) {
    val minutesUntilBreak: Int
        get() = (intervalMinutes - drivingElapsedMinutes).coerceAtLeast(0)
}

data class CompletedTripSummary(
    val destinationName: String,
    val distanceMeters: Int,
    val durationSeconds: Int,
    val trafficDelaySeconds: Int,
    val camerasPassedCount: Int,
    val estimatedTotalCostInr: Int,
    val estimatedEnergyCostInr: Int,
    val estimatedTollCostInr: Int
)
