package com.example.ui.cockpit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.RouteOption
import com.example.data.model.TrafficIncident
import com.example.service.RouteMath
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.CockpitSurfaceOutline
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TabularHeadlineStyle
import com.example.ui.theme.TabularLabelStyle
import com.example.ui.theme.TrafficSlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteWhyComparisonSheet(
    routes: List<RouteOption>,
    selectedIndex: Int,
    incidents: List<TrafficIncident>,
    onSelectRoute: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .testTag("route_why_comparison_sheet"),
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
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = PulseCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.why_comparison_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Live TomTom telemetry • ${routes.size} route${if (routes.size > 1) "s" else ""} analyzed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_why_comparison_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close route comparison",
                        tint = Color.White
                    )
                }
            }

            routes.forEachIndexed { idx, route ->
                val isSelected = idx == selectedIndex
                val incidentsOnRoute = if (idx == selectedIndex) {
                    incidents.count { it.distanceAlongRouteMeters != null }
                } else {
                    route.trafficSegments.count { it.delaySeconds >= 120 }
                }

                WhyRouteCard(
                    route = route,
                    isSelected = isSelected,
                    incidentOrJamCount = incidentsOnRoute,
                    onSelect = {
                        onSelectRoute(idx)
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun WhyRouteCard(
    route: RouteOption,
    isSelected: Boolean,
    incidentOrJamCount: Int,
    onSelect: () -> Unit
) {
    val isRecommended = route.whyHeadline == "RECOMMENDED"
    val borderColor = when {
        isSelected -> PulseEmerald.copy(alpha = 0.85f)
        isRecommended -> PulseCyan.copy(alpha = 0.65f)
        else -> CockpitSurfaceOutline
    }

    Surface(
        color = CockpitSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(if (isSelected) 2.dp else 1.dp, borderColor, RoundedCornerShape(18.dp))
            .testTag("why_route_card_${route.index}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar: Verdict badge + Label + Live ETA
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val badgeColor = if (isRecommended) PulseEmerald else PulseCyan
                        Surface(
                            color = badgeColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(7.dp),
                            modifier = Modifier.border(1.dp, badgeColor.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
                        ) {
                            Text(
                                text = route.whyHeadline.ifBlank { route.label.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (route.hasTollRoad) {
                            Surface(
                                color = TrafficSlow.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(7.dp)
                            ) {
                                Text(
                                    text = "TOLL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TrafficSlow,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = RouteMath.formatDuration(route.travelTimeSeconds),
                            style = TabularHeadlineStyle,
                            color = Color.White
                        )
                        TrafficLevelBadge(level = route.trafficLevel)
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = RouteMath.formatDistance(route.distanceMeters),
                        style = TabularLabelStyle,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ETA ${RouteMath.formatEtaClock(route.travelTimeSeconds)}",
                        style = TabularLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Verdict sentence
            if (route.whyVerdict.isNotBlank()) {
                Surface(
                    color = CockpitVoid.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = route.whyVerdict,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp)
                    )
                }
            }

            // 2x2 Metrics Grid: Delay vs Normal, Turns & Signals, Cameras, Incidents/Jams
            val delayVsNormalText = if (route.trafficDelaySeconds >= 60) {
                "+${route.trafficDelaySeconds / 60}m vs ${RouteMath.formatDuration(route.noTrafficTravelTimeSeconds)}"
            } else {
                "On time (${RouteMath.formatDuration(route.noTrafficTravelTimeSeconds)} normal)"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WhyMetricCell(
                    icon = Icons.Rounded.Timer,
                    label = "Delay vs Normal",
                    value = delayVsNormalText,
                    accent = route.trafficLevel.color,
                    modifier = Modifier.weight(1f)
                )
                WhyMetricCell(
                    icon = Icons.Rounded.Traffic,
                    label = "Turns & Signals",
                    value = "${route.signalTurnCount} turns • $incidentOrJamCount jam${if (incidentOrJamCount == 1) "" else "s"}",
                    accent = PulseCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WhyMetricCell(
                    icon = Icons.Rounded.DirectionsCar,
                    label = "Highway / City Mix",
                    value = "${route.highwayPercent}% Hwy • ${route.cityPercent}% City",
                    accent = PulseEmerald,
                    modifier = Modifier.weight(1f)
                )
                WhyMetricCell(
                    icon = Icons.Rounded.Speed,
                    label = "Speed Cameras",
                    value = "OSM radar in Stage 3",
                    accent = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            // Visual Highway vs City proportion bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(CockpitVoid)
                ) {
                    if (route.highwayPercent > 0) {
                        Box(
                            modifier = Modifier
                                .weight(route.highwayPercent.toFloat())
                                .height(7.dp)
                                .background(PulseCyan)
                        )
                    }
                    if (route.cityPercent > 0) {
                        Box(
                            modifier = Modifier
                                .weight(route.cityPercent.toFloat())
                                .height(7.dp)
                                .background(TrafficSlow.copy(alpha = 0.85f))
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Highway ${route.highwayPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseCyan
                    )
                    Text(
                        text = "City streets ${route.cityPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = TrafficSlow
                    )
                }
            }

            // Select Route CTA
            if (isSelected) {
                OutlinedButton(
                    onClick = onSelect,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("why_route_selected_${route.index}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = PulseEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Currently Selected Route",
                        style = MaterialTheme.typography.labelLarge,
                        color = PulseEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = onSelect,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PulseCyan,
                        contentColor = CockpitVoid
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("why_route_select_${route.index}")
                ) {
                    Text(
                        text = "Select ${route.label}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun WhyMetricCell(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CockpitVoid.copy(alpha = 0.65f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, CockpitSurfaceOutline.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = TabularLabelStyle,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
