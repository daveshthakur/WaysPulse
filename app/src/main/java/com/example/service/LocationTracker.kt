package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.example.data.model.DriverLocation
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class LocationTracker(context: Context) {
    private val fusedClient =
        LocationServices.getFusedLocationProviderClient(context.applicationContext)

    @SuppressLint("MissingPermission")
    fun locationUpdates(): Flow<DriverLocation> = callbackFlow {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000L)
            .setMinUpdateIntervalMillis(1000L)
            .setMinUpdateDistanceMeters(2f)
            .build()

        // Emit last known location immediately if available for fast lock
        fusedClient.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                trySend(
                    DriverLocation(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        speedMetersPerSecond = if (loc.hasSpeed()) loc.speed else 0f,
                        bearingDegrees = if (loc.hasBearing()) loc.bearing else 0f,
                        accuracyMeters = loc.accuracy,
                        timestampMillis = loc.time
                    )
                )
            }
        }

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                trySend(
                    DriverLocation(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        speedMetersPerSecond = if (loc.hasSpeed()) loc.speed else 0f,
                        bearingDegrees = if (loc.hasBearing()) loc.bearing else 0f,
                        accuracyMeters = loc.accuracy,
                        timestampMillis = loc.time
                    )
                )
            }
        }

        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        awaitClose {
            fusedClient.removeLocationUpdates(callback)
        }
    }
}
