package com.example.service

import android.content.Context
import android.util.Log
import com.example.data.model.LatLngPoint
import com.example.data.model.MapStyleOption
import com.example.data.model.OfflineRegionStatus
import com.example.data.network.ApiKeys
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus as MlOfflineStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import kotlin.math.cos

object MapStyleFactory {
    /**
     * Builds a MapLibre GL style JSON that automatically adapts between:
     * - Rich Browse Mode (not navigating): TomTom Map Display API v1 basic/night & basic/main
     *   high-DPI tiles showing building footprints, malls, companies, transit, and rich POI labels
     *   (falling back to Mapbox streets-v12/dark-v11 if only Mapbox is configured).
     * - Clean Driving Mode (active turn-by-turn): Mapbox Navigation Night/Day decluttered driving
     *   styles so live traffic, maneuvers, and speed cameras stand out cleanly.
     */
    fun buildStyleJson(
        styleOption: MapStyleOption,
        isDarkCockpit: Boolean,
        isDetailedBrowseMode: Boolean = true
    ): String {
        val mapboxToken = ApiKeys.mapboxToken
        val tomtomKey = ApiKeys.tomtomKey
        val hasMapbox = ApiKeys.isMapboxConfigured()
        val hasTomTom = ApiKeys.isTomTomConfigured()

        val tileUrl = when (styleOption) {
            MapStyleOption.MAP -> {
                if (isDetailedBrowseMode) {
                    when {
                        hasTomTom -> {
                            val variant = if (isDarkCockpit) "night" else "main"
                            "https://api.tomtom.com/map/1/tile/basic/$variant/{z}/{x}/{y}.png?key=$tomtomKey&tileSize=512"
                        }
                        hasMapbox -> {
                            val styleId = if (isDarkCockpit) "mapbox/dark-v11" else "mapbox/streets-v12"
                            "https://api.mapbox.com/styles/v1/$styleId/tiles/256/{z}/{x}/{y}@2x?access_token=$mapboxToken"
                        }
                        else -> fallbackCartoTileUrl(isDarkCockpit)
                    }
                } else {
                    when {
                        hasMapbox -> {
                            val styleId = if (isDarkCockpit) "mapbox/navigation-night-v1" else "mapbox/navigation-day-v1"
                            "https://api.mapbox.com/styles/v1/$styleId/tiles/256/{z}/{x}/{y}@2x?access_token=$mapboxToken"
                        }
                        hasTomTom -> {
                            val variant = if (isDarkCockpit) "night" else "main"
                            "https://api.tomtom.com/map/1/tile/basic/$variant/{z}/{x}/{y}.png?key=$tomtomKey&tileSize=512"
                        }
                        else -> fallbackCartoTileUrl(isDarkCockpit)
                    }
                }
            }
            MapStyleOption.SATELLITE -> {
                if (hasMapbox) {
                    "https://api.mapbox.com/styles/v1/mapbox/satellite-streets-v12/tiles/256/{z}/{x}/{y}@2x?access_token=$mapboxToken"
                } else if (hasTomTom) {
                    "https://api.tomtom.com/map/1/tile/basic/night/{z}/{x}/{y}.png?key=$tomtomKey&tileSize=512"
                } else {
                    fallbackCartoTileUrl(isDarkCockpit)
                }
            }
            MapStyleOption.TERRAIN -> {
                if (hasMapbox) {
                    "https://api.mapbox.com/styles/v1/mapbox/outdoors-v12/tiles/256/{z}/{x}/{y}@2x?access_token=$mapboxToken"
                } else if (hasTomTom) {
                    "https://api.tomtom.com/map/1/tile/basic/main/{z}/{x}/{y}.png?key=$tomtomKey&tileSize=512"
                } else {
                    fallbackCartoTileUrl(isDarkCockpit)
                }
            }
        }
        val bgColor = if (isDarkCockpit) "#0B1120" else "#E8EEF6"
        return """
            {
              "version": 8,
              "name": "RoadPulse-${styleOption.name}-${if (isDarkCockpit) "Night" else "Day"}-${if (isDetailedBrowseMode) "Browse" else "Drive"}",
              "sources": {
                "roadpulse-basemap": {
                  "type": "raster",
                  "tiles": ["$tileUrl"],
                  "tileSize": 256,
                  "maxzoom": 19
                }
              },
              "layers": [
                {
                  "id": "background",
                  "type": "background",
                  "paint": { "background-color": "$bgColor" }
                },
                {
                  "id": "roadpulse-basemap-layer",
                  "type": "raster",
                  "source": "roadpulse-basemap",
                  "minzoom": 0,
                  "maxzoom": 22
                }
              ]
            }
        """.trimIndent()
    }

    private fun fallbackCartoTileUrl(isDarkCockpit: Boolean): String =
        if (isDarkCockpit) {
            "https://basemaps.cartocdn.com/dark_all/{z}/{x}/{y}@2x.png"
        } else {
            "https://basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}@2x.png"
        }
}

class OfflineMapTileManager(private val context: Context) {
    private val _status = MutableStateFlow(OfflineRegionStatus())
    val status: StateFlow<OfflineRegionStatus> = _status.asStateFlow()

    fun refreshCachedRegions() {
        runCatching {
            val manager = OfflineManager.getInstance(context.applicationContext)
            manager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val regions = offlineRegions.orEmpty()
                    val latestName = regions.lastOrNull()?.metadata?.let { String(it, Charsets.UTF_8) }
                    _status.value = _status.value.copy(
                        cachedRegionCount = regions.size,
                        lastRegionName = latestName
                    )
                }

                override fun onError(error: String) {
                    Log.w("OfflineTiles", "listOfflineRegions error: $error")
                }
            })
        }
    }

    fun downloadAreaAround(
        center: LatLngPoint,
        regionLabel: String,
        styleOption: MapStyleOption,
        isDarkCockpit: Boolean
    ) {
        if (_status.value.isDownloading) return
        _status.value = _status.value.copy(
            isDownloading = true,
            downloadProgressPercent = 0,
            statusMessage = "Caching map tiles around $regionLabel…"
        )

        runCatching {
            val styleFile = java.io.File(context.filesDir, "roadpulse_offline_style.json")
            styleFile.writeText(MapStyleFactory.buildStyleJson(styleOption, isDarkCockpit))
            val styleUri = "file://${styleFile.absolutePath}"

            // ~12 km radius bounding box around center
            val deltaLat = 0.11
            val deltaLng = 0.11 / cos(Math.toRadians(center.latitude)).coerceAtLeast(0.2)
            val bounds = LatLngBounds.Builder()
                .include(LatLng((center.latitude + deltaLat).coerceIn(-85.0, 85.0), center.longitude + deltaLng))
                .include(LatLng((center.latitude - deltaLat).coerceIn(-85.0, 85.0), center.longitude - deltaLng))
                .build()

            val definition = OfflineTilePyramidRegionDefinition(
                styleUri,
                bounds,
                10.0,
                13.0,
                context.resources.displayMetrics.density
            )

            val manager = OfflineManager.getInstance(context.applicationContext)
            manager.createOfflineRegion(
                definition,
                regionLabel.toByteArray(Charsets.UTF_8),
                object : OfflineManager.CreateOfflineRegionCallback {
                    override fun onCreate(offlineRegion: OfflineRegion) {
                        offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                        offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                            override fun onStatusChanged(status: MlOfflineStatus) {
                                val pct = if (status.requiredResourceCount > 0) {
                                    ((status.completedResourceCount * 100L) / status.requiredResourceCount)
                                        .toInt().coerceIn(0, 100)
                                } else 0

                                if (status.isComplete) {
                                    offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                    _status.value = _status.value.copy(
                                        isDownloading = false,
                                        downloadProgressPercent = 100,
                                        lastRegionName = regionLabel,
                                        statusMessage = "Offline map area cached ($regionLabel)"
                                    )
                                    refreshCachedRegions()
                                } else {
                                    _status.value = _status.value.copy(
                                        isDownloading = true,
                                        downloadProgressPercent = pct,
                                        statusMessage = "Downloading tiles: $pct%"
                                    )
                                }
                            }

                            override fun onError(error: OfflineRegionError) {
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                _status.value = _status.value.copy(
                                    isDownloading = false,
                                    statusMessage = "Tile download failed: ${error.message}"
                                )
                            }

                            override fun mapboxTileCountLimitExceeded(limit: Long) {
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                _status.value = _status.value.copy(
                                    isDownloading = false,
                                    statusMessage = "Tile limit reached ($limit tiles)"
                                )
                            }
                        })
                    }

                    override fun onError(error: String) {
                        _status.value = _status.value.copy(
                            isDownloading = false,
                            statusMessage = "Could not create offline cache: $error"
                        )
                    }
                }
            )
        }.onFailure { err ->
            _status.value = _status.value.copy(
                isDownloading = false,
                statusMessage = err.localizedMessage ?: "Offline tile cache unavailable"
            )
        }
    }

    fun clearAllRegions() {
        runCatching {
            val manager = OfflineManager.getInstance(context.applicationContext)
            manager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val regions = offlineRegions.orEmpty()
                    if (regions.isEmpty()) {
                        _status.value = OfflineRegionStatus(statusMessage = "No cached areas to clear")
                        return
                    }
                    var remaining = regions.size
                    regions.forEach { region ->
                        region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                            override fun onDelete() {
                                remaining--
                                if (remaining <= 0) {
                                    _status.value = OfflineRegionStatus(statusMessage = "Offline tile cache cleared")
                                }
                            }

                            override fun onError(error: String) {
                                remaining--
                                if (remaining <= 0) refreshCachedRegions()
                            }
                        })
                    }
                }

                override fun onError(error: String) {
                    _status.value = _status.value.copy(statusMessage = "Failed to clear cache: $error")
                }
            })
        }
    }
}
