package com.example.ui.plan

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.billing.ProFeature
import com.example.data.config.BrandConfig
import com.example.data.model.PlanTier
import com.example.data.repository.SetupDiagnosticsReport
import com.example.service.VoiceSpeechRate
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.CockpitSurfaceOutline
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.CockpitThemeMode
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TabularLabelStyle
import com.example.ui.theme.TrafficSlow
import com.google.firebase.auth.FirebaseUser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsSheet(
    currentUser: FirebaseUser?,
    planAccess: PlanAccess,
    setupReport: SetupDiagnosticsReport,
    themeMode: CockpitThemeMode,
    voiceEnabled: Boolean,
    voiceSpeechRate: VoiceSpeechRate,
    cameraQuietMode: Boolean,
    isSigningIn: Boolean,
    onSignInWithGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onStartTrialOrUpgrade: () -> Unit,
    onProFeatureClicked: (ProFeature) -> Unit,
    onRecheckSetup: () -> Unit,
    onCycleThemeMode: () -> Unit,
    onToggleVoice: () -> Unit,
    onSelectVoiceSpeechRate: (VoiceSpeechRate) -> Unit,
    onTestTurnVoice: () -> Unit,
    onTestCameraVoice: () -> Unit,
    onToggleCameraQuietMode: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CockpitSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.roadpulse_icon_dark),
                    contentDescription = BrandConfig.LOGO_CONTENT_DESCRIPTION,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .border(1.dp, PulseCyan.copy(alpha = 0.45f), RoundedCornerShape(11.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${BrandConfig.APP_NAME} Settings",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = BrandConfig.TAGLINE,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Account / Guest Card
            Surface(
                color = CockpitVoid.copy(alpha = 0.85f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        UserAvatarCircle(
                            user = currentUser,
                            sizeDp = 48
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUser?.displayName?.ifBlank { "Google Driver" } ?: "Guest Driver",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentUser?.email ?: "Local guest mode • Map & search unlocked",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        PlanStatusPill(planAccess = planAccess)
                    }

                    if (currentUser == null) {
                        if (!planAccess.isFirebaseReady) {
                            Text(
                                text = "Setup needed: configure Firebase Authentication to enable Google Sign-In and cloud sync.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TrafficSlow
                            )
                        } else {
                            Button(
                                onClick = onSignInWithGoogle,
                                enabled = !isSigningIn,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PulseCyan,
                                    contentColor = CockpitVoid
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_sign_in_google_button")
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = CockpitVoid,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Sign in with Google",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!planAccess.isPro) {
                                Button(
                                    onClick = onStartTrialOrUpgrade,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PulseEmerald,
                                        contentColor = CockpitVoid
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .testTag("settings_trial_or_upgrade_button")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (planAccess.trialEnded) "Upgrade Pro" else "7-Day Trial",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = onSignOut,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("settings_sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Sign out", color = Color.White)
                            }
                        }
                    }
                }
            }

            // Setup Section: Required Variables & Live Service Reachability (no key values ever shown)
            SetupStatusSection(
                report = setupReport,
                onRecheck = onRecheckSetup
            )

            // Pro Features Directory (every item routes cleanly through usePlan())
            Text(
                text = "ROADPULSE PRO FEATURES",
                style = TabularLabelStyle,
                color = PulseCyan
            )
            Surface(
                color = CockpitSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ProFeature.entries.forEachIndexed { idx, feature ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onProFeatureClicked(feature) }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("settings_pro_feature_${feature.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (planAccess.isPro) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (planAccess.isPro) PulseEmerald else TrafficSlow,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = feature.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = feature.tagline,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = if (planAccess.isPro) PulseEmerald.copy(alpha = 0.16f) else PulseCyan.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (planAccess.isPro) "ACTIVE" else "PRO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (planAccess.isPro) PulseEmerald else PulseCyan,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (idx < ProFeature.entries.lastIndex) {
                            HorizontalDivider(color = CockpitSurfaceOutline.copy(alpha = 0.45f))
                        }
                    }
                }
            }

            // Cockpit Quick Settings
            Text(
                text = "COCKPIT CONTROLS",
                style = TabularLabelStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsQuickTile(
                    icon = when (themeMode) {
                        CockpitThemeMode.DARK -> Icons.Rounded.DarkMode
                        CockpitThemeMode.DAY -> Icons.Rounded.LightMode
                        CockpitThemeMode.AUTO -> Icons.Rounded.BrightnessAuto
                    },
                    label = "Theme: ${themeMode.name}",
                    onClick = onCycleThemeMode,
                    modifier = Modifier.weight(1f)
                )
                SettingsQuickTile(
                    icon = if (voiceEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                    label = if (voiceEnabled) "Voice: ON" else "Voice: OFF",
                    onClick = onToggleVoice,
                    modifier = Modifier.weight(1f)
                )
                SettingsQuickTile(
                    icon = Icons.Rounded.Sensors,
                    label = "Diagnostics",
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.weight(1f)
                )
            }
            SettingsQuickTile(
                icon = if (cameraQuietMode) Icons.Rounded.NotificationsOff else Icons.Rounded.Radar,
                label = when {
                    !planAccess.isPro -> "Camera Driving Alerts (Pro)"
                    cameraQuietMode -> "Camera Alerts: Quiet (Visual Only)"
                    else -> "Camera Alerts: Voice + Chime"
                },
                onClick = onToggleCameraQuietMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_camera_quiet_mode_tile")
            )

            // Dedicated Voice Guidance & Speed Camera Alert Audio Controls
            Surface(
                color = CockpitVoid.copy(alpha = 0.85f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "VOICE GUIDANCE & CAMERA TTS",
                        style = TabularLabelStyle,
                        color = PulseCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Announces upcoming turns (1 km, 500 m, 200 m, now) and progressive speed camera warnings with music ducking.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceSpeechRate.entries.forEach { rate ->
                            val selected = rate == voiceSpeechRate
                            Surface(
                                color = if (selected) PulseCyan.copy(alpha = 0.2f) else CockpitSurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(
                                        1.dp,
                                        if (selected) PulseCyan else CockpitSurfaceOutline,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectVoiceSpeechRate(rate) }
                                    .testTag("voice_rate_${rate.name.lowercase()}")
                            ) {
                                Text(
                                    text = rate.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) PulseCyan else Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SettingsQuickTile(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            label = "Test Turn Alert",
                            onClick = onTestTurnVoice,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_test_turn_voice_button")
                        )
                        SettingsQuickTile(
                            icon = Icons.Rounded.Radar,
                            label = "Test Camera Alert",
                            onClick = onTestCameraVoice,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_test_camera_voice_button")
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
fun UserAvatarCircle(
    user: FirebaseUser?,
    sizeDp: Int
) {
    val photoUrl = user?.photoUrl?.toString()
    val initials = (user?.displayName ?: user?.email ?: "G")
        .trim()
        .take(1)
        .uppercase()

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(PulseCyan.copy(alpha = 0.2f))
            .border(1.dp, PulseCyan.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = user?.displayName ?: "Profile avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else if (user == null) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = "Guest profile",
                tint = PulseCyan,
                modifier = Modifier.size((sizeDp * 0.55f).dp)
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium,
                color = PulseCyan,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PlanStatusPill(planAccess: PlanAccess) {
    val (label, color) = when {
        planAccess.plan == PlanTier.PRO && planAccess.isPro -> "PRO" to PulseEmerald
        planAccess.plan == PlanTier.TRIAL && planAccess.isPro ->
            "Trial: ${planAccess.trialDaysLeft}d left" to PulseCyan
        planAccess.trialEnded -> "Trial ended" to TrafficSlow
        else -> "Free" to Color.White.copy(alpha = 0.8f)
    }

    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
            .testTag("plan_status_pill")
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SettingsQuickTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CockpitSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .height(64.dp)
            .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = PulseCyan, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
