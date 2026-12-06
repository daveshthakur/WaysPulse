package com.example.ui.cockpit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CarCrash
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ActiveCameraAlert
import com.example.data.model.CameraAlertStage
import com.example.data.model.CameraDataSource
import com.example.data.model.EnforcementMarker
import com.example.data.model.EnforcementType
import com.example.data.model.LatLngPoint
import com.example.service.RouteMath
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.CockpitSurfaceOutline
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TabularHeadlineStyle
import com.example.ui.theme.TabularLabelStyle
import com.example.ui.theme.TrafficBlocked
import com.example.ui.theme.TrafficHeavy
import com.example.ui.theme.TrafficSlow

/**
 * Pro Driving Speed Camera Alert Banner (1 km -> 500 m -> 200 m).
 * Displays progressive distance, camera type, OSM/community speed limit ring,
 * pulsing crimson overspeed warning, and a 1-tap Quiet Mode toggle.
 */
@Composable
fun CameraAlertHudBanner(
    alert: ActiveCameraAlert?,
    quietMode: Boolean,
    onToggleQuietMode: () -> Unit,
    onInspectCamera: (EnforcementMarker) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = alert != null,
        enter = slideInVertically(initialOffsetY = { -it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it / 2 }) + fadeOut(),
        modifier = modifier
    ) {
        val current = alert ?: return@AnimatedVisibility
        val isUrgent = current.isOverspeed || current.stage == CameraAlertStage.IMMINENT_200M
        val pulseTransition = rememberInfiniteTransition(label = "overspeed_pulse")
        val pulseAlpha by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = if (current.isOverspeed) 0.58f else 0.92f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (current.isOverspeed) 420 else 900),
                repeatMode = RepeatMode.Reverse
            ),
            label = "overspeed_alpha"
        )

        val borderColor = when {
            current.isOverspeed -> TrafficHeavy
            current.stage == CameraAlertStage.IMMINENT_200M -> TrafficSlow
            else -> current.marker.type.color
        }
        val bgColor = if (current.isOverspeed) {
            TrafficBlocked.copy(alpha = 0.94f)
        } else {
            CockpitSurface.copy(alpha = 0.96f)
        }

        Surface(
            color = bgColor,
            shape = RoundedCornerShape(20.dp),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (isUrgent) pulseAlpha else 1f)
                .border(2.dp, borderColor, RoundedCornerShape(20.dp))
                .clickable { onInspectCamera(current.marker) }
                .testTag("camera_alert_hud_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Speed Limit Road Sign Ring (or Radar Icon if speed limit isn't tagged in OSM)
                if (current.marker.speedLimitKmh != null) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(5.dp, TrafficHeavy, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${current.marker.speedLimitKmh}",
                            style = TabularHeadlineStyle,
                            color = Color(0xFF0A0D14),
                            fontWeight = FontWeight.Black
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(current.marker.type.color.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = enforcementIconFor(current.marker.type),
                            contentDescription = current.marker.type.displayName,
                            tint = current.marker.type.color,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = borderColor.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = current.stage.badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (current.isOverspeed) Color.White else borderColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = RouteMath.formatDistance(current.distanceMeters),
                            style = TabularHeadlineStyle,
                            color = Color.White
                        )
                    }

                    Text(
                        text = if (current.isOverspeed) {
                            "SLOW DOWN • +${current.overspeedDeltaKmh} km/h over limit"
                        } else {
                            current.marker.type.displayName
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = buildString {
                            if (current.marker.roadName.isNotBlank()) {
                                append(current.marker.roadName)
                                append(" • ")
                            }
                            append(current.marker.confidenceLabel)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 1-tap Quiet Mode toggle (48dp touch target)
                IconButton(
                    onClick = onToggleQuietMode,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(CockpitVoid.copy(alpha = 0.55f))
                        .testTag("camera_quiet_mode_toggle")
                ) {
                    Icon(
                        imageVector = if (quietMode) {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = if (quietMode) "Camera Quiet Mode On" else "Camera Sound Alerts On",
                        tint = if (quietMode) TrafficSlow else PulseCyan
                    )
                }
            }
        }
    }
}

/**
 * Tap-to-expand Dark Cockpit Detail Card for any OSM speed camera or community report marker.
 */
@Composable
fun CameraDetailCard(
    marker: EnforcementMarker?,
    referencePoint: LatLngPoint,
    currentUserId: String?,
    isVoting: Boolean,
    onVote: (EnforcementMarker, Boolean) -> Unit,
    onDeleteOwnReport: (EnforcementMarker) -> Unit,
    onFocusOnMap: (EnforcementMarker) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = marker != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        val item = marker ?: return@AnimatedVisibility
        val distMeters = RouteMath.haversineMeters(referencePoint, item.point).toInt()
        val effectiveUid = currentUserId ?: "guest"
        val hasVoted = effectiveUid in item.voterUids
        val isOwnReport = item.isCommunityReport && item.reporterUid == effectiveUid
        val ageMinutes = ((System.currentTimeMillis() - item.updatedAtEpochMillis) / 60_000L).coerceAtLeast(0L)
        val ageLabel = when {
            item.source == CameraDataSource.OSM_OVERPASS -> "Cached from OpenStreetMap"
            ageMinutes < 1L -> "Updated just now"
            ageMinutes < 60L -> "Updated ${ageMinutes}m ago"
            else -> "Updated ${ageMinutes / 60}h ago"
        }

        Surface(
            color = CockpitSurface.copy(alpha = 0.97f),
            shape = RoundedCornerShape(20.dp),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, item.type.color.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                .testTag("camera_detail_card")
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
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(item.type.color.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = enforcementIconFor(item.type),
                            contentDescription = item.type.displayName,
                            tint = item.type.color,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = item.type.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.speedLimitKmh != null) {
                                Surface(
                                    color = TrafficHeavy.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.border(1.dp, TrafficHeavy, RoundedCornerShape(999.dp))
                                ) {
                                    Text(
                                        text = "${item.speedLimitKmh} km/h",
                                        style = TabularLabelStyle,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = buildString {
                                if (item.roadName.isNotBlank()) {
                                    append(item.roadName)
                                    append(" • ")
                                }
                                append("${RouteMath.formatDistance(distMeters)} away")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("camera_detail_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close camera details",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Provenance & confidence row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = CockpitSurfaceElevated,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${item.source.label} • ${item.confidenceLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PulseCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = ageLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Actions row: Confirm / Dismiss for community reports + Focus
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.isCommunityReport) {
                        Button(
                            onClick = { onVote(item, true) },
                            enabled = !hasVoted && !isVoting,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PulseEmerald.copy(alpha = 0.2f),
                                contentColor = PulseEmerald,
                                disabledContainerColor = CockpitSurfaceElevated,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("camera_vote_confirm_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ThumbUp,
                                contentDescription = "Confirm still there",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (hasVoted) "Confirmed (${item.confirmCount})" else "Still there (${item.confirmCount})",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { onVote(item, false) },
                            enabled = !hasVoted && !isVoting,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("camera_vote_dismiss_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ThumbDown,
                                contentDescription = "Report gone",
                                tint = TrafficSlow,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Gone (${item.dismissCount})",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    } else {
                        Button(
                            onClick = { onFocusOnMap(item) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CockpitSurfaceElevated,
                                contentColor = PulseCyan
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("camera_focus_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = "Focus on camera",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Center on Map", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (isOwnReport) {
                        IconButton(
                            onClick = { onDeleteOwnReport(item) },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(TrafficHeavy.copy(alpha = 0.16f))
                                .testTag("camera_delete_own_report_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove my report",
                                tint = TrafficHeavy
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 1-tap Free Community Reporting Bottom Sheet for speed cameras & road hazards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickReportBottomSheet(
    isSignedIn: Boolean,
    usingLiveGps: Boolean,
    resolvedRoadLabel: String,
    isSubmitting: Boolean,
    onSubmitReport: (EnforcementType, Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedType by remember { mutableStateOf(EnforcementType.MOBILE_CAMERA) }
    var selectedSpeedLimit by remember { mutableStateOf<Int?>(null) }
    val speedOptions = remember { listOf<Int?>(null, 40, 50, 60, 70, 80, 100, 120) }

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
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Report Camera or Hazard",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (usingLiveGps) {
                            "Pinning at your live GPS • $resolvedRoadLabel"
                        } else {
                            "Pinning at map center • $resolvedRoadLabel"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = PulseCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("report_sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close report sheet",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!isSignedIn) {
                Surface(
                    color = CockpitSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, PulseCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                ) {
                    Text(
                        text = "Guest mode: Report saves locally on this device. Sign in with Google anytime to share live with nearby drivers.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Two-row high-contrast category selector (large thumb-reachable tiles)
            val types = EnforcementType.quickReportTypes
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                types.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { type ->
                            val isSelected = selectedType == type
                            Surface(
                                color = if (isSelected) type.color.copy(alpha = 0.22f) else CockpitSurfaceElevated,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) type.color else CockpitSurfaceOutline,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { selectedType = type }
                                    .testTag("report_type_${type.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = enforcementIconFor(type),
                                        contentDescription = type.displayName,
                                        tint = type.color,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = type.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Optional speed limit selector for camera/enforcement reports
            if (selectedType.isCamera) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Posted Speed Limit (Optional)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(speedOptions) { speed ->
                            val active = selectedSpeedLimit == speed
                            Surface(
                                color = if (active) PulseCyan.copy(alpha = 0.22f) else CockpitSurfaceElevated,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .border(
                                        width = if (active) 1.5.dp else 1.dp,
                                        color = if (active) PulseCyan else CockpitSurfaceOutline,
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                    .clickable { selectedSpeedLimit = speed }
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (speed == null) "Unspecified" else "$speed km/h",
                                        style = TabularLabelStyle,
                                        color = if (active) PulseCyan else Color.White,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { onSubmitReport(selectedType, if (selectedType.isCamera) selectedSpeedLimit else null) },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = selectedType.color,
                    contentColor = Color(0xFF070A10)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("submit_community_report_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = Color(0xFF070A10),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Submitting...", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                } else {
                    Icon(
                        imageVector = enforcementIconFor(selectedType),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Submit ${selectedType.displayName}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

fun enforcementIconFor(type: EnforcementType): ImageVector = when (type) {
    EnforcementType.FIXED_CAMERA -> Icons.Rounded.PhotoCamera
    EnforcementType.AVERAGE_SPEED -> Icons.Rounded.Speed
    EnforcementType.RED_LIGHT_CAMERA -> Icons.Rounded.Traffic
    EnforcementType.MOBILE_CAMERA -> Icons.Rounded.Radar
    EnforcementType.POLICE_CHECK -> Icons.Rounded.LocalPolice
    EnforcementType.HAZARD -> Icons.Rounded.Warning
    EnforcementType.ACCIDENT -> Icons.Rounded.CarCrash
    EnforcementType.ROAD_CLOSURE -> Icons.Rounded.Block
}
