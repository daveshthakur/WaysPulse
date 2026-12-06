package com.example.ui.cockpit

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.config.TrafficCategory
import com.example.data.model.LiveTrafficSegment
import com.example.service.RouteMath
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.CockpitSurfaceOutline
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.TabularLabelStyle
import com.example.ui.theme.TrafficHeavy

/**
 * Smooth Dark Cockpit bottom sheet listing road stretches in the visible map area
 * for a selected [TrafficCategory], sorted worst-first, capped at 15 with "Show more",
 * shimmering skeleton loaders while road names reverse-geocode, and tap-to-highlight.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrafficCategoryListSheet(
    category: TrafficCategory,
    segments: List<LiveTrafficSegment>,
    visibleLimit: Int,
    highlightedSegmentId: String?,
    secondsSinceUpdate: Long,
    isOnline: Boolean,
    errorMessage: String?,
    onSelectSegment: (LiveTrafficSegment) -> Unit,
    onShowMore: () -> Unit,
    onRetry: () -> Unit,
    onResetFilter: () -> Unit,
    onDismissSheetOnly: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val displayedSegments = segments.take(visibleLimit)
    val remainingCount = (segments.size - displayedSegments.size).coerceAtLeast(0)

    ModalBottomSheet(
        onDismissRequest = onDismissSheetOnly,
        sheetState = sheetState,
        containerColor = CockpitSurface,
        contentColor = Color.White,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("traffic_category_list_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Header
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
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(category.color.copy(alpha = 0.16f))
                            .border(1.dp, category.color.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = categoryIconFor(category),
                            contentDescription = category.label,
                            tint = category.color,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${category.label} Traffic",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = category.color.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = "${segments.size} in view",
                                    style = TabularLabelStyle,
                                    color = category.color,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        LiveFreshnessChip(
                            secondsSinceUpdate = secondsSinceUpdate,
                            isOnline = isOnline,
                            compact = true
                        )
                    }
                }

                IconButton(
                    onClick = onDismissSheetOnly,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_category_list_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close traffic category list",
                        tint = Color.White
                    )
                }
            }

            // Content body: Error / Empty / Worst-first Segment List
            when {
                errorMessage != null && segments.isEmpty() -> {
                    Surface(
                        color = CockpitVoid.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, TrafficHeavy.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = TrafficHeavy,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "Unable to load live traffic",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onRetry,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PulseCyan,
                                    contentColor = CockpitVoid
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("category_sheet_retry_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                segments.isEmpty() -> {
                    Surface(
                        color = CockpitVoid.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(16.dp))
                            .testTag("category_sheet_empty_state")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = categoryIconFor(category),
                                contentDescription = null,
                                tint = category.color,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "No ${category.emptyPhrase} traffic in this area right now",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Pan or zoom the map to inspect another area, or reset the category filter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = onResetFilter,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(46.dp)
                                    .testTag("category_sheet_clear_filter_button")
                            ) {
                                Text("Reset map view", color = PulseCyan, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 430.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 6.dp)
                    ) {
                        items(displayedSegments, key = { it.id }) { segment ->
                            TrafficSegmentRowCard(
                                segment = segment,
                                isHighlighted = segment.id == highlightedSegmentId,
                                secondsSinceUpdate = secondsSinceUpdate,
                                onClick = { onSelectSegment(segment) }
                            )
                        }

                        if (remainingCount > 0) {
                            item(key = "show_more_footer") {
                                OutlinedButton(
                                    onClick = onShowMore,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("category_sheet_show_more_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = PulseCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Show more ($remainingCount remaining)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PulseCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Bottom bar: Reset map filter
                    OutlinedButton(
                        onClick = onResetFilter,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("category_sheet_reset_map_button")
                    ) {
                        Text(
                            text = "Show All Categories on Map",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrafficSegmentRowCard(
    segment: LiveTrafficSegment,
    isHighlighted: Boolean,
    secondsSinceUpdate: Long,
    onClick: () -> Unit
) {
    val accent = segment.category.color
    val updatedLabel = if (secondsSinceUpdate < 2L) {
        "updated now"
    } else {
        "updated ${secondsSinceUpdate}s ago"
    }

    val delayLabel = when {
        segment.isRoadClosure -> "Road closed"
        segment.estimatedDelaySeconds >= 60 -> "+${(segment.estimatedDelaySeconds + 30) / 60} min delay"
        segment.estimatedDelaySeconds >= 15 -> "+${segment.estimatedDelaySeconds}s delay"
        else -> "No delay"
    }

    val speedComparison = if (segment.isRoadClosure) {
        "0 km/h vs ${segment.normalSpeedKmh} km/h normal"
    } else {
        "${segment.currentSpeedKmh} km/h vs ${segment.normalSpeedKmh} km/h normal"
    }

    Surface(
        color = if (isHighlighted) accent.copy(alpha = 0.14f) else CockpitSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isHighlighted) 1.75.dp else 1.dp,
                color = if (isHighlighted) accent else CockpitSurfaceOutline,
                shape = RoundedCornerShape(16.dp)
            )
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("traffic_segment_item_${segment.id}")
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (segment.isResolvingName) {
                        NameSkeletonLoader()
                    } else {
                        Text(
                            text = segment.displayRoadName,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val localityText = segment.displayLocality.ifBlank {
                            segment.incidentDescription.orEmpty()
                        }
                        if (localityText.isNotBlank()) {
                            Text(
                                text = localityText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                // Focus indicator + delay badge
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        color = accent.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    ) {
                        Text(
                            text = delayLabel,
                            style = TabularLabelStyle,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GpsFixed,
                            contentDescription = "Zoom to road stretch",
                            tint = PulseCyan,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Locate",
                            style = MaterialTheme.typography.labelSmall,
                            color = PulseCyan
                        )
                    }
                }
            }

            // Metrics row: Current vs Normal Speed + Stretch Length + Updated Xs ago
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = speedComparison,
                        style = TabularLabelStyle,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = RouteMath.formatDistance(segment.lengthMeters),
                        style = TabularLabelStyle,
                        color = PulseCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                    Text(
                        text = updatedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun NameSkeletonLoader() {
    val transition = rememberInfiniteTransition(label = "skeleton_shimmer")
    val shimmerAlpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "skeleton_alpha"
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(16.dp)
                .alpha(shimmerAlpha)
                .clip(RoundedCornerShape(6.dp))
                .background(CockpitSurfaceOutline)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.48f)
                .height(12.dp)
                .alpha(shimmerAlpha * 0.8f)
                .clip(RoundedCornerShape(6.dp))
                .background(CockpitSurfaceOutline)
        )
    }
}
