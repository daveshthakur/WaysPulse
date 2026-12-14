package com.example.ui.cockpit

import android.app.Activity
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.billing.BillingConfig
import com.example.data.billing.CheckoutOrderRequest
import com.example.data.billing.CheckoutOutcome
import com.example.data.billing.PaymentGateway
import com.example.data.billing.PricingTier
import com.example.data.billing.ProFeature
import com.example.data.billing.RazorpayCheckoutStub
import com.example.data.config.TrafficCategory
import com.example.data.config.TrafficCategoryConfig
import com.example.data.firestore.CommunityReportsRepository
import com.example.data.firestore.PlacesRepository
import com.example.data.firestore.PlanRepository
import com.example.data.firestore.PlanSnapshot
import com.example.data.local.PreferencesRepository
import com.example.data.model.ActiveCameraAlert
import com.example.data.model.CompletedTripSummary
import com.example.data.model.DepartureSlotEstimate
import com.example.data.model.DriverLocation
import com.example.data.model.EnforcementMarker
import com.example.data.model.EnforcementType
import com.example.data.model.FatigueBreakState
import com.example.data.model.GeocodingPlace
import com.example.data.model.HighwayCorridorStop
import com.example.data.model.LatLngPoint
import com.example.data.model.LiveTrafficSegment
import com.example.data.model.MapStyleOption
import com.example.data.model.OfflineRegionStatus
import com.example.data.model.PlaceCategory
import com.example.data.model.QuickExploreCategory
import com.example.data.model.RawVectorFlowFeature
import com.example.data.model.RecentSearch
import com.example.data.model.RouteOption
import com.example.data.model.SavedPlace
import com.example.data.model.TrafficAheadHorizon
import com.example.data.model.TrafficIncident
import com.example.data.model.TripCostBreakdown
import com.example.data.model.VehicleCostProfile
import com.example.data.model.VisibleMapBounds
import com.example.data.network.NetworkMonitor
import com.example.data.repository.LongTripPoiRepository
import com.example.data.repository.NavigationRepository
import com.example.data.repository.RoadNameResolver
import com.example.data.repository.ServiceReachabilityCheck
import com.example.data.repository.ServiceReachabilityState
import com.example.data.repository.SetupDiagnosticsChecker
import com.example.data.repository.SetupDiagnosticsReport
import com.example.data.repository.SpeedCameraRepository
import com.example.service.CameraAlertEngine
import com.example.service.LocationTracker
import com.example.service.NavigationProgress
import com.example.service.OfflineMapTileManager
import com.example.service.RouteMath
import com.example.service.VoiceAlertKind
import com.example.service.VoiceAnnouncement
import com.example.service.VoiceGuidanceEngine
import com.example.service.VoiceSpeechRate
import com.example.ui.theme.CockpitThemeMode
import com.example.ui.theme.resolveIsDarkCockpit
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class CockpitUiState(
    val themeMode: CockpitThemeMode = CockpitThemeMode.DARK,
    val mapStyle: MapStyleOption = MapStyleOption.MAP,
    val isOnline: Boolean = true,
    val hasLocationPermission: Boolean = false,
    val driverLocation: DriverLocation? = null,
    val mapCenter: LatLngPoint = LatLngPoint.DELHI_CENTER,
    val recenterNonce: Int = 0,
    val cameraFitNonce: Int = 0,

    // Search & Places
    val isSearchSheetOpen: Boolean = false,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val isResolvingPlace: Boolean = false,
    val activeExploreCategory: QuickExploreCategory? = null,
    val searchResults: List<GeocodingPlace> = emptyList(),
    val searchError: String? = null,
    val selectedPlacePreview: GeocodingPlace? = null,
    val placePreviewNonce: Int = 0,
    val savedPlaces: List<SavedPlace> = emptyList(),
    val recentSearches: List<RecentSearch> = emptyList(),
    val placesError: String? = null,

    // Routing & Navigation
    val isRouting: Boolean = false,
    val routingError: String? = null,
    val routeOptions: List<RouteOption> = emptyList(),
    val selectedRouteIndex: Int = 0,
    val isNavigating: Boolean = false,
    val isRerouting: Boolean = false,
    val navigationProgress: NavigationProgress? = null,
    val voiceEnabled: Boolean = true,
    val voiceSpeechRate: VoiceSpeechRate = VoiceSpeechRate.NORMAL,
    val activeVoiceAnnouncement: VoiceAnnouncement? = null,

    // Data freshness (Live, updated Xs ago)
    val lastLiveUpdateEpochMillis: Long = System.currentTimeMillis(),
    val secondsSinceUpdate: Long = 0L,
    val isAppInForeground: Boolean = true,

    // Offline cache
    val isOfflineSheetOpen: Boolean = false,
    val cachedLastRoute: RouteOption? = null,
    val offlineRegionStatus: OfflineRegionStatus = OfflineRegionStatus(),

    // Freemium, Plan, Profile & Waitlist
    val isProfileSheetOpen: Boolean = false,
    val planSnapshot: PlanSnapshot = PlanSnapshot(),
    val gatedProFeature: ProFeature? = null,
    val selectedPricingTier: PricingTier = BillingConfig.yearlyTier,
    val paymentsSoonTier: PricingTier? = null,
    val isStartingTrial: Boolean = false,
    val isSubmittingWaitlist: Boolean = false,
    val waitlistJoined: Boolean = false,
    val waitlistMessage: String? = null,

    // Stage 2: Live Traffic Overlay, Incidents, Traffic Ahead, WHY & Departure Planner
    val showTrafficOverlay: Boolean = true,
    val liveIncidents: List<TrafficIncident> = emptyList(),
    val selectedIncident: TrafficIncident? = null,
    val focusPoint: LatLngPoint? = null,
    val focusPointNonce: Int = 0,
    val trafficAheadHorizon: TrafficAheadHorizon = TrafficAheadHorizon.KM_20,
    val isWhyComparisonSheetOpen: Boolean = false,
    val isDeparturePlannerOpen: Boolean = false,
    val departureSelectedOffsetMinutes: Int = 0,
    val departureSlotEstimates: Map<Int, DepartureSlotEstimate> = emptyMap(),
    val isLoadingDepartureSlot: Boolean = false,
    val departurePlannerError: String? = null,
    val appliedDepartureLabel: String? = null,

    // Live Traffic Categories (Free core feature on main map)
    val trafficSegmentsInView: List<LiveTrafficSegment> = emptyList(),
    val trafficCategoryCounts: Map<TrafficCategory, Int> = emptyMap(),
    val selectedTrafficCategory: TrafficCategory? = null,
    val isCategoryListSheetOpen: Boolean = false,
    val categoryVisibleLimit: Int = TrafficCategoryConfig.INITIAL_LIST_PAGE_SIZE,
    val highlightedTrafficSegment: LiveTrafficSegment? = null,
    val highlightSegmentNonce: Int = 0,
    val viewportQueryNonce: Int = 0,
    val trafficCategoriesError: String? = null,

    // Setup diagnostics (Settings -> Setup)
    val setupReport: SetupDiagnosticsReport = SetupDiagnosticsReport(),

    // Stage 3: Speed Cameras (OSM Overpass + Room), Community Reports (Firestore) & Pro Camera Alerts
    val showCamerasLayer: Boolean = true,
    val cameraQuietMode: Boolean = false,
    val osmCameras: List<EnforcementMarker> = emptyList(),
    val communityReports: List<EnforcementMarker> = emptyList(),
    val isSyncingCameras: Boolean = false,
    val selectedEnforcementMarker: EnforcementMarker? = null,
    val activeCameraAlert: ActiveCameraAlert? = null,
    val isQuickReportSheetOpen: Boolean = false,
    val quickReportRoadLabel: String = "Locating street...",
    val isSubmittingReport: Boolean = false,
    val isVotingReport: Boolean = false,

    // Stage 4: Long-Trip Mode (Pro), Fatigue Guard & Arrival Summary
    val isLongTripSheetOpen: Boolean = false,
    val vehicleCostProfile: VehicleCostProfile = VehicleCostProfile(),
    val corridorStops: List<HighwayCorridorStop> = emptyList(),
    val isLoadingCorridorStops: Boolean = false,
    val corridorStopsError: String? = null,
    val fatigueBreakState: FatigueBreakState = FatigueBreakState(),
    val completedTripSummary: CompletedTripSummary? = null,

    // Transient feedback
    val statusBannerMessage: String? = null
) {
    val activeRoute: RouteOption?
        get() = routeOptions.getOrNull(selectedRouteIndex) ?: routeOptions.firstOrNull()

    val isDarkCockpit: Boolean
        get() = resolveIsDarkCockpit(themeMode)

    val allEnforcementMarkers: List<EnforcementMarker>
        get() = communityReports + osmCameras
}

class CockpitViewModel(
    private val currentUserId: String?,
    private val placesRepository: PlacesRepository,
    private val planRepository: PlanRepository,
    private val navigationRepository: NavigationRepository,
    private val speedCameraRepository: SpeedCameraRepository,
    private val communityReportsRepository: CommunityReportsRepository,
    private val preferencesRepository: PreferencesRepository,
    private val networkMonitor: NetworkMonitor,
    private val locationTracker: LocationTracker,
    private val voiceEngine: VoiceGuidanceEngine,
    private val offlineTileManager: OfflineMapTileManager,
    private val setupDiagnosticsChecker: SetupDiagnosticsChecker,
    private val roadNameResolver: RoadNameResolver = RoadNameResolver(),
    private val longTripPoiRepository: LongTripPoiRepository = LongTripPoiRepository(),
    private val paymentGateway: PaymentGateway = RazorpayCheckoutStub()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CockpitUiState(
            planSnapshot = PlanSnapshot(isFirebaseReady = planRepository.isFirebaseReady),
            setupReport = SetupDiagnosticsReport(
                variables = setupDiagnosticsChecker.inspectEnvironmentVariables()
            )
        )
    )
    val uiState: StateFlow<CockpitUiState> = _uiState.asStateFlow()

    private var locationJob: Job? = null
    private var searchJob: Job? = null
    private var resolvePlaceJob: Job? = null
    private var searchSessionToken: String = java.util.UUID.randomUUID().toString()
    private var autoRefreshJob: Job? = null
    private var incidentFetchJob: Job? = null
    private var viewportDebounceJob: Job? = null
    private var nameResolveJob: Job? = null
    private var departureSweepJob: Job? = null
    private var departureSliderJob: Job? = null
    private var setupCheckJob: Job? = null
    private var cameraSyncJob: Job? = null
    private var corridorStopsJob: Job? = null
    private var fatigueTimerJob: Job? = null
    private var voicePillDismissJob: Job? = null
    private var navSessionStartMillis: Long = 0L
    private var fatigueAnchorMillis: Long = 0L
    private val sessionPassedCameraIds = LinkedHashSet<String>()
    private val spokenTurnStages = LinkedHashSet<String>()
    private var hasReceivedInitialGpsLock = false
    private var lastRerouteEpochMillis = 0L
    private var lastUserMapInteractionMs = System.currentTimeMillis()
    private var latestVisibleBounds: VisibleMapBounds? = null
    private var lastFetchedIncidentBounds: VisibleMapBounds? = null
    private var latestVectorFlowFeatures: List<RawVectorFlowFeature> = emptyList()

    private val savedPlacesFlow = placesRepository.observeSavedPlaces(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing saved places", root)
            _uiState.update { it.copy(placesError = root.localizedMessage ?: "Failed to load saved places") }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val recentSearchesFlow = placesRepository.observeRecentSearches(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing recent searches", root)
            _uiState.update { it.copy(placesError = root.localizedMessage ?: "Failed to load recent searches") }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val communityReportsFlow = communityReportsRepository.observeActiveReports(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing community reports", firestoreError ?: error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        observeStateStreams()
        startFreshnessTicker()
        offlineTileManager.refreshCachedRegions()
        restartAutoRefreshLoop()
        refreshLiveIncidents()
        syncSpeedCamerasForCurrentArea()

        // Refresh server-side clock timestamp on existing user plan doc (never relies on device clock)
        if (!currentUserId.isNullOrBlank()) {
            viewModelScope.launch {
                planRepository.syncServerClock(currentUserId)
            }
        }
    }

    private fun observeStateStreams() {
        viewModelScope.launch {
            savedPlacesFlow.collect { places ->
                _uiState.update { it.copy(savedPlaces = places, placesError = null) }
            }
        }
        viewModelScope.launch {
            recentSearchesFlow.collect { searches ->
                _uiState.update { it.copy(recentSearches = searches) }
            }
        }
        viewModelScope.launch {
            planRepository.observeUserPlan(currentUserId).collect { snapshot ->
                _uiState.update { it.copy(planSnapshot = snapshot) }
            }
        }
        viewModelScope.launch {
            planRepository.observeWaitlistStatus(currentUserId).collect { joined ->
                _uiState.update { it.copy(waitlistJoined = joined) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.themeMode.collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.mapStyle.collect { style ->
                _uiState.update { it.copy(mapStyle = style) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.voiceEnabled.collect { enabled ->
                voiceEngine.isEnabled = enabled
                _uiState.update { it.copy(voiceEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.voiceSpeechRate.collect { rate ->
                voiceEngine.speechRate = rate
                _uiState.update { it.copy(voiceSpeechRate = rate) }
            }
        }
        viewModelScope.launch {
            voiceEngine.activeAnnouncement.collect { announcement ->
                _uiState.update { it.copy(activeVoiceAnnouncement = announcement) }
                voicePillDismissJob?.cancel()
                if (announcement != null) {
                    voicePillDismissJob = viewModelScope.launch {
                        delay(4_500L)
                        if (_uiState.value.activeVoiceAnnouncement?.id == announcement.id) {
                            voiceEngine.clearActiveAnnouncement()
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            preferencesRepository.cameraQuietMode.collect { quiet ->
                voiceEngine.cameraQuietMode = quiet
                _uiState.update { it.copy(cameraQuietMode = quiet) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.showCamerasLayer.collect { visible ->
                _uiState.update { it.copy(showCamerasLayer = visible) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.vehicleCostProfile.collect { profile ->
                _uiState.update { state ->
                    state.copy(
                        vehicleCostProfile = profile,
                        fatigueBreakState = state.fatigueBreakState.copy(
                            intervalMinutes = profile.fatigueIntervalMinutes
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            speedCameraRepository.observeCachedCameras().collect { cameras ->
                _uiState.update { state ->
                    val updatedSelected = state.selectedEnforcementMarker?.let { sel ->
                        if (!sel.isCommunityReport) cameras.firstOrNull { it.id == sel.id } else sel
                    }
                    state.copy(
                        osmCameras = cameras,
                        selectedEnforcementMarker = updatedSelected
                    )
                }
                evaluateActiveCameraAlert()
            }
        }
        viewModelScope.launch {
            communityReportsFlow.collect { reports ->
                _uiState.update { state ->
                    val updatedSelected = state.selectedEnforcementMarker?.let { sel ->
                        if (sel.isCommunityReport) reports.firstOrNull { it.id == sel.id } else sel
                    }
                    state.copy(
                        communityReports = reports,
                        selectedEnforcementMarker = updatedSelected
                    )
                }
                evaluateActiveCameraAlert()
            }
        }
        viewModelScope.launch {
            networkMonitor.isOnlineFlow.collect { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
        }
        viewModelScope.launch {
            navigationRepository.observeCachedLastRoute().collect { cached ->
                _uiState.update { it.copy(cachedLastRoute = cached) }
            }
        }
        viewModelScope.launch {
            offlineTileManager.status.collect { status ->
                _uiState.update { it.copy(offlineRegionStatus = status) }
            }
        }
    }

    // ---------------- Plan, Trial, Paywall & Pro Feature Gating ----------------

    fun openProfileSheet() {
        _uiState.update { it.copy(isProfileSheetOpen = true) }
        refreshSetupDiagnostics()
    }

    fun closeProfileSheet() {
        _uiState.update { it.copy(isProfileSheetOpen = false) }
    }

    fun refreshSetupDiagnostics() {
        setupCheckJob?.cancel()
        val vars = setupDiagnosticsChecker.inspectEnvironmentVariables()
        _uiState.update {
            it.copy(
                setupReport = SetupDiagnosticsReport(
                    variables = vars,
                    googleSignIn = ServiceReachabilityCheck(
                        serviceName = "Google Sign-In",
                        state = ServiceReachabilityState.CHECKING,
                        detail = "Checking reachability…"
                    ),
                    firestore = ServiceReachabilityCheck(
                        serviceName = "Cloud Firestore",
                        state = ServiceReachabilityState.CHECKING,
                        detail = "Checking reachability…"
                    ),
                    isChecking = true
                )
            )
        }
        setupCheckJob = viewModelScope.launch {
            val googleDeferred = async { setupDiagnosticsChecker.checkGoogleSignInReachability() }
            val firestoreDeferred = async { setupDiagnosticsChecker.checkFirestoreReachability() }
            val googleRes = googleDeferred.await()
            val firestoreRes = firestoreDeferred.await()
            _uiState.update {
                it.copy(
                    setupReport = SetupDiagnosticsReport(
                        variables = vars,
                        googleSignIn = googleRes,
                        firestore = firestoreRes,
                        isChecking = false
                    )
                )
            }
        }
    }

    fun openProGateFor(feature: ProFeature) {
        _uiState.update { it.copy(gatedProFeature = feature) }
    }

    fun dismissProGate() {
        _uiState.update { it.copy(gatedProFeature = null) }
    }

    fun selectPricingTier(tier: PricingTier) {
        _uiState.update { it.copy(selectedPricingTier = tier) }
    }

    fun handleProFeatureAccess(feature: ProFeature, isPro: Boolean, onUnlocked: () -> Unit) {
        if (isPro) {
            onUnlocked()
        } else {
            openProGateFor(feature)
        }
    }

    fun startFreeTrial() {
        val uid = currentUserId
        if (uid.isNullOrBlank()) {
            _uiState.update { it.copy(statusBannerMessage = "Sign in with Google to start your 7-day free trial.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isStartingTrial = true) }
            val result = planRepository.startFreeTrial(uid)
            result.onSuccess {
                val pendingFeature = _uiState.value.gatedProFeature
                _uiState.update {
                    it.copy(
                        isStartingTrial = false,
                        gatedProFeature = null,
                        isOfflineSheetOpen = pendingFeature == ProFeature.OFFLINE_MAPS,
                        isWhyComparisonSheetOpen = pendingFeature == ProFeature.ROUTE_COMPARISON_WHY && it.routeOptions.isNotEmpty(),
                        statusBannerMessage = "7-day Pro trial active! All Pro features unlocked."
                    )
                }
                if (pendingFeature == ProFeature.SMART_DEPARTURE_PLANNER && _uiState.value.activeRoute != null) {
                    openDeparturePlanner(isPro = true)
                } else if (pendingFeature == ProFeature.LONG_TRIP_MODE && _uiState.value.activeRoute != null) {
                    openLongTripSheet(isPro = true)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isStartingTrial = false,
                        statusBannerMessage = err.localizedMessage ?: "Unable to start free trial."
                    )
                }
            }
        }
    }

    fun initiateUpgradeToPro(activity: Activity?, userEmail: String?) {
        val tier = _uiState.value.selectedPricingTier
        val uid = currentUserId ?: "guest"
        viewModelScope.launch {
            val outcome = paymentGateway.startCheckout(
                activity = activity,
                request = CheckoutOrderRequest(userId = uid, userEmail = userEmail, tier = tier)
            )
            when (outcome) {
                is CheckoutOutcome.LaunchingSoon -> {
                    _uiState.update {
                        it.copy(
                            gatedProFeature = null,
                            paymentsSoonTier = outcome.tier,
                            waitlistMessage = null
                        )
                    }
                }
                is CheckoutOutcome.VerifiedByServer -> {
                    _uiState.update {
                        it.copy(
                            gatedProFeature = null,
                            statusBannerMessage = "Payment confirmed. Syncing Pro status…"
                        )
                    }
                }
                is CheckoutOutcome.Failed -> {
                    _uiState.update { it.copy(statusBannerMessage = outcome.reason) }
                }
            }
        }
    }

    fun dismissPaymentsSoonSheet() {
        _uiState.update { it.copy(paymentsSoonTier = null, waitlistMessage = null) }
    }

    fun submitProWaitlist(email: String) {
        val uid = currentUserId
        val tier = _uiState.value.paymentsSoonTier ?: _uiState.value.selectedPricingTier
        if (uid.isNullOrBlank()) {
            _uiState.update {
                it.copy(waitlistMessage = "Sign in with Google first to save your waitlist spot.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingWaitlist = true, waitlistMessage = null) }
            val result = planRepository.joinProWaitlist(uid, email, tier)
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isSubmittingWaitlist = false,
                        waitlistJoined = true,
                        waitlistMessage = "You're on the RoadPulse Pro launch waitlist (${tier.title})."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingWaitlist = false,
                        waitlistMessage = err.localizedMessage ?: "Failed to save waitlist entry."
                    )
                }
            }
        }
    }

    // ---------------- Freshness & Live Refresh ----------------

    private fun startFreshnessTicker() {
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _uiState.update { state ->
                    val elapsedSec = ((now - state.lastLiveUpdateEpochMillis) / 1000L).coerceAtLeast(0L)
                    state.copy(secondsSinceUpdate = elapsedSec)
                }
                delay(1000L)
            }
        }
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        _uiState.update { it.copy(isAppInForeground = inForeground) }
        if (inForeground) {
            restartAutoRefreshLoop()
            if (!currentUserId.isNullOrBlank()) {
                viewModelScope.launch { planRepository.syncServerClock(currentUserId) }
            }
        } else {
            autoRefreshJob?.cancel()
            autoRefreshJob = null
        }
    }

    private fun restartAutoRefreshLoop() {
        autoRefreshJob?.cancel()
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(TrafficCategoryConfig.AUTO_REFRESH_INTERVAL_MS)
                val state = _uiState.value
                if (!state.isAppInForeground || !state.isOnline) continue

                val active = state.activeRoute
                val isIdle = active == null &&
                    !state.isCategoryListSheetOpen &&
                    state.selectedTrafficCategory == null &&
                    (System.currentTimeMillis() - lastUserMapInteractionMs) > TrafficCategoryConfig.IDLE_POLL_CUTOFF_MS

                // Respect free quota: never poll while the map sits idle
                if (isIdle) continue

                if (active != null && !state.isRouting && !state.isRerouting) {
                    refreshActiveRouteLive(active)
                } else if (state.showTrafficOverlay) {
                    _uiState.update { it.copy(viewportQueryNonce = it.viewportQueryNonce + 1) }
                    refreshLiveIncidents(force = true)
                }
            }
        }
    }

    private suspend fun refreshActiveRouteLive(current: RouteOption) {
        val origin = _uiState.value.driverLocation?.toLatLng() ?: current.origin
        val result = navigationRepository.calculateRoutes(
            origin = origin,
            destination = current.destination,
            destinationName = current.destinationName,
            destinationAddress = current.destinationAddress
        )
        result.onSuccess { refreshedRoutes ->
            val maxAllowedIdx = if (_uiState.value.planSnapshot.isPro) refreshedRoutes.lastIndex else 0
            val keptIdx = _uiState.value.selectedRouteIndex.coerceIn(0, maxAllowedIdx)
            _uiState.update { state ->
                val selected = refreshedRoutes[keptIdx]
                val progress = if (state.isNavigating) {
                    val loc = state.driverLocation?.toLatLng() ?: origin
                    RouteMath.computeProgress(loc, selected)
                } else {
                    state.navigationProgress
                }
                state.copy(
                    routeOptions = refreshedRoutes,
                    selectedRouteIndex = keptIdx,
                    navigationProgress = progress,
                    lastLiveUpdateEpochMillis = System.currentTimeMillis()
                )
            }
            refreshLiveIncidents()
        }
    }

    // ---------------- Location & Turn-by-Turn ----------------

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            startLocationUpdates()
        } else {
            locationJob?.cancel()
            locationJob = null
        }
    }

    private fun startLocationUpdates() {
        if (locationJob?.isActive == true) return
        locationJob = viewModelScope.launch {
            locationTracker.locationUpdates()
                .catch { e -> Log.w(TAG, "GPS stream error", e) }
                .collect { driverLoc ->
                    val shouldAutoRecenter = !hasReceivedInitialGpsLock
                    hasReceivedInitialGpsLock = true
                    _uiState.update { state ->
                        val nextProgress = if (state.isNavigating && state.activeRoute != null) {
                            RouteMath.computeProgress(driverLoc.toLatLng(), state.activeRoute!!)
                        } else {
                            state.navigationProgress
                        }
                        state.copy(
                            driverLocation = driverLoc,
                            mapCenter = if (shouldAutoRecenter) driverLoc.toLatLng() else state.mapCenter,
                            recenterNonce = if (shouldAutoRecenter) state.recenterNonce + 1 else state.recenterNonce,
                            navigationProgress = nextProgress
                        )
                    }

                    if (shouldAutoRecenter) {
                        refreshLiveIncidents()
                        syncSpeedCamerasForCurrentArea()
                    }

                    evaluateActiveCameraAlert()

                    val currentState = _uiState.value
                    if (currentState.isNavigating && currentState.activeRoute != null && currentState.navigationProgress != null) {
                        handleLiveTurnByTurnUpdate(
                            location = driverLoc,
                            route = currentState.activeRoute!!,
                            progress = currentState.navigationProgress!!
                        )
                    }
                }
        }
    }

    private fun handleLiveTurnByTurnUpdate(
        location: DriverLocation,
        route: RouteOption,
        progress: NavigationProgress
    ) {
        if (progress.arrived) {
            voiceEngine.speakTurnPrompt("arrived_${route.destinationName}", "You have arrived at ${route.destinationName}.")
            val actualDurationSec = if (navSessionStartMillis > 0L) {
                ((System.currentTimeMillis() - navSessionStartMillis) / 1000L).toInt().coerceAtLeast(60)
            } else {
                route.travelTimeSeconds
            }
            val cost = TripCostBreakdown.compute(route, _uiState.value.vehicleCostProfile)
            fatigueTimerJob?.cancel()
            _uiState.update {
                it.copy(
                    isNavigating = false,
                    completedTripSummary = CompletedTripSummary(
                        destinationName = route.destinationName,
                        distanceMeters = route.distanceMeters,
                        durationSeconds = actualDurationSec,
                        trafficDelaySeconds = route.trafficDelaySeconds,
                        camerasPassedCount = sessionPassedCameraIds.size,
                        estimatedTotalCostInr = cost.totalCostInr,
                        estimatedEnergyCostInr = cost.energyCostInr,
                        estimatedTollCostInr = cost.tollCostInr
                    ),
                    statusBannerMessage = "Arrived at ${route.destinationName}"
                )
            }
            return
        }

        val nextInst = progress.nextInstruction
        if (nextInst != null && nextInst.message.isNotBlank()) {
            val d = progress.distanceToNextTurnMeters
            val offset = nextInst.routeOffsetMeters
            val key1000 = "1000_$offset"
            val key500 = "500_$offset"
            val key200 = "200_$offset"
            val keyNow = "now_$offset"
            when {
                d <= 65 -> {
                    spokenTurnStages.add(key1000)
                    spokenTurnStages.add(key500)
                    spokenTurnStages.add(key200)
                    if (spokenTurnStages.add(keyNow)) {
                        voiceEngine.speakTurnPrompt(keyNow, "Now, ${nextInst.message}")
                    }
                }
                d in 90..230 -> {
                    spokenTurnStages.add(key1000)
                    spokenTurnStages.add(key500)
                    if (spokenTurnStages.add(key200)) {
                        voiceEngine.speakTurnPrompt(key200, "In 200 meters, ${nextInst.message}")
                    }
                }
                d in 320..580 -> {
                    spokenTurnStages.add(key1000)
                    if (spokenTurnStages.add(key500)) {
                        voiceEngine.speakTurnPrompt(key500, "In 500 meters, ${nextInst.message}")
                    }
                }
                d in 780..1150 -> {
                    if (spokenTurnStages.add(key1000)) {
                        voiceEngine.speakTurnPrompt(key1000, "In 1 kilometer, ${nextInst.message}")
                    }
                }
            }
        }

        val now = System.currentTimeMillis()
        val isOffRoute = progress.distanceOffRouteMeters > OFF_ROUTE_THRESHOLD_METERS
        if (isOffRoute &&
            _uiState.value.isOnline &&
            !_uiState.value.isRerouting &&
            (now - lastRerouteEpochMillis) > REROUTE_COOLDOWN_MS
        ) {
            lastRerouteEpochMillis = now
            triggerAutoReroute(location.toLatLng(), route)
        }
    }

    private fun triggerAutoReroute(currentPos: LatLngPoint, currentRoute: RouteOption) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRerouting = true) }
            voiceEngine.speakImmediate("Off route. Recalculating.", VoiceAlertKind.TURN)
            val result = navigationRepository.calculateRoutes(
                origin = currentPos,
                destination = currentRoute.destination,
                destinationName = currentRoute.destinationName,
                destinationAddress = currentRoute.destinationAddress
            )
            result.onSuccess { routes ->
                val primary = routes.first()
                spokenTurnStages.clear()
                voiceEngine.resetSession()
                _uiState.update {
                    it.copy(
                        isRerouting = false,
                        routeOptions = routes,
                        selectedRouteIndex = 0,
                        navigationProgress = RouteMath.computeProgress(currentPos, primary),
                        lastLiveUpdateEpochMillis = System.currentTimeMillis(),
                        statusBannerMessage = "Route recalculated"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isRerouting = false,
                        statusBannerMessage = err.localizedMessage ?: "Auto-reroute failed"
                    )
                }
            }
        }
    }

    // ---------------- Map, Search & Routing ----------------

    fun cycleThemeMode() {
        val next = when (_uiState.value.themeMode) {
            CockpitThemeMode.DARK -> CockpitThemeMode.DAY
            CockpitThemeMode.DAY -> CockpitThemeMode.AUTO
            CockpitThemeMode.AUTO -> CockpitThemeMode.DARK
        }
        viewModelScope.launch { preferencesRepository.setThemeMode(next) }
    }

    fun selectMapStyle(style: MapStyleOption) {
        viewModelScope.launch { preferencesRepository.setMapStyle(style) }
    }

    fun toggleVoiceGuidance() {
        val next = !_uiState.value.voiceEnabled
        voiceEngine.isEnabled = next
        if (!next) voiceEngine.resetSession()
        viewModelScope.launch { preferencesRepository.setVoiceEnabled(next) }
    }

    fun requestRecenterToGps() {
        val target = _uiState.value.driverLocation?.toLatLng() ?: LatLngPoint.DELHI_CENTER
        _uiState.update {
            it.copy(
                mapCenter = target,
                recenterNonce = it.recenterNonce + 1
            )
        }
    }

    fun openSearchSheet() {
        searchSessionToken = java.util.UUID.randomUUID().toString()
        _uiState.update { it.copy(isSearchSheetOpen = true, searchError = null) }
    }

    fun closeSearchSheet() {
        resolvePlaceJob?.cancel()
        _uiState.update { it.copy(isSearchSheetOpen = false, isResolvingPlace = false) }
    }

    private fun currentSearchProximity(): LatLngPoint {
        val bounds = latestVisibleBounds
        return if (bounds != null) {
            LatLngPoint(
                latitude = (bounds.minLat + bounds.maxLat) / 2.0,
                longitude = (bounds.minLon + bounds.maxLon) / 2.0
            )
        } else {
            _uiState.value.driverLocation?.toLatLng() ?: _uiState.value.mapCenter
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                activeExploreCategory = null,
                searchError = null
            )
        }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(280L)
            if (!_uiState.value.isOnline) {
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchError = "Offline — select a saved place or load cached route."
                    )
                }
                return@launch
            }
            _uiState.update { it.copy(isSearching = true, searchError = null) }
            val proximity = currentSearchProximity()
            val result = navigationRepository.searchPlaces(
                query = query,
                proximity = proximity,
                sessionToken = searchSessionToken
            )
            result.onSuccess { places ->
                _uiState.update { it.copy(isSearching = false, searchResults = places) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchResults = emptyList(),
                        searchError = err.localizedMessage ?: "Search failed"
                    )
                }
            }
        }
    }

    fun onSelectExploreCategory(category: QuickExploreCategory) {
        searchJob?.cancel()
        if (_uiState.value.activeExploreCategory == category) {
            _uiState.update {
                it.copy(
                    activeExploreCategory = null,
                    searchResults = emptyList(),
                    isSearching = false,
                    searchError = null
                )
            }
            return
        }
        if (!_uiState.value.isOnline) {
            _uiState.update {
                it.copy(
                    activeExploreCategory = category,
                    searchQuery = "",
                    searchResults = emptyList(),
                    isSearching = false,
                    searchError = "Offline — reconnect to explore nearby ${category.label.lowercase()}."
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                activeExploreCategory = category,
                searchQuery = "",
                isSearching = true,
                searchError = null
            )
        }
        searchJob = viewModelScope.launch {
            val proximity = currentSearchProximity()
            val result = navigationRepository.exploreNearbyCategory(
                category = category,
                proximity = proximity,
                sessionToken = searchSessionToken
            )
            result.onSuccess { places ->
                _uiState.update { it.copy(isSearching = false, searchResults = places) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchResults = emptyList(),
                        searchError = err.localizedMessage ?: "Unable to load nearby ${category.label.lowercase()}"
                    )
                }
            }
        }
    }

    fun selectPlaceForPreview(
        place: GeocodingPlace,
        recordSearchQuery: String? = null
    ) {
        resolvePlaceJob?.cancel()
        val refPoint = _uiState.value.driverLocation?.toLatLng() ?: _uiState.value.mapCenter

        fun showResolvedPreview(resolved: GeocodingPlace) {
            val enriched = if (resolved.distanceMeters == null && resolved.hasCoordinates) {
                resolved.copy(
                    distanceMeters = RouteMath.haversineMeters(
                        refPoint,
                        LatLngPoint(resolved.latitude, resolved.longitude)
                    ).toInt()
                )
            } else {
                resolved
            }
            searchSessionToken = java.util.UUID.randomUUID().toString()
            _uiState.update {
                it.copy(
                    isSearchSheetOpen = false,
                    isResolvingPlace = false,
                    searchError = null,
                    selectedPlacePreview = enriched,
                    placePreviewNonce = it.placePreviewNonce + 1,
                    routeOptions = emptyList(),
                    selectedRouteIndex = 0,
                    isNavigating = false,
                    selectedIncident = null,
                    selectedEnforcementMarker = null,
                    corridorStops = emptyList()
                )
            }
            if (!recordSearchQuery.isNullOrBlank() && enriched.hasCoordinates) {
                viewModelScope.launch {
                    placesRepository.recordRecentSearch(
                        userId = currentUserId,
                        queryText = recordSearchQuery,
                        placeName = enriched.name,
                        address = enriched.address,
                        latitude = enriched.latitude,
                        longitude = enriched.longitude
                    )
                }
            }
        }

        if (place.hasCoordinates) {
            showResolvedPreview(place)
            return
        }

        _uiState.update { it.copy(isResolvingPlace = true, searchError = null) }
        resolvePlaceJob = viewModelScope.launch {
            val result = navigationRepository.resolvePlaceDetails(
                place = place,
                proximity = refPoint,
                sessionToken = searchSessionToken
            )
            result.onSuccess { resolved ->
                showResolvedPreview(resolved)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isResolvingPlace = false,
                        searchError = err.localizedMessage ?: "Could not load exact location for ${place.name}"
                    )
                }
            }
        }
    }

    fun dismissPlacePreview() {
        _uiState.update { it.copy(selectedPlacePreview = null) }
    }

    fun requestDirectionsToPreviewedPlace() {
        val place = _uiState.value.selectedPlacePreview ?: return
        if (!place.hasCoordinates) return
        selectDestinationAndRoute(
            name = place.name,
            address = place.address,
            destination = LatLngPoint(place.latitude, place.longitude),
            recordSearchQuery = null
        )
    }

    fun selectDestinationAndRoute(
        name: String,
        address: String,
        destination: LatLngPoint,
        recordSearchQuery: String? = null
    ) {
        _uiState.update {
            it.copy(
                isSearchSheetOpen = false,
                isRouting = true,
                routingError = null,
                isNavigating = false
            )
        }

        if (!recordSearchQuery.isNullOrBlank()) {
            viewModelScope.launch {
                placesRepository.recordRecentSearch(
                    userId = currentUserId,
                    queryText = recordSearchQuery,
                    placeName = name,
                    address = address,
                    latitude = destination.latitude,
                    longitude = destination.longitude
                )
            }
        }

        val origin = _uiState.value.driverLocation?.toLatLng() ?: LatLngPoint.DELHI_CENTER
        viewModelScope.launch {
            if (!_uiState.value.isOnline) {
                val cached = navigationRepository.getCachedLastRoute()
                if (cached != null) {
                    _uiState.update {
                        it.copy(
                            isRouting = false,
                            selectedPlacePreview = null,
                            routeOptions = listOf(cached),
                            selectedRouteIndex = 0,
                            cameraFitNonce = it.cameraFitNonce + 1,
                            statusBannerMessage = "Offline — loaded last cached route"
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isRouting = false,
                            routingError = "No internet connection and no cached route saved yet."
                        )
                    }
                }
                return@launch
            }

            val result = navigationRepository.calculateRoutes(
                origin = origin,
                destination = destination,
                destinationName = name,
                destinationAddress = address
            )
            result.onSuccess { routes ->
                _uiState.update {
                    it.copy(
                        isRouting = false,
                        selectedPlacePreview = null,
                        routeOptions = routes,
                        selectedRouteIndex = 0,
                        cameraFitNonce = it.cameraFitNonce + 1,
                        lastLiveUpdateEpochMillis = System.currentTimeMillis(),
                        routingError = null,
                        appliedDepartureLabel = null,
                        departureSlotEstimates = emptyMap(),
                        departureSelectedOffsetMinutes = 0
                    )
                }
                refreshLiveIncidents()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isRouting = false,
                        routingError = err.localizedMessage ?: "Unable to calculate route"
                    )
                }
            }
        }
    }

    fun selectRouteOption(index: Int, isPro: Boolean) {
        val routes = _uiState.value.routeOptions
        if (index !in routes.indices) return
        if (index > 0 && !isPro) {
            openProGateFor(ProFeature.ALL_ALTERNATIVE_ROUTES)
            return
        }
        val selected = routes[index]
        _uiState.update { it.copy(selectedRouteIndex = index) }
        viewModelScope.launch {
            navigationRepository.cacheLastRoute(selected)
        }
        refreshLiveIncidents()
    }

    fun repeatNextTurnVoicePrompt() {
        val progress = _uiState.value.navigationProgress ?: return
        val next = progress.nextInstruction
        if (next == null || next.message.isBlank()) {
            val dest = _uiState.value.activeRoute?.destinationName ?: "your destination"
            voiceEngine.speakTurnPrompt("repeat_${System.currentTimeMillis()}", "Continue toward $dest.", forceRepeat = true)
            return
        }
        val distMeters = progress.distanceToNextTurnMeters
        val distSpeech = when {
            distMeters <= 60 -> "Now"
            distMeters < 1000 -> "In ${(distMeters / 50) * 50} meters"
            else -> "In ${String.format(java.util.Locale.US, "%.1f", distMeters / 1000.0)} kilometers"
        }
        voiceEngine.speakTurnPrompt(
            dedupeKey = "repeat_${System.currentTimeMillis()}",
            text = "$distSpeech, ${next.message}",
            forceRepeat = true
        )
    }

    fun setVoiceSpeechRate(rate: VoiceSpeechRate) {
        voiceEngine.speechRate = rate
        _uiState.update { it.copy(voiceSpeechRate = rate) }
        viewModelScope.launch {
            preferencesRepository.setVoiceSpeechRate(rate)
        }
    }

    fun testTurnVoiceAlert() {
        voiceEngine.playSampleTurnAlert()
    }

    fun testCameraVoiceAlert() {
        voiceEngine.playSampleCameraWarning()
    }

    fun startTurnByTurnNavigation() {
        val route = _uiState.value.activeRoute ?: return
        val loc = _uiState.value.driverLocation?.toLatLng() ?: route.origin
        val progress = RouteMath.computeProgress(loc, route)
        spokenTurnStages.clear()
        voiceEngine.resetSession()
        sessionPassedCameraIds.clear()
        navSessionStartMillis = System.currentTimeMillis()
        fatigueAnchorMillis = navSessionStartMillis
        val firstInstruction = progress.nextInstruction?.message ?: "Proceed to the route"
        voiceEngine.speakImmediate(
            "Starting navigation to ${route.destinationName}. $firstInstruction",
            VoiceAlertKind.TURN
        )
        _uiState.update {
            it.copy(
                isNavigating = true,
                navigationProgress = progress,
                completedTripSummary = null,
                fatigueBreakState = FatigueBreakState(
                    drivingElapsedMinutes = 0,
                    intervalMinutes = it.vehicleCostProfile.fatigueIntervalMinutes,
                    isBreakDue = false,
                    isDismissedForCurrentInterval = false
                )
            )
        }
        startFatigueBreakTicker()
        if (_uiState.value.planSnapshot.isPro && route.distanceMeters >= 100_000 && _uiState.value.corridorStops.isEmpty()) {
            refreshCorridorStops()
        }
    }

    fun stopTurnByTurnNavigation() {
        spokenTurnStages.clear()
        voiceEngine.resetSession()
        fatigueTimerJob?.cancel()
        _uiState.update {
            it.copy(
                isNavigating = false,
                isRerouting = false,
                navigationProgress = null
            )
        }
    }

    fun clearActiveRoutes() {
        spokenTurnStages.clear()
        voiceEngine.resetSession()
        departureSweepJob?.cancel()
        departureSliderJob?.cancel()
        corridorStopsJob?.cancel()
        fatigueTimerJob?.cancel()
        _uiState.update {
            it.copy(
                routeOptions = emptyList(),
                selectedRouteIndex = 0,
                selectedPlacePreview = null,
                isNavigating = false,
                isRerouting = false,
                navigationProgress = null,
                routingError = null,
                selectedIncident = null,
                isWhyComparisonSheetOpen = false,
                isDeparturePlannerOpen = false,
                isLongTripSheetOpen = false,
                corridorStops = emptyList(),
                corridorStopsError = null,
                departureSlotEstimates = emptyMap(),
                departureSelectedOffsetMinutes = 0,
                appliedDepartureLabel = null
            )
        }
        refreshLiveIncidents()
    }

    // ---------------- Stage 2: Live Traffic Overlay, Incidents, WHY & Departure Planner ----------------

    fun toggleTrafficOverlay() {
        val next = !_uiState.value.showTrafficOverlay
        _uiState.update {
            it.copy(
                showTrafficOverlay = next,
                selectedIncident = if (next) it.selectedIncident else null,
                statusBannerMessage = if (next) "Live TomTom traffic flow & incidents ON" else "Traffic overlay hidden"
            )
        }
        if (next) refreshLiveIncidents()
    }

    fun refreshLiveIncidents(force: Boolean = false) {
        val state = _uiState.value
        if (!state.isOnline) {
            _uiState.update { it.copy(trafficCategoriesError = "Offline — reconnect to load live traffic.") }
            return
        }
        if (!state.showTrafficOverlay) return
        val bounds = latestVisibleBounds
        if (!force && bounds != null && !bounds.isSignificantlyDifferentFrom(lastFetchedIncidentBounds)) {
            rebuildTrafficCategoriesFromCurrentData()
            return
        }

        incidentFetchJob?.cancel()
        incidentFetchJob = viewModelScope.launch {
            val center = bounds?.center() ?: state.driverLocation?.toLatLng() ?: state.mapCenter
            val res = navigationRepository.fetchLiveIncidents(
                route = state.activeRoute,
                fallbackCenter = center,
                visibleBounds = bounds
            )
            res.onSuccess { list ->
                lastFetchedIncidentBounds = bounds
                val now = System.currentTimeMillis()
                val segments = navigationRepository.buildLiveTrafficSegments(
                    vectorFeatures = latestVectorFlowFeatures,
                    incidents = list,
                    nowMillis = now,
                    nameCacheLookup = { key -> roadNameResolver.getCached(key) }
                )
                val counts = computeCategoryCounts(segments)
                _uiState.update { current ->
                    val stillSelected = current.selectedIncident?.let { sel ->
                        list.firstOrNull { it.id == sel.id }
                    }
                    current.copy(
                        liveIncidents = list,
                        selectedIncident = stillSelected,
                        trafficSegmentsInView = segments,
                        trafficCategoryCounts = counts,
                        trafficCategoriesError = null,
                        lastLiveUpdateEpochMillis = now
                    )
                }
                if (_uiState.value.isCategoryListSheetOpen) {
                    resolveVisibleSegmentNames()
                }
            }.onFailure { err ->
                Log.w(TAG, "Live incidents fetch failed: ${err.message}")
                rebuildTrafficCategoriesFromCurrentData()
                _uiState.update {
                    it.copy(
                        trafficCategoriesError = err.localizedMessage ?: "Failed to load live TomTom traffic"
                    )
                }
            }
        }
    }

    /**
     * Called by RoadPulseMapView when camera becomes idle or on 60s refresh tick.
     * Debounces network calls by ~800ms after the user stops moving the map.
     */
    fun onViewportTrafficSnapshot(
        bounds: VisibleMapBounds,
        vectorFeatures: List<RawVectorFlowFeature>,
        isUserGesture: Boolean
    ) {
        if (isUserGesture) {
            lastUserMapInteractionMs = System.currentTimeMillis()
        }
        latestVisibleBounds = bounds
        latestVectorFlowFeatures = vectorFeatures
        rebuildTrafficCategoriesFromCurrentData()

        viewportDebounceJob?.cancel()
        viewportDebounceJob = viewModelScope.launch {
            if (isUserGesture) {
                delay(TrafficCategoryConfig.CAMERA_IDLE_DEBOUNCE_MS)
            }
            refreshLiveIncidents(force = lastFetchedIncidentBounds == null)
            syncSpeedCamerasForCurrentArea()
        }
    }

    private fun rebuildTrafficCategoriesFromCurrentData() {
        val state = _uiState.value
        val segments = navigationRepository.buildLiveTrafficSegments(
            vectorFeatures = latestVectorFlowFeatures,
            incidents = state.liveIncidents,
            nowMillis = state.lastLiveUpdateEpochMillis,
            nameCacheLookup = { key -> roadNameResolver.getCached(key) }
        )
        val counts = computeCategoryCounts(segments)
        _uiState.update {
            it.copy(
                trafficSegmentsInView = segments,
                trafficCategoryCounts = counts
            )
        }
        if (state.isCategoryListSheetOpen) {
            resolveVisibleSegmentNames()
        }
    }

    private fun computeCategoryCounts(segments: List<LiveTrafficSegment>): Map<TrafficCategory, Int> {
        val map = TrafficCategory.entries.associateWith { 0 }.toMutableMap()
        segments.forEach { seg ->
            map[seg.category] = (map[seg.category] ?: 0) + 1
        }
        return map
    }

    fun onTrafficCategoryTapped(category: TrafficCategory) {
        lastUserMapInteractionMs = System.currentTimeMillis()
        val current = _uiState.value.selectedTrafficCategory
        if (current == category) {
            resetTrafficCategoryFilter()
            return
        }
        _uiState.update {
            it.copy(
                showTrafficOverlay = true,
                selectedTrafficCategory = category,
                isCategoryListSheetOpen = true,
                categoryVisibleLimit = TrafficCategoryConfig.INITIAL_LIST_PAGE_SIZE,
                highlightedTrafficSegment = null
            )
        }
        resolveVisibleSegmentNames()
    }

    fun reopenCategoryListSheet() {
        if (_uiState.value.selectedTrafficCategory == null) return
        lastUserMapInteractionMs = System.currentTimeMillis()
        _uiState.update { it.copy(isCategoryListSheetOpen = true) }
        resolveVisibleSegmentNames()
    }

    fun dismissCategoryListSheetOnly() {
        _uiState.update { it.copy(isCategoryListSheetOpen = false) }
    }

    fun resetTrafficCategoryFilter() {
        nameResolveJob?.cancel()
        _uiState.update {
            it.copy(
                selectedTrafficCategory = null,
                isCategoryListSheetOpen = false,
                highlightedTrafficSegment = null,
                categoryVisibleLimit = TrafficCategoryConfig.INITIAL_LIST_PAGE_SIZE
            )
        }
    }

    fun showMoreCategorySegments() {
        lastUserMapInteractionMs = System.currentTimeMillis()
        _uiState.update {
            it.copy(categoryVisibleLimit = it.categoryVisibleLimit + TrafficCategoryConfig.PAGE_INCREMENT_SIZE)
        }
        resolveVisibleSegmentNames()
    }

    fun onSelectTrafficSegment(segment: LiveTrafficSegment) {
        lastUserMapInteractionMs = System.currentTimeMillis()
        _uiState.update {
            it.copy(
                highlightedTrafficSegment = segment,
                highlightSegmentNonce = it.highlightSegmentNonce + 1,
                isCategoryListSheetOpen = false
            )
        }
    }

    fun retryTrafficCategories() {
        lastUserMapInteractionMs = System.currentTimeMillis()
        lastFetchedIncidentBounds = null
        _uiState.update {
            it.copy(
                trafficCategoriesError = null,
                showTrafficOverlay = true,
                viewportQueryNonce = it.viewportQueryNonce + 1
            )
        }
        refreshLiveIncidents(force = true)
    }

    /**
     * Resolves road names strictly for the visible page of the selected category using:
     * 1) Incident road names if present, else 2) Rounded-coordinate cache, else 3) Throttled Mapbox
     * reverse geocode (limit = 1). Shows skeleton loaders on unresolved rows while loading.
     */
    private fun resolveVisibleSegmentNames() {
        val state = _uiState.value
        val category = state.selectedTrafficCategory ?: return
        val visibleItems = state.trafficSegmentsInView
            .filter { it.category == category }
            .take(state.categoryVisibleLimit)

        val needsLookupIds = visibleItems
            .filter { !it.hasIncidentName && it.resolvedName == null }
            .map { it.id }
            .toSet()

        if (needsLookupIds.isEmpty()) return

        // Mark unresolved visible items as loading so skeleton loaders render immediately
        _uiState.update { st ->
            st.copy(
                trafficSegmentsInView = st.trafficSegmentsInView.map { seg ->
                    if (seg.id in needsLookupIds) seg.copy(isResolvingName = true) else seg
                }
            )
        }

        nameResolveJob?.cancel()
        nameResolveJob = viewModelScope.launch {
            val targets = visibleItems.filter { it.id in needsLookupIds }
            for (seg in targets) {
                if (!isActive) break
                val resolved = roadNameResolver.resolveForSegment(seg)
                _uiState.update { st ->
                    st.copy(
                        trafficSegmentsInView = st.trafficSegmentsInView.map { item ->
                            if (item.id == seg.id || item.coordCacheKey == seg.coordCacheKey) {
                                item.copy(resolvedName = resolved, isResolvingName = false)
                            } else {
                                item
                            }
                        }
                    )
                }
            }
        }
    }

    fun onIncidentMarkerTapped(incidentId: String) {
        val match = _uiState.value.liveIncidents.firstOrNull { it.id == incidentId } ?: return
        _uiState.update { it.copy(selectedIncident = match) }
    }

    fun selectIncident(incident: TrafficIncident) {
        _uiState.update {
            it.copy(
                selectedIncident = incident,
                focusPoint = incident.position,
                focusPointNonce = it.focusPointNonce + 1
            )
        }
    }

    fun dismissSelectedIncident() {
        _uiState.update { it.copy(selectedIncident = null) }
    }

    fun focusOnIncident(incident: TrafficIncident) {
        _uiState.update {
            it.copy(
                focusPoint = incident.position,
                focusPointNonce = it.focusPointNonce + 1
            )
        }
    }

    fun setTrafficAheadHorizon(horizon: TrafficAheadHorizon) {
        _uiState.update { it.copy(trafficAheadHorizon = horizon) }
    }

    fun openWhyComparisonSheet(isPro: Boolean) {
        handleProFeatureAccess(ProFeature.ROUTE_COMPARISON_WHY, isPro) {
            if (_uiState.value.routeOptions.isEmpty()) {
                showStatusBanner("Search a destination first to compare routes.")
            } else {
                _uiState.update { it.copy(isWhyComparisonSheetOpen = true) }
            }
        }
    }

    fun closeWhyComparisonSheet() {
        _uiState.update { it.copy(isWhyComparisonSheetOpen = false) }
    }

    fun openDeparturePlanner(isPro: Boolean) {
        handleProFeatureAccess(ProFeature.SMART_DEPARTURE_PLANNER, isPro) {
            val active = _uiState.value.activeRoute
            if (active == null) {
                showStatusBanner("Search a destination first to plan departure times.")
                return@handleProFeatureAccess
            }

            // Seed slot 0 ("Now") from the live route immediately
            val nowMillis = System.currentTimeMillis()
            val nowEstimate = DepartureSlotEstimate(
                offsetMinutes = 0,
                departAtIso = RouteMath.formatIsoUtcForOffsetMinutes(0),
                departureClockLabel = "Now",
                arrivalClockLabel = RouteMath.formatClockForEpoch(nowMillis + active.travelTimeSeconds * 1000L),
                travelTimeSeconds = active.travelTimeSeconds,
                trafficDelaySeconds = active.trafficDelaySeconds,
                trafficLevel = active.trafficLevel,
                deltaVsNowSeconds = 0
            )

            _uiState.update { state ->
                val updatedMap = state.departureSlotEstimates.toMutableMap()
                updatedMap[0] = nowEstimate
                state.copy(
                    isDeparturePlannerOpen = true,
                    departureSlotEstimates = updatedMap,
                    departurePlannerError = null
                )
            }

            // Pre-fetch key TomTom departAt windows so the forecast bar chart shows genuine live data
            departureSweepJob?.cancel()
            departureSweepJob = viewModelScope.launch {
                val origin = _uiState.value.driverLocation?.toLatLng() ?: active.origin
                val sampleOffsets = listOf(30, 60, 90, 120, 180, 240)
                _uiState.update { it.copy(isLoadingDepartureSlot = true) }
                for (offset in sampleOffsets) {
                    if (_uiState.value.departureSlotEstimates.containsKey(offset)) continue
                    val res = navigationRepository.estimateDepartureSlot(
                        origin = origin,
                        destination = active.destination,
                        offsetMinutes = offset,
                        baselineNowSeconds = active.travelTimeSeconds
                    )
                    res.onSuccess { est ->
                        _uiState.update { st ->
                            st.copy(
                                departureSlotEstimates = st.departureSlotEstimates + (offset to est),
                                departurePlannerError = null
                            )
                        }
                    }.onFailure { err ->
                        _uiState.update { st ->
                            st.copy(departurePlannerError = err.localizedMessage ?: "Forecast unavailable")
                        }
                    }
                }
                _uiState.update { it.copy(isLoadingDepartureSlot = false) }
            }
        }
    }

    fun closeDeparturePlanner() {
        departureSweepJob?.cancel()
        departureSliderJob?.cancel()
        _uiState.update { it.copy(isDeparturePlannerOpen = false, isLoadingDepartureSlot = false) }
    }

    fun onDepartureOffsetChanged(offsetMinutes: Int) {
        val clamped = offsetMinutes.coerceIn(0, 240)
        _uiState.update {
            it.copy(
                departureSelectedOffsetMinutes = clamped,
                departurePlannerError = null
            )
        }
        if (_uiState.value.departureSlotEstimates.containsKey(clamped)) return

        val active = _uiState.value.activeRoute ?: return
        val origin = _uiState.value.driverLocation?.toLatLng() ?: active.origin
        val baseline = _uiState.value.departureSlotEstimates[0]?.travelTimeSeconds ?: active.travelTimeSeconds

        departureSliderJob?.cancel()
        departureSliderJob = viewModelScope.launch {
            delay(220L)
            _uiState.update { it.copy(isLoadingDepartureSlot = true) }
            val res = navigationRepository.estimateDepartureSlot(
                origin = origin,
                destination = active.destination,
                offsetMinutes = clamped,
                baselineNowSeconds = baseline
            )
            res.onSuccess { est ->
                _uiState.update { st ->
                    st.copy(
                        isLoadingDepartureSlot = false,
                        departureSlotEstimates = st.departureSlotEstimates + (clamped to est),
                        departurePlannerError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update { st ->
                    st.copy(
                        isLoadingDepartureSlot = false,
                        departurePlannerError = err.localizedMessage ?: "Unable to fetch departAt forecast"
                    )
                }
            }
        }
    }

    fun applyDepartureWindow(estimate: DepartureSlotEstimate) {
        val active = _uiState.value.activeRoute ?: return
        val origin = _uiState.value.driverLocation?.toLatLng() ?: active.origin
        closeDeparturePlanner()

        if (estimate.offsetMinutes == 0) {
            resetDepartureToNow()
            return
        }

        val label = "Leave ${estimate.departureClockLabel} (ETA ${estimate.arrivalClockLabel})"
        _uiState.update {
            it.copy(
                isRouting = true,
                appliedDepartureLabel = label,
                statusBannerMessage = "Updated route for ${estimate.departureClockLabel} departure"
            )
        }
        viewModelScope.launch {
            val res = navigationRepository.calculateRoutes(
                origin = origin,
                destination = active.destination,
                destinationName = active.destinationName,
                destinationAddress = active.destinationAddress,
                departAtIso = estimate.departAtIso
            )
            res.onSuccess { routes ->
                _uiState.update {
                    it.copy(
                        isRouting = false,
                        routeOptions = routes,
                        selectedRouteIndex = 0,
                        lastLiveUpdateEpochMillis = System.currentTimeMillis()
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isRouting = false,
                        statusBannerMessage = err.localizedMessage ?: "Failed to apply departure window"
                    )
                }
            }
        }
    }

    fun resetDepartureToNow() {
        val active = _uiState.value.activeRoute
        closeDeparturePlanner()
        _uiState.update {
            it.copy(
                appliedDepartureLabel = null,
                departureSelectedOffsetMinutes = 0
            )
        }
        if (active != null && _uiState.value.isOnline) {
            viewModelScope.launch {
                refreshActiveRouteLive(active)
                showStatusBanner("Switched back to Leave Now live traffic.")
            }
        }
    }

    fun savePlace(
        label: String,
        address: String,
        category: PlaceCategory,
        latitude: Double,
        longitude: Double
    ) {
        viewModelScope.launch {
            val res = placesRepository.upsertSavedPlace(
                userId = currentUserId,
                label = label,
                address = address,
                category = category,
                latitude = latitude,
                longitude = longitude
            )
            res.onSuccess {
                _uiState.update { it.copy(statusBannerMessage = "Saved ${category.displayLabel}: $label") }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusBannerMessage = err.localizedMessage ?: "Failed to save place")
                }
            }
        }
    }

    fun deleteSavedPlace(placeId: String) {
        viewModelScope.launch {
            placesRepository.deleteSavedPlace(currentUserId, placeId)
        }
    }

    fun deleteRecentSearch(searchId: String) {
        viewModelScope.launch {
            placesRepository.deleteRecentSearch(currentUserId, searchId)
        }
    }

    // ---------------- Offline Cache ----------------

    fun openOfflineSheet(isPro: Boolean) {
        handleProFeatureAccess(ProFeature.OFFLINE_MAPS, isPro) {
            offlineTileManager.refreshCachedRegions()
            _uiState.update { it.copy(isOfflineSheetOpen = true) }
        }
    }

    fun closeOfflineSheet() {
        _uiState.update { it.copy(isOfflineSheetOpen = false) }
    }

    fun downloadOfflineAreaCache() {
        val state = _uiState.value
        val center = state.driverLocation?.toLatLng() ?: state.mapCenter
        val label = if (state.driverLocation != null) "Current GPS Area" else "Delhi NCR Core"
        offlineTileManager.downloadAreaAround(
            center = center,
            regionLabel = label,
            styleOption = state.mapStyle,
            isDarkCockpit = state.isDarkCockpit
        )
    }

    fun clearOfflineTileCache() {
        offlineTileManager.clearAllRegions()
    }

    fun loadCachedLastRoute() {
        val cached = _uiState.value.cachedLastRoute ?: return
        _uiState.update {
            it.copy(
                isOfflineSheetOpen = false,
                routeOptions = listOf(cached),
                selectedRouteIndex = 0,
                cameraFitNonce = it.cameraFitNonce + 1,
                statusBannerMessage = "Loaded cached route to ${cached.destinationName}"
            )
        }
    }

    // ---------------- Stage 3: Speed Cameras, Enforcement Alerts & Community Reports ----------------

    fun syncSpeedCamerasForCurrentArea(force: Boolean = false) {
        val state = _uiState.value
        if (!state.isOnline || !state.showCamerasLayer) return
        val center = latestVisibleBounds?.center() ?: state.driverLocation?.toLatLng() ?: state.mapCenter
        val bounds = latestVisibleBounds

        cameraSyncJob?.cancel()
        cameraSyncJob = viewModelScope.launch {
            _uiState.update { it.copy(isSyncingCameras = true) }
            val result = speedCameraRepository.syncCamerasForArea(
                center = center,
                visibleBounds = bounds,
                forceRefresh = force
            )
            _uiState.update { it.copy(isSyncingCameras = false) }
            result.onFailure { err ->
                Log.w(TAG, "OSM speed camera sync skipped/failed: ${err.message}")
            }
        }
    }

    fun toggleCamerasLayer() {
        val next = !_uiState.value.showCamerasLayer
        viewModelScope.launch {
            preferencesRepository.setShowCamerasLayer(next)
        }
        _uiState.update {
            it.copy(
                showCamerasLayer = next,
                selectedEnforcementMarker = if (!next) null else it.selectedEnforcementMarker,
                statusBannerMessage = if (next) "Speed cameras & community reports shown" else "Speed camera layer hidden"
            )
        }
        if (next) {
            syncSpeedCamerasForCurrentArea()
        }
    }

    fun toggleCameraQuietMode(isPro: Boolean) {
        handleProFeatureAccess(ProFeature.CAMERA_ALERTS_DRIVING, isPro) {
            val next = !_uiState.value.cameraQuietMode
            voiceEngine.cameraQuietMode = next
            viewModelScope.launch {
                preferencesRepository.setCameraQuietMode(next)
            }
            _uiState.update {
                it.copy(
                    cameraQuietMode = next,
                    statusBannerMessage = if (next) {
                        "Camera Quiet Mode ON (visual alerts only)"
                    } else {
                        "Camera Voice & Chime Alerts ON"
                    }
                )
            }
        }
    }

    fun onCameraMarkerTapped(cameraId: String) {
        val marker = _uiState.value.allEnforcementMarkers.firstOrNull { it.id == cameraId } ?: return
        selectEnforcementMarker(marker)
    }

    fun selectEnforcementMarker(marker: EnforcementMarker) {
        _uiState.update {
            it.copy(
                selectedEnforcementMarker = marker,
                selectedIncident = null
            )
        }
    }

    fun dismissSelectedCamera() {
        _uiState.update { it.copy(selectedEnforcementMarker = null) }
    }

    fun focusOnCamera(marker: EnforcementMarker) {
        _uiState.update {
            it.copy(
                selectedEnforcementMarker = marker,
                focusPoint = marker.point,
                focusPointNonce = it.focusPointNonce + 1
            )
        }
    }

    fun openQuickReportSheet() {
        val state = _uiState.value
        val targetPoint = state.driverLocation?.toLatLng()
            ?: latestVisibleBounds?.center()
            ?: state.mapCenter
        _uiState.update {
            it.copy(
                isQuickReportSheetOpen = true,
                quickReportRoadLabel = "Resolving road name..."
            )
        }
        viewModelScope.launch {
            val resolved = roadNameResolver.resolvePoint(targetPoint)
            val label = buildString {
                append(resolved.roadName)
                if (resolved.locality.isNotBlank() && resolved.locality != resolved.roadName) {
                    append(", ")
                    append(resolved.locality)
                }
            }
            _uiState.update { it.copy(quickReportRoadLabel = label) }
        }
    }

    fun closeQuickReportSheet() {
        _uiState.update { it.copy(isQuickReportSheetOpen = false) }
    }

    fun submitCommunityReport(type: EnforcementType, speedLimitKmh: Int?) {
        val state = _uiState.value
        val targetPoint = state.driverLocation?.toLatLng()
            ?: latestVisibleBounds?.center()
            ?: state.mapCenter
        val roadLabel = state.quickReportRoadLabel
            .takeIf { it != "Resolving road name..." && it != "Locating street..." }
            .orEmpty()

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingReport = true) }
            val res = communityReportsRepository.submitReport(
                userId = currentUserId,
                type = type,
                location = targetPoint,
                speedLimitKmh = speedLimitKmh,
                roadName = roadLabel
            )
            res.onSuccess { marker ->
                _uiState.update {
                    it.copy(
                        isSubmittingReport = false,
                        isQuickReportSheetOpen = false,
                        showCamerasLayer = true,
                        selectedEnforcementMarker = marker,
                        focusPoint = marker.point,
                        focusPointNonce = it.focusPointNonce + 1,
                        statusBannerMessage = if (currentUserId != null) {
                            "${type.displayName} shared with nearby drivers."
                        } else {
                            "${type.displayName} saved locally on map."
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingReport = false,
                        statusBannerMessage = err.localizedMessage ?: "Unable to submit report."
                    )
                }
            }
        }
    }

    fun voteCommunityReport(marker: EnforcementMarker, confirm: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isVotingReport = true) }
            val res = communityReportsRepository.voteReport(
                userId = currentUserId,
                marker = marker,
                confirm = confirm
            )
            res.onSuccess {
                _uiState.update {
                    it.copy(
                        isVotingReport = false,
                        statusBannerMessage = if (confirm) {
                            "Confirmed still there (+1)"
                        } else {
                            "Marked as gone — thanks for updating"
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isVotingReport = false,
                        statusBannerMessage = err.localizedMessage ?: "Unable to record confirmation."
                    )
                }
            }
        }
    }

    fun deleteOwnCommunityReport(marker: EnforcementMarker) {
        viewModelScope.launch {
            val res = communityReportsRepository.deleteOwnReport(currentUserId, marker)
            res.onSuccess {
                _uiState.update {
                    it.copy(
                        selectedEnforcementMarker = null,
                        statusBannerMessage = "Removed your report."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusBannerMessage = err.localizedMessage ?: "Unable to remove report.")
                }
            }
        }
    }

    private fun evaluateActiveCameraAlert() {
        val state = _uiState.value
        // Active driving camera alerts (1 km / 500 m / 200 m + audio + overspeed) are Pro-gated via usePlan()
        if (!state.planSnapshot.isPro || !state.showCamerasLayer) {
            if (state.activeCameraAlert != null) {
                _uiState.update { it.copy(activeCameraAlert = null) }
            }
            return
        }

        val alert = CameraAlertEngine.evaluateUpcomingAlert(
            driverLocation = state.driverLocation,
            activeRoute = state.activeRoute,
            markers = state.allEnforcementMarkers
        )
        _uiState.update { it.copy(activeCameraAlert = alert) }

        if (alert != null) {
            if (state.isNavigating) {
                sessionPassedCameraIds.add(alert.marker.id)
            }
            val limitPhrase = alert.marker.speedLimitKmh?.let { ", speed limit $it" }.orEmpty()
            val dedupeKey = if (alert.isOverspeed) {
                "cam_${alert.marker.id}_${alert.stage.name}_overspeed"
            } else {
                "cam_${alert.marker.id}_${alert.stage.name}"
            }
            val spoken = when {
                alert.isOverspeed ->
                    "Caution. ${alert.marker.type.displayName} ${alert.stage.spokenDistance}$limitPhrase. You are over the limit, slow down."
                alert.stage == com.example.data.model.CameraAlertStage.IMMINENT_200M ->
                    "${alert.marker.type.displayName} in 200 meters$limitPhrase."
                else ->
                    "${alert.marker.type.displayName} ${alert.stage.spokenDistance}$limitPhrase."
            }
            voiceEngine.speakCameraAlert(
                dedupeKey = dedupeKey,
                text = spoken,
                urgentTone = alert.isOverspeed || alert.stage == com.example.data.model.CameraAlertStage.IMMINENT_200M
            )
        }
    }

    // ---------------- Stage 4: Long-Trip Mode (Pro), Fatigue Guard & Arrival Summary ----------------

    fun openLongTripSheet(isPro: Boolean) {
        handleProFeatureAccess(ProFeature.LONG_TRIP_MODE, isPro) {
            if (_uiState.value.activeRoute == null) {
                showStatusBanner("Search a destination first to inspect highway stops and trip costs.")
                return@handleProFeatureAccess
            }
            _uiState.update { it.copy(isLongTripSheetOpen = true) }
            if (_uiState.value.corridorStops.isEmpty()) {
                refreshCorridorStops()
            }
        }
    }

    fun closeLongTripSheet() {
        _uiState.update { it.copy(isLongTripSheetOpen = false) }
    }

    fun refreshCorridorStops(force: Boolean = false) {
        val route = _uiState.value.activeRoute ?: return
        if (!_uiState.value.isOnline) {
            _uiState.update { it.copy(corridorStopsError = "Offline — reconnect to load highway stops.") }
            return
        }
        corridorStopsJob?.cancel()
        corridorStopsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCorridorStops = true, corridorStopsError = null) }
            val result = longTripPoiRepository.fetchCorridorStops(route, forceRefresh = force)
            result.onSuccess { stops ->
                _uiState.update {
                    it.copy(
                        isLoadingCorridorStops = false,
                        corridorStops = stops,
                        corridorStopsError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingCorridorStops = false,
                        corridorStopsError = err.localizedMessage ?: "Unable to fetch highway Fuel & EV stops."
                    )
                }
            }
        }
    }

    fun updateVehicleCostProfile(profile: VehicleCostProfile) {
        viewModelScope.launch {
            preferencesRepository.setVehicleCostProfile(profile)
        }
        _uiState.update {
            it.copy(
                vehicleCostProfile = profile,
                fatigueBreakState = it.fatigueBreakState.copy(intervalMinutes = profile.fatigueIntervalMinutes),
                statusBannerMessage = "Updated ${profile.powertrain.displayName} trip cost rates."
            )
        }
    }

    fun focusOnCorridorStop(stop: HighwayCorridorStop) {
        _uiState.update {
            it.copy(
                isLongTripSheetOpen = false,
                focusPoint = stop.point,
                focusPointNonce = it.focusPointNonce + 1,
                statusBannerMessage = "${stop.name} (${RouteMath.formatDistance(stop.distanceAlongRouteMeters)} along route)"
            )
        }
    }

    fun navigateToCorridorStop(stop: HighwayCorridorStop) {
        _uiState.update { it.copy(isLongTripSheetOpen = false) }
        selectDestinationAndRoute(
            name = stop.name,
            address = buildString {
                append(stop.category.label)
                if (stop.detailTag.isNotBlank()) {
                    append(" • ")
                    append(stop.detailTag)
                }
            },
            destination = stop.point
        )
    }

    fun resetFatigueBreakTimer() {
        fatigueAnchorMillis = System.currentTimeMillis()
        _uiState.update {
            it.copy(
                fatigueBreakState = FatigueBreakState(
                    drivingElapsedMinutes = 0,
                    intervalMinutes = it.vehicleCostProfile.fatigueIntervalMinutes,
                    isBreakDue = false,
                    isDismissedForCurrentInterval = false
                ),
                statusBannerMessage = "Fatigue break timer reset."
            )
        }
    }

    private fun startFatigueBreakTicker() {
        fatigueTimerJob?.cancel()
        fatigueTimerJob = viewModelScope.launch {
            while (isActive && _uiState.value.isNavigating) {
                delay(60_000L)
                val state = _uiState.value
                if (!state.isNavigating) break
                val elapsedMinutes = ((System.currentTimeMillis() - fatigueAnchorMillis) / 60_000L).toInt().coerceAtLeast(0)
                val interval = state.vehicleCostProfile.fatigueIntervalMinutes
                val wasDue = state.fatigueBreakState.isBreakDue
                val nowDue = state.planSnapshot.isPro && elapsedMinutes >= interval

                _uiState.update {
                    it.copy(
                        fatigueBreakState = it.fatigueBreakState.copy(
                            drivingElapsedMinutes = elapsedMinutes,
                            intervalMinutes = interval,
                            isBreakDue = nowDue
                        )
                    )
                }

                if (nowDue && !wasDue) {
                    voiceEngine.speakImmediate(
                        "You have been driving for ${elapsedMinutes / 60} hours. Consider taking a 15-minute rest break."
                    )
                }
            }
        }
    }

    fun dismissTripSummary() {
        _uiState.update { it.copy(completedTripSummary = null) }
    }

    fun showStatusBanner(message: String) {
        _uiState.update { it.copy(statusBannerMessage = message) }
    }

    fun dismissStatusBanner() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        locationJob?.cancel()
        searchJob?.cancel()
        autoRefreshJob?.cancel()
        incidentFetchJob?.cancel()
        viewportDebounceJob?.cancel()
        nameResolveJob?.cancel()
        departureSweepJob?.cancel()
        departureSliderJob?.cancel()
        setupCheckJob?.cancel()
        cameraSyncJob?.cancel()
        corridorStopsJob?.cancel()
        fatigueTimerJob?.cancel()
        voiceEngine.shutdown()
    }

    private companion object {
        const val TAG = "CockpitVM"
        const val AUTO_REFRESH_INTERVAL_MS = 45_000L
        const val OFF_ROUTE_THRESHOLD_METERS = 65.0
        const val REROUTE_COOLDOWN_MS = 15_000L
    }
}
