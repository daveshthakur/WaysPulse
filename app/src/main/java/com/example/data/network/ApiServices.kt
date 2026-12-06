package com.example.data.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

// ---------------- Mapbox API ----------------

@JsonClass(generateAdapter = true)
data class MapboxTokenResponse(
    val code: String? = null
)

@JsonClass(generateAdapter = true)
data class MapboxGeocodingResponse(
    val features: List<MapboxFeatureDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MapboxContextDto(
    val id: String = "",
    val text: String = ""
)

@JsonClass(generateAdapter = true)
data class MapboxFeatureDto(
    val id: String = "",
    val text: String = "",
    @Json(name = "place_name") val placeName: String = "",
    @Json(name = "place_type") val placeType: List<String> = emptyList(),
    val center: List<Double> = emptyList(),
    val context: List<MapboxContextDto> = emptyList()
)

interface MapboxApiService {
    @GET("tokens/v2")
    suspend fun verifyToken(
        @Query("access_token") accessToken: String
    ): Response<MapboxTokenResponse>

    @GET("geocoding/v5/mapbox.places/{query}.json")
    suspend fun geocodePlaces(
        @Path(value = "query", encoded = false) query: String,
        @Query("access_token") accessToken: String,
        @Query("proximity") proximity: String? = null,
        @Query("autocomplete") autocomplete: Boolean = true,
        @Query("limit") limit: Int = 6,
        @Query("language") language: String = "en"
    ): Response<MapboxGeocodingResponse>

    /**
     * Reverse geocodes a segment midpoint (strictly limit = 1 to respect free quota).
     */
    @GET("geocoding/v5/mapbox.places/{longitude},{latitude}.json")
    suspend fun reverseGeocode(
        @Path("longitude") longitude: Double,
        @Path("latitude") latitude: Double,
        @Query("access_token") accessToken: String,
        @Query("types") types: String = "address,street,poi,neighborhood,locality,place",
        @Query("limit") limit: Int = 1,
        @Query("language") language: String = "en"
    ): Response<MapboxGeocodingResponse>
}

// ---------------- TomTom Routing API v1 ----------------

@JsonClass(generateAdapter = true)
data class TomTomRouteResponse(
    val routes: List<TomTomRouteDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TomTomRouteDto(
    val summary: TomTomRouteSummaryDto? = null,
    val legs: List<TomTomRouteLegDto> = emptyList(),
    val sections: List<TomTomSectionDto> = emptyList(),
    val guidance: TomTomGuidanceDto? = null
)

@JsonClass(generateAdapter = true)
data class TomTomRouteSummaryDto(
    val lengthInMeters: Int = 0,
    val travelTimeInSeconds: Int = 0,
    val trafficDelayInSeconds: Int = 0,
    val noTrafficTravelTimeInSeconds: Int? = null,
    val historicTrafficTravelTimeInSeconds: Int? = null,
    val liveTrafficIncidentsTravelTimeInSeconds: Int? = null,
    val departureTime: String? = null,
    val arrivalTime: String? = null
)

@JsonClass(generateAdapter = true)
data class TomTomRouteLegDto(
    val points: List<TomTomPointDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TomTomPointDto(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class TomTomSectionDto(
    val startPointIndex: Int = 0,
    val endPointIndex: Int = 0,
    val sectionType: String = "",
    val simpleCategory: String? = null,
    val effectiveSpeedInKmh: Int? = null,
    val delayInSeconds: Int? = null,
    val magnitudeOfDelay: Int? = null
)

@JsonClass(generateAdapter = true)
data class TomTomGuidanceDto(
    val instructions: List<TomTomInstructionDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TomTomInstructionDto(
    val routeOffsetInMeters: Int = 0,
    val travelTimeInSeconds: Int = 0,
    val maneuver: String? = null,
    val message: String? = null,
    val street: String? = null,
    val point: TomTomPointDto? = null
)

// ---------------- TomTom Traffic API v5 & Flow Tiles ----------------

interface TomTomApiService {
    @GET("routing/1/calculateRoute/{locations}/json")
    suspend fun calculateRoute(
        @Path("locations", encoded = true) locations: String,
        @Query("key") apiKey: String,
        @Query("traffic") traffic: Boolean = true,
        @Query("maxAlternatives") maxAlternatives: Int = 2,
        @Query("instructionsType") instructionsType: String = "text",
        @Query("language") language: String = "en-US",
        @Query("routeRepresentation") routeRepresentation: String = "polyline",
        @Query("computeTravelTimeFor") computeTravelTimeFor: String = "all",
        @Query("sectionType") sectionTypes: List<String> = listOf("traffic", "motorway", "urban", "tollRoad"),
        @Query("departAt") departAt: String? = null
    ): Response<TomTomRouteResponse>

    @GET("traffic/map/4/tile/flow/relative/{z}/{x}/{y}.png")
    suspend fun fetchTrafficFlowTile(
        @Path("z") z: Int,
        @Path("x") x: Int,
        @Path("y") y: Int,
        @Query("key") apiKey: String
    ): Response<ResponseBody>

    /**
     * TomTom Traffic Incidents API v5 (raw JSON response parsed safely for polymorphic
     * GeoJSON Point vs LineString geometries).
     */
    @GET("traffic/services/5/incidentDetails")
    suspend fun fetchTrafficIncidents(
        @Query("key") apiKey: String,
        @Query("bbox") bbox: String,
        @Query("fields") fields: String = "{incidents{type,geometry{type,coordinates},properties{id,iconCategory,magnitudeOfDelay,events{description,code},startTime,endTime,from,to,length,delay,roadNumbers}}}",
        @Query("language") language: String = "en-GB",
        @Query("categoryFilter") categoryFilter: String = "0,1,2,3,4,5,6,7,8,9,10,11,14",
        @Query("timeValidityFilter") timeValidityFilter: String = "present"
    ): Response<ResponseBody>
}

// ---------------- OpenStreetMap Overpass API ----------------

interface OverpassApiService {
    @retrofit2.http.FormUrlEncoded
    @retrofit2.http.POST("interpreter")
    suspend fun queryOverpass(
        @retrofit2.http.Field("data") query: String
    ): Response<ResponseBody>
}
