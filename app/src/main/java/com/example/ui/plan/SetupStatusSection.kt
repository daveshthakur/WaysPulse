package com.example.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.ServiceReachabilityCheck
import com.example.data.repository.ServiceReachabilityState
import com.example.data.repository.SetupDiagnosticsReport
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.CockpitSurfaceOutline
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TabularLabelStyle
import com.example.ui.theme.TrafficHeavy

@Composable
fun SetupStatusSection(
    report: SetupDiagnosticsReport,
    onRecheck: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_setup_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "SETUP",
                style = TabularLabelStyle,
                color = PulseCyan,
                fontWeight = FontWeight.Bold
            )

            Surface(
                color = CockpitSurfaceElevated,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(999.dp))
                    .clickable(enabled = !report.isChecking, onClick = onRecheck)
                    .testTag("setup_recheck_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (report.isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            color = PulseCyan,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Re-check setup status",
                            tint = PulseCyan,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (report.isChecking) "Checking…" else "Re-check",
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 1. Required Environment Variables Card (green tick / red cross — NEVER displays key values)
        Surface(
            color = CockpitSurfaceElevated,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                report.variables.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("setup_var_${item.variableName.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (item.isSet) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                            contentDescription = if (item.isSet) "${item.variableName} is set" else "${item.variableName} is missing",
                            tint = if (item.isSet) PulseEmerald else TrafficHeavy,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.variableName,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.sourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.isSet) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    TrafficHeavy
                                }
                            )
                        }
                        Surface(
                            color = if (item.isSet) PulseEmerald.copy(alpha = 0.16f) else TrafficHeavy.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (item.isSet) "SET" else "MISSING",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.isSet) PulseEmerald else TrafficHeavy,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (idx < report.variables.lastIndex) {
                        HorizontalDivider(color = CockpitSurfaceOutline.copy(alpha = 0.45f))
                    }
                }
            }
        }

        // 2. Live Service Reachability Card (Google Sign-In & Cloud Firestore + exact error message)
        Surface(
            color = CockpitVoid.copy(alpha = 0.85f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ServiceReachabilityRow(
                    check = report.googleSignIn,
                    testTag = "setup_reachability_google_signin"
                )
                HorizontalDivider(color = CockpitSurfaceOutline.copy(alpha = 0.45f))
                ServiceReachabilityRow(
                    check = report.firestore,
                    testTag = "setup_reachability_firestore"
                )
            }
        }
    }
}

@Composable
private fun ServiceReachabilityRow(
    check: ServiceReachabilityCheck,
    testTag: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (check.state) {
                ServiceReachabilityState.CHECKING -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = PulseCyan,
                        strokeWidth = 2.dp
                    )
                }
                ServiceReachabilityState.REACHABLE -> {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "${check.serviceName} reachable",
                        tint = PulseEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                }
                ServiceReachabilityState.UNREACHABLE -> {
                    Icon(
                        imageVector = Icons.Rounded.Cancel,
                        contentDescription = "${check.serviceName} unreachable",
                        tint = TrafficHeavy,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = check.serviceName,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = check.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (check.state) {
                        ServiceReachabilityState.REACHABLE -> PulseEmerald
                        ServiceReachabilityState.UNREACHABLE -> TrafficHeavy
                        ServiceReachabilityState.CHECKING -> PulseCyan
                    }
                )
            }
        }

        if (!check.errorMessage.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TrafficHeavy.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                    .border(1.dp, TrafficHeavy.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = check.errorMessage,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = TrafficHeavy
                )
            }
        }
    }
}
