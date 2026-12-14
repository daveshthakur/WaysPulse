package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.MapStyleOption
import com.example.data.model.VehicleCostProfile
import com.example.data.model.VehiclePowertrain
import com.example.service.VoiceSpeechRate
import com.example.ui.theme.CockpitThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.roadPulseDataStore by preferencesDataStore(name = "roadpulse_prefs")

class PreferencesRepository(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val mapStyleKey = stringPreferencesKey("map_style")
    private val voiceEnabledKey = booleanPreferencesKey("voice_enabled")
    private val voiceSpeechRateKey = stringPreferencesKey("voice_speech_rate")
    private val cameraQuietModeKey = booleanPreferencesKey("camera_quiet_mode")
    private val showCamerasLayerKey = booleanPreferencesKey("show_cameras_layer")
    private val powertrainKey = stringPreferencesKey("vehicle_powertrain")
    private val efficiencyKey = doublePreferencesKey("vehicle_efficiency_km_per_unit")
    private val unitPriceKey = doublePreferencesKey("vehicle_unit_price_inr")
    private val tollRateKey = doublePreferencesKey("vehicle_toll_rate_inr_per_km")
    private val fatigueIntervalKey = intPreferencesKey("fatigue_break_interval_minutes")

    val themeMode: Flow<CockpitThemeMode> = context.roadPulseDataStore.data.map { prefs ->
        val raw = prefs[themeModeKey]
        CockpitThemeMode.entries.firstOrNull { it.name == raw } ?: CockpitThemeMode.DARK
    }

    val mapStyle: Flow<MapStyleOption> = context.roadPulseDataStore.data.map { prefs ->
        val raw = prefs[mapStyleKey]
        MapStyleOption.entries.firstOrNull { it.name == raw } ?: MapStyleOption.MAP
    }

    val voiceEnabled: Flow<Boolean> = context.roadPulseDataStore.data.map { prefs ->
        prefs[voiceEnabledKey] ?: true
    }

    val voiceSpeechRate: Flow<VoiceSpeechRate> = context.roadPulseDataStore.data.map { prefs ->
        VoiceSpeechRate.fromRaw(prefs[voiceSpeechRateKey])
    }

    val cameraQuietMode: Flow<Boolean> = context.roadPulseDataStore.data.map { prefs ->
        prefs[cameraQuietModeKey] ?: false
    }

    val showCamerasLayer: Flow<Boolean> = context.roadPulseDataStore.data.map { prefs ->
        prefs[showCamerasLayerKey] ?: true
    }

    val vehicleCostProfile: Flow<VehicleCostProfile> = context.roadPulseDataStore.data.map { prefs ->
        val powertrain = VehiclePowertrain.fromRaw(prefs[powertrainKey])
        VehicleCostProfile(
            powertrain = powertrain,
            efficiencyKmPerUnit = prefs[efficiencyKey] ?: powertrain.defaultEfficiency,
            unitPriceInr = prefs[unitPriceKey] ?: powertrain.defaultUnitPriceInr,
            tollRateInrPerKm = prefs[tollRateKey] ?: 2.20,
            fatigueIntervalMinutes = (prefs[fatigueIntervalKey] ?: 120).coerceIn(30, 240)
        )
    }

    suspend fun setThemeMode(mode: CockpitThemeMode) {
        context.roadPulseDataStore.edit { it[themeModeKey] = mode.name }
    }

    suspend fun setMapStyle(style: MapStyleOption) {
        context.roadPulseDataStore.edit { it[mapStyleKey] = style.name }
    }

    suspend fun setVoiceEnabled(enabled: Boolean) {
        context.roadPulseDataStore.edit { it[voiceEnabledKey] = enabled }
    }

    suspend fun setVoiceSpeechRate(rate: VoiceSpeechRate) {
        context.roadPulseDataStore.edit { it[voiceSpeechRateKey] = rate.name }
    }

    suspend fun setCameraQuietMode(enabled: Boolean) {
        context.roadPulseDataStore.edit { it[cameraQuietModeKey] = enabled }
    }

    suspend fun setShowCamerasLayer(visible: Boolean) {
        context.roadPulseDataStore.edit { it[showCamerasLayerKey] = visible }
    }

    suspend fun setVehicleCostProfile(profile: VehicleCostProfile) {
        context.roadPulseDataStore.edit { prefs ->
            prefs[powertrainKey] = profile.powertrain.name
            prefs[efficiencyKey] = profile.efficiencyKmPerUnit.coerceIn(1.0, 120.0)
            prefs[unitPriceKey] = profile.unitPriceInr.coerceIn(0.0, 500.0)
            prefs[tollRateKey] = profile.tollRateInrPerKm.coerceIn(0.0, 50.0)
            prefs[fatigueIntervalKey] = profile.fatigueIntervalMinutes.coerceIn(30, 240)
        }
    }
}
