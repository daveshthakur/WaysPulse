package com.example.ui.cockpit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DepartureSlotEstimate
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
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartDeparturePlannerSheet(
    destinationName: String,
    selectedOffsetMinutes: Int,
    slotEstimates: Map<Int, DepartureSlotEstimate>,
    isLoadingSlot: Boolean,
    errorMessage: String?,
    onOffsetChanged: (Int) -> Unit,
    onApplyDepartureWindow: (DepartureSlotEstimate) -> Unit,
    onResetToNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeEstimate = slotEstimates[selectedOffsetMinutes]
    val sortedSlots = slotEstimates.values.sortedBy { it.offsetMinutes }
    val bestSlot = sortedSlots.minByOrNull { it.travelTimeSeconds }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CockpitSurface,
        contentColor = Color.White,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .testTag("smart_departure_planner_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PulseCyan.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = PulseCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.departure_planner_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "TomTom live & predicted traffic to $destinationName",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_departure_planner_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close departure planner",
                        tint = Color.White
                    )
                }
            }

            // Best Departure Window Callout (strictly computed from returned TomTom departAt slots)
            if (bestSlot != null && sortedSlots.size >= 2) {
                val savingsMin = ((-bestSlot.deltaVsNowSeconds) / 60).coerceAtLeast(0)
                val bestCopy = if (bestSlot.offsetMinutes == 0 || savingsMin == 0) {
                    "Leaving Now is the fastest window (${RouteMath.formatDuration(bestSlot.travelTimeSeconds)})."
                } else {
                    "Leave at ${bestSlot.departureClockLabel} (+${formatOffsetChip(bestSlot.offsetMinutes)}) to save $savingsMin min."
                }
                Surface(
                    color = PulseEmerald.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, PulseEmerald.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .clickable { onOffsetChanged(bestSlot.offsetMinutes) }
                        .testTag("departure_best_window_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = PulseEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = bestCopy,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Forecast Bar Chart across sampled departAt slots
            if (sortedSlots.isNotEmpty()) {
                DepartureForecastBarChart(
                    slots = sortedSlots,
                    selectedOffsetMinutes = selectedOffsetMinutes,
                    bestOffsetMinutes = bestSlot?.offsetMinutes,
                    onSelectSlot = onOffsetChanged
                )
            }

            // Selected Slot Live Telemetry Readout Card
            Surface(
                color = CockpitSurfaceElevated,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(18.dp))
                    .testTag("departure_active_readout")
            ) {
                if (activeEstimate == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isLoadingSlot) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = PulseCyan,
                                strokeWidth = 2.5.dp
                            )
                            Text(
                                text = "Querying TomTom departAt (+${formatOffsetChip(selectedOffsetMinutes)})…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PulseCyan
                            )
                        } else {
                            Text(
                                text = errorMessage ?: "Move the slider to query TomTom departure ETA.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TrafficSlow
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = if (activeEstimate.offsetMinutes == 0) {
                                        "Leave Now"
                                    } else {
                                        "Leave ${activeEstimate.departureClockLabel} (+${formatOffsetChip(activeEstimate.offsetMinutes)})"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PulseCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = RouteMath.formatDuration(activeEstimate.travelTimeSeconds),
                                        style = TabularHeadlineStyle,
                                        color = Color.White
                                    )
                                    TrafficLevelBadge(level = activeEstimate.trafficLevel)
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Arrive ${activeEstimate.arrivalClockLabel}",
                                    style = TabularLabelStyle,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val deltaColor = when {
                                    activeEstimate.deltaVsNowSeconds < -60 -> PulseEmerald
                                    activeEstimate.deltaVsNowSeconds > 60 -> TrafficHeavy
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Text(
                                    text = RouteMath.formatSignedDeltaMinutes(activeEstimate.deltaVsNowSeconds),
                                    style = TabularLabelStyle,
                                    color = deltaColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = RouteMath.formatDelayBadge(activeEstimate.trafficDelaySeconds),
                                style = MaterialTheme.typography.bodySmall,
                                color = activeEstimate.trafficLevel.color,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (isLoadingSlot) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(12.dp),
                                        color = PulseCyan,
                                        strokeWidth = 2.dp
                                    )
                                    Text(
                                        text = "Syncing forecasts…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Slider (0 to 240 min in 15-min increments)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Departure offset",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (selectedOffsetMinutes == 0) "Now" else "+${formatOffsetChip(selectedOffsetMinutes)}",
                        style = TabularLabelStyle,
                        color = PulseCyan,
                        fontWeight = FontWeight.Bold
                    )
                }

                Slider(
                    value = selectedOffsetMinutes.toFloat(),
                    onValueChange = { raw ->
                        val snapped = ((raw / 15f).roundToInt() * 15).coerceIn(0, 240)
                        onOffsetChanged(snapped)
                    },
                    valueRange = 0f..240f,
                    steps = 15, // 16 intervals -> 0, 15, 30, ..., 240
                    colors = SliderDefaults.colors(
                        thumbColor = PulseCyan,
                        activeTrackColor = PulseCyan,
                        inactiveTrackColor = CockpitSurfaceOutline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("departure_planner_slider")
                )

                // Quick-jump preset chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0, 30, 60, 120, 180).forEach { offset ->
                        val isSelected = selectedOffsetMinutes == offset
                        Surface(
                            color = if (isSelected) PulseCyan.copy(alpha = 0.2f) else CockpitVoid.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .border(
                                    1.dp,
                                    if (isSelected) PulseCyan else CockpitSurfaceOutline,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onOffsetChanged(offset) }
                                .testTag("departure_quick_chip_$offset")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (offset == 0) "Now" else "+${formatOffsetChip(offset)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) PulseCyan else Color.White,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onResetToNow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("departure_reset_now_button")
                ) {
                    Text(
                        text = "Leave Now",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }

                Button(
                    onClick = { activeEstimate?.let(onApplyDepartureWindow) },
                    enabled = activeEstimate != null,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PulseCyan,
                        contentColor = CockpitVoid
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("departure_apply_button")
                ) {
                    Text(
                        text = "Apply Window",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun DepartureForecastBarChart(
    slots: List<DepartureSlotEstimate>,
    selectedOffsetMinutes: Int,
    bestOffsetMinutes: Int?,
    onSelectSlot: (Int) -> Unit
) {
    val chartSlots = slots.take(8)
    val maxSec = (chartSlots.maxOfOrNull { it.travelTimeSeconds } ?: 1).coerceAtLeast(1)
    val minSec = (chartSlots.minOfOrNull { it.travelTimeSeconds } ?: 0).coerceAtLeast(0)
    val span = (maxSec - minSec).coerceAtLeast(60)

    Surface(
        color = CockpitVoid.copy(alpha = 0.75f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Predicted Travel Time by Departure Window",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                chartSlots.forEach { slot ->
                    val isSelected = slot.offsetMinutes == selectedOffsetMinutes
                    val isBest = slot.offsetMinutes == bestOffsetMinutes
                    val normalized = 0.34f + 0.66f * ((slot.travelTimeSeconds - minSec).toFloat() / span.toFloat())
                    val barHeightDp = (normalized * 62f).dp
                    val mins = (slot.travelTimeSeconds + 30) / 60

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectSlot(slot.offsetMinutes) }
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            text = "${mins}m",
                            style = TabularLabelStyle,
                            color = if (isSelected) PulseCyan else if (isBest) PulseEmerald else Color.White,
                            fontWeight = if (isSelected || isBest) FontWeight.Bold else FontWeight.Medium
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(barHeightDp)
                                .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(
                                    if (isSelected) {
                                        PulseCyan
                                    } else {
                                        slot.trafficLevel.color.copy(alpha = if (isBest) 0.95f else 0.72f)
                                    }
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.dp,
                                    color = if (isSelected) Color.White else Color.Transparent,
                                    shape = RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp)
                                )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (slot.offsetMinutes == 0) "Now" else "+${formatOffsetChip(slot.offsetMinutes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private fun formatOffsetChip(offsetMinutes: Int): String {
    if (offsetMinutes <= 0) return "0m"
    val h = offsetMinutes / 60
    val m = offsetMinutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}
