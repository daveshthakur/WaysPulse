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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DriverLocation
import com.example.data.model.RouteOption
import com.example.data.model.TrafficLevel
import com.example.service.NavigationProgress
import com.example.service.RouteMath
import com.example.service.VoiceAlertKind
import com.example.service.VoiceAnnouncement
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.CockpitSurfaceOutline
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TabularDisplayStyle
import com.example.ui.theme.TabularHeadlineStyle
import com.example.ui.theme.TabularLabelStyle
import com.example.ui.theme.TrafficHeavy
import com.example.ui.theme.TrafficSlow

@Composable
fun TurnByTurnTopBanner(
    progress: NavigationProgress?,
    isRerouting: Boolean,
    secondsSinceUpdate: Long,
    isOnline: Boolean,
    voiceEnabled: Boolean = true,
    onRepeatVoicePrompt: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val nextInstruction = progress?.nextInstruction
    val maneuverCode = nextInstruction?.maneuver.orEmpty()
    val distanceText = RouteMath.formatDistance(progress?.distanceToNextTurnMeters ?: 0)
    val streetTitle = nextInstruction?.street?.ifBlank { nextInstruction.message }
        ?: nextInstruction?.message
        ?: "Follow active route"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            color = CockpitSurface.copy(alpha = 0.96f),
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, PulseEmerald.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .clickable(enabled = voiceEnabled && !isRerouting, onClick = onRepeatVoicePrompt)
                .testTag("hud_next_turn_card")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(PulseEmerald.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isRerouting) Icons.Rounded.Sync else maneuverIconFor(maneuverCode),
                        contentDescription = maneuverCode,
                        tint = if (isRerouting) TrafficSlow else PulseEmerald,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isRerouting) stringResource(R.string.rerouting_status) else distanceText,
                            style = TabularHeadlineStyle,
                            color = if (isRerouting) TrafficSlow else Color.White
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (voiceEnabled && !isRerouting) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Tap turn banner to repeat voice guidance",
                                    tint = PulseCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            LiveFreshnessChip(
                                secondsSinceUpdate = secondsSinceUpdate,
                                isOnline = isOnline,
                                compact = true
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = streetTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!nextInstruction?.message.isNullOrBlank() && nextInstruction?.street?.isNotBlank() == true) {
                        Text(
                            text = nextInstruction.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Lane guidance strip derived from upcoming maneuver
        if (!isRerouting && maneuverCode.isNotBlank()) {
            LaneGuidanceBar(maneuverCode = maneuverCode)
        }
    }
}

@Composable
fun VoiceAnnouncementPill(
    announcement: VoiceAnnouncement?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = announcement != null,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = modifier
    ) {
        val current = announcement ?: return@AnimatedVisibility
        val accent = when {
            current.kind == VoiceAlertKind.CAMERA && current.isUrgent -> TrafficHeavy
            current.kind == VoiceAlertKind.CAMERA -> TrafficSlow
            else -> PulseCyan
        }
        val kindTag = when (current.kind) {
            VoiceAlertKind.CAMERA -> if (current.isUrgent) "CAMERA WARNING" else "CAMERA VOICE"
            VoiceAlertKind.TURN -> "VOICE GUIDANCE"
            VoiceAlertKind.SYSTEM -> "VOICE ALERT"
        }
        Surface(
            color = CockpitVoid.copy(alpha = 0.94f),
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.2.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                .testTag("hud_voice_announcement_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = kindTag,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = kindTag,
                        style = TabularLabelStyle,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = current.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LaneGuidanceBar(maneuverCode: String) {
    val activeLane = when {
        maneuverCode.contains("LEFT", ignoreCase = true) -> 0
        maneuverCode.contains("RIGHT", ignoreCase = true) -> 2
        else -> 1
    }
    Surface(
        color = CockpitVoid.copy(alpha = 0.88f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(14.dp))
            .testTag("hud_lane_guidance")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LANES",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            listOf(
                Icons.Rounded.TurnSlightLeft to 0,
                Icons.Rounded.ArrowUpward to 1,
                Icons.Rounded.TurnSlightRight to 2
            ).forEach { (icon, idx) ->
                val active = idx == activeLane
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) PulseCyan else Color.White.copy(alpha = 0.28f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun SpeedTelemetryPanel(
    driverLocation: DriverLocation?,
    activeSpeedLimitKmh: Int? = null,
    isOverspeed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val speedText = if (driverLocation != null) "${driverLocation.speedKmh}" else "--"
    val headingText = if (driverLocation != null) {
        RouteMath.compassLabel(driverLocation.bearingDegrees)
    } else {
        "GPS"
    }

    val panelBg = if (isOverspeed) TrafficHeavy.copy(alpha = 0.92f) else CockpitSurface.copy(alpha = 0.94f)
    val borderColor = if (isOverspeed) Color.White else CockpitSurfaceOutline

    Surface(
        color = panelBg,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 8.dp,
        modifier = modifier
            .border(1.5.dp, borderColor, RoundedCornerShape(18.dp))
            .testTag("hud_speed_panel")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (activeSpeedLimitKmh != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(3.dp, TrafficHeavy, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$activeSpeedLimitKmh",
                        style = TabularLabelStyle,
                        color = Color(0xFF0A0D14),
                        fontWeight = FontWeight.Black
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = speedText,
                style = TabularDisplayStyle,
                color = Color.White
            )
            Text(
                text = if (isOverspeed) "OVER LIMIT" else "km/h",
                style = MaterialTheme.typography.labelSmall,
                color = if (isOverspeed) Color.White else PulseCyan,
                fontWeight = if (isOverspeed) FontWeight.Bold else FontWeight.Normal
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Explore,
                    contentDescription = null,
                    tint = if (isOverspeed) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = headingText,
                    style = TabularLabelStyle,
                    color = if (isOverspeed) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun TurnByTurnBottomBar(
    route: RouteOption,
    progress: NavigationProgress?,
    voiceEnabled: Boolean,
    onToggleVoice: () -> Unit,
    onRecenter: () -> Unit,
    onStopNavigation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val remainingSec = progress?.remainingTimeSeconds ?: route.travelTimeSeconds
    val remainingMeters = progress?.remainingDistanceMeters ?: route.distanceMeters
    val etaClock = RouteMath.formatEtaClock(remainingSec)
    val durationText = RouteMath.formatDuration(remainingSec)
    val distanceText = RouteMath.formatDistance(remainingMeters)

    Surface(
        color = CockpitSurface.copy(alpha = 0.97f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = 14.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .testTag("hud_bottom_eta_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = durationText,
                            style = TabularHeadlineStyle,
                            color = route.trafficLevel.color
                        )
                        TrafficLevelBadge(level = route.trafficLevel)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "$distanceText  •  ETA $etaClock  •  ${route.destinationName}",
                        style = TabularLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Voice TTS toggle (48dp touch target)
                IconButton(
                    onClick = onToggleVoice,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(CockpitSurfaceElevated)
                        .testTag("hud_voice_toggle_button")
                ) {
                    Icon(
                        imageVector = if (voiceEnabled) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        },
                        contentDescription = stringResource(
                            if (voiceEnabled) R.string.voice_on else R.string.voice_off
                        ),
                        tint = if (voiceEnabled) PulseCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onRecenter,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CockpitSurfaceElevated,
                        contentColor = PulseCyan
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("hud_recenter_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = stringResource(R.string.recenter_gps),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Recenter", style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = onStopNavigation,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TrafficHeavy,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("hud_end_navigation_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.end_navigation),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.end_navigation),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun TrafficLevelBadge(level: TrafficLevel) {
    val alpha = if (level.isPulsing) {
        val transition = rememberInfiniteTransition(label = "blocked_pulse")
        val animated by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.42f,
            animationSpec = infiniteRepeatable(
                animation = tween(650),
                repeatMode = RepeatMode.Reverse
            ),
            label = "blocked_alpha"
        )
        animated
    } else {
        1f
    }

    Surface(
        color = level.color.copy(alpha = 0.18f),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .alpha(alpha)
            .border(1.dp, level.color.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(level.color)
            )
            Text(
                text = level.label,
                style = MaterialTheme.typography.labelSmall,
                color = level.color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun LiveFreshnessChip(
    secondsSinceUpdate: Long,
    isOnline: Boolean,
    compact: Boolean = false
) {
    val label = if (!isOnline) {
        "Cached"
    } else if (secondsSinceUpdate < 2L) {
        "Live, updated now"
    } else {
        "Live, updated ${secondsSinceUpdate}s ago"
    }
    val dotColor = if (isOnline) PulseEmerald else TrafficSlow

    Surface(
        color = CockpitVoid.copy(alpha = 0.88f),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .border(1.dp, dotColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .testTag("live_freshness_chip")
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 11.dp,
                vertical = if (compact) 4.dp else 6.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
    }
}

private fun maneuverIconFor(maneuver: String): ImageVector {
    val upper = maneuver.uppercase()
    return when {
        upper.contains("ARRIVE") -> Icons.Rounded.Flag
        upper.contains("ROUNDABOUT") -> Icons.Rounded.RoundaboutRight
        upper.contains("UTURN") || upper.contains("MAKE_UTURN") -> Icons.Rounded.UTurnLeft
        upper.contains("SHARP_LEFT") -> Icons.Rounded.TurnSharpLeft
        upper.contains("SHARP_RIGHT") -> Icons.Rounded.TurnSharpRight
        upper.contains("BEAR_LEFT") || upper.contains("KEEP_LEFT") -> Icons.Rounded.TurnSlightLeft
        upper.contains("BEAR_RIGHT") || upper.contains("KEEP_RIGHT") -> Icons.Rounded.TurnSlightRight
        upper.contains("LEFT") -> Icons.Rounded.TurnLeft
        upper.contains("RIGHT") -> Icons.Rounded.TurnRight
        upper.contains("MERGE") || upper.contains("MOTORWAY") -> Icons.AutoMirrored.Rounded.MergeType
        else -> Icons.Rounded.ArrowUpward
    }
}
