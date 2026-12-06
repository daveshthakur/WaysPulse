package com.example.ui.cockpit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CarCrash
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.IncidentCategory
import com.example.data.model.RouteOption
import com.example.data.model.TrafficAheadHorizon
import com.example.data.model.TrafficIncident
import com.example.data.model.TrafficLevel
import com.example.service.RouteMath
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.CockpitSurfaceOutline
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.TabularLabelStyle
import com.example.ui.theme.TrafficBlocked
import com.example.ui.theme.TrafficFreeFlow
import kotlin.math.max
import kotlin.math.min

@Composable
fun TrafficAheadStrip(
    route: RouteOption,
    traveledMeters: Int,
    horizon: TrafficAheadHorizon,
    incidents: List<TrafficIncident>,
    onSelectHorizon: (TrafficAheadHorizon) -> Unit,
    onIncidentClick: (TrafficIncident) -> Unit,
    modifier: Modifier = Modifier
) {
    val remainingMeters = (route.distanceMeters - traveledMeters).coerceAtLeast(1)
    val windowMeters = min(horizon.meters, max(remainingMeters, 1000))
    val windowEnd = traveledMeters + windowMeters

    // Filter real TomTom traffic sections overlapping [traveledMeters, windowEnd]
    val segmentsInWindow = route.trafficSegments.filter { seg ->
        seg.endDistanceMeters > traveledMeters && seg.startDistanceMeters < windowEnd
    }

    // Filter real TomTom incidents snapped onto this route ahead within the horizon
    val incidentsAhead = incidents.filter { inc ->
        val d = inc.distanceAlongRouteMeters ?: return@filter false
        d in traveledMeters..windowEnd
    }.sortedBy { it.distanceAlongRouteMeters ?: Int.MAX_VALUE }

    val worstSegment = segmentsInWindow.maxByOrNull { it.trafficLevel.ordinal }
    val worstIncident = incidentsAhead.maxByOrNull { it.trafficLevel.ordinal }
    val dominantLevel = listOfNotNull(
        worstSegment?.trafficLevel,
        worstIncident?.trafficLevel
    ).maxByOrNull { it.ordinal } ?: if (route.trafficSegments.isEmpty()) route.trafficLevel else TrafficLevel.FREE_FLOW

    val headlineSummary = when {
        worstIncident != null -> {
            val distAhead = ((worstIncident.distanceAlongRouteMeters ?: traveledMeters) - traveledMeters).coerceAtLeast(0)
            val delayPart = if (worstIncident.delaySeconds >= 60) " • +${worstIncident.delaySeconds / 60}m" else ""
            "${worstIncident.category.label} in ${RouteMath.formatDistance(distAhead)}$delayPart"
        }
        worstSegment != null && worstSegment.trafficLevel != TrafficLevel.FREE_FLOW -> {
            val distAhead = (worstSegment.startDistanceMeters - traveledMeters).coerceAtLeast(0)
            val delayPart = if (worstSegment.delaySeconds >= 60) " • +${worstSegment.delaySeconds / 60}m" else ""
            val where = if (distAhead < 150) "ahead now" else "in ${RouteMath.formatDistance(distAhead)}"
            "${worstSegment.trafficLevel.label} traffic $where$delayPart"
        }
        else -> "Next ${RouteMath.formatDistance(windowMeters)} • ${dominantLevel.label}"
    }

    val pulseTransition = rememberInfiniteTransition(label = "strip_blocked_pulse")
    val blockedPulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "strip_blocked_alpha"
    )

    Surface(
        color = CockpitSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(16.dp))
            .testTag("traffic_ahead_strip")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row: title + dominant status + 10/20/30 km horizon switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.traffic_ahead_title),
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseCyan,
                        fontWeight = FontWeight.Bold
                    )
                    TrafficLevelBadge(level = dominantLevel)
                }

                // 10 / 20 / 30 km Horizon Pills
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TrafficAheadHorizon.entries.forEach { option ->
                        val selected = option == horizon
                        Surface(
                            color = if (selected) PulseCyan.copy(alpha = 0.22f) else CockpitVoid.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (selected) PulseCyan.copy(alpha = 0.7f) else CockpitSurfaceOutline,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectHorizon(option) }
                                .testTag("traffic_horizon_${option.km}km")
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) PulseCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // Text summary paired with traffic color
            Text(
                text = headlineSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Horizontal Segmented Traffic Flow Ribbon
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .testTag("traffic_ahead_bar_canvas")
            ) {
                val barHeight = size.height
                val radius = CornerRadius(barHeight / 2f, barHeight / 2f)

                // Base ribbon: Free flow neon green (or route level if no granular segments returned)
                val baseColor = if (route.trafficSegments.isEmpty()) route.trafficLevel.color else TrafficFreeFlow
                drawRoundRect(
                    color = baseColor.copy(alpha = 0.85f),
                    topLeft = Offset.Zero,
                    size = Size(size.width, barHeight),
                    cornerRadius = radius
                )

                // Draw each real TomTom congested traffic section proportionally across the horizon
                segmentsInWindow.forEach { seg ->
                    val clampedStart = max(seg.startDistanceMeters, traveledMeters) - traveledMeters
                    val clampedEnd = min(seg.endDistanceMeters, windowEnd) - traveledMeters
                    val startFrac = (clampedStart.toFloat() / windowMeters.toFloat()).coerceIn(0f, 1f)
                    val endFrac = (clampedEnd.toFloat() / windowMeters.toFloat()).coerceIn(startFrac, 1f)
                    val x = startFrac * size.width
                    val w = ((endFrac - startFrac) * size.width).coerceAtLeast(8f)
                    val segAlpha = if (seg.trafficLevel == TrafficLevel.BLOCKED) blockedPulseAlpha else 0.96f
                    drawRoundRect(
                        color = seg.trafficLevel.color.copy(alpha = segAlpha),
                        topLeft = Offset(x, 0f),
                        size = Size(w.coerceAtMost(size.width - x), barHeight),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }

                // Draw live incident pips along the ribbon
                incidentsAhead.forEach { inc ->
                    val d = (inc.distanceAlongRouteMeters ?: traveledMeters) - traveledMeters
                    val frac = (d.toFloat() / windowMeters.toFloat()).coerceIn(0.03f, 0.97f)
                    val cx = frac * size.width
                    drawCircle(
                        color = CockpitVoid,
                        radius = barHeight * 0.45f,
                        center = Offset(cx, barHeight / 2f)
                    )
                    drawCircle(
                        color = inc.severityColor,
                        radius = barHeight * 0.30f,
                        center = Offset(cx, barHeight / 2f)
                    )
                }
            }

            // Distance scale ticks
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("0 km", style = TabularLabelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    RouteMath.formatDistance(windowMeters / 2),
                    style = TabularLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    RouteMath.formatDistance(windowMeters),
                    style = TabularLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Tappable incident chips ahead (only rendered when live incidents exist on route)
            if (incidentsAhead.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(incidentsAhead, key = { it.id }) { inc ->
                        val distAhead = ((inc.distanceAlongRouteMeters ?: traveledMeters) - traveledMeters)
                            .coerceAtLeast(0)
                        Surface(
                            color = inc.severityColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .border(1.dp, inc.severityColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .clickable { onIncidentClick(inc) }
                                .testTag("traffic_ahead_incident_chip_${inc.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = incidentCategoryIcon(inc.category),
                                    contentDescription = inc.category.label,
                                    tint = inc.severityColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${inc.category.shortBadge} • ${RouteMath.formatDistance(distAhead)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun IncidentDetailCard(
    incident: TrafficIncident?,
    onFocusOnMap: (TrafficIncident) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = incident != null,
        enter = fadeIn(tween(180)) + expandVertically(),
        exit = fadeOut(tween(150)) + shrinkVertically(),
        modifier = modifier
    ) {
        val inc = incident ?: return@AnimatedVisibility
        Surface(
            color = CockpitSurface.copy(alpha = 0.97f),
            shape = RoundedCornerShape(20.dp),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, inc.severityColor.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                .testTag("incident_detail_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(inc.severityColor.copy(alpha = 0.18f))
                            .border(1.dp, inc.severityColor.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = incidentCategoryIcon(inc.category),
                            contentDescription = inc.category.label,
                            tint = inc.severityColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = inc.category.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            TrafficLevelBadge(level = inc.trafficLevel)
                        }
                        Text(
                            text = inc.corridorLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("dismiss_incident_card_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close incident details",
                            tint = Color.White
                        )
                    }
                }

                // Event description from TomTom v5
                Text(
                    text = inc.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )

                // Telemetry row: Delay, Queue Length, Road Numbers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val delayText = if (inc.delaySeconds >= 60) {
                        "+${inc.delaySeconds / 60} min delay"
                    } else {
                        "Minor delay"
                    }
                    IncidentStatPill(label = delayText, accent = inc.severityColor)
                    if (inc.lengthMeters > 0) {
                        IncidentStatPill(
                            label = "${RouteMath.formatDistance(inc.lengthMeters)} span",
                            accent = PulseCyan
                        )
                    }
                    if (inc.roadNumbers.isNotEmpty()) {
                        IncidentStatPill(
                            label = inc.roadNumbers.take(2).joinToString(" • "),
                            accent = Color.White
                        )
                    }
                }

                // Focus button
                Button(
                    onClick = { onFocusOnMap(inc) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CockpitSurfaceElevated,
                        contentColor = PulseCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("focus_incident_on_map_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GpsFixed,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.incident_focus_map),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun IncidentStatPill(label: String, accent: Color) {
    Surface(
        color = CockpitSurfaceElevated,
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier.border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(9.dp))
    ) {
        Text(
            text = label,
            style = TabularLabelStyle,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

fun incidentCategoryIcon(category: IncidentCategory): ImageVector = when (category) {
    IncidentCategory.ACCIDENT -> Icons.Rounded.CarCrash
    IncidentCategory.ROAD_CLOSED, IncidentCategory.LANE_CLOSED -> Icons.Rounded.Block
    IncidentCategory.ROAD_WORKS -> Icons.Rounded.Construction
    IncidentCategory.RAIN, IncidentCategory.FLOODING -> Icons.Rounded.WaterDrop
    IncidentCategory.JAM -> Icons.Rounded.Traffic
    else -> Icons.Rounded.Warning
}
