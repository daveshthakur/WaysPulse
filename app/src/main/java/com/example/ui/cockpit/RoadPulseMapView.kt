package com.example.ui.cockpit

import android.graphics.Color as AndroidColor
import android.graphics.RectF
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.config.TrafficCategory
import com.example.data.config.TrafficCategoryConfig
import com.example.data.model.DriverLocation
import com.example.data.model.EnforcementMarker
import com.example.data.model.GeocodingPlace
import com.example.data.model.HighwayCorridorStop
import com.example.data.model.LatLngPoint
import com.example.data.model.LiveTrafficSegment
import com.example.data.model.MapStyleOption
import com.example.data.model.RawVectorFlowFeature
import com.example.data.model.RouteOption
import com.example.data.model.TrafficIncident
import com.example.data.model.VisibleMapBounds
import com.example.data.network.ApiKeys
import com.example.service.MapStyleFactory
import com.example.service.RouteMath
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.android.style.sources.VectorSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import kotlin.math.roundToInt

private const val SOURCE_TRAFFIC_RASTER = "roadpulse-tomtom-traffic-src"
private const val LAYER_TRAFFIC_RASTER = "roadpulse-tomtom-traffic-layer"
private const val SOURCE_TRAFFIC_VECTOR = "roadpulse-tomtom-flow-vector-src"
private const val LAYER_TRAFFIC_VECTOR = "roadpulse-tomtom-flow-vector-layer"
private const val TOMTOM_FLOW_SOURCE_LAYER = "Traffic flow"

private const val SOURCE_ALT_ROUTES = "roadpulse-alt-routes-src"
private const val LAYER_ALT_ROUTES = "roadpulse-alt-routes-layer"
private const val SOURCE_PRIMARY_ROUTE = "roadpulse-primary-route-src"
private const val LAYER_PRIMARY_CASING = "roadpulse-primary-casing-layer"
private const val LAYER_PRIMARY_ROUTE = "roadpulse-primary-route-layer"

private const val SOURCE_HIGHLIGHT_SEGMENT = "roadpulse-highlight-segment-src"
private const val LAYER_HIGHLIGHT_HALO = "roadpulse-highlight-halo-layer"
private const val LAYER_HIGHLIGHT_LINE = "roadpulse-highlight-line-layer"
private const val LAYER_HIGHLIGHT_DOT = "roadpulse-highlight-dot-layer"

private const val SOURCE_INCIDENTS = "roadpulse-incidents-src"
private const val LAYER_INCIDENT_HALO = "roadpulse-incident-halo-layer"
private const val LAYER_INCIDENT_PIN = "roadpulse-incident-pin-layer"
private const val SOURCE_CAMERAS = "roadpulse-cameras-src"
private const val LAYER_CAMERA_HALO = "roadpulse-camera-halo-layer"
private const val LAYER_CAMERA_PIN = "roadpulse-camera-pin-layer"
private const val LAYER_CAMERA_CORE = "roadpulse-camera-core-layer"
private const val SOURCE_CORRIDOR_STOPS = "roadpulse-corridor-stops-src"
private const val LAYER_CORRIDOR_STOPS = "roadpulse-corridor-stops-layer"
private const val SOURCE_MARKERS = "roadpulse-markers-src"
private const val LAYER_DEST_HALO = "roadpulse-dest-halo-layer"
private const val LAYER_DEST_PIN = "roadpulse-dest-pin-layer"
private const val SOURCE_SELECTED_PLACE = "roadpulse-selected-place-src"
private const val LAYER_SELECTED_PLACE_HALO = "roadpulse-selected-place-halo-layer"
private const val LAYER_SELECTED_PLACE_RING = "roadpulse-selected-place-ring-layer"
private const val LAYER_SELECTED_PLACE_PIN = "roadpulse-selected-place-pin-layer"
private const val SOURCE_USER_LOC = "roadpulse-user-loc-src"
private const val LAYER_USER_HALO = "roadpulse-user-halo-layer"
private const val LAYER_USER_DOT = "roadpulse-user-dot-layer"

@Composable
fun RoadPulseMapView(
    mapStyleOption: MapStyleOption,
    isDarkCockpit: Boolean,
    showTrafficOverlay: Boolean,
    selectedTrafficCategory: TrafficCategory?,
    highlightedSegment: LiveTrafficSegment?,
    highlightSegmentNonce: Int,
    viewportQueryNonce: Int,
    mapCenter: LatLngPoint,
    recenterNonce: Int,
    cameraFitNonce: Int,
    focusPoint: LatLngPoint?,
    focusPointNonce: Int,
    driverLocation: DriverLocation?,
    routeOptions: List<RouteOption>,
    selectedRouteIndex: Int,
    incidents: List<TrafficIncident>,
    selectedIncidentId: String?,
    showCamerasLayer: Boolean,
    enforcementMarkers: List<EnforcementMarker>,
    selectedCameraId: String?,
    corridorStops: List<HighwayCorridorStop> = emptyList(),
    selectedPlacePreview: GeocodingPlace? = null,
    placePreviewNonce: Int = 0,
    isNavigating: Boolean,
    onRouteTapped: (Int) -> Unit,
    onIncidentTapped: (String) -> Unit,
    onCameraTapped: (String) -> Unit,
    onViewportTrafficSnapshot: (VisibleMapBounds, List<RawVectorFlowFeature>, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnRouteTapped by rememberUpdatedState(onRouteTapped)
    val latestOnIncidentTapped by rememberUpdatedState(onIncidentTapped)
    val latestOnCameraTapped by rememberUpdatedState(onCameraTapped)
    val latestOnViewportSnapshot by rememberUpdatedState(onViewportTrafficSnapshot)
    val latestRoutes by rememberUpdatedState(routeOptions)
    val latestSelectedIdx by rememberUpdatedState(selectedRouteIndex)
    val latestDriverLoc by rememberUpdatedState(driverLocation)
    val latestIncidents by rememberUpdatedState(incidents)
    val latestSelectedIncidentId by rememberUpdatedState(selectedIncidentId)
    val latestShowTraffic by rememberUpdatedState(showTrafficOverlay)
    val latestSelectedCategory by rememberUpdatedState(selectedTrafficCategory)
    val latestHighlightedSegment by rememberUpdatedState(highlightedSegment)
    val latestShowCameras by rememberUpdatedState(showCamerasLayer)
    val latestEnforcementMarkers by rememberUpdatedState(enforcementMarkers)
    val latestSelectedCameraId by rememberUpdatedState(selectedCameraId)
    val latestCorridorStops by rememberUpdatedState(corridorStops)
    val latestSelectedPlacePreview by rememberUpdatedState(selectedPlacePreview)

    val mapView = remember {
        MapView(context).apply {
            onCreate(Bundle())
        }
    }
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReadyVersion by remember { mutableStateOf(0) }

    fun captureAndEmitViewport(map: MapLibreMap, isUserGesture: Boolean) {
        if (mapView.width <= 0 || mapView.height <= 0) return
        val region = runCatching { map.projection.visibleRegion.latLngBounds }.getOrNull() ?: return
        val bounds = VisibleMapBounds(
            minLat = region.latitudeSouth,
            maxLat = region.latitudeNorth,
            minLon = region.longitudeWest,
            maxLon = region.longitudeEast,
            zoom = map.cameraPosition.zoom
        )
        val features = if (latestShowTraffic && map.style?.isFullyLoaded == true) {
            extractVisibleVectorFlowFeatures(map, mapView.width.toFloat(), mapView.height.toFloat())
        } else {
            emptyList()
        }
        latestOnViewportSnapshot(bounds, features, isUserGesture)
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Reload style whenever Map/Satellite/Terrain, Dark/Day, or Browse-vs-Driving detail mode changes
    val isDetailedBrowseMode = !isNavigating
    LaunchedEffect(mapLibreMap, mapStyleOption, isDarkCockpit, isDetailedBrowseMode) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val json = MapStyleFactory.buildStyleJson(
            styleOption = mapStyleOption,
            isDarkCockpit = isDarkCockpit,
            isDetailedBrowseMode = isDetailedBrowseMode
        )
        map.setStyle(Style.Builder().fromJson(json)) { style ->
            ensureOverlayLayers(style, latestShowTraffic, latestSelectedCategory, latestShowCameras)
            updateRouteSources(style, latestRoutes, latestSelectedIdx)
            updateIncidentSource(style, latestIncidents, latestSelectedIncidentId, latestShowTraffic, latestSelectedCategory)
            updateCameraSource(style, latestEnforcementMarkers, latestSelectedCameraId, latestShowCameras)
            updateCorridorStopsSource(style, latestCorridorStops)
            updateHighlightSegmentSource(style, latestHighlightedSegment)
            updateSelectedPlaceSource(style, latestSelectedPlacePreview)
            updateUserLocationSource(style, latestDriverLoc)
            styleReadyVersion++
        }
    }

    // Trigger an initial & post-tile-render viewport query once style is ready
    LaunchedEffect(mapLibreMap, styleReadyVersion) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (styleReadyVersion == 0) return@LaunchedEffect
        delay(650L)
        captureAndEmitViewport(map, false)
        // Second sweep after vector tiles finish decoding on initial load
        delay(1_400L)
        captureAndEmitViewport(map, false)
    }

    // Explicit re-query requested by ViewModel (60s auto-refresh or Retry button)
    LaunchedEffect(mapLibreMap, viewportQueryNonce) {
        if (viewportQueryNonce == 0) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        captureAndEmitViewport(map, false)
    }

    // Toggle TomTom Traffic Flow layers & dynamically emphasize/dim selected category at 60fps in GPU
    LaunchedEffect(mapLibreMap, styleReadyVersion, showTrafficOverlay, selectedTrafficCategory) {
        val style = mapLibreMap?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        updateTrafficCategoryStyling(style, selectedTrafficCategory, showTrafficOverlay)
        updateIncidentSource(style, latestIncidents, latestSelectedIncidentId, showTrafficOverlay, selectedTrafficCategory)
    }

    // Update routes & destination pin whenever route selection changes
    LaunchedEffect(mapLibreMap, styleReadyVersion, routeOptions, selectedRouteIndex) {
        val style = mapLibreMap?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        updateRouteSources(style, routeOptions, selectedRouteIndex)
    }

    // Update live TomTom incident markers whenever incidents or selection change
    LaunchedEffect(mapLibreMap, styleReadyVersion, incidents, selectedIncidentId, showTrafficOverlay, selectedTrafficCategory) {
        val style = mapLibreMap?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        updateIncidentSource(style, incidents, selectedIncidentId, showTrafficOverlay, selectedTrafficCategory)
    }

    // Update OSM speed cameras & community report markers
    LaunchedEffect(mapLibreMap, styleReadyVersion, enforcementMarkers, selectedCameraId, showCamerasLayer) {
        val style = mapLibreMap?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val vis = if (showCamerasLayer) Property.VISIBLE else Property.NONE
        style.getLayer(LAYER_CAMERA_HALO)?.setProperties(PropertyFactory.visibility(vis))
        style.getLayer(LAYER_CAMERA_PIN)?.setProperties(PropertyFactory.visibility(vis))
        style.getLayer(LAYER_CAMERA_CORE)?.setProperties(PropertyFactory.visibility(vis))
        updateCameraSource(style, enforcementMarkers, selectedCameraId, showCamerasLayer)
    }

    // Update Stage 4 Long-Trip Fuel & EV Charger corridor markers
    LaunchedEffect(mapLibreMap, styleReadyVersion, corridorStops) {
        val style = mapLibreMap?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        updateCorridorStopsSource(style, corridorStops)
    }

    // Update Selected Place Preview Pin & fly smoothly to building/street zoom 16.5
    LaunchedEffect(mapLibreMap, styleReadyVersion, selectedPlacePreview) {
        val style = mapLibreMap?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        updateSelectedPlaceSource(style, selectedPlacePreview)
    }

    LaunchedEffect(mapLibreMap, placePreviewNonce) {
        if (placePreviewNonce == 0) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val place = selectedPlacePreview ?: return@LaunchedEffect
        if (!place.hasCoordinates) return@LaunchedEffect
        val pos = CameraPosition.Builder()
            .target(LatLng(place.latitude, place.longitude))
            .zoom(16.5)
            .tilt(0.0)
            .bearing(0.0)
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 700)
    }

    // Update highlighted traffic stretch & smoothly animate camera to it
    LaunchedEffect(mapLibreMap, styleReadyVersion, highlightedSegment) {
        val style = mapLibreMap?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        updateHighlightSegmentSource(style, highlightedSegment)
    }

    LaunchedEffect(mapLibreMap, highlightSegmentNonce) {
        if (highlightSegmentNonce == 0) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val seg = highlightedSegment ?: return@LaunchedEffect
        if (seg.polyline.size >= 2) {
            val builder = LatLngBounds.Builder()
            seg.polyline.forEach { pt -> builder.include(LatLng(pt.latitude, pt.longitude)) }
            val bounds = runCatching { builder.build() }.getOrNull()
            if (bounds != null && (bounds.latitudeSpan > 0.0004 || bounds.longitudeSpan > 0.0004)) {
                map.animateCamera(
                    CameraUpdateFactory.newLatLngBounds(bounds, 140, 260, 140, 440),
                    650
                )
                return@LaunchedEffect
            }
        }
        val pos = CameraPosition.Builder()
            .target(LatLng(seg.midpoint.latitude, seg.midpoint.longitude))
            .zoom(15.2)
            .tilt(0.0)
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 650)
    }

    // Update GPS puck & 3D navigation follow camera
    LaunchedEffect(mapLibreMap, styleReadyVersion, driverLocation, isNavigating) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val style = map.style
        if (style != null && style.isFullyLoaded) {
            updateUserLocationSource(style, driverLocation)
        }
        if (isNavigating && driverLocation != null) {
            val navCamera = CameraPosition.Builder()
                .target(LatLng(driverLocation.latitude, driverLocation.longitude))
                .zoom(16.5)
                .tilt(52.0)
                .bearing(driverLocation.bearingDegrees.toDouble())
                .build()
            map.animateCamera(CameraUpdateFactory.newCameraPosition(navCamera), 650)
        }
    }

    // Recenter camera on GPS lock or user tap
    LaunchedEffect(mapLibreMap, recenterNonce) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val target = driverLocation?.toLatLng() ?: mapCenter
        val pos = CameraPosition.Builder()
            .target(LatLng(target.latitude, target.longitude))
            .zoom(if (isNavigating) 16.5 else 13.5)
            .tilt(if (isNavigating) 52.0 else 0.0)
            .bearing(if (isNavigating && driverLocation != null) driverLocation.bearingDegrees.toDouble() else 0.0)
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 600)
    }

    // Focus camera on a selected incident or point of interest
    LaunchedEffect(mapLibreMap, focusPointNonce) {
        if (focusPointNonce == 0 || focusPoint == null) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val pos = CameraPosition.Builder()
            .target(LatLng(focusPoint.latitude, focusPoint.longitude))
            .zoom(14.8)
            .tilt(0.0)
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 600)
    }

    // Fit bounds around active route when a new destination is routed
    LaunchedEffect(mapLibreMap, cameraFitNonce) {
        if (cameraFitNonce == 0) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val active = routeOptions.getOrNull(selectedRouteIndex) ?: routeOptions.firstOrNull() ?: return@LaunchedEffect
        if (active.polylinePoints.size >= 2) {
            val boundsBuilder = LatLngBounds.Builder()
            active.polylinePoints.forEach { pt ->
                boundsBuilder.include(LatLng(pt.latitude, pt.longitude))
            }
            runCatching {
                map.animateCamera(
                    CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 120, 280, 120, 460),
                    750
                )
            }
        }
    }

    AndroidView(
        factory = {
            mapView.apply {
                getMapAsync { map ->
                    map.uiSettings.apply {
                        isCompassEnabled = false
                        isAttributionEnabled = false
                        isLogoEnabled = false
                        isRotateGesturesEnabled = true
                        isTiltGesturesEnabled = true
                    }
                    // Initial camera centered on Delhi until GPS lock
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(LatLngPoint.DELHI_CENTER.latitude, LatLngPoint.DELHI_CENTER.longitude))
                        .zoom(12.6)
                        .build()

                    // Notify ViewModel when camera stops moving (debounced 800ms in ViewModel)
                    map.addOnCameraIdleListener {
                        captureAndEmitViewport(map, true)
                    }

                    // Hit-test incident markers first, then alternative/primary route polylines
                    map.addOnMapClickListener { latLng ->
                        val screenPt = map.projection.toScreenLocation(latLng)
                        val hitRect = RectF(
                            screenPt.x - 28f,
                            screenPt.y - 28f,
                            screenPt.x + 28f,
                            screenPt.y + 28f
                        )
                        val cameraFeatures = map.queryRenderedFeatures(
                            hitRect,
                            LAYER_CAMERA_CORE,
                            LAYER_CAMERA_PIN,
                            LAYER_CAMERA_HALO
                        )
                        val tappedCamera = cameraFeatures.firstOrNull()
                        if (tappedCamera != null && tappedCamera.hasProperty("cameraId")) {
                            val id = tappedCamera.getStringProperty("cameraId")
                            latestOnCameraTapped(id)
                            return@addOnMapClickListener true
                        }

                        val incidentFeatures = map.queryRenderedFeatures(
                            hitRect,
                            LAYER_INCIDENT_PIN,
                            LAYER_INCIDENT_HALO
                        )
                        val tappedIncident = incidentFeatures.firstOrNull()
                        if (tappedIncident != null && tappedIncident.hasProperty("incidentId")) {
                            val id = tappedIncident.getStringProperty("incidentId")
                            latestOnIncidentTapped(id)
                            return@addOnMapClickListener true
                        }

                        val routeFeatures = map.queryRenderedFeatures(
                            hitRect,
                            LAYER_ALT_ROUTES,
                            LAYER_PRIMARY_ROUTE
                        )
                        val tappedRoute = routeFeatures.firstOrNull()
                        if (tappedRoute != null && tappedRoute.hasProperty("routeIndex")) {
                            val idx = tappedRoute.getNumberProperty("routeIndex").toInt()
                            latestOnRouteTapped(idx)
                            true
                        } else {
                            false
                        }
                    }

                    mapLibreMap = map
                }
            }
        },
        modifier = modifier
    )
}

private fun ensureOverlayLayers(
    style: Style,
    showTrafficOverlay: Boolean,
    selectedCategory: TrafficCategory?,
    showCamerasLayer: Boolean
) {
    val trafficVis = if (showTrafficOverlay) Property.VISIBLE else Property.NONE
    val cameraVis = if (showCamerasLayer) Property.VISIBLE else Property.NONE

    if (ApiKeys.isTomTomConfigured()) {
        // 1A. Subtle TomTom Traffic Flow Raster fallback layer (hidden whenever a category filter dims others)
        if (style.getSource(SOURCE_TRAFFIC_RASTER) == null) {
            val rasterUrl =
                "https://api.tomtom.com/traffic/map/4/tile/flow/relative/{z}/{x}/{y}.png?key=${ApiKeys.tomtomKey}"
            val rasterTiles = TileSet("2.2.0", rasterUrl).apply {
                minZoom = 6f
                maxZoom = 19f
            }
            style.addSource(RasterSource(SOURCE_TRAFFIC_RASTER, rasterTiles, 256))
        }
        if (style.getLayer(LAYER_TRAFFIC_RASTER) == null) {
            style.addLayer(
                RasterLayer(LAYER_TRAFFIC_RASTER, SOURCE_TRAFFIC_RASTER).withProperties(
                    PropertyFactory.rasterOpacity(if (selectedCategory == null) 0.28f else 0.0f),
                    PropertyFactory.visibility(trafficVis)
                )
            )
        }

        // 1B. TomTom Traffic Flow Vector Tiles (queryable segment speed ratio properties + GPU category dimming)
        if (style.getSource(SOURCE_TRAFFIC_VECTOR) == null) {
            val vectorUrl =
                "https://api.tomtom.com/traffic/map/4/tile/flow/relative/{z}/{x}/{y}.pbf?key=${ApiKeys.tomtomKey}"
            val vectorTiles = TileSet("2.2.0", vectorUrl).apply {
                minZoom = 8f
                maxZoom = 19f
            }
            style.addSource(VectorSource(SOURCE_TRAFFIC_VECTOR, vectorTiles))
        }
        if (style.getLayer(LAYER_TRAFFIC_VECTOR) == null) {
            style.addLayer(
                LineLayer(LAYER_TRAFFIC_VECTOR, SOURCE_TRAFFIC_VECTOR)
                    .withSourceLayer(TOMTOM_FLOW_SOURCE_LAYER)
                    .withProperties(
                        PropertyFactory.lineColor(buildCategoryColorExpression()),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                        PropertyFactory.visibility(trafficVis)
                    )
            )
        }
        updateTrafficCategoryStyling(style, selectedCategory, showTrafficOverlay)
    }

    // 2. GeoJSON overlay sources
    if (style.getSource(SOURCE_ALT_ROUTES) == null) {
        style.addSource(GeoJsonSource(SOURCE_ALT_ROUTES, emptyFeatureCollection()))
    }
    if (style.getSource(SOURCE_PRIMARY_ROUTE) == null) {
        style.addSource(GeoJsonSource(SOURCE_PRIMARY_ROUTE, emptyFeatureCollection()))
    }
    if (style.getSource(SOURCE_HIGHLIGHT_SEGMENT) == null) {
        style.addSource(GeoJsonSource(SOURCE_HIGHLIGHT_SEGMENT, emptyFeatureCollection()))
    }
    if (style.getSource(SOURCE_INCIDENTS) == null) {
        style.addSource(GeoJsonSource(SOURCE_INCIDENTS, emptyFeatureCollection()))
    }
    if (style.getSource(SOURCE_CAMERAS) == null) {
        style.addSource(GeoJsonSource(SOURCE_CAMERAS, emptyFeatureCollection()))
    }
    if (style.getSource(SOURCE_CORRIDOR_STOPS) == null) {
        style.addSource(GeoJsonSource(SOURCE_CORRIDOR_STOPS, emptyFeatureCollection()))
    }
    if (style.getSource(SOURCE_MARKERS) == null) {
        style.addSource(GeoJsonSource(SOURCE_MARKERS, emptyFeatureCollection()))
    }
    if (style.getSource(SOURCE_SELECTED_PLACE) == null) {
        style.addSource(GeoJsonSource(SOURCE_SELECTED_PLACE, emptyFeatureCollection()))
    }
    if (style.getSource(SOURCE_USER_LOC) == null) {
        style.addSource(GeoJsonSource(SOURCE_USER_LOC, emptyFeatureCollection()))
    }

    // 3. Route polyline layers
    if (style.getLayer(LAYER_ALT_ROUTES) == null) {
        style.addLayer(
            LineLayer(LAYER_ALT_ROUTES, SOURCE_ALT_ROUTES).withProperties(
                PropertyFactory.lineColor(AndroidColor.parseColor("#64748B")),
                PropertyFactory.lineWidth(6.5f),
                PropertyFactory.lineOpacity(0.74f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    if (style.getLayer(LAYER_PRIMARY_CASING) == null) {
        style.addLayer(
            LineLayer(LAYER_PRIMARY_CASING, SOURCE_PRIMARY_ROUTE).withProperties(
                PropertyFactory.lineColor(AndroidColor.parseColor("#070B14")),
                PropertyFactory.lineWidth(12f),
                PropertyFactory.lineOpacity(0.85f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    if (style.getLayer(LAYER_PRIMARY_ROUTE) == null) {
        style.addLayer(
            LineLayer(LAYER_PRIMARY_ROUTE, SOURCE_PRIMARY_ROUTE).withProperties(
                PropertyFactory.lineColor(Expression.get("color")),
                PropertyFactory.lineWidth(7.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    // 4. Highlighted Traffic Stretch Overlay (from Category List tap)
    if (style.getLayer(LAYER_HIGHLIGHT_HALO) == null) {
        style.addLayer(
            LineLayer(LAYER_HIGHLIGHT_HALO, SOURCE_HIGHLIGHT_SEGMENT).withProperties(
                PropertyFactory.lineColor(Expression.get("color")),
                PropertyFactory.lineWidth(16f),
                PropertyFactory.lineOpacity(0.36f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(LAYER_HIGHLIGHT_LINE) == null) {
        style.addLayer(
            LineLayer(LAYER_HIGHLIGHT_LINE, SOURCE_HIGHLIGHT_SEGMENT).withProperties(
                PropertyFactory.lineColor(Expression.get("color")),
                PropertyFactory.lineWidth(7.5f),
                PropertyFactory.lineOpacity(1.0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(LAYER_HIGHLIGHT_DOT) == null) {
        style.addLayer(
            CircleLayer(LAYER_HIGHLIGHT_DOT, SOURCE_HIGHLIGHT_SEGMENT)
                .withFilter(Expression.eq(Expression.geometryType(), Expression.literal("Point")))
                .withProperties(
                    PropertyFactory.circleRadius(12f),
                    PropertyFactory.circleColor(Expression.get("color")),
                    PropertyFactory.circleStrokeWidth(3f),
                    PropertyFactory.circleStrokeColor(AndroidColor.WHITE)
                )
        )
    }

    // 5. Live TomTom Traffic Incident Markers (tap-to-expand)
    if (style.getLayer(LAYER_INCIDENT_HALO) == null) {
        style.addLayer(
            CircleLayer(LAYER_INCIDENT_HALO, SOURCE_INCIDENTS).withProperties(
                PropertyFactory.circleRadius(Expression.get("haloRadius")),
                PropertyFactory.circleColor(Expression.get("color")),
                PropertyFactory.circleOpacity(Expression.get("haloOpacity")),
                PropertyFactory.visibility(trafficVis)
            )
        )
    }

    if (style.getLayer(LAYER_INCIDENT_PIN) == null) {
        style.addLayer(
            CircleLayer(LAYER_INCIDENT_PIN, SOURCE_INCIDENTS).withProperties(
                PropertyFactory.circleRadius(Expression.get("pinRadius")),
                PropertyFactory.circleColor(Expression.get("color")),
                PropertyFactory.circleOpacity(Expression.get("pinOpacity")),
                PropertyFactory.circleStrokeWidth(2.5f),
                PropertyFactory.circleStrokeColor(AndroidColor.parseColor("#070B14")),
                PropertyFactory.visibility(trafficVis)
            )
        )
    }

    // 5B. Speed Cameras & Community Enforcement Markers (OSM Overpass + Community)
    if (style.getLayer(LAYER_CAMERA_HALO) == null) {
        style.addLayer(
            CircleLayer(LAYER_CAMERA_HALO, SOURCE_CAMERAS).withProperties(
                PropertyFactory.circleRadius(Expression.get("haloRadius")),
                PropertyFactory.circleColor(Expression.get("color")),
                PropertyFactory.circleOpacity(0.26f),
                PropertyFactory.visibility(cameraVis)
            )
        )
    }
    if (style.getLayer(LAYER_CAMERA_PIN) == null) {
        style.addLayer(
            CircleLayer(LAYER_CAMERA_PIN, SOURCE_CAMERAS).withProperties(
                PropertyFactory.circleRadius(Expression.get("pinRadius")),
                PropertyFactory.circleColor(AndroidColor.parseColor("#0B101D")),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor(Expression.get("color")),
                PropertyFactory.visibility(cameraVis)
            )
        )
    }
    if (style.getLayer(LAYER_CAMERA_CORE) == null) {
        style.addLayer(
            CircleLayer(LAYER_CAMERA_CORE, SOURCE_CAMERAS).withProperties(
                PropertyFactory.circleRadius(Expression.get("coreRadius")),
                PropertyFactory.circleColor(Expression.get("color")),
                PropertyFactory.visibility(cameraVis)
            )
        )
    }

    // 5C. Stage 4 Highway Fuel & EV Charger Corridor Stops
    if (style.getLayer(LAYER_CORRIDOR_STOPS) == null) {
        style.addLayer(
            CircleLayer(LAYER_CORRIDOR_STOPS, SOURCE_CORRIDOR_STOPS).withProperties(
                PropertyFactory.circleRadius(7.0f),
                PropertyFactory.circleColor(Expression.get("color")),
                PropertyFactory.circleStrokeWidth(2.5f),
                PropertyFactory.circleStrokeColor(AndroidColor.parseColor("#0B101D"))
            )
        )
    }

    // 6. Destination Pin
    if (style.getLayer(LAYER_DEST_HALO) == null) {
        style.addLayer(
            CircleLayer(LAYER_DEST_HALO, SOURCE_MARKERS).withProperties(
                PropertyFactory.circleRadius(14f),
                PropertyFactory.circleColor(AndroidColor.parseColor("#FF3D57")),
                PropertyFactory.circleOpacity(0.28f)
            )
        )
    }

    if (style.getLayer(LAYER_DEST_PIN) == null) {
        style.addLayer(
            CircleLayer(LAYER_DEST_PIN, SOURCE_MARKERS).withProperties(
                PropertyFactory.circleRadius(7.5f),
                PropertyFactory.circleColor(AndroidColor.parseColor("#FF3D57")),
                PropertyFactory.circleStrokeWidth(2.5f),
                PropertyFactory.circleStrokeColor(AndroidColor.WHITE)
            )
        )
    }

    // 6b. Selected Place Preview Pin (high-visibility cyan/emerald pin when inspecting a searched place)
    if (style.getLayer(LAYER_SELECTED_PLACE_HALO) == null) {
        style.addLayer(
            CircleLayer(LAYER_SELECTED_PLACE_HALO, SOURCE_SELECTED_PLACE).withProperties(
                PropertyFactory.circleRadius(24f),
                PropertyFactory.circleColor(AndroidColor.parseColor("#00E5FF")),
                PropertyFactory.circleOpacity(0.22f)
            )
        )
    }
    if (style.getLayer(LAYER_SELECTED_PLACE_RING) == null) {
        style.addLayer(
            CircleLayer(LAYER_SELECTED_PLACE_RING, SOURCE_SELECTED_PLACE).withProperties(
                PropertyFactory.circleRadius(13f),
                PropertyFactory.circleColor(AndroidColor.parseColor("#00E676")),
                PropertyFactory.circleOpacity(0.35f),
                PropertyFactory.circleStrokeWidth(2f),
                PropertyFactory.circleStrokeColor(AndroidColor.parseColor("#00E5FF"))
            )
        )
    }
    if (style.getLayer(LAYER_SELECTED_PLACE_PIN) == null) {
        style.addLayer(
            CircleLayer(LAYER_SELECTED_PLACE_PIN, SOURCE_SELECTED_PLACE).withProperties(
                PropertyFactory.circleRadius(8.5f),
                PropertyFactory.circleColor(AndroidColor.parseColor("#00E5FF")),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor(AndroidColor.WHITE)
            )
        )
    }

    // 7. User GPS Location Puck
    if (style.getLayer(LAYER_USER_HALO) == null) {
        style.addLayer(
            CircleLayer(LAYER_USER_HALO, SOURCE_USER_LOC).withProperties(
                PropertyFactory.circleRadius(18f),
                PropertyFactory.circleColor(AndroidColor.parseColor("#00E5FF")),
                PropertyFactory.circleOpacity(0.24f)
            )
        )
    }

    if (style.getLayer(LAYER_USER_DOT) == null) {
        style.addLayer(
            CircleLayer(LAYER_USER_DOT, SOURCE_USER_LOC).withProperties(
                PropertyFactory.circleRadius(7.5f),
                PropertyFactory.circleColor(AndroidColor.parseColor("#00E5FF")),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor(AndroidColor.WHITE)
            )
        )
    }
}

private fun trafficRatioExpression(): Expression =
    Expression.coalesce(
        Expression.toNumber(Expression.get("traffic_level")),
        Expression.literal(1.0)
    )

private fun isRoadClosureExpression(): Expression =
    Expression.eq(Expression.get("road_closure"), Expression.literal(true))

private fun matchesCategoryExpression(category: TrafficCategory): Expression {
    val ratio = trafficRatioExpression()
    val closed = isRoadClosureExpression()
    val notClosed = Expression.not(closed)
    return when (category) {
        TrafficCategory.STANDSTILL -> Expression.any(
            closed,
            Expression.lt(ratio, Expression.literal(TrafficCategoryConfig.HEAVY_MIN_RATIO))
        )
        TrafficCategory.HEAVY -> Expression.all(
            notClosed,
            Expression.gte(ratio, Expression.literal(TrafficCategoryConfig.HEAVY_MIN_RATIO)),
            Expression.lt(ratio, Expression.literal(TrafficCategoryConfig.MODERATE_MIN_RATIO))
        )
        TrafficCategory.MODERATE -> Expression.all(
            notClosed,
            Expression.gte(ratio, Expression.literal(TrafficCategoryConfig.MODERATE_MIN_RATIO)),
            Expression.lt(ratio, Expression.literal(TrafficCategoryConfig.FREE_MIN_RATIO))
        )
        TrafficCategory.FREE -> Expression.all(
            notClosed,
            Expression.gte(ratio, Expression.literal(TrafficCategoryConfig.FREE_MIN_RATIO))
        )
    }
}

private fun buildCategoryColorExpression(): Expression = Expression.switchCase(
    matchesCategoryExpression(TrafficCategory.STANDSTILL), Expression.literal(TrafficCategory.STANDSTILL.hexColor),
    matchesCategoryExpression(TrafficCategory.HEAVY), Expression.literal(TrafficCategory.HEAVY.hexColor),
    matchesCategoryExpression(TrafficCategory.MODERATE), Expression.literal(TrafficCategory.MODERATE.hexColor),
    Expression.literal(TrafficCategory.FREE.hexColor)
)

private fun updateTrafficCategoryStyling(
    style: Style,
    selectedCategory: TrafficCategory?,
    showTrafficOverlay: Boolean
) {
    val vis = if (showTrafficOverlay) Property.VISIBLE else Property.NONE
    style.getLayer(LAYER_TRAFFIC_RASTER)?.setProperties(
        PropertyFactory.visibility(vis),
        PropertyFactory.rasterOpacity(if (selectedCategory == null) 0.28f else 0.0f)
    )
    style.getLayer(LAYER_INCIDENT_HALO)?.setProperties(PropertyFactory.visibility(vis))
    style.getLayer(LAYER_INCIDENT_PIN)?.setProperties(PropertyFactory.visibility(vis))

    val vectorLayer = style.getLayer(LAYER_TRAFFIC_VECTOR) ?: return
    if (selectedCategory == null) {
        vectorLayer.setProperties(
            PropertyFactory.visibility(vis),
            PropertyFactory.lineOpacity(0.88f),
            PropertyFactory.lineWidth(3.8f)
        )
    } else {
        val matchExpr = matchesCategoryExpression(selectedCategory)
        vectorLayer.setProperties(
            PropertyFactory.visibility(vis),
            PropertyFactory.lineOpacity(
                Expression.switchCase(matchExpr, Expression.literal(1.0f), Expression.literal(0.14f))
            ),
            PropertyFactory.lineWidth(
                Expression.switchCase(matchExpr, Expression.literal(6.4f), Expression.literal(2.0f))
            )
        )
    }
}

private fun extractVisibleVectorFlowFeatures(
    map: MapLibreMap,
    widthPx: Float,
    heightPx: Float
): List<RawVectorFlowFeature> {
    val rendered: List<Feature> = runCatching {
        map.queryRenderedFeatures(RectF(0f, 0f, widthPx, heightPx), LAYER_TRAFFIC_VECTOR)
    }.getOrDefault(emptyList())

    if (rendered.isEmpty()) return emptyList()

    val out = ArrayList<RawVectorFlowFeature>(rendered.size.coerceAtMost(450))
    for (idx in rendered.indices) {
        if (out.size >= 450) break
        val feature = rendered[idx]
        val points = extractPointsFromGeoJsonFeature(feature)
        if (points.size < 2) continue

        val isClosure = feature.hasProperty("road_closure") &&
            runCatching { feature.getBooleanProperty("road_closure") }.getOrDefault(false)

        val explicitCur = if (feature.hasProperty("currentSpeed")) {
            runCatching { feature.getNumberProperty("currentSpeed").toInt() }.getOrNull()
        } else null
        val explicitFree = if (feature.hasProperty("freeFlowSpeed")) {
            runCatching { feature.getNumberProperty("freeFlowSpeed").toInt() }.getOrNull()
        } else null

        val speedRatio = when {
            isClosure -> 0.0
            explicitCur != null && explicitFree != null && explicitFree > 0 ->
                (explicitCur.toDouble() / explicitFree.toDouble()).coerceIn(0.0, 1.0)
            feature.hasProperty("traffic_level") ->
                runCatching { feature.getNumberProperty("traffic_level").toDouble() }
                    .getOrDefault(1.0)
                    .coerceIn(0.0, 1.0)
            else -> 1.0
        }

        val roadType = if (feature.hasProperty("road_type")) {
            runCatching { feature.getStringProperty("road_type") }.getOrDefault("")
        } else ""

        var lenMeters = 0.0
        for (i in 1 until points.size) {
            lenMeters += RouteMath.haversineMeters(points[i - 1], points[i])
        }

        out.add(
            RawVectorFlowFeature(
                id = feature.id() ?: "vec_$idx",
                speedRatio = speedRatio,
                explicitCurrentSpeedKmh = explicitCur,
                explicitFreeFlowSpeedKmh = explicitFree,
                isRoadClosure = isClosure,
                roadType = roadType,
                points = points,
                lengthMeters = lenMeters.roundToInt().coerceAtLeast(40)
            )
        )
    }
    return out
}

private fun extractPointsFromGeoJsonFeature(feature: Feature): List<LatLngPoint> {
    return when (val geom = feature.geometry()) {
        is LineString -> geom.coordinates().map { LatLngPoint(it.latitude(), it.longitude()) }
        is MultiLineString -> geom.coordinates().firstOrNull()
            ?.map { LatLngPoint(it.latitude(), it.longitude()) }
            .orEmpty()
        else -> emptyList()
    }
}

private fun updateHighlightSegmentSource(
    style: Style,
    segment: LiveTrafficSegment?
) {
    val features = JSONArray()
    if (segment != null) {
        val hexColor = segment.category.hexColor
        if (segment.polyline.size >= 2) {
            val coords = JSONArray()
            segment.polyline.forEach { pt ->
                coords.put(JSONArray().put(pt.longitude).put(pt.latitude))
            }
            features.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("properties", JSONObject().put("color", hexColor))
                    put(
                        "geometry",
                        JSONObject().apply {
                            put("type", "LineString")
                            put("coordinates", coords)
                        }
                    )
                }
            )
        }
        // Always include midpoint dot for visual anchor
        features.put(
            JSONObject().apply {
                put("type", "Feature")
                put("properties", JSONObject().put("color", hexColor))
                put(
                    "geometry",
                    JSONObject().apply {
                        put("type", "Point")
                        put(
                            "coordinates",
                            JSONArray().put(segment.midpoint.longitude).put(segment.midpoint.latitude)
                        )
                    }
                )
            }
        )
    }
    (style.getSource(SOURCE_HIGHLIGHT_SEGMENT) as? GeoJsonSource)?.setGeoJson(
        JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    )
}

private fun updateIncidentSource(
    style: Style,
    incidents: List<TrafficIncident>,
    selectedIncidentId: String?,
    showTrafficOverlay: Boolean,
    selectedCategory: TrafficCategory?
) {
    val features = JSONArray()
    if (showTrafficOverlay) {
        incidents.forEach { inc ->
            val isSelected = inc.id == selectedIncidentId
            val incCategory = when {
                inc.category.code == 8 || inc.magnitudeOfDelay >= 4 -> TrafficCategory.STANDSTILL
                inc.magnitudeOfDelay == 3 || inc.delaySeconds >= 480 -> TrafficCategory.HEAVY
                inc.magnitudeOfDelay in 1..2 || inc.delaySeconds >= 60 -> TrafficCategory.MODERATE
                else -> TrafficCategory.FREE
            }
            val emphasized = selectedCategory == null || selectedCategory == incCategory || isSelected
            val pinRadius = when {
                isSelected -> 11.0
                !emphasized -> 5.0
                inc.distanceAlongRouteMeters != null -> 8.5
                else -> 6.5
            }
            val haloRadius = when {
                isSelected -> 21.0
                !emphasized -> 8.0
                inc.distanceAlongRouteMeters != null -> 15.0
                else -> 12.0
            }
            features.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put(
                        "properties",
                        JSONObject().apply {
                            put("incidentId", inc.id)
                            put("color", inc.trafficLevel.hexColor)
                            put("pinRadius", pinRadius)
                            put("haloRadius", haloRadius)
                            put("pinOpacity", if (emphasized) 1.0 else 0.22)
                            put("haloOpacity", if (emphasized) 0.30 else 0.08)
                        }
                    )
                    put(
                        "geometry",
                        JSONObject().apply {
                            put("type", "Point")
                            put(
                                "coordinates",
                                JSONArray()
                                    .put(inc.position.longitude)
                                    .put(inc.position.latitude)
                            )
                        }
                    )
                }
            )
        }
    }
    (style.getSource(SOURCE_INCIDENTS) as? GeoJsonSource)?.setGeoJson(
        JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    )
}

private fun updateCameraSource(
    style: Style,
    markers: List<EnforcementMarker>,
    selectedCameraId: String?,
    showCamerasLayer: Boolean
) {
    val features = JSONArray()
    if (showCamerasLayer) {
        markers.forEach { marker ->
            val isSelected = marker.id == selectedCameraId
            val pinRadius = when {
                isSelected -> 12.0
                marker.isCommunityReport -> 9.0
                else -> 8.0
            }
            val haloRadius = when {
                isSelected -> 23.0
                marker.isCommunityReport -> 16.5
                else -> 14.0
            }
            val coreRadius = if (isSelected) 4.8 else 3.5
            features.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put(
                        "properties",
                        JSONObject().apply {
                            put("cameraId", marker.id)
                            put("color", marker.type.hexColor)
                            put("pinRadius", pinRadius)
                            put("haloRadius", haloRadius)
                            put("coreRadius", coreRadius)
                        }
                    )
                    put(
                        "geometry",
                        JSONObject().apply {
                            put("type", "Point")
                            put(
                                "coordinates",
                                JSONArray()
                                    .put(marker.longitude)
                                    .put(marker.latitude)
                            )
                        }
                    )
                }
            )
        }
    }
    (style.getSource(SOURCE_CAMERAS) as? GeoJsonSource)?.setGeoJson(
        JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    )
}

private fun updateCorridorStopsSource(
    style: Style,
    stops: List<HighwayCorridorStop>
) {
    val features = JSONArray()
    stops.forEach { stop ->
        features.put(
            JSONObject().apply {
                put("type", "Feature")
                put(
                    "properties",
                    JSONObject().apply {
                        put("stopId", stop.id)
                        put("color", stop.category.hexColor)
                    }
                )
                put(
                    "geometry",
                    JSONObject().apply {
                        put("type", "Point")
                        put(
                            "coordinates",
                            JSONArray()
                                .put(stop.longitude)
                                .put(stop.latitude)
                        )
                    }
                )
            }
        )
    }
    (style.getSource(SOURCE_CORRIDOR_STOPS) as? GeoJsonSource)?.setGeoJson(
        JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    )
}

private fun updateRouteSources(
    style: Style,
    routes: List<RouteOption>,
    selectedIndex: Int
) {
    val altFeatures = JSONArray()
    val primaryFeatures = JSONArray()
    val markerFeatures = JSONArray()

    routes.forEachIndexed { idx, route ->
        if (route.polylinePoints.size < 2) return@forEachIndexed
        val coords = JSONArray()
        route.polylinePoints.forEach { pt ->
            coords.put(JSONArray().put(pt.longitude).put(pt.latitude))
        }
        val feature = JSONObject().apply {
            put("type", "Feature")
            put(
                "properties",
                JSONObject().apply {
                    put("routeIndex", idx)
                    put("color", route.trafficLevel.hexColor)
                }
            )
            put(
                "geometry",
                JSONObject().apply {
                    put("type", "LineString")
                    put("coordinates", coords)
                }
            )
        }
        if (idx == selectedIndex) {
            primaryFeatures.put(feature)
            markerFeatures.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("properties", JSONObject())
                    put(
                        "geometry",
                        JSONObject().apply {
                            put("type", "Point")
                            put(
                                "coordinates",
                                JSONArray()
                                    .put(route.destination.longitude)
                                    .put(route.destination.latitude)
                            )
                        }
                    )
                }
            )
        } else {
            altFeatures.put(feature)
        }
    }

    (style.getSource(SOURCE_ALT_ROUTES) as? GeoJsonSource)?.setGeoJson(
        JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", altFeatures)
        }.toString()
    )
    (style.getSource(SOURCE_PRIMARY_ROUTE) as? GeoJsonSource)?.setGeoJson(
        JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", primaryFeatures)
        }.toString()
    )
    (style.getSource(SOURCE_MARKERS) as? GeoJsonSource)?.setGeoJson(
        JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", markerFeatures)
        }.toString()
    )
}

private fun updateSelectedPlaceSource(style: Style, place: GeocodingPlace?) {
    val features = JSONArray()
    if (place != null && place.hasCoordinates) {
        features.put(
            JSONObject().apply {
                put("type", "Feature")
                put("properties", JSONObject().put("name", place.name))
                put(
                    "geometry",
                    JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(place.longitude).put(place.latitude))
                    }
                )
            }
        )
    }
    (style.getSource(SOURCE_SELECTED_PLACE) as? GeoJsonSource)?.setGeoJson(
        JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    )
}

private fun updateUserLocationSource(style: Style, location: DriverLocation?) {
    val features = JSONArray()
    if (location != null) {
        features.put(
            JSONObject().apply {
                put("type", "Feature")
                put("properties", JSONObject())
                put(
                    "geometry",
                    JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(location.longitude).put(location.latitude))
                    }
                )
            }
        )
    }
    (style.getSource(SOURCE_USER_LOC) as? GeoJsonSource)?.setGeoJson(
        JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    )
}

private fun emptyFeatureCollection(): String = """{"type":"FeatureCollection","features":[]}"""
