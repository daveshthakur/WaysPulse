package com.example.ui.cockpit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.model.GeocodingPlace
import com.example.data.model.PlaceCategory
import com.example.data.model.PlaceKind
import com.example.data.model.PlaceSearchProvider
import com.example.data.model.QuickExploreCategory
import com.example.data.model.RecentSearch
import com.example.data.model.SavedPlace
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TrafficSlow

@Composable
fun SearchDestinationSheet(
    query: String,
    isSearching: Boolean,
    isResolvingPlace: Boolean,
    activeExploreCategory: QuickExploreCategory?,
    searchResults: List<GeocodingPlace>,
    searchError: String?,
    savedPlaces: List<SavedPlace>,
    recentSearches: List<RecentSearch>,
    onQueryChange: (String) -> Unit,
    onSelectExploreCategory: (QuickExploreCategory) -> Unit,
    onSelectPlaceForPreview: (place: GeocodingPlace, recordQuery: String?) -> Unit,
    onSavePlace: (label: String, address: String, category: PlaceCategory, lat: Double, lng: Double) -> Unit,
    onDeleteSavedPlace: (String) -> Unit,
    onDeleteRecentSearch: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("search_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Close search",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = {
                        Text(
                            text = "Search companies, malls, streets, buildings…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = PulseCyan
                        )
                    },
                    trailingIcon = {
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = PulseCyan
                            )
                        } else if (query.isNotEmpty() || activeExploreCategory != null) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PulseCyan,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("destination_search_input")
                )
            }

            if (isResolvingPlace) {
                LinearProgressIndicator(
                    color = PulseCyan,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Quick Explore Category Chips (Malls, Offices, Hospitals, Metro, Fuel, Food, Parking)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(QuickExploreCategory.entries, key = { it.name }) { category ->
                    val isSelected = activeExploreCategory == category
                    val tint = placeKindTint(category.placeKind)
                    Surface(
                        color = if (isSelected) tint.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) tint else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clickable { onSelectExploreCategory(category) }
                            .testTag("explore_category_${category.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = placeKindIcon(category.placeKind),
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) tint else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Saved Places horizontal rail (Home, Work, Favorites)
            if (savedPlaces.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(savedPlaces, key = { it.id }) { place ->
                        val cat = place.categoryEnum()
                        val icon = when (cat) {
                            PlaceCategory.HOME -> Icons.Rounded.Home
                            PlaceCategory.WORK -> Icons.Rounded.Work
                            PlaceCategory.FAVORITE -> Icons.Rounded.Star
                        }
                        val tint = when (cat) {
                            PlaceCategory.HOME -> PulseEmerald
                            PlaceCategory.WORK -> PulseCyan
                            PlaceCategory.FAVORITE -> TrafficSlow
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                .clickable {
                                    onSelectPlaceForPreview(
                                        GeocodingPlace(
                                            id = "saved_${place.id}",
                                            name = place.label,
                                            address = place.address,
                                            latitude = place.latitude,
                                            longitude = place.longitude,
                                            categoryLabel = cat.name.lowercase().replaceFirstChar { it.uppercase() },
                                            placeKind = if (cat == PlaceCategory.WORK) PlaceKind.COMPANY else PlaceKind.ADDRESS,
                                            provider = PlaceSearchProvider.SAVED,
                                            hasCoordinates = true
                                        ),
                                        null
                                    )
                                }
                                .testTag("saved_place_chip_${place.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                                Text(
                                    text = place.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove saved place",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onDeleteSavedPlace(place.id) }
                                )
                            }
                        }
                    }
                }
            }

            if (searchError != null) {
                Text(
                    text = searchError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }

            val isShowingActiveQuery = query.trim().length >= 2 || activeExploreCategory != null

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Live Hybrid POI & Address Results (TomTom POI + Mapbox Search Box)
                if (searchResults.isNotEmpty()) {
                    item {
                        val headerText = if (activeExploreCategory != null) {
                            "NEARBY ${activeExploreCategory.label.uppercase()} (${searchResults.size})"
                        } else {
                            "PLACES, BUILDINGS & STREETS (${searchResults.size})"
                        }
                        Text(
                            text = headerText,
                            style = MaterialTheme.typography.labelSmall,
                            color = PulseCyan,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(searchResults, key = { it.id }) { place ->
                        GeocodingResultRow(
                            place = place,
                            enabled = !isResolvingPlace,
                            onPlaceClick = {
                                val recordText = query.trim().takeIf { it.length >= 2 }
                                    ?: activeExploreCategory?.label
                                onSelectPlaceForPreview(place, recordText)
                            },
                            onSaveAs = { category ->
                                if (place.hasCoordinates) {
                                    val label = when (category) {
                                        PlaceCategory.HOME -> "Home"
                                        PlaceCategory.WORK -> "Work"
                                        PlaceCategory.FAVORITE -> place.name
                                    }
                                    onSavePlace(label, place.address, category, place.latitude, place.longitude)
                                } else {
                                    // Open preview first so coordinates resolve cleanly before saving
                                    onSelectPlaceForPreview(place, query.trim().takeIf { it.length >= 2 })
                                }
                            }
                        )
                    }
                } else if (isShowingActiveQuery && !isSearching && searchError == null) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationSearching,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = "No matching places found",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Try including the locality or city name (e.g., DLF Cyber City Gurugram, Select Citywalk Saket, Sector 62 Noida).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Recent Searches
                if (!isShowingActiveQuery) {
                    item {
                        Text(
                            text = stringResource(R.string.recent_searches).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                    }
                    if (recentSearches.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = "No recent searches yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Search any company, mall, building, metro station, or street—or tap a category chip above to inspect places on the map.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(recentSearches, key = { it.id }) { recent ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectPlaceForPreview(
                                            GeocodingPlace(
                                                id = "recent_${recent.id}",
                                                name = recent.placeName,
                                                address = recent.address,
                                                latitude = recent.latitude,
                                                longitude = recent.longitude,
                                                categoryLabel = "Recent Search",
                                                placeKind = PlaceKind.ADDRESS,
                                                provider = PlaceSearchProvider.RECENT,
                                                hasCoordinates = true
                                            ),
                                            recent.queryText
                                        )
                                    }
                                    .testTag("recent_search_row_${recent.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = PulseCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = recent.placeName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = recent.address,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteRecentSearch(recent.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete recent search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeocodingResultRow(
    place: GeocodingPlace,
    enabled: Boolean,
    onPlaceClick: () -> Unit,
    onSaveAs: (PlaceCategory) -> Unit
) {
    val tint = placeKindTint(place.placeKind)
    val icon = placeKindIcon(place.placeKind)
    val categoryText = place.categoryLabel.ifBlank { place.placeKind.defaultLabel }
    val distanceText = formatPlaceDistance(place.distanceMeters)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .testTag("search_result_${place.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled, onClick = onPlaceClick),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tint.copy(alpha = 0.15f))
                        .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = categoryText,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = place.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (distanceText != null) {
                            Text(
                                text = distanceText,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = tint,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = tint.copy(alpha = 0.13f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = categoryText,
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = place.provider.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }

                    Text(
                        text = place.address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SavePlaceActionChip(
                    label = stringResource(R.string.set_home),
                    icon = Icons.Rounded.Home,
                    tint = PulseEmerald,
                    onClick = { onSaveAs(PlaceCategory.HOME) }
                )
                SavePlaceActionChip(
                    label = stringResource(R.string.set_work),
                    icon = Icons.Rounded.Work,
                    tint = PulseCyan,
                    onClick = { onSaveAs(PlaceCategory.WORK) }
                )
                SavePlaceActionChip(
                    label = "Favorite",
                    icon = Icons.Rounded.BookmarkAdd,
                    tint = TrafficSlow,
                    onClick = { onSaveAs(PlaceCategory.FAVORITE) }
                )
            }
        }
    }
}

@Composable
private fun SavePlaceActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        color = tint.copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .clickable(onClick = onClick)
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
