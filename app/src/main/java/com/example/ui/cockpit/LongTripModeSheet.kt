package com.example.ui.cockpit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CompletedTripSummary
import com.example.data.model.FatigueBreakState
import com.example.data.model.HighwayCorridorStop
import com.example.data.model.HighwayStopCategory
import com.example.data.model.RouteOption
import com.example.data.model.TripCostBreakdown
import com.example.data.model.VehicleCostProfile
import com.example.data.model.VehiclePowertrain
import com.example.service.RouteMath
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.CockpitSurfaceOutline
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TabularHeadlineStyle
import com.example.ui.theme.TabularLabelStyle
import com.example.ui.theme.TrafficHeavy
import com.example.ui.theme.TrafficSlow
import java.text.NumberFormat
import java.util.Locale

private enum class StopFilterTab(val label: String) {
    ALL("All"),
    FUEL("Fuel"),
    EV("EV Chargers")
}

/**
 * Stage 4 Pro: Long-Trip Mode Sheet (100+ km Highway Cockpit)
 * - Real OpenStreetMap Fuel & EV Chargers snapped along the route corridor
 * - Editable Vehicle Economy, Fuel/kWh Price & Toll Rate Trip Cost Estimator
 * - 2-Hour Driver Fatigue Break Timer & Controls
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LongTripModeSheet(
    route: RouteOption,
    profile: VehicleCostProfile,
    stops: List<HighwayCorridorStop>,
    isLoadingStops: Boolean,
    stopsError: String?,
    fatigueState: FatigueBreakState,
    onUpdateProfile: (VehicleCostProfile) -> Unit,
    onRetryStops: () -> Unit,
    onFocusStopOnMap: (HighwayCorridorStop) -> Unit,
    onNavigateToStop: (HighwayCorridorStop) -> Unit,
    onResetFatigueTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cost = remember(route, profile) { TripCostBreakdown.compute(route, profile) }
    var selectedFilter by remember {
        mutableStateOf(
            if (profile.powertrain == VehiclePowertrain.EV) StopFilterTab.EV else StopFilterTab.ALL
        )
    }
    var showCostEditor by remember { mutableStateOf(false) }

    val filteredStops = remember(stops, selectedFilter) {
        when (selectedFilter) {
            StopFilterTab.ALL -> stops
            StopFilterTab.FUEL -> stops.filter { it.category == HighwayStopCategory.FUEL }
            StopFilterTab.EV -> stops.filter { it.category == HighwayStopCategory.EV_CHARGER }
        }
    }
    val fuelCount = remember(stops) { stops.count { it.category == HighwayStopCategory.FUEL } }
    val evCount = remember(stops) { stops.count { it.category == HighwayStopCategory.EV_CHARGER } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CockpitSurface,
        contentColor = Color.White,
        dragHandle = null
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Long-Trip Mode",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = if (route.distanceMeters >= 100_000) {
                                    PulseEmerald.copy(alpha = 0.2f)
                                } else {
                                    PulseCyan.copy(alpha = 0.16f)
                                },
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = if (route.distanceMeters >= 100_000) "HIGHWAY" else "PRO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (route.distanceMeters >= 100_000) PulseEmerald else PulseCyan,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = "${route.destinationName} • ${RouteMath.formatDistance(route.distanceMeters)} • ${RouteMath.formatDuration(route.travelTimeSeconds)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("long_trip_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Long-Trip Mode",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 1. Editable Fuel / EV + Toll Cost Breakdown Card
            item {
                Surface(
                    color = CockpitSurfaceElevated,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, PulseCyan.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                        .testTag("long_trip_cost_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CurrencyRupee,
                                    contentDescription = null,
                                    tint = PulseCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Estimated Trip Cost",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                color = PulseCyan.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .clickable { showCostEditor = !showCostEditor }
                                    .testTag("long_trip_edit_rates_button")
                            ) {
                                Text(
                                    text = if (showCostEditor) "Done" else "Edit Rates",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PulseCyan,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CostStatTile(
                                label = if (profile.powertrain == VehiclePowertrain.EV) "EV Energy" else profile.powertrain.displayName,
                                value = formatInr(cost.energyCostInr),
                                subtext = String.format(
                                    Locale.US,
                                    "%.1f %s @ ₹%.0f",
                                    cost.energyUnitsNeeded,
                                    profile.powertrain.energyUnit,
                                    profile.unitPriceInr
                                ),
                                accent = TrafficSlow,
                                modifier = Modifier.weight(1f)
                            )
                            CostStatTile(
                                label = "Tolls",
                                value = if (cost.hasTollRoad) formatInr(cost.tollCostInr) else "₹0",
                                subtext = if (cost.hasTollRoad) {
                                    String.format(Locale.US, "%.0f km toll road", cost.tollDistanceKm)
                                } else {
                                    "No tolls detected"
                                },
                                accent = PulseCyan,
                                modifier = Modifier.weight(1f)
                            )
                            CostStatTile(
                                label = "Total Est.",
                                value = formatInr(cost.totalCostInr),
                                subtext = "${profile.efficiencyKmPerUnit} ${profile.powertrain.efficiencyUnit}",
                                accent = PulseEmerald,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (showCostEditor) {
                            HorizontalDivider(color = CockpitSurfaceOutline.copy(alpha = 0.5f))
                            VehicleCostEditorPanel(
                                profile = profile,
                                onApply = { updated ->
                                    onUpdateProfile(updated)
                                    showCostEditor = false
                                }
                            )
                        }
                    }
                }
            }

            // 2. 2-Hour Driver Fatigue Break Guard Card
            item {
                Surface(
                    color = CockpitSurfaceElevated,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (fatigueState.isBreakDue) TrafficSlow else CockpitSurfaceOutline,
                            RoundedCornerShape(16.dp)
                        )
                        .testTag("long_trip_fatigue_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    (if (fatigueState.isBreakDue) TrafficSlow else PulseEmerald).copy(alpha = 0.18f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Coffee,
                                contentDescription = "Fatigue break guard",
                                tint = if (fatigueState.isBreakDue) TrafficSlow else PulseEmerald,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (fatigueState.isBreakDue) {
                                    "Fatigue Break Recommended"
                                } else {
                                    "Driver Fatigue Guard Armed"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Alerts every ${profile.fatigueIntervalMinutes / 60}h • " +
                                    "Driven ${fatigueState.drivingElapsedMinutes}m (${fatigueState.minutesUntilBreak}m until break)",
                                style = TabularLabelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onResetFatigueTimer,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text("Reset", style = MaterialTheme.typography.labelSmall, color = PulseCyan)
                        }
                    }
                }
            }

            // 3. Corridor Fuel & EV Charger Filter Header
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "STOPS ALONG CORRIDOR (OSM)",
                            style = TabularLabelStyle,
                            color = PulseCyan,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = onRetryStops,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh corridor stops",
                                tint = PulseCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple(StopFilterTab.ALL, "All (${stops.size})", PulseCyan),
                            Triple(StopFilterTab.FUEL, "Fuel ($fuelCount)", TrafficSlow),
                            Triple(StopFilterTab.EV, "EV ($evCount)", PulseEmerald)
                        ).forEach { (tab, label, tint) ->
                            val active = selectedFilter == tab
                            Surface(
                                color = if (active) tint.copy(alpha = 0.22f) else CockpitSurfaceElevated,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .border(
                                        1.dp,
                                        if (active) tint else CockpitSurfaceOutline,
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable { selectedFilter = tab }
                                    .testTag("corridor_filter_${tab.name.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = TabularLabelStyle,
                                        color = if (active) tint else Color.White,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Stops List / Loading / Error / Empty
            when {
                isLoadingStops -> {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = PulseCyan,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Scanning highway Fuel & EV stations via OpenStreetMap...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                stopsError != null && filteredStops.isEmpty() -> {
                    item {
                        Surface(
                            color = TrafficHeavy.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, TrafficHeavy.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stopsError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = onRetryStops,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PulseCyan,
                                        contentColor = CockpitVoid
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Retry", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                filteredStops.isEmpty() -> {
                    item {
                        Surface(
                            color = CockpitSurfaceElevated,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No ${selectedFilter.label.lowercase()} mapped along this corridor on OpenStreetMap right now.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                else -> {
                    items(filteredStops, key = { it.id }) { stop ->
                        CorridorStopRow(
                            stop = stop,
                            onFocusOnMap = { onFocusStopOnMap(stop) },
                            onNavigateToStop = { onNavigateToStop(stop) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CostStatTile(
    label: String,
    value: String,
    subtext: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CockpitVoid.copy(alpha = 0.72f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = TabularHeadlineStyle,
                color = accent,
                maxLines = 1
            )
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VehicleCostEditorPanel(
    profile: VehicleCostProfile,
    onApply: (VehicleCostProfile) -> Unit
) {
    var powertrain by remember(profile) { mutableStateOf(profile.powertrain) }
    var effText by remember(profile) { mutableStateOf(String.format(Locale.US, "%.1f", profile.efficiencyKmPerUnit)) }
    var priceText by remember(profile) { mutableStateOf(String.format(Locale.US, "%.1f", profile.unitPriceInr)) }
    var tollText by remember(profile) { mutableStateOf(String.format(Locale.US, "%.2f", profile.tollRateInrPerKm)) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VehiclePowertrain.entries.forEach { pt ->
                val selected = powertrain == pt
                Surface(
                    color = if (selected) PulseCyan.copy(alpha = 0.22f) else CockpitVoid,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .border(
                            1.dp,
                            if (selected) PulseCyan else CockpitSurfaceOutline,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            powertrain = pt
                            effText = String.format(Locale.US, "%.1f", pt.defaultEfficiency)
                            priceText = String.format(Locale.US, "%.1f", pt.defaultUnitPriceInr)
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = pt.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) PulseCyan else Color.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = PulseCyan,
            unfocusedBorderColor = CockpitSurfaceOutline,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedLabelColor = PulseCyan,
            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = effText,
                onValueChange = { effText = it },
                label = { Text(powertrain.efficiencyUnit, maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = fieldColors,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                label = { Text("₹/${powertrain.energyUnit}", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = fieldColors,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = tollText,
                onValueChange = { tollText = it },
                label = { Text("Toll ₹/km", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = fieldColors,
                modifier = Modifier.weight(1f)
            )
        }

        Button(
            onClick = {
                val eff = effText.toDoubleOrNull()?.coerceIn(1.0, 120.0) ?: powertrain.defaultEfficiency
                val price = priceText.toDoubleOrNull()?.coerceIn(0.0, 500.0) ?: powertrain.defaultUnitPriceInr
                val toll = tollText.toDoubleOrNull()?.coerceIn(0.0, 50.0) ?: profile.tollRateInrPerKm
                onApply(
                    profile.copy(
                        powertrain = powertrain,
                        efficiencyKmPerUnit = eff,
                        unitPriceInr = price,
                        tollRateInrPerKm = toll
                    )
                )
            },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PulseCyan,
                contentColor = CockpitVoid
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("save_vehicle_cost_profile_button")
        ) {
            Text("Save Vehicle Rates", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CorridorStopRow(
    stop: HighwayCorridorStop,
    onFocusOnMap: () -> Unit,
    onNavigateToStop: () -> Unit
) {
    Surface(
        color = CockpitSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, stop.category.color.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .clickable(onClick = onFocusOnMap)
            .testTag("corridor_stop_${stop.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(stop.category.color.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (stop.category == HighwayStopCategory.EV_CHARGER) {
                        Icons.Rounded.EvStation
                    } else {
                        Icons.Rounded.LocalGasStation
                    },
                    contentDescription = stop.category.label,
                    tint = stop.category.color,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stop.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append("At ${RouteMath.formatDistance(stop.distanceAlongRouteMeters)}")
                        if (stop.detourMeters > 120) {
                            append(" • ${RouteMath.formatDistance(stop.detourMeters)} off route")
                        }
                        if (stop.detailTag.isNotBlank()) {
                            append(" • ${stop.detailTag}")
                        }
                    },
                    style = TabularLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onFocusOnMap,
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = "Locate on map",
                    tint = PulseCyan,
                    modifier = Modifier.size(18.dp)
                )
            }

            Button(
                onClick = onNavigateToStop,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = stop.category.color,
                    contentColor = CockpitVoid
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.height(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Directions,
                    contentDescription = "Route to stop",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Go", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * High-contrast 2-hour Fatigue Break Alert Banner shown during active navigation.
 */
@Composable
fun FatigueBreakBanner(
    fatigueState: FatigueBreakState,
    onFindRestStop: () -> Unit,
    onResetTimer: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = fatigueState.isBreakDue && !fatigueState.isDismissedForCurrentInterval,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = TrafficSlow.copy(alpha = 0.95f),
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("fatigue_break_banner")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Coffee,
                    contentDescription = "Rest break due",
                    tint = CockpitVoid,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${fatigueState.drivingElapsedMinutes / 60}h+ Continuous Drive — Take a Break",
                        style = MaterialTheme.typography.titleSmall,
                        color = CockpitVoid,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Pull over for a 15-minute rest or refuel stop.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CockpitVoid.copy(alpha = 0.85f)
                    )
                }
                Button(
                    onClick = onFindRestStop,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CockpitVoid,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Text("Stops", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                IconButton(
                    onClick = onResetTimer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Reset fatigue timer",
                        tint = CockpitVoid
                    )
                }
            }
        }
    }
}

/**
 * Arrival Trip Summary Bottom Sheet displayed upon completing a turn-by-turn drive.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripCompletedSummarySheet(
    summary: CompletedTripSummary,
    onDone: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDone,
        sheetState = sheetState,
        containerColor = CockpitSurface,
        contentColor = Color.White,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(PulseEmerald.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = "Arrived",
                        tint = PulseEmerald,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "You Have Arrived",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = summary.destinationName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PulseCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CostStatTile(
                    label = "Distance",
                    value = RouteMath.formatDistance(summary.distanceMeters),
                    subtext = "Total driven",
                    accent = PulseCyan,
                    modifier = Modifier.weight(1f)
                )
                CostStatTile(
                    label = "Drive Time",
                    value = RouteMath.formatDuration(summary.durationSeconds),
                    subtext = RouteMath.formatDelayBadge(summary.trafficDelaySeconds),
                    accent = PulseEmerald,
                    modifier = Modifier.weight(1f)
                )
                CostStatTile(
                    label = "Est. Cost",
                    value = formatInr(summary.estimatedTotalCostInr),
                    subtext = "${summary.camerasPassedCount} cams passed",
                    accent = TrafficSlow,
                    modifier = Modifier.weight(1f)
                )
            }

            Button(
                onClick = onDone,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PulseEmerald,
                    contentColor = CockpitVoid
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("trip_summary_done_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Finish Drive", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun formatInr(amount: Int): String {
    val formatter = NumberFormat.getIntegerInstance(Locale("en", "IN"))
    return "₹${formatter.format(amount.coerceAtLeast(0))}"
}
