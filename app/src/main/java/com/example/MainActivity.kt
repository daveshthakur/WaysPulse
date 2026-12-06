package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firestore.CommunityReportsRepository
import com.example.data.firestore.FirebaseConfigGuard
import com.example.data.firestore.PlacesRepository
import com.example.data.firestore.PlanRepository
import com.example.data.local.PreferencesRepository
import com.example.data.local.RoadPulseDatabase
import com.example.data.network.NetworkMonitor
import com.example.data.repository.DiagnosticsRepository
import com.example.data.repository.NavigationRepository
import com.example.data.repository.RoadNameResolver
import com.example.data.repository.SetupDiagnosticsChecker
import com.example.data.repository.SpeedCameraRepository
import com.example.service.LocationTracker
import com.example.service.OfflineMapTileManager
import com.example.service.VoiceGuidanceEngine
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutUser
import com.example.ui.cockpit.CockpitScreen
import com.example.ui.cockpit.CockpitViewModel
import com.example.ui.diagnostics.DiagnosticsScreen
import com.example.ui.diagnostics.DiagnosticsViewModel
import com.example.ui.theme.CockpitThemeMode
import com.example.ui.theme.RoadPulseTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import org.maplibre.android.MapLibre

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MapLibre.getInstance(applicationContext)

        setContent {
            RoadPulseAppRoot()
        }
    }
}

/**
 * Root composition: The map ALWAYS opens first with no login wall.
 * Guest use is the default (`currentUser == null`); signing in with Google is optional
 * via the top bar, Settings/Profile sheet, or Pro feature gate bottom sheet.
 */
@Composable
private fun RoadPulseAppRoot() {
    val context = LocalContext.current
    val isFirebaseReady = remember(context) { FirebaseConfigGuard.isFirebaseConfigured(context) }

    var currentUser by remember {
        mutableStateOf<FirebaseUser?>(
            if (isFirebaseReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null
        )
    }

    if (isFirebaseReady) {
        DisposableEffect(Unit) {
            val auth = Firebase.auth
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                currentUser = firebaseAuth.currentUser
            }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
    }

    val sessionKey = currentUser?.uid ?: "guest"
    key(sessionKey) {
        RoadPulseSessionHost(
            currentUser = currentUser,
            sessionKey = sessionKey,
            onAuthStateUpdated = {
                currentUser = if (isFirebaseReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null
            }
        )
    }
}

@Composable
private fun RoadPulseSessionHost(
    currentUser: FirebaseUser?,
    sessionKey: String,
    onAuthStateUpdated: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authErrorMessage by remember { mutableStateOf<String?>(null) }

    val cockpitViewModel: CockpitViewModel = viewModel(
        key = "cockpit_$sessionKey",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val firestore = FirebaseConfigGuard.getFirestoreOrNull(app)
                val roomDb = RoadPulseDatabase.getInstance(app)
                CockpitViewModel(
                    currentUserId = currentUser?.uid,
                    placesRepository = PlacesRepository(firestore, roomDb.roadPulseDao()),
                    planRepository = PlanRepository(firestore),
                    navigationRepository = NavigationRepository(roomDb.roadPulseDao()),
                    speedCameraRepository = SpeedCameraRepository(roomDb.roadPulseDao()),
                    communityReportsRepository = CommunityReportsRepository(firestore, roomDb.roadPulseDao()),
                    preferencesRepository = PreferencesRepository(app),
                    networkMonitor = NetworkMonitor(app),
                    locationTracker = LocationTracker(app),
                    voiceEngine = VoiceGuidanceEngine(app),
                    offlineTileManager = OfflineMapTileManager(app),
                    setupDiagnosticsChecker = SetupDiagnosticsChecker(app),
                    roadNameResolver = RoadNameResolver()
                )
            }
        }
    )

    val uiState by cockpitViewModel.uiState.collectAsStateWithLifecycle()

    if (showDiagnostics) {
        BackHandler { showDiagnostics = false }
        val diagnosticsViewModel: DiagnosticsViewModel = viewModel(
            key = "diag_$sessionKey",
            factory = viewModelFactory {
                initializer { DiagnosticsViewModel(DiagnosticsRepository()) }
            }
        )
        RoadPulseTheme(themeMode = CockpitThemeMode.DARK) {
            DiagnosticsScreen(
                viewModel = diagnosticsViewModel,
                onContinueToMap = { showDiagnostics = false }
            )
        }
    } else {
        RoadPulseTheme(themeMode = uiState.themeMode) {
            CockpitScreen(
                viewModel = cockpitViewModel,
                currentUser = currentUser,
                isSigningIn = isSigningIn,
                authErrorMessage = authErrorMessage,
                onDismissAuthError = { authErrorMessage = null },
                onSignInWithGoogle = {
                    authErrorMessage = null
                    isSigningIn = true
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            isSigningIn = false
                            onAuthStateUpdated()
                        },
                        onAuthError = { msg ->
                            isSigningIn = false
                            authErrorMessage = msg
                        },
                        scope = scope,
                        onAuthCancelled = {
                            isSigningIn = false
                        }
                    )
                },
                onSignOutClick = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = onAuthStateUpdated
                    )
                },
                onOpenDiagnostics = { showDiagnostics = true }
            )
        }
    }
}
