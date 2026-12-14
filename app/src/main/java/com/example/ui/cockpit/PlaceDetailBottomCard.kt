package com.example.ui.cockpit

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.GeocodingPlace
import com.example.data.model.PlaceCategory
import com.example.data.model.PlaceKind
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TrafficHeavy
import com.example.ui.theme.TrafficSlow
import java.util.Locale

fun placeKindIcon(kind: PlaceKind): ImageVector = when (kind) {
    PlaceKind.COMPANY -> Icons.Rounded.Business
    PlaceKind.MALL -> Icons.Rounded.ShoppingBag
    PlaceKind.HOSPITAL -> Icons.Rounded.LocalHospital
    PlaceKind.TRANSIT -> Icons.Rounded.Train
    PlaceKind.FOOD -> Icons.Rounded.Restaurant
    PlaceKind.FUEL -> Icons.Rounded.LocalGasStation
    PlaceKind.PARKING -> Icons.Rounded.LocalParking
    PlaceKind.LANDMARK -> Icons.Rounded.AccountBalance
    PlaceKind.ADDRESS -> Icons.Rounded.Place
}

fun placeKindTint(kind: PlaceKind): Color = when (kind) {
    PlaceKind.COMPANY -> PulseCyan
    PlaceKind.MALL -> TrafficSlow
    PlaceKind.HOSPITAL -> TrafficHeavy
    PlaceKind.TRANSIT -> PulseEmerald
    PlaceKind.FOOD -> Color(0xFFFF8A65)
    PlaceKind.FUEL -> PulseEmerald
    PlaceKind.PARKING -> Color(0xFF60A5FA)
    PlaceKind.LANDMARK -> Color(0xFFC084FC)
    PlaceKind.ADDRESS -> PulseCyan
}

fun formatPlaceDistance(distanceMeters: Int?): String? {
    if (distanceMeters == null || distanceMeters < 0) return null
    return if (distanceMeters < 1000) {
        "${distanceMeters} m"
    } else {
        String.format(Locale.US, "%.1f km", distanceMeters / 1000.0)
    }
}

@Composable
fun PlaceDetailBottomCard(
    place: GeocodingPlace,
    isRouting: Boolean,
    onDirectionsClick: () -> Unit,
    onSavePlace: (label: String, address: String, category: PlaceCategory, lat: Double, lng: Double) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onDismiss() }

    val context = LocalContext.current
    val tint = placeKindTint(place.placeKind)
    val icon = placeKindIcon(place.placeKind)
    val categoryDisplay = place.categoryLabel.ifBlank { place.placeKind.defaultLabel }
    val distanceLabel = formatPlaceDistance(place.distanceMeters)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .border(1.2.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                .testTag("place_detail_bottom_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: Icon + Name + Category/Distance + Dismiss
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tint.copy(alpha = 0.16f))
                            .border(1.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = categoryDisplay,
                            tint = tint,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = place.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = tint.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = categoryDisplay,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tint,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (distanceLabel != null) {
                                Text(
                                    text = "• $distanceLabel away",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("place_preview_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close place preview",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Full street/building address + optional verified phone chip
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = place.address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = place.provider.badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }

                        if (!place.phoneNumber.isNullOrBlank()) {
                            Surface(
                                color = PulseEmerald.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .border(1.dp, PulseEmerald.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                    .clickable {
                                        runCatching {
                                            val intent = Intent(
                                                Intent.ACTION_DIAL,
                                                Uri.parse("tel:${place.phoneNumber}")
                                            )
                                            context.startActivity(intent)
                                        }
                                    }
                                    .testTag("place_preview_call_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Call,
                                        contentDescription = "Call place",
                                        tint = PulseEmerald,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = place.phoneNumber,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PulseEmerald,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                // Quick Save pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlacePreviewSaveChip(
                        label = "Save Home",
                        icon = Icons.Rounded.Home,
                        tint = PulseEmerald,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onSavePlace("Home", place.address, PlaceCategory.HOME, place.latitude, place.longitude)
                        }
                    )
                    PlacePreviewSaveChip(
                        label = "Save Work",
                        icon = Icons.Rounded.Work,
                        tint = PulseCyan,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onSavePlace("Work", place.address, PlaceCategory.WORK, place.latitude, place.longitude)
                        }
                    )
                    PlacePreviewSaveChip(
                        label = "Favorite",
                        icon = Icons.Rounded.BookmarkAdd,
                        tint = TrafficSlow,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onSavePlace(place.name, place.address, PlaceCategory.FAVORITE, place.latitude, place.longitude)
                        }
                    )
                }

                // Primary Directions CTA
                Button(
                    onClick = onDirectionsClick,
                    enabled = !isRouting,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PulseCyan,
                        contentColor = CockpitVoid
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("place_preview_directions_button")
                ) {
                    if (isRouting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = CockpitVoid
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Calculating live routes…",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Directions,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Directions",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlacePreviewSaveChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = tint.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(40.dp)
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
