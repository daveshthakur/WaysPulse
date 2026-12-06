package com.example.data.repository

import android.os.SystemClock
import com.example.data.model.DiagnosticCheckItem
import com.example.data.model.DiagnosticStatus
import com.example.data.network.ApiKeys
import com.example.data.network.MapboxApiService
import com.example.data.network.NetworkModule
import com.example.data.network.TomTomApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DiagnosticsRepository(
    private val mapboxService: MapboxApiService = NetworkModule.mapboxService,
    private val tomtomService: TomTomApiService = NetworkModule.tomtomService
) {
    companion object {
        const val ID_MAPBOX_TOKEN = "mapbox_token"
        const val ID_TOMTOM_ROUTING = "tomtom_routing"
        const val ID_TOMTOM_TILE = "tomtom_tile"

        // Delhi (Connaught Place / Central) -> Gurugram
        private const val DELHI_TO_GURUGRAM = "28.6139,77.2090:28.4595,77.0266"
    }

    fun initialChecks(): List<DiagnosticCheckItem> = listOf(
        DiagnosticCheckItem(
            id = ID_MAPBOX_TOKEN,
            title = "Mapbox Token Verification",
            endpoint = "GET /tokens/v2"
        ),
        DiagnosticCheckItem(
            id = ID_TOMTOM_ROUTING,
            title = "TomTom Live Routing (Delhi → Gurugram)",
            endpoint = "GET /routing/1/calculateRoute/28.6139,77.2090:28.4595,77.0266"
        ),
        DiagnosticCheckItem(
            id = ID_TOMTOM_TILE,
            title = "TomTom Traffic Flow Tile",
            endpoint = "GET /traffic/map/4/tile/flow/relative/10/732/439.png"
        )
    )

    suspend fun verifyMapboxToken(): DiagnosticCheckItem = withContext(Dispatchers.IO) {
        val base = initialChecks()[0]
        if (!ApiKeys.isMapboxConfigured()) {
            return@withContext base.copy(
                status = DiagnosticStatus.FAILED,
                detail = "MAPBOX_TOKEN not configured in AI Studio Secrets"
            )
        }
        val start = SystemClock.elapsedRealtime()
        try {
            val response = mapboxService.verifyToken(ApiKeys.mapboxToken)
            val elapsed = SystemClock.elapsedRealtime() - start
            val code = response.body()?.code
            if (response.isSuccessful && code.equals("TokenValid", ignoreCase = true)) {
                base.copy(
                    status = DiagnosticStatus.PASSED,
                    httpCode = response.code(),
                    latencyMs = elapsed,
                    detail = "TokenValid • Styles & Geocoding ready"
                )
            } else {
                base.copy(
                    status = DiagnosticStatus.FAILED,
                    httpCode = response.code(),
                    latencyMs = elapsed,
                    detail = "Mapbox returned ${code ?: "HTTP ${response.code()}"}"
                )
            }
        } catch (e: Exception) {
            base.copy(
                status = DiagnosticStatus.FAILED,
                latencyMs = SystemClock.elapsedRealtime() - start,
                detail = e.localizedMessage ?: "Network unreachable"
            )
        }
    }

    suspend fun verifyTomTomRouting(): DiagnosticCheckItem = withContext(Dispatchers.IO) {
        val base = initialChecks()[1]
        if (!ApiKeys.isTomTomConfigured()) {
            return@withContext base.copy(
                status = DiagnosticStatus.FAILED,
                detail = "TOMTOM_KEY not configured in AI Studio Secrets"
            )
        }
        val start = SystemClock.elapsedRealtime()
        try {
            val response = tomtomService.calculateRoute(
                locations = DELHI_TO_GURUGRAM,
                apiKey = ApiKeys.tomtomKey,
                traffic = true,
                maxAlternatives = 1
            )
            val elapsed = SystemClock.elapsedRealtime() - start
            val firstRoute = response.body()?.routes?.firstOrNull()?.summary
            if (response.isSuccessful && firstRoute != null && firstRoute.lengthInMeters > 0) {
                val km = String.format("%.1f km", firstRoute.lengthInMeters / 1000.0)
                val min = (firstRoute.travelTimeInSeconds / 60).coerceAtLeast(1)
                val delayMin = firstRoute.trafficDelayInSeconds / 60
                val delaySuffix = if (delayMin > 0) " (+${delayMin}m delay)" else " (free flow)"
                base.copy(
                    status = DiagnosticStatus.PASSED,
                    httpCode = response.code(),
                    latencyMs = elapsed,
                    detail = "$km • ${min} min$delaySuffix"
                )
            } else {
                base.copy(
                    status = DiagnosticStatus.FAILED,
                    httpCode = response.code(),
                    latencyMs = elapsed,
                    detail = "Routing check failed (HTTP ${response.code()})"
                )
            }
        } catch (e: Exception) {
            base.copy(
                status = DiagnosticStatus.FAILED,
                latencyMs = SystemClock.elapsedRealtime() - start,
                detail = e.localizedMessage ?: "Network unreachable"
            )
        }
    }

    suspend fun verifyTomTomTrafficTile(): DiagnosticCheckItem = withContext(Dispatchers.IO) {
        val base = initialChecks()[2]
        if (!ApiKeys.isTomTomConfigured()) {
            return@withContext base.copy(
                status = DiagnosticStatus.FAILED,
                detail = "TOMTOM_KEY not configured in AI Studio Secrets"
            )
        }
        val start = SystemClock.elapsedRealtime()
        try {
            val response = tomtomService.fetchTrafficFlowTile(
                z = 10,
                x = 732,
                y = 439,
                apiKey = ApiKeys.tomtomKey
            )
            val elapsed = SystemClock.elapsedRealtime() - start
            val bytes = response.body()?.bytes()
            val isPng = bytes != null && bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()
            if (response.isSuccessful && isPng) {
                val kb = String.format("%.1f KB", bytes!!.size / 1024.0)
                base.copy(
                    status = DiagnosticStatus.PASSED,
                    httpCode = response.code(),
                    latencyMs = elapsed,
                    detail = "Valid PNG tile ($kb) • Delhi NCR grid"
                )
            } else {
                base.copy(
                    status = DiagnosticStatus.FAILED,
                    httpCode = response.code(),
                    latencyMs = elapsed,
                    detail = "Tile check failed (HTTP ${response.code()})"
                )
            }
        } catch (e: Exception) {
            base.copy(
                status = DiagnosticStatus.FAILED,
                latencyMs = SystemClock.elapsedRealtime() - start,
                detail = e.localizedMessage ?: "Network unreachable"
            )
        }
    }
}
