package com.example.ui.cockpit

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAlert
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.billing.ProFeature
import com.example.data.config.BrandConfig
import com.example.data.model.LatLngPoint
import com.example.data.model.MapStyleOption
import com.example.data.model.PlaceCategory
import com.example.data.model.PlanTier
import com.example.data.model.RouteOption
import com.example.service.RouteMath
import com.example.ui.auth.findActivity
import com.example.ui.plan.PaymentsSoonSheet
import com.example.ui.plan.ProFeatureGateSheet
import com.example.ui.plan.ProfileSettingsSheet
import com.example.ui.plan.UserAvatarCircle
import com.example.ui.plan.usePlan
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.CockpitSurfaceOutline
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TabularHeadlineStyle
import com.example.ui.theme.TabularLabelStyle
import com.example.ui.theme.TrafficHeavy
import com.example.ui.theme.TrafficSlow
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.delay

@Composable
fun CockpitScreen(
    viewModel: CockpitViewModel,
    currentUser: FirebaseUser?,
    isSigningIn: Boolean,
    authErrorMessage: String?,
    onDismissAuthError: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onSignOutClick: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val planAccess = usePlan(state.planSnapshot)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showStylePicker by remember { mutableStateOf(false) }

    // Pause live auto-refresh when app is backgrounded
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onAppForegroundChanged(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.onAppForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Foreground location permission launcher (least-privilege fine + coarse)
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(granted)
    }

    LaunchedEffect(Unit) {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            viewModel.onLocationPermissionResult(true)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // Auto-dismiss transient toast banners
    LaunchedEffect(state.statusBannerMessage) {
        if (state.statusBannerMessage != null) {
            delay(3200L)
            viewModel.dismissStatusBanner()
        }
    }

    LaunchedEffect(authErrorMessage) {
        if (authErrorMessage != null) {
            delay(4000L)
            onDismissAuthError()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Full-screen Mapbox-styled MapLibre GL Native Map + Live TomTom Vector/Raster Traffic & Incidents
        RoadPulseMapView(
            mapStyleOption = state.mapStyle,
            isDarkCockpit = state.isDarkCockpit,
            showTrafficOverlay = state.showTrafficOverlay,
            selectedTrafficCategory = state.selectedTrafficCategory,
            highlightedSegment = state.highlightedTrafficSegment,
            highlightSegmentNonce = state.highlightSegmentNonce,
            viewportQueryNonce = state.viewportQueryNonce,
            mapCenter = state.mapCenter,
            recenterNonce = state.recenterNonce,
            cameraFitNonce = state.cameraFitNonce,
            focusPoint = state.focusPoint,
            focusPointNonce = state.focusPointNonce,
            driverLocation = state.driverLocation,
            routeOptions = state.routeOptions,
            selectedRouteIndex = state.selectedRouteIndex,
            incidents = state.liveIncidents,
            selectedIncidentId = state.selectedIncident?.id,
            showCamerasLayer = state.showCamerasLayer,
            enforcementMarkers = state.allEnforcementMarkers,
            selectedCameraId = state.selectedEnforcementMarker?.id,
            corridorStops = state.corridorStops,
            selectedPlacePreview = state.selectedPlacePreview,
            placePreviewNonce = state.placePreviewNonce,
            isNavigating = state.isNavigating,
            onRouteTapped = { index -> viewModel.selectRouteOption(index, planAccess.isPro) },
            onIncidentTapped = { incidentId -> viewModel.onIncidentMarkerTapped(incidentId) },
            onCameraTapped = { cameraId -> viewModel.onCameraMarkerTapped(cameraId) },
            onViewportTrafficSnapshot = { bounds, features, isUserGesture ->
                viewModel.onViewportTrafficSnapshot(bounds, features, isUserGesture)
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top Overlay (Turn-by-Turn HUD Banner + Traffic Ahead + Pro Camera Alert OR Idle Telemetry Bar)
        if (state.isNavigating && state.activeRoute != null) {
            val activeNavRoute = state.activeRoute!!
            val traveledNavMeters = (activeNavRoute.distanceMeters - (state.navigationProgress?.remainingDistanceMeters ?: activeNavRoute.distanceMeters))
                .coerceAtLeast(0)
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TurnByTurnTopBanner(
                    progress = state.navigationProgress,
                    isRerouting = state.isRerouting,
                    secondsSinceUpdate = state.secondsSinceUpdate,
                    isOnline = state.isOnline,
                    voiceEnabled = state.voiceEnabled,
                    onRepeatVoicePrompt = { viewModel.repeatNextTurnVoicePrompt() }
                )
                VoiceAnnouncementPill(
                    announcement = state.activeVoiceAnnouncement,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
                // Stage 3 Pro: Progressive 1 km -> 500 m -> 200 m Speed Camera & Overspeed Alert Banner
                CameraAlertHudBanner(
                    alert = state.activeCameraAlert,
                    quietMode = state.cameraQuietMode,
                    onToggleQuietMode = { viewModel.toggleCameraQuietMode(planAccess.isPro) },
                    onInspectCamera = { viewModel.selectEnforcementMarker(it) },
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
                // Stage 4 Pro: 2-Hour Driver Fatigue Break Banner
                FatigueBreakBanner(
                    fatigueState = state.fatigueBreakState,
                    onFindRestStop = { viewModel.openLongTripSheet(planAccess.isPro) },
                    onResetTimer = { viewModel.resetFatigueBreakTimer() },
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
                TrafficAheadStrip(
                    route = activeNavRoute,
                    traveledMeters = traveledNavMeters,
                    horizon = state.trafficAheadHorizon,
                    incidents = state.liveIncidents,
                    onSelectHorizon = { viewModel.setTrafficAheadHorizon(it) },
                    onIncidentClick = { viewModel.selectIncident(it) },
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
                IncidentDetailCard(
                    incident = state.selectedIncident,
                    onFocusOnMap = { viewModel.focusOnIncident(it) },
                    onDismiss = { viewModel.dismissSelectedIncident() },
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
                CameraDetailCard(
                    marker = state.selectedEnforcementMarker,
                    referencePoint = state.driverLocation?.toLatLng() ?: state.mapCenter,
                    currentUserId = currentUser?.uid,
                    isVoting = state.isVotingReport,
                    onVote = { marker, confirm -> viewModel.voteCommunityReport(marker, confirm) },
                    onDeleteOwnReport = { viewModel.deleteOwnCommunityReport(it) },
                    onFocusOnMap = { viewModel.focusOnCamera(it) },
                    onDismiss = { viewModel.dismissSelectedCamera() },
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Left: Official RoadPulse brand logo (dark logo on dark cockpit, light logo on day map)
                    val logoBgColor = if (state.isDarkCockpit) Color(0xFF0B1220) else Color.White
                    val logoBorderColor = if (state.isDarkCockpit) {
                        CockpitSurfaceOutline
                    } else {
                        Color(0xFFD6E0EE)
                    }
                    Surface(
                        color = logoBgColor,
                        shape = RoundedCornerShape(12.dp),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .height(38.dp)
                            .border(1.dp, logoBorderColor, RoundedCornerShape(12.dp))
                            .testTag("topbar_brand_logo")
                    ) {
                        Image(
                            painter = painterResource(
                                if (state.isDarkCockpit) {
                                    R.drawable.roadpulse_logo_dark
                                } else {
                                    R.drawable.roadpulse_logo_light
                                }
                            ),
                            contentDescription = BrandConfig.LOGO_CONTENT_DESCRIPTION,
                            contentScale = ContentScale.FillHeight,
                            modifier = Modifier
                                .height(38.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    // Right: Optional Google Sign-In / User Avatar Chip + Offline Maps + Settings
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (currentUser == null) {
                            if (planAccess.isFirebaseReady) {
                                Surface(
                                    color = CockpitSurface.copy(alpha = 0.94f),
                                    shape = RoundedCornerShape(999.dp),
                                    shadowElevation = 6.dp,
                                    modifier = Modifier
                                        .height(40.dp)
                                        .border(1.dp, PulseCyan.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                                        .clickable(enabled = !isSigningIn, onClick = onSignInWithGoogle)
                                        .testTag("topbar_google_sign_in_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isSigningIn) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                color = PulseCyan,
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Login,
                                                contentDescription = null,
                                                tint = PulseCyan,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Text(
                                            text = "Sign in",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            CockpitCircleAction(
                                icon = Icons.Rounded.Settings,
                                contentDescription = "Open Profile and Settings",
                                tint = Color.White,
                                sizeDp = 42,
                                testTag = "topbar_profile_button",
                                onClick = { viewModel.openProfileSheet() }
                            )
                        } else {
                            // Signed-in user avatar + first name pill
                            val firstName = (currentUser.displayName ?: currentUser.email ?: "Driver")
                                .substringBefore(" ")
                                .substringBefore("@")
                                .take(12)
                            Surface(
                                color = CockpitSurface.copy(alpha = 0.94f),
                                shape = RoundedCornerShape(999.dp),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .height(42.dp)
                                    .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(999.dp))
                                    .clickable { viewModel.openProfileSheet() }
                                    .testTag("topbar_user_profile_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 5.dp, end = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    UserAvatarCircle(user = currentUser, sizeDp = 30)
                                    Text(
                                        text = firstName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Offline Maps button (gated through usePlan())
                        Box {
                            CockpitCircleAction(
                                icon = Icons.Rounded.DownloadForOffline,
                                contentDescription = "Offline Maps",
                                tint = if (planAccess.isPro && state.offlineRegionStatus.cachedRegionCount > 0) {
                                    PulseEmerald
                                } else {
                                    Color.White
                                },
                                sizeDp = 42,
                                testTag = "offline_cache_button",
                                onClick = { viewModel.openOfflineSheet(planAccess.isPro) }
                            )
                            if (!planAccess.isPro) {
                                Surface(
                                    color = TrafficSlow,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                ) {
                                    Text(
                                        text = "PRO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CockpitVoid,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Freshness + Trial Countdown status row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiveFreshnessChip(
                        secondsSinceUpdate = state.secondsSinceUpdate,
                        isOnline = state.isOnline,
                        compact = true
                    )
                    AnimatedVisibility(
                        visible = planAccess.plan == PlanTier.TRIAL && planAccess.isPro && planAccess.trialDaysLeft > 0,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        val days = planAccess.trialDaysLeft
                        val dayLabel = if (days == 1) "1 day left" else "$days days left"
                        Surface(
                            color = CockpitVoid.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .border(1.dp, PulseCyan.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                                .clickable { viewModel.openProfileSheet() }
                                .testTag("trial_countdown_chip")
                        ) {
                            Text(
                                text = "Trial: $dayLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = PulseCyan,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Core Live Traffic Categories Floating Chip Bar (Free for all users)
                LiveTrafficCategoryBar(
                    counts = state.trafficCategoryCounts,
                    selectedCategory = state.selectedTrafficCategory,
                    errorMessage = state.trafficCategoriesError,
                    onCategoryTapped = { cat -> viewModel.onTrafficCategoryTapped(cat) },
                    onRetry = { viewModel.retryTrafficCategories() }
                )

                // Active Highlighted Road Stretch Mini Pill (reopen list or reset filter)
                if (state.selectedTrafficCategory != null && !state.isCategoryListSheetOpen) {
                    val activeCat = state.selectedTrafficCategory!!
                    val highlighted = state.highlightedTrafficSegment
                    Surface(
                        color = CockpitSurface.copy(alpha = 0.95f),
                        shape = RoundedCornerShape(14.dp),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, activeCat.color.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                            .testTag("highlighted_segment_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = categoryIconFor(activeCat),
                                contentDescription = activeCat.label,
                                tint = activeCat.color,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = highlighted?.displayRoadName ?: "${activeCat.label} traffic filter active",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (highlighted != null) {
                                        "${highlighted.currentSpeedKmh} vs ${highlighted.normalSpeedKmh} km/h • ${RouteMath.formatDistance(highlighted.lengthMeters)}"
                                    } else {
                                        "Other categories dimmed on map"
                                    },
                                    style = TabularLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = PulseCyan.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .clickable { viewModel.reopenCategoryListSheet() }
                                    .testTag("reopen_category_list_button")
                            ) {
                                Text(
                                    text = "List",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PulseCyan,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.resetTrafficCategoryFilter() },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("clear_category_filter_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Reset traffic category view",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Offline Banner
                if (!state.isOnline) {
                    Surface(
                        color = TrafficSlow.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.openOfflineSheet(planAccess.isPro) }
                            .testTag("offline_mode_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = CockpitVoid,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.offline_banner),
                                style = MaterialTheme.typography.labelLarge,
                                color = CockpitVoid,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // GPS Permission Prompt Pill
                if (!state.hasLocationPermission) {
                    Surface(
                        color = CockpitSurface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, PulseCyan.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GpsFixed,
                                contentDescription = null,
                                tint = PulseCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Centered on Delhi until GPS lock.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PulseCyan,
                                    contentColor = CockpitVoid
                                ),
                                modifier = Modifier.testTag("enable_gps_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.enable_gps),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Status / Auth Error / Routing Error Toast Banner
                val banner = authErrorMessage ?: state.statusBannerMessage ?: state.routingError
                if (banner != null) {
                    val isErr = authErrorMessage != null || (state.routingError != null && state.statusBannerMessage == null)
                    Surface(
                        color = if (isErr) TrafficHeavy.copy(alpha = 0.94f) else CockpitSurfaceElevated.copy(alpha = 0.95f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (isErr) TrafficHeavy else PulseCyan.copy(alpha = 0.45f),
                                RoundedCornerShape(14.dp)
                            )
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                // Stage 2: "Traffic Ahead" 10-30 km Horizontal Strip when route previewing
                state.activeRoute?.let { previewRoute ->
                    TrafficAheadStrip(
                        route = previewRoute,
                        traveledMeters = 0,
                        horizon = state.trafficAheadHorizon,
                        incidents = state.liveIncidents,
                        onSelectHorizon = { viewModel.setTrafficAheadHorizon(it) },
                        onIncidentClick = { viewModel.selectIncident(it) }
                    )
                }

                // Stage 2: Tap-to-Expand Live TomTom Incident Detail Card
                IncidentDetailCard(
                    incident = state.selectedIncident,
                    onFocusOnMap = { viewModel.focusOnIncident(it) },
                    onDismiss = { viewModel.dismissSelectedIncident() }
                )

                // Stage 3 Pro: Free-drive upcoming speed camera radar banner
                CameraAlertHudBanner(
                    alert = state.activeCameraAlert,
                    quietMode = state.cameraQuietMode,
                    onToggleQuietMode = { viewModel.toggleCameraQuietMode(planAccess.isPro) },
                    onInspectCamera = { viewModel.selectEnforcementMarker(it) }
                )

                VoiceAnnouncementPill(
                    announcement = state.activeVoiceAnnouncement
                )

                // Stage 3 Free: Tap-to-Expand OSM Speed Camera / Community Report Detail Card
                CameraDetailCard(
                    marker = state.selectedEnforcementMarker,
                    referencePoint = state.driverLocation?.toLatLng() ?: state.mapCenter,
                    currentUserId = currentUser?.uid,
                    isVoting = state.isVotingReport,
                    onVote = { marker, confirm -> viewModel.voteCommunityReport(marker, confirm) },
                    onDeleteOwnReport = { viewModel.deleteOwnCommunityReport(it) },
                    onFocusOnMap = { viewModel.focusOnCamera(it) },
                    onDismiss = { viewModel.dismissSelectedCamera() }
                )
            }
        }

        // 3. Speed & Heading Telemetry Panel (left side during navigation)
        if (state.isNavigating) {
            SpeedTelemetryPanel(
                driverLocation = state.driverLocation,
                activeSpeedLimitKmh = state.activeCameraAlert?.marker?.speedLimitKmh,
                isOverspeed = state.activeCameraAlert?.isOverspeed == true,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 158.dp)
            )
        }

        // 4. Right-side Thumb-Reachable Map Controls (Style Switcher + GPS Recenter)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 14.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showStylePicker) {
                Surface(
                    color = CockpitSurface.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier.border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MapStyleOption.entries.forEach { option ->
                            val selected = option == state.mapStyle
                            Surface(
                                color = if (selected) PulseCyan.copy(alpha = 0.2f) else Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .clickable {
                                        viewModel.selectMapStyle(option)
                                        showStylePicker = false
                                    }
                                    .testTag("map_style_option_${option.name.lowercase()}")
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) PulseCyan else Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Live Traffic Flow + Incidents Overlay Toggle (Free)
            Box {
                CockpitCircleAction(
                    icon = Icons.Rounded.Traffic,
                    contentDescription = stringResource(R.string.traffic_overlay_toggle),
                    tint = if (state.showTrafficOverlay) PulseEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    sizeDp = 50,
                    testTag = "traffic_overlay_toggle_button",
                    onClick = { viewModel.toggleTrafficOverlay() }
                )
                if (state.showTrafficOverlay && state.liveIncidents.isNotEmpty()) {
                    Surface(
                        color = TrafficHeavy,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Text(
                            text = "${state.liveIncidents.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            // Stage 3 Free: Speed Cameras & Community Reports Layer Toggle
            Box {
                CockpitCircleAction(
                    icon = Icons.Rounded.PhotoCamera,
                    contentDescription = "Toggle speed cameras and community reports on map",
                    tint = if (state.showCamerasLayer) TrafficSlow else MaterialTheme.colorScheme.onSurfaceVariant,
                    sizeDp = 50,
                    testTag = "cameras_overlay_toggle_button",
                    onClick = { viewModel.toggleCamerasLayer() }
                )
                if (state.showCamerasLayer && state.allEnforcementMarkers.isNotEmpty()) {
                    Surface(
                        color = TrafficSlow,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Text(
                            text = "${state.allEnforcementMarkers.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CockpitVoid,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            // Stage 3 Free: 1-Tap Quick Report Camera / Road Hazard Button
            CockpitCircleAction(
                icon = Icons.Rounded.AddAlert,
                contentDescription = "Report speed camera or road hazard",
                tint = PulseCyan,
                sizeDp = 50,
                testTag = "quick_report_fab",
                onClick = { viewModel.openQuickReportSheet() }
            )

            CockpitCircleAction(
                icon = Icons.Rounded.Layers,
                contentDescription = "Switch Map, Satellite, or Terrain style",
                tint = if (showStylePicker) PulseCyan else Color.White,
                sizeDp = 50,
                testTag = "map_style_switcher_button",
                onClick = { showStylePicker = !showStylePicker }
            )

            if (!state.isNavigating) {
                CockpitCircleAction(
                    icon = Icons.Rounded.MyLocation,
                    contentDescription = stringResource(R.string.recenter_gps),
                    tint = if (state.driverLocation != null) PulseCyan else Color.White,
                    sizeDp = 50,
                    testTag = "recenter_gps_button",
                    onClick = { viewModel.requestRecenterToGps() }
                )
            }
        }

        // 5. Bottom Thumb-Reachable Cockpit Dock
        when {
            state.isNavigating && state.activeRoute != null -> {
                TurnByTurnBottomBar(
                    route = state.activeRoute!!,
                    progress = state.navigationProgress,
                    voiceEnabled = state.voiceEnabled,
                    onToggleVoice = { viewModel.toggleVoiceGuidance() },
                    onRecenter = { viewModel.requestRecenterToGps() },
                    onStopNavigation = { viewModel.stopTurnByTurnNavigation() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            state.routeOptions.isNotEmpty() -> {
                RouteSelectionBottomDock(
                    routes = state.routeOptions,
                    selectedIndex = state.selectedRouteIndex,
                    isPro = planAccess.isPro,
                    appliedDepartureLabel = state.appliedDepartureLabel,
                    onSelectRoute = { idx -> viewModel.selectRouteOption(idx, planAccess.isPro) },
                    onWhyComparisonClick = { viewModel.openWhyComparisonSheet(planAccess.isPro) },
                    onSmartDepartureClick = { viewModel.openDeparturePlanner(planAccess.isPro) },
                    onLongTripClick = { viewModel.openLongTripSheet(planAccess.isPro) },
                    onStartNavigation = { viewModel.startTurnByTurnNavigation() },
                    onClearRoutes = { viewModel.clearActiveRoutes() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            state.selectedPlacePreview != null -> {
                PlaceDetailBottomCard(
                    place = state.selectedPlacePreview!!,
                    isRouting = state.isRouting,
                    onDirectionsClick = { viewModel.requestDirectionsToPreviewedPlace() },
                    onSavePlace = { label, addr, cat, lat, lng ->
                        viewModel.savePlace(label, addr, cat, lat, lng)
                    },
                    onDismiss = { viewModel.dismissPlacePreview() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            else -> {
                IdleSearchBottomDock(
                    isRouting = state.isRouting,
                    savedPlaces = state.savedPlaces,
                    onOpenSearch = { viewModel.openSearchSheet() },
                    onSelectSavedPlace = { place ->
                        viewModel.selectDestinationAndRoute(
                            name = place.label,
                            address = place.address,
                            destination = LatLngPoint(place.latitude, place.longitude)
                        )
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        // 6. Full-Screen Search & Saved Places Overlay
        if (state.isSearchSheetOpen) {
            SearchDestinationSheet(
                query = state.searchQuery,
                isSearching = state.isSearching,
                isResolvingPlace = state.isResolvingPlace,
                activeExploreCategory = state.activeExploreCategory,
                searchResults = state.searchResults,
                searchError = state.searchError,
                savedPlaces = state.savedPlaces,
                recentSearches = state.recentSearches,
                onQueryChange = { viewModel.onSearchQueryChanged(it) },
                onSelectExploreCategory = { viewModel.onSelectExploreCategory(it) },
                onSelectPlaceForPreview = { place, q ->
                    viewModel.selectPlaceForPreview(place, q)
                },
                onSavePlace = { label, addr, cat, lat, lng ->
                    viewModel.savePlace(label, addr, cat, lat, lng)
                },
                onDeleteSavedPlace = { viewModel.deleteSavedPlace(it) },
                onDeleteRecentSearch = { viewModel.deleteRecentSearch(it) },
                onDismiss = { viewModel.closeSearchSheet() }
            )
        }

        // 7. Offline TileStore & Cached Route Sheet (Pro-gated)
        if (state.isOfflineSheetOpen) {
            OfflineCacheSheet(
                isOnline = state.isOnline,
                offlineRegionStatus = state.offlineRegionStatus,
                cachedLastRoute = state.cachedLastRoute,
                onDownloadArea = { viewModel.downloadOfflineAreaCache() },
                onClearTileCache = { viewModel.clearOfflineTileCache() },
                onLoadCachedRoute = { viewModel.loadCachedLastRoute() },
                onDismiss = { viewModel.closeOfflineSheet() }
            )
        }

        // 8. Profile & Settings Sheet
        if (state.isProfileSheetOpen) {
            ProfileSettingsSheet(
                currentUser = currentUser,
                planAccess = planAccess,
                setupReport = state.setupReport,
                themeMode = state.themeMode,
                voiceEnabled = state.voiceEnabled,
                voiceSpeechRate = state.voiceSpeechRate,
                cameraQuietMode = state.cameraQuietMode,
                isSigningIn = isSigningIn,
                onSignInWithGoogle = onSignInWithGoogle,
                onSignOut = {
                    viewModel.closeProfileSheet()
                    onSignOutClick()
                },
                onStartTrialOrUpgrade = {
                    viewModel.closeProfileSheet()
                    viewModel.openProGateFor(ProFeature.ALL_ALTERNATIVE_ROUTES)
                },
                onProFeatureClicked = { feature ->
                    viewModel.closeProfileSheet()
                    when (feature) {
                        ProFeature.OFFLINE_MAPS -> viewModel.openOfflineSheet(planAccess.isPro)
                        ProFeature.ROUTE_COMPARISON_WHY -> viewModel.openWhyComparisonSheet(planAccess.isPro)
                        ProFeature.SMART_DEPARTURE_PLANNER -> viewModel.openDeparturePlanner(planAccess.isPro)
                        ProFeature.CAMERA_ALERTS_DRIVING -> viewModel.toggleCameraQuietMode(planAccess.isPro)
                        ProFeature.LONG_TRIP_MODE -> viewModel.openLongTripSheet(planAccess.isPro)
                        else -> if (!planAccess.isPro) {
                            viewModel.openProGateFor(feature)
                        } else {
                            viewModel.showStatusBanner("${feature.title} is active on your Pro plan.")
                        }
                    }
                },
                onRecheckSetup = { viewModel.refreshSetupDiagnostics() },
                onCycleThemeMode = { viewModel.cycleThemeMode() },
                onToggleVoice = { viewModel.toggleVoiceGuidance() },
                onSelectVoiceSpeechRate = { viewModel.setVoiceSpeechRate(it) },
                onTestTurnVoice = { viewModel.testTurnVoiceAlert() },
                onTestCameraVoice = { viewModel.testCameraVoiceAlert() },
                onToggleCameraQuietMode = { viewModel.toggleCameraQuietMode(planAccess.isPro) },
                onOpenDiagnostics = {
                    viewModel.closeProfileSheet()
                    onOpenDiagnostics()
                },
                onDismiss = { viewModel.closeProfileSheet() }
            )
        }

        // 9. Pro Feature Gate & Trial-Ended Paywall Bottom Sheet (never blocks map)
        state.gatedProFeature?.let { feature ->
            ProFeatureGateSheet(
                feature = feature,
                planAccess = planAccess,
                isSignedIn = currentUser != null,
                isSigningIn = isSigningIn,
                isStartingTrial = state.isStartingTrial,
                selectedTier = state.selectedPricingTier,
                onSelectTier = { viewModel.selectPricingTier(it) },
                onSignInWithGoogle = onSignInWithGoogle,
                onStartFreeTrial = { viewModel.startFreeTrial() },
                onUpgradeToPro = {
                    viewModel.initiateUpgradeToPro(
                        activity = context.findActivity(),
                        userEmail = currentUser?.email
                    )
                },
                onDismiss = { viewModel.dismissProGate() }
            )
        }

        // 10. "Payments Launching Soon" Waitlist Sheet (never fakes purchase)
        state.paymentsSoonTier?.let { tier ->
            PaymentsSoonSheet(
                selectedTier = tier,
                defaultEmail = currentUser?.email.orEmpty(),
                isSignedIn = currentUser != null,
                isSubmitting = state.isSubmittingWaitlist,
                waitlistJoined = state.waitlistJoined,
                feedbackMessage = state.waitlistMessage,
                onSignInWithGoogle = onSignInWithGoogle,
                onJoinWaitlist = { email -> viewModel.submitProWaitlist(email) },
                onDismiss = { viewModel.dismissPaymentsSoonSheet() }
            )
        }

        // 11. Stage 2 Pro: WHY Route Comparison Sheet
        if (state.isWhyComparisonSheetOpen && state.routeOptions.isNotEmpty()) {
            RouteWhyComparisonSheet(
                routes = state.routeOptions,
                selectedIndex = state.selectedRouteIndex,
                incidents = state.liveIncidents,
                onSelectRoute = { idx -> viewModel.selectRouteOption(idx, planAccess.isPro) },
                onDismiss = { viewModel.closeWhyComparisonSheet() }
            )
        }

        // 12. Stage 2 Pro: Smart Departure Planner Sheet (TomTom departAt)
        if (state.isDeparturePlannerOpen && state.activeRoute != null) {
            SmartDeparturePlannerSheet(
                destinationName = state.activeRoute!!.destinationName,
                selectedOffsetMinutes = state.departureSelectedOffsetMinutes,
                slotEstimates = state.departureSlotEstimates,
                isLoadingSlot = state.isLoadingDepartureSlot,
                errorMessage = state.departurePlannerError,
                onOffsetChanged = { offset -> viewModel.onDepartureOffsetChanged(offset) },
                onApplyDepartureWindow = { est -> viewModel.applyDepartureWindow(est) },
                onResetToNow = { viewModel.resetDepartureToNow() },
                onDismiss = { viewModel.closeDeparturePlanner() }
            )
        }

        // 13. Live Traffic Category List Bottom Sheet (Free core feature)
        if (state.isCategoryListSheetOpen && state.selectedTrafficCategory != null) {
            val activeCategory = state.selectedTrafficCategory!!
            val categorySegments = state.trafficSegmentsInView.filter { it.category == activeCategory }
            TrafficCategoryListSheet(
                category = activeCategory,
                segments = categorySegments,
                visibleLimit = state.categoryVisibleLimit,
                highlightedSegmentId = state.highlightedTrafficSegment?.id,
                secondsSinceUpdate = state.secondsSinceUpdate,
                isOnline = state.isOnline,
                errorMessage = state.trafficCategoriesError,
                onSelectSegment = { seg -> viewModel.onSelectTrafficSegment(seg) },
                onShowMore = { viewModel.showMoreCategorySegments() },
                onRetry = { viewModel.retryTrafficCategories() },
                onResetFilter = { viewModel.resetTrafficCategoryFilter() },
                onDismissSheetOnly = { viewModel.dismissCategoryListSheetOnly() }
            )
        }

        // 14. Stage 3 Free: 1-Tap Community Speed Camera & Hazard Reporting Sheet
        if (state.isQuickReportSheetOpen) {
            QuickReportBottomSheet(
                isSignedIn = currentUser != null,
                usingLiveGps = state.driverLocation != null,
                resolvedRoadLabel = state.quickReportRoadLabel,
                isSubmitting = state.isSubmittingReport,
                onSubmitReport = { type, speedLimit ->
                    viewModel.submitCommunityReport(type, speedLimit)
                },
                onDismiss = { viewModel.closeQuickReportSheet() }
            )
        }

        // 15. Stage 4 Pro: Long-Trip Mode (Highway Fuel/EV Stops, Editable Cost Estimator & Fatigue Guard)
        if (state.isLongTripSheetOpen && state.activeRoute != null) {
            LongTripModeSheet(
                route = state.activeRoute!!,
                profile = state.vehicleCostProfile,
                stops = state.corridorStops,
                isLoadingStops = state.isLoadingCorridorStops,
                stopsError = state.corridorStopsError,
                fatigueState = state.fatigueBreakState,
                onUpdateProfile = { viewModel.updateVehicleCostProfile(it) },
                onRetryStops = { viewModel.refreshCorridorStops(force = true) },
                onFocusStopOnMap = { viewModel.focusOnCorridorStop(it) },
                onNavigateToStop = { viewModel.navigateToCorridorStop(it) },
                onResetFatigueTimer = { viewModel.resetFatigueBreakTimer() },
                onDismiss = { viewModel.closeLongTripSheet() }
            )
        }

        // 16. Stage 4: Arrival Trip Completed Summary Sheet
        state.completedTripSummary?.let { summary ->
            TripCompletedSummarySheet(
                summary = summary,
                onDone = { viewModel.dismissTripSummary() }
            )
        }
    }
}

@Composable
private fun CockpitCircleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    testTag: String,
    sizeDp: Int = 48,
    onClick: () -> Unit
) {
    Surface(
        color = CockpitSurface.copy(alpha = 0.92f),
        shape = CircleShape,
        shadowElevation = 6.dp,
        modifier = Modifier
            .size(sizeDp.dp)
            .border(1.dp, CockpitSurfaceOutline, CircleShape)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxSize()
                .testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun IdleSearchBottomDock(
    isRouting: Boolean,
    savedPlaces: List<com.example.data.model.SavedPlace>,
    onOpenSearch: () -> Unit,
    onSelectSavedPlace: (com.example.data.model.SavedPlace) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CockpitSurface.copy(alpha = 0.97f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = 14.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = CockpitSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .border(1.dp, PulseCyan.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .clickable(enabled = !isRouting, onClick = onOpenSearch)
                    .testTag("cockpit_search_bar")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isRouting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = PulseCyan,
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = "Calculating live TomTom routes…",
                            style = MaterialTheme.typography.titleMedium,
                            color = PulseCyan
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = PulseCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = stringResource(R.string.search_placeholder),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (savedPlaces.isEmpty()) {
                    item {
                        QuickPlaceChip(
                            label = "Set Home",
                            icon = Icons.Rounded.Home,
                            tint = PulseEmerald,
                            onClick = onOpenSearch
                        )
                    }
                    item {
                        QuickPlaceChip(
                            label = "Set Work",
                            icon = Icons.Rounded.Work,
                            tint = PulseCyan,
                            onClick = onOpenSearch
                        )
                    }
                    item {
                        QuickPlaceChip(
                            label = "Favorites",
                            icon = Icons.Rounded.Star,
                            tint = TrafficSlow,
                            onClick = onOpenSearch
                        )
                    }
                } else {
                    items(savedPlaces, key = { it.id }) { place ->
                        val cat = place.categoryEnum()
                        QuickPlaceChip(
                            label = place.label,
                            icon = when (cat) {
                                PlaceCategory.HOME -> Icons.Rounded.Home
                                PlaceCategory.WORK -> Icons.Rounded.Work
                                PlaceCategory.FAVORITE -> Icons.Rounded.Star
                            },
                            tint = when (cat) {
                                PlaceCategory.HOME -> PulseEmerald
                                PlaceCategory.WORK -> PulseCyan
                                PlaceCategory.FAVORITE -> TrafficSlow
                            },
                            onClick = { onSelectSavedPlace(place) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPlaceChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        color = CockpitSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .height(44.dp)
            .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
        }
    }
}

@Composable
private fun RouteSelectionBottomDock(
    routes: List<RouteOption>,
    selectedIndex: Int,
    isPro: Boolean,
    appliedDepartureLabel: String?,
    onSelectRoute: (Int) -> Unit,
    onWhyComparisonClick: () -> Unit,
    onSmartDepartureClick: () -> Unit,
    onLongTripClick: () -> Unit,
    onStartNavigation: () -> Unit,
    onClearRoutes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = routes.getOrNull(selectedIndex) ?: routes.first()

    Surface(
        color = CockpitSurface.copy(alpha = 0.97f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = 14.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CockpitSurfaceOutline, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = active.destinationName,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            appliedDepartureLabel != null -> appliedDepartureLabel
                            active.fromOfflineCache -> "Offline cached route • Tap Start to navigate"
                            else -> "${routes.size} live TomTom route${if (routes.size > 1) "s" else ""} • Tap card to compare"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (appliedDepartureLabel != null) PulseCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onClearRoutes,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("clear_routes_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear route",
                        tint = Color.White
                    )
                }
            }

            // 2-3 Tap-to-Select Route Cards (Alternative routes gated by usePlan())
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(routes) { idx, route ->
                    val isLockedAlt = idx > 0 && !isPro
                    val isSelected = idx == selectedIndex
                    val borderColor = when {
                        isSelected -> route.trafficLevel.color
                        isLockedAlt -> TrafficSlow.copy(alpha = 0.45f)
                        else -> CockpitSurfaceOutline
                    }
                    Surface(
                        color = if (isSelected) CockpitSurfaceElevated else CockpitVoid.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .width(198.dp)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { onSelectRoute(idx) }
                            .testTag("route_option_card_$idx")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isLockedAlt) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "Pro feature",
                                            tint = TrafficSlow,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isLockedAlt) "${route.label} • PRO" else route.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when {
                                            isLockedAlt -> TrafficSlow
                                            isSelected -> PulseCyan
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                TrafficLevelBadge(level = route.trafficLevel)
                            }
                            Text(
                                text = RouteMath.formatDuration(route.travelTimeSeconds),
                                style = TabularHeadlineStyle,
                                color = Color.White
                            )
                            Text(
                                text = "${RouteMath.formatDistance(route.distanceMeters)} • ${RouteMath.formatDelayBadge(route.trafficDelaySeconds)}",
                                style = TabularLabelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Pro Quick Pills (Route Comparison "Why" + Smart Departure + Long-Trip Mode)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProDockChip(
                    label = "Why?",
                    icon = Icons.Rounded.AutoAwesome,
                    isPro = isPro,
                    testTag = "route_why_comparison_button",
                    onClick = onWhyComparisonClick,
                    modifier = Modifier.weight(1f)
                )
                ProDockChip(
                    label = "Depart",
                    icon = Icons.Rounded.Schedule,
                    isPro = isPro,
                    testTag = "smart_departure_button",
                    onClick = onSmartDepartureClick,
                    modifier = Modifier.weight(1f)
                )
                ProDockChip(
                    label = if (active.distanceMeters >= 100_000) "Long Trip ★" else "Long Trip",
                    icon = Icons.Rounded.LocalGasStation,
                    isPro = isPro,
                    testTag = "long_trip_mode_button",
                    onClick = onLongTripClick,
                    modifier = Modifier.weight(1f)
                )
            }

            Button(
                onClick = onStartNavigation,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PulseEmerald,
                    contentColor = CockpitVoid
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("start_navigation_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Navigation,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "${stringResource(R.string.start_navigation)} • ETA ${RouteMath.formatEtaClock(active.travelTimeSeconds)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ProDockChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isPro: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CockpitVoid.copy(alpha = 0.78f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(40.dp)
            .border(
                1.dp,
                if (isPro) PulseCyan.copy(alpha = 0.45f) else TrafficSlow.copy(alpha = 0.4f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (isPro) icon else Icons.Rounded.Lock,
                contentDescription = null,
                tint = if (isPro) PulseCyan else TrafficSlow,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isPro) label else "$label • PRO",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
