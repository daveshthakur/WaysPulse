package com.example.data.repository

import android.content.Context
import android.os.SystemClock
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.R
import com.example.data.firestore.FirebaseConfigGuard
import com.example.data.network.ApiKeys
import com.example.data.network.NetworkModule
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Request

data class SetupEnvVarCheck(
    val variableName: String,
    val isSet: Boolean,
    val sourceLabel: String
)

enum class ServiceReachabilityState {
    CHECKING,
    REACHABLE,
    UNREACHABLE
}

data class ServiceReachabilityCheck(
    val serviceName: String,
    val state: ServiceReachabilityState = ServiceReachabilityState.CHECKING,
    val detail: String = "Checking…",
    val errorMessage: String? = null
)

data class SetupDiagnosticsReport(
    val variables: List<SetupEnvVarCheck> = emptyList(),
    val googleSignIn: ServiceReachabilityCheck = ServiceReachabilityCheck("Google Sign-In"),
    val firestore: ServiceReachabilityCheck = ServiceReachabilityCheck("Cloud Firestore"),
    val isChecking: Boolean = false
)

/**
 * Inspects required configuration variables (strictly boolean presence — NEVER exposing key values)
 * and verifies live reachability of Google Sign-In and Cloud Firestore.
 */
class SetupDiagnosticsChecker(private val context: Context) {

    fun inspectEnvironmentVariables(): List<SetupEnvVarCheck> {
        val appContext = context.applicationContext
        val firebaseOptions: FirebaseOptions? = runCatching {
            FirebaseApp.getApps(appContext).firstOrNull()?.options
        }.getOrNull()

        val webClientId = runCatching {
            appContext.getString(R.string.default_web_client_id).trim()
        }.getOrDefault("")

        val mapboxSet = ApiKeys.isMapboxConfigured()
        val tomtomSet = ApiKeys.isTomTomConfigured()

        val fbApiKeySecret = isNonPlaceholderSecret(BuildConfig.VITE_FIREBASE_API_KEY)
        val fbApiKeyNative = firebaseOptions?.apiKey?.trim()?.isNotBlank() == true
        val fbApiKeySet = fbApiKeySecret || fbApiKeyNative

        val fbProjectIdSecret = isNonPlaceholderSecret(BuildConfig.VITE_FIREBASE_PROJECT_ID)
        val fbProjectIdNative = firebaseOptions?.projectId?.trim()
            ?.let { it.isNotBlank() && it != "remixed-project-id" } == true
        val fbProjectIdSet = fbProjectIdSecret || fbProjectIdNative

        val fbAuthDomainSecret = isNonPlaceholderSecret(BuildConfig.VITE_FIREBASE_AUTH_DOMAIN)
        val fbAuthDomainNative = fbProjectIdNative && webClientId.isNotBlank()
        val fbAuthDomainSet = fbAuthDomainSecret || fbAuthDomainNative

        val fbAppIdSecret = isNonPlaceholderSecret(BuildConfig.VITE_FIREBASE_APP_ID)
        val fbAppIdNative = firebaseOptions?.applicationId?.trim()?.isNotBlank() == true
        val fbAppIdSet = fbAppIdSecret || fbAppIdNative

        return listOf(
            SetupEnvVarCheck(
                variableName = "VITE_MAPBOX_TOKEN",
                isSet = mapboxSet,
                sourceLabel = if (mapboxSet) "Configured" else "Missing"
            ),
            SetupEnvVarCheck(
                variableName = "VITE_TOMTOM_KEY",
                isSet = tomtomSet,
                sourceLabel = if (tomtomSet) "Configured" else "Missing"
            ),
            SetupEnvVarCheck(
                variableName = "VITE_FIREBASE_API_KEY",
                isSet = fbApiKeySet,
                sourceLabel = when {
                    fbApiKeySecret -> "Set via Secrets"
                    fbApiKeyNative -> "Set via google-services.json"
                    else -> "Missing"
                }
            ),
            SetupEnvVarCheck(
                variableName = "VITE_FIREBASE_AUTH_DOMAIN",
                isSet = fbAuthDomainSet,
                sourceLabel = when {
                    fbAuthDomainSecret -> "Set via Secrets"
                    fbAuthDomainNative -> "Set via Firebase Auth config"
                    else -> "Missing"
                }
            ),
            SetupEnvVarCheck(
                variableName = "VITE_FIREBASE_PROJECT_ID",
                isSet = fbProjectIdSet,
                sourceLabel = when {
                    fbProjectIdSecret -> "Set via Secrets"
                    fbProjectIdNative -> "Set via google-services.json"
                    else -> "Missing"
                }
            ),
            SetupEnvVarCheck(
                variableName = "VITE_FIREBASE_APP_ID",
                isSet = fbAppIdSet,
                sourceLabel = when {
                    fbAppIdSecret -> "Set via Secrets"
                    fbAppIdNative -> "Set via google-services.json"
                    else -> "Missing"
                }
            )
        )
    }

    suspend fun checkGoogleSignInReachability(): ServiceReachabilityCheck = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val start = SystemClock.elapsedRealtime()
        try {
            val apps = FirebaseApp.getApps(appContext)
            if (apps.isEmpty()) {
                return@withContext ServiceReachabilityCheck(
                    serviceName = "Google Sign-In",
                    state = ServiceReachabilityState.UNREACHABLE,
                    detail = "Not configured",
                    errorMessage = "FirebaseApp is not initialized (missing google-services.json)."
                )
            }

            val webClientId = runCatching {
                appContext.getString(R.string.default_web_client_id).trim()
            }.getOrDefault("")
            if (webClientId.isBlank()) {
                return@withContext ServiceReachabilityCheck(
                    serviceName = "Google Sign-In",
                    state = ServiceReachabilityState.UNREACHABLE,
                    detail = "OAuth client missing",
                    errorMessage = "Missing default_web_client_id resource for Google Sign-In."
                )
            }

            val playStatus = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext)
            if (playStatus != ConnectionResult.SUCCESS) {
                val errStr = GoogleApiAvailability.getInstance().getErrorString(playStatus)
                return@withContext ServiceReachabilityCheck(
                    serviceName = "Google Sign-In",
                    state = ServiceReachabilityState.UNREACHABLE,
                    detail = "Play Services unavailable",
                    errorMessage = "Google Play Services status $playStatus ($errStr)."
                )
            }

            // Ensure CredentialManager and FirebaseAuth bind cleanly
            CredentialManager.create(appContext)
            val currentUser = Firebase.auth.currentUser

            // Live reachability probe to Google Identity OpenID discovery endpoint (no keys sent)
            val request = Request.Builder()
                .url("https://accounts.google.com/.well-known/openid-configuration")
                .get()
                .build()
            val response = withTimeout(8_000L) {
                NetworkModule.okHttpClient.newCall(request).execute()
            }
            val elapsed = SystemClock.elapsedRealtime() - start
            response.use { res ->
                if (!res.isSuccessful) {
                    return@withContext ServiceReachabilityCheck(
                        serviceName = "Google Sign-In",
                        state = ServiceReachabilityState.UNREACHABLE,
                        detail = "HTTP ${res.code}",
                        errorMessage = "Google Identity endpoint returned HTTP ${res.code} ${res.message}."
                    )
                }
            }

            val authNote = if (currentUser != null) "Signed in" else "Ready (Guest mode)"
            ServiceReachabilityCheck(
                serviceName = "Google Sign-In",
                state = ServiceReachabilityState.REACHABLE,
                detail = "Reachable • $authNote (${elapsed}ms)",
                errorMessage = null
            )
        } catch (e: Exception) {
            ServiceReachabilityCheck(
                serviceName = "Google Sign-In",
                state = ServiceReachabilityState.UNREACHABLE,
                detail = "Unreachable",
                errorMessage = sanitizeError(e)
            )
        }
    }

    suspend fun checkFirestoreReachability(): ServiceReachabilityCheck = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val start = SystemClock.elapsedRealtime()
        val firestore = FirebaseConfigGuard.getFirestoreOrNull(appContext)
            ?: return@withContext ServiceReachabilityCheck(
                serviceName = "Cloud Firestore",
                state = ServiceReachabilityState.UNREACHABLE,
                detail = "Not configured",
                errorMessage = "Firestore is not initialized (missing FirebaseApp or firestore_database_id)."
            )

        val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        return@withContext try {
            val docId = currentUid ?: "_reachability_probe"
            withTimeout(8_000L) {
                firestore.collection("users").document(docId).get(Source.SERVER).await()
            }
            val elapsed = SystemClock.elapsedRealtime() - start
            ServiceReachabilityCheck(
                serviceName = "Cloud Firestore",
                state = ServiceReachabilityState.REACHABLE,
                detail = "Reachable • Server verified (${elapsed}ms)",
                errorMessage = null
            )
        } catch (e: FirebaseFirestoreException) {
            val elapsed = SystemClock.elapsedRealtime() - start
            // In guest mode (unauthenticated), a live PERMISSION_DENIED from Source.SERVER confirms
            // Firestore is reachable and security rules are actively enforced.
            if (currentUid == null && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                ServiceReachabilityCheck(
                    serviceName = "Cloud Firestore",
                    state = ServiceReachabilityState.REACHABLE,
                    detail = "Reachable (${elapsed}ms) • Sign in for cloud read/write",
                    errorMessage = null
                )
            } else {
                ServiceReachabilityCheck(
                    serviceName = "Cloud Firestore",
                    state = ServiceReachabilityState.UNREACHABLE,
                    detail = e.code.name,
                    errorMessage = "${e.code.name}: ${e.message ?: "Firestore request failed"}"
                )
            }
        } catch (e: Exception) {
            ServiceReachabilityCheck(
                serviceName = "Cloud Firestore",
                state = ServiceReachabilityState.UNREACHABLE,
                detail = "Unreachable",
                errorMessage = sanitizeError(e)
            )
        }
    }

    private fun isNonPlaceholderSecret(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isNotBlank() && trimmed != "UNSET"
    }

    private fun sanitizeError(e: Exception): String {
        val raw = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
        // Strip any query string tokens if a networking error includes a URL
        return raw.replace(Regex("(key|access_token)=[^&\\s]+"), "$1=[REDACTED]")
    }
}
