package com.example.data.repository

import com.example.data.config.TrafficCategory
import com.example.data.config.TrafficCategoryConfig
import com.example.data.local.CachedRouteEntity
import com.example.data.local.RoadPulseDao
import com.example.data.model.DepartureSlotEstimate
import com.example.data.model.GeocodingPlace
import com.example.data.model.IncidentCategory
import com.example.data.model.LatLngPoint
import com.example.data.model.LiveTrafficSegment
import com.example.data.model.ManeuverInstruction
import com.example.data.model.PlaceKind
import com.example.data.model.PlaceSearchProvider
import com.example.data.model.QuickExploreCategory
import com.example.data.model.RawVectorFlowFeature
import com.example.data.model.RouteOption
import com.example.data.model.RouteTrafficSegment
import com.example.data.model.TrafficIncident
import com.example.data.model.TrafficLevel
import com.example.data.model.VisibleMapBounds
import com.example.data.network.ApiKeys
import com.example.data.network.MapboxApiService
import com.example.data.network.MapboxSearchBoxSuggestionDto
import com.example.data.network.NetworkModule
import com.example.data.network.TomTomApiService
import com.example.data.network.TomTomRouteDto
import com.example.data.network.TomTomSearchResultDto
import com.example.service.RouteMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class NavigationRepository(
    private val dao: RoadPulseDao,
    private val mapboxService: MapboxApiService = NetworkModule.mapboxService,
    private val tomtomService: TomTomApiService = NetworkModule.tomtomService
) {
    fun observeCachedLastRoute(): Flow<RouteOption?> =
        dao.observeLastRoute().map { entity -> entity?.toDomainModel() }

    suspend fun getCachedLastRoute(): RouteOption? = withContext(Dispatchers.IO) {
        dao.getLastRoute()?.toDomainModel()
    }

    suspend fun cacheLastRoute(route: RouteOption) = withContext(Dispatchers.IO) {
        dao.saveLastRoute(route.toEntity())
    }

    /**
     * Hybrid Dual-Engine Place Search combining TomTom Search API v2 (rich companies, malls,
     * infrastructure POIs, exact building/street addresses) and Mapbox Search Box API v1
     * (complementary global POIs, landmarks, and localities) concurrently.
     */
    suspend fun searchPlaces(
        query: String,
        proximity: LatLngPoint,
        sessionToken: String = java.util.UUID.randomUUID().toString()
    ): Result<List<GeocodingPlace>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())

        val hasTomTom = ApiKeys.isTomTomConfigured()
        val hasMapbox = ApiKeys.isMapboxConfigured()
        if (!hasTomTom && !hasMapbox) {
            return@withContext Result.failure(
                IllegalStateException("Add TOMTOM_KEY or MAPBOX_TOKEN in AI Studio Secrets to search places.")
            )
        }

        coroutineScope {
            val tomtomDeferred = async {
                if (!hasTomTom) Result.success(emptyList())
                else runTomTomFuzzySearch(trimmed, proximity)
            }
            val mapboxDeferred = async {
                if (!hasMapbox) Result.success(emptyList())
                else runMapboxSearchBoxSuggest(trimmed, proximity, sessionToken)
            }

            val tomtomResult = tomtomDeferred.await()
            val mapboxResult = mapboxDeferred.await()

            val tomtomPlaces = tomtomResult.getOrDefault(emptyList())
            val mapboxPlaces = mapboxResult.getOrDefault(emptyList())

            if (tomtomPlaces.isEmpty() && mapboxPlaces.isEmpty()) {
                val firstErr = tomtomResult.exceptionOrNull() ?: mapboxResult.exceptionOrNull()
                if (firstErr != null) {
                    return@coroutineScope Result.failure(firstErr)
                }
                return@coroutineScope Result.success(emptyList())
            }

            val merged = mergeAndDeduplicatePlaces(
                tomtomPlaces = tomtomPlaces,
                mapboxPlaces = mapboxPlaces,
                maxResults = 14
            )
            Result.success(merged)
        }
    }

    /**
     * Quick Category Explore: queries real nearby malls, corporate offices, hospitals, metro
     * stations, fuel/EV, restaurants, or parking around [proximity] using TomTom POI Search v2
     * (or Mapbox Search Box if only Mapbox is configured).
     */
    suspend fun exploreNearbyCategory(
        category: QuickExploreCategory,
        proximity: LatLngPoint,
        sessionToken: String = java.util.UUID.randomUUID().toString()
    ): Result<List<GeocodingPlace>> = withContext(Dispatchers.IO) {
        if (ApiKeys.isTomTomConfigured()) {
            try {
                val response = tomtomService.poiSearch(
                    query = category.queryTerm,
                    apiKey = ApiKeys.tomtomKey,
                    lat = proximity.latitude,
                    lon = proximity.longitude,
                    radiusMeters = 15_000,
                    limit = 12
                )
                if (response.isSuccessful) {
                    val places = response.body()?.results.orEmpty()
                        .mapNotNull { it.toGeocodingPlace(proximity, fallbackKind = category.placeKind) }
                        .sortedBy { it.distanceMeters ?: Int.MAX_VALUE }
                    return@withContext Result.success(places)
                }
            } catch (_: Exception) {
                // Fall through to Mapbox Search Box if available
            }
        }
        if (ApiKeys.isMapboxConfigured()) {
            return@withContext runMapboxSearchBoxSuggest(
                query = category.queryTerm,
                proximity = proximity,
                sessionToken = sessionToken,
                fallbackKind = category.placeKind
            )
        }
        Result.failure(
            IllegalStateException("Configure TOMTOM_KEY or MAPBOX_TOKEN in AI Studio Secrets to explore nearby places.")
        )
    }

    /**
     * Resolves exact coordinates and phone/address metadata for a Mapbox Search Box suggestion
     * using the matching [sessionToken]. Already-resolved places (TomTom/Saved/Recent) return immediately.
     */
    suspend fun resolvePlaceDetails(
        place: GeocodingPlace,
        proximity: LatLngPoint,
        sessionToken: String
    ): Result<GeocodingPlace> = withContext(Dispatchers.IO) {
        if (place.hasCoordinates || place.mapboxRetrieveId.isNullOrBlank()) {
            return@withContext Result.success(place)
        }
        if (!ApiKeys.isMapboxConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("Mapbox token not configured.")
            )
        }
        try {
            val response = mapboxService.searchBoxRetrieve(
                mapboxId = place.mapboxRetrieveId,
                accessToken = ApiKeys.mapboxToken,
                sessionToken = sessionToken
            )
            if (!response.isSuccessful) {
                return@withContext Result.failure(
                    IllegalStateException("Could not resolve place coordinates (HTTP ${response.code()})")
                )
            }
            val feature = response.body()?.features?.firstOrNull()
                ?: return@withContext Result.failure(IllegalStateException("No coordinates found for ${place.name}"))
            val props = feature.properties
            val lon = props?.coordinates?.longitude ?: feature.geometry?.coordinates?.getOrNull(0)
            val lat = props?.coordinates?.latitude ?: feature.geometry?.coordinates?.getOrNull(1)
            if (lat == null || lon == null) {
                return@withContext Result.failure(IllegalStateException("Missing location coordinates for ${place.name}"))
            }
            val fullAddress = props?.fullAddress?.takeIf { it.isNotBlank() }
                ?: listOfNotNull(
                    props?.address?.takeIf { it.isNotBlank() },
                    props?.placeFormatted?.takeIf { it.isNotBlank() }
                ).joinToString(", ").ifBlank { place.address }

            val dist = RouteMath.haversineMeters(proximity, LatLngPoint(lat, lon)).roundToInt()
            val categories = props?.poiCategory.orEmpty()
            val resolvedKind = if (categories.isNotEmpty() || !props?.featureType.isNullOrBlank()) {
                classifyPlaceKind(categories, props?.featureType, place.name)
            } else {
                place.placeKind
            }
            val resolvedCategoryLabel = categories.firstOrNull()
                ?.replace('_', ' ')
                ?.replaceFirstChar { it.titlecase(Locale.getDefault()) }
                ?: place.categoryLabel.ifBlank { resolvedKind.defaultLabel }

            Result.success(
                place.copy(
                    name = props?.name?.takeIf { it.isNotBlank() } ?: place.name,
                    address = fullAddress,
                    latitude = lat,
                    longitude = lon,
                    categoryLabel = resolvedCategoryLabel,
                    placeKind = resolvedKind,
                    distanceMeters = dist,
                    phoneNumber = props?.metadata?.phone?.takeIf { it.isNotBlank() } ?: place.phoneNumber,
                    hasCoordinates = true
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun runTomTomFuzzySearch(
        query: String,
        proximity: LatLngPoint
    ): Result<List<GeocodingPlace>> {
        return try {
            val response = tomtomService.fuzzySearch(
                query = query,
                apiKey = ApiKeys.tomtomKey,
                typeahead = true,
                limit = 10,
                lat = proximity.latitude,
                lon = proximity.longitude,
                idxSet = "POI,PAD,Addr,Str,Xstr,Geo"
            )
            if (!response.isSuccessful) {
                return Result.failure(IllegalStateException("TomTom Search failed (HTTP ${response.code()})"))
            }
            val places = response.body()?.results.orEmpty().mapNotNull { it.toGeocodingPlace(proximity) }
            Result.success(places)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun runMapboxSearchBoxSuggest(
        query: String,
        proximity: LatLngPoint,
        sessionToken: String,
        fallbackKind: PlaceKind? = null
    ): Result<List<GeocodingPlace>> {
        return try {
            val response = mapboxService.searchBoxSuggest(
                query = query,
                accessToken = ApiKeys.mapboxToken,
                sessionToken = sessionToken,
                proximity = "${proximity.longitude},${proximity.latitude}",
                limit = 8
            )
            if (response.isSuccessful) {
                val suggestions = response.body()?.suggestions.orEmpty()
                val mapped = suggestions.mapNotNull { it.toGeocodingPlace(fallbackKind) }
                return Result.success(mapped)
            }
            // Graceful fallback to Mapbox Geocoding v5 if Search Box returns non-2xx
            val v5Resp = mapboxService.geocodePlaces(
                query = query,
                accessToken = ApiKeys.mapboxToken,
                proximity = "${proximity.longitude},${proximity.latitude}",
                autocomplete = true,
                limit = 6
            )
            if (!v5Resp.isSuccessful) {
                return Result.failure(IllegalStateException("Mapbox Search failed (HTTP ${response.code()})"))
            }
            val features = v5Resp.body()?.features.orEmpty()
            val results = features.mapNotNull { dto ->
                if (dto.center.size < 2) return@mapNotNull null
                val lat = dto.center[1]
                val lon = dto.center[0]
                val name = dto.text.ifBlank { dto.placeName }
                val kind = fallbackKind ?: classifyPlaceKind(dto.placeType, dto.placeType.firstOrNull(), name)
                val dist = RouteMath.haversineMeters(proximity, LatLngPoint(lat, lon)).roundToInt()
                GeocodingPlace(
                    id = "mbv5_${dto.id.ifBlank { "${lat}_${lon}" }}",
                    name = name,
                    address = dto.placeName,
                    latitude = lat,
                    longitude = lon,
                    categoryLabel = kind.defaultLabel,
                    placeKind = kind,
                    distanceMeters = dist,
                    provider = PlaceSearchProvider.MAPBOX_SEARCHBOX,
                    hasCoordinates = true
                )
            }
            Result.success(results)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun TomTomSearchResultDto.toGeocodingPlace(
        proximity: LatLngPoint,
        fallbackKind: PlaceKind? = null
    ): GeocodingPlace? {
        val lat = position?.lat ?: return null
        val lon = position.lon ?: return null
        val poiName = poi?.name?.takeIf { it.isNotBlank() }
        val streetDisplay = listOfNotNull(
            address?.streetNumber?.takeIf { it.isNotBlank() },
            address?.streetName?.takeIf { it.isNotBlank() }
        ).joinToString(" ").takeIf { it.isNotBlank() }

        val displayName = poiName
            ?: streetDisplay
            ?: address?.municipalitySubdivision?.takeIf { it.isNotBlank() }
            ?: address?.municipality?.takeIf { it.isNotBlank() }
            ?: address?.freeformAddress?.takeIf { it.isNotBlank() }
            ?: return null

        val fullAddress = address?.freeformAddress?.takeIf { it.isNotBlank() }
            ?: listOfNotNull(
                streetDisplay,
                address?.municipalitySubdivision?.takeIf { it.isNotBlank() },
                address?.municipality?.takeIf { it.isNotBlank() },
                address?.countrySubdivision?.takeIf { it.isNotBlank() }
            ).joinToString(", ").ifBlank { displayName }

        val categories = poi?.categories.orEmpty()
        val kind = classifyPlaceKind(categories, type.ifBlank { entityType }, displayName)
            .let { detected ->
                if (detected == PlaceKind.ADDRESS && fallbackKind != null) fallbackKind else detected
            }
        val rawCategory = categories.firstOrNull()
            ?.replaceFirstChar { it.titlecase(Locale.getDefault()) }
            ?: when (type) {
                "Point Address" -> "Building Address"
                "Street" -> "Street"
                "Cross Street" -> "Intersection"
                "Geography" -> entityType?.replace("MunicipalitySubdivision", "Locality") ?: "Area"
                else -> kind.defaultLabel
            }

        val distanceMeters = dist?.roundToInt()
            ?: RouteMath.haversineMeters(proximity, LatLngPoint(lat, lon)).roundToInt()

        return GeocodingPlace(
            id = "tt_${id.ifBlank { "${lat}_${lon}" }}",
            name = displayName,
            address = fullAddress,
            latitude = lat,
            longitude = lon,
            categoryLabel = rawCategory,
            placeKind = kind,
            distanceMeters = distanceMeters,
            phoneNumber = poi?.phone?.takeIf { it.isNotBlank() },
            provider = PlaceSearchProvider.TOMTOM_POI,
            hasCoordinates = true
        )
    }

    private fun MapboxSearchBoxSuggestionDto.toGeocodingPlace(
        fallbackKind: PlaceKind? = null
    ): GeocodingPlace? {
        if (mapboxId.isBlank() || name.isBlank()) return null
        val categories = poiCategory.orEmpty()
        val kind = classifyPlaceKind(categories, featureType, name).let { detected ->
            if (detected == PlaceKind.ADDRESS && fallbackKind != null) fallbackKind else detected
        }
        val categoryLabel = categories.firstOrNull()
            ?.replace('_', ' ')
            ?.replaceFirstChar { it.titlecase(Locale.getDefault()) }
            ?: when (featureType?.lowercase(Locale.US)) {
                "poi" -> kind.defaultLabel
                "address" -> "Building Address"
                "street" -> "Street"
                "neighborhood", "locality" -> "Neighborhood"
                "place" -> "City / Area"
                else -> kind.defaultLabel
            }

        val formattedAddress = fullAddress?.takeIf { it.isNotBlank() }
            ?: listOfNotNull(
                address?.takeIf { it.isNotBlank() },
                placeFormatted?.takeIf { it.isNotBlank() }
            ).joinToString(", ").ifBlank { name }

        return GeocodingPlace(
            id = "mbsb_$mapboxId",
            name = name,
            address = formattedAddress,
            latitude = 0.0,
            longitude = 0.0,
            categoryLabel = categoryLabel,
            placeKind = kind,
            distanceMeters = distance?.roundToInt(),
            provider = PlaceSearchProvider.MAPBOX_SEARCHBOX,
            mapboxRetrieveId = mapboxId,
            hasCoordinates = false
        )
    }

    private fun mergeAndDeduplicatePlaces(
        tomtomPlaces: List<GeocodingPlace>,
        mapboxPlaces: List<GeocodingPlace>,
        maxResults: Int
    ): List<GeocodingPlace> {
        val merged = ArrayList<GeocodingPlace>(maxResults)
        val seenKeys = HashSet<String>()

        fun normalizeKey(text: String): String =
            text.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

        fun isDuplicate(candidate: GeocodingPlace): Boolean {
            val candNameKey = normalizeKey(candidate.name)
            if (candNameKey.isBlank()) return true
            for (existing in merged) {
                val existNameKey = normalizeKey(existing.name)
                val sameName = existNameKey == candNameKey ||
                    (candNameKey.length >= 6 && (existNameKey.contains(candNameKey) || candNameKey.contains(existNameKey)))
                if (!sameName) continue
                if (candidate.hasCoordinates && existing.hasCoordinates) {
                    val meters = RouteMath.haversineMeters(
                        LatLngPoint(candidate.latitude, candidate.longitude),
                        LatLngPoint(existing.latitude, existing.longitude)
                    )
                    if (meters < 220.0) return true
                } else {
                    // Compare locality tokens when Mapbox suggestion hasn't retrieved coordinates yet
                    val candAddr = normalizeKey(candidate.address)
                    val existAddr = normalizeKey(existing.address)
                    if (existNameKey == candNameKey || candAddr.take(16) == existAddr.take(16)) {
                        return true
                    }
                }
            }
            return false
        }

        // Prioritize TomTom POI & building results first (already have exact coordinates + phone + distance)
        for (place in tomtomPlaces) {
            if (merged.size >= maxResults) break
            val key = "${normalizeKey(place.name)}_${(place.latitude * 1000).roundToInt()}_${(place.longitude * 1000).roundToInt()}"
            if (seenKeys.add(key) && !isDuplicate(place)) {
                merged.add(place)
            }
        }

        // Interleave unique Mapbox Search Box results to fill any gaps
        for (place in mapboxPlaces) {
            if (merged.size >= maxResults) break
            if (!isDuplicate(place)) {
                merged.add(place)
            }
        }

        return merged
    }

    private fun classifyPlaceKind(
        categories: List<String>,
        featureType: String?,
        placeName: String
    ): PlaceKind {
        val haystack = (categories + listOfNotNull(featureType, placeName))
            .joinToString(" ")
            .lowercase(Locale.US)

        return when {
            listOf("mall", "shopping", "plaza", "market", "store", "retail", "supermarket", "emporium", "bazaar", "complex")
                .any { haystack.contains(it) } -> PlaceKind.MALL
            listOf("company", "office", "corporate", "business", "tech park", "cyber", "tower", "infotech", "software", "bank", "headquarter", "industrial", "enterprise", "solutions", "technologies", "pvt", "ltd", "inc")
                .any { haystack.contains(it) } -> PlaceKind.COMPANY
            listOf("hospital", "clinic", "medical", "pharmacy", "health", "doctor", "aiims", "apollo", "fortis", "medanta", "max health")
                .any { haystack.contains(it) } -> PlaceKind.HOSPITAL
            listOf("metro", "station", "railway", "airport", "terminal", "bus", "transit", "subway", "train")
                .any { haystack.contains(it) } -> PlaceKind.TRANSIT
            listOf("fuel", "petrol", "gas station", "charging", "ev ", "cng", "diesel", "indian oil", "hpcl", "bpcl")
                .any { haystack.contains(it) } -> PlaceKind.FUEL
            listOf("parking", "garage")
                .any { haystack.contains(it) } -> PlaceKind.PARKING
            listOf("restaurant", "cafe", "coffee", "food", "hotel", "bakery", "bar", "pub", "diner", "bistro")
                .any { haystack.contains(it) } -> PlaceKind.FOOD
            listOf("park", "monument", "temple", "fort", "museum", "stadium", "school", "college", "university", "government", "embassy", "bridge", "flyover", "gate", "landmark")
                .any { haystack.contains(it) } -> PlaceKind.LANDMARK
            else -> PlaceKind.ADDRESS
        }
    }

    suspend fun calculateRoutes(
        origin: LatLngPoint,
        destination: LatLngPoint,
        destinationName: String,
        destinationAddress: String,
        departAtIso: String? = null
    ): Result<List<RouteOption>> = withContext(Dispatchers.IO) {
        if (!ApiKeys.isTomTomConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("TomTom API key not configured. Add TOMTOM_KEY in AI Studio Secrets.")
            )
        }
        try {
            val locations = "${origin.latitude},${origin.longitude}:${destination.latitude},${destination.longitude}"
            val response = tomtomService.calculateRoute(
                locations = locations,
                apiKey = ApiKeys.tomtomKey,
                traffic = true,
                maxAlternatives = 2,
                departAt = departAtIso
            )
            if (!response.isSuccessful) {
                return@withContext Result.failure(
                    IllegalStateException("TomTom Routing failed (HTTP ${response.code()})")
                )
            }
            val nowMillis = System.currentTimeMillis()
            val dtos = response.body()?.routes.orEmpty()
            if (dtos.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("No drivable routes returned by TomTom."))
            }

            val rawRoutes = dtos.mapIndexed { idx, dto ->
                mapRouteDto(
                    idx = idx,
                    dto = dto,
                    origin = origin,
                    destination = destination,
                    destinationName = destinationName,
                    destinationAddress = destinationAddress,
                    nowMillis = nowMillis
                )
            }

            val enrichedRoutes = attachWhyComparisonVerdicts(rawRoutes)

            // Cache primary route in Room for offline resilience (only for live "now" routes)
            if (departAtIso == null) {
                enrichedRoutes.firstOrNull()?.let { dao.saveLastRoute(it.toEntity()) }
            }
            Result.success(enrichedRoutes)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Queries TomTom Routing API v1 with a specific future [offsetMinutes] using `departAt`
     * to power the Pro Smart Departure Planner slider with genuine traffic forecasts.
     */
    suspend fun estimateDepartureSlot(
        origin: LatLngPoint,
        destination: LatLngPoint,
        offsetMinutes: Int,
        baselineNowSeconds: Int
    ): Result<DepartureSlotEstimate> = withContext(Dispatchers.IO) {
        if (!ApiKeys.isTomTomConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("TomTom API key not configured. Add TOMTOM_KEY in AI Studio Secrets.")
            )
        }
        try {
            val departEpochMillis = System.currentTimeMillis() + offsetMinutes * 60_000L
            val departAtIso = if (offsetMinutes > 0) {
                RouteMath.formatIsoUtcForOffsetMinutes(offsetMinutes)
            } else {
                null
            }
            val locations = "${origin.latitude},${origin.longitude}:${destination.latitude},${destination.longitude}"
            val response = tomtomService.calculateRoute(
                locations = locations,
                apiKey = ApiKeys.tomtomKey,
                traffic = true,
                maxAlternatives = 0,
                sectionTypes = listOf("traffic"),
                departAt = departAtIso
            )
            if (!response.isSuccessful) {
                return@withContext Result.failure(
                    IllegalStateException("TomTom departure forecast failed (HTTP ${response.code()})")
                )
            }
            val summary = response.body()?.routes?.firstOrNull()?.summary
                ?: return@withContext Result.failure(IllegalStateException("No route summary returned for departure time."))

            val travelSec = summary.travelTimeInSeconds
            val delaySec = summary.trafficDelayInSeconds
            val arrivalEpoch = departEpochMillis + travelSec * 1000L
            val baseRef = if (baselineNowSeconds > 0) baselineNowSeconds else travelSec

            Result.success(
                DepartureSlotEstimate(
                    offsetMinutes = offsetMinutes,
                    departAtIso = departAtIso ?: RouteMath.formatIsoUtcForOffsetMinutes(0),
                    departureClockLabel = if (offsetMinutes == 0) {
                        "Now"
                    } else {
                        RouteMath.formatClockForEpoch(departEpochMillis)
                    },
                    arrivalClockLabel = RouteMath.formatClockForEpoch(arrivalEpoch),
                    travelTimeSeconds = travelSec,
                    trafficDelaySeconds = delaySec,
                    trafficLevel = TrafficLevel.fromDelay(travelSec, delaySec),
                    deltaVsNowSeconds = travelSec - baseRef
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches live TomTom Traffic Incidents API v5 strictly for the visible map viewport bounds
     * (or route corridor when bounds aren't provided yet). Never fabricates incidents.
     */
    suspend fun fetchLiveIncidents(
        route: RouteOption?,
        fallbackCenter: LatLngPoint,
        visibleBounds: VisibleMapBounds? = null
    ): Result<List<TrafficIncident>> = withContext(Dispatchers.IO) {
        if (!ApiKeys.isTomTomConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("TomTom API key not configured. Add TOMTOM_KEY in AI Studio Secrets.")
            )
        }
        try {
            val bbox = visibleBounds?.toTomTomBbox() ?: RouteMath.computeTomTomBbox(
                points = route?.polylinePoints.orEmpty(),
                fallbackCenter = fallbackCenter
            )
            val response = tomtomService.fetchTrafficIncidents(
                apiKey = ApiKeys.tomtomKey,
                bbox = bbox
            )
            if (!response.isSuccessful) {
                return@withContext Result.failure(
                    IllegalStateException("TomTom Incidents API failed (HTTP ${response.code()})")
                )
            }
            val rawBody = response.body()?.string().orEmpty()
            if (rawBody.isBlank()) return@withContext Result.success(emptyList())

            val parsed = parseIncidentsJson(rawBody, route)
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Combines visible TomTom Traffic Flow vector tile features with live TomTom Incidents
     * into deduplicated, worst-first sorted [LiveTrafficSegment] entries classified using
     * [TrafficCategoryConfig].
     */
    fun buildLiveTrafficSegments(
        vectorFeatures: List<RawVectorFlowFeature>,
        incidents: List<TrafficIncident>,
        nowMillis: Long,
        nameCacheLookup: (String) -> com.example.data.model.ResolvedRoadName?
    ): List<LiveTrafficSegment> {
        val mergedIncidentsUsed = mutableSetOf<String>()
        val results = mutableListOf<LiveTrafficSegment>()

        // Group fragmented vector tile pieces by ~220m spatial grid cell + category so the same
        // road stretch isn't duplicated 10 times across tile boundaries.
        data class CellKey(val latBucket: Int, val lonBucket: Int, val category: TrafficCategory)
        val grouped = LinkedHashMap<CellKey, MutableList<RawVectorFlowFeature>>()

        for (feat in vectorFeatures) {
            if (feat.points.isEmpty()) continue
            val mid = feat.points[feat.points.size / 2]
            val category = TrafficCategoryConfig.classify(feat.speedRatio, feat.isRoadClosure)
            val key = CellKey(
                latBucket = (mid.latitude / 0.0022).roundToInt(),
                lonBucket = (mid.longitude / 0.0022).roundToInt(),
                category = category
            )
            grouped.getOrPut(key) { mutableListOf() }.add(feat)
        }

        grouped.forEach { (cellKey, group) ->
            val representative = group.minByOrNull { it.speedRatio } ?: return@forEach
            val longest = group.maxByOrNull { it.lengthMeters } ?: representative
            val combinedLength = group.sumOf { it.lengthMeters }.coerceIn(50, 25_000)
            val midpoint = longest.points[longest.points.size / 2]

            val normalKmh = representative.explicitFreeFlowSpeedKmh
                ?: TrafficCategoryConfig.baselineFreeFlowKmhForRoadType(representative.roadType)
            val currentKmh = representative.explicitCurrentSpeedKmh
                ?: if (representative.isRoadClosure) 0
                else (normalKmh * representative.speedRatio).roundToInt().coerceIn(0, normalKmh)

            // Match nearby live TomTom incident (within ~160m) to inherit real road name & exact delay
            val matchedIncident = incidents.firstOrNull { inc ->
                RouteMath.haversineMeters(midpoint, inc.position) <= 160.0
            }
            if (matchedIncident != null) {
                mergedIncidentsUsed.add(matchedIncident.id)
            }

            val isClosure = representative.isRoadClosure ||
                matchedIncident?.category == IncidentCategory.ROAD_CLOSED
            val effectiveRatio = if (isClosure) 0.0 else representative.speedRatio.coerceIn(0.0, 1.0)
            val category = TrafficCategoryConfig.classify(effectiveRatio, isClosure)

            val estimatedDelaySec = when {
                matchedIncident != null && matchedIncident.delaySeconds > 0 -> matchedIncident.delaySeconds
                isClosure -> max(600, combinedLength / 2)
                currentKmh > 0 && normalKmh > currentKmh -> {
                    val actualSec = combinedLength / (currentKmh / 3.6)
                    val freeSec = combinedLength / (normalKmh / 3.6)
                    (actualSec - freeSec).roundToInt().coerceAtLeast(0)
                }
                else -> 0
            }

            val incidentRoadName = matchedIncident?.let { inc ->
                inc.roadNumbers.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: inc.fromRoad.takeIf { it.isNotBlank() }
            }
            val incidentLocality = matchedIncident?.let { inc ->
                when {
                    inc.fromRoad.isNotBlank() && inc.toRoad.isNotBlank() && inc.fromRoad != incidentRoadName ->
                        "${inc.fromRoad} → ${inc.toRoad}"
                    inc.toRoad.isNotBlank() -> "Toward ${inc.toRoad}"
                    else -> null
                }
            }

            val segmentId = "vf_${cellKey.latBucket}_${cellKey.lonBucket}_${category.name}"
            val cacheKey = String.format(
                java.util.Locale.US,
                TrafficCategoryConfig.CACHE_COORD_PRECISION_FORMAT,
                midpoint.latitude,
                midpoint.longitude
            )

            results.add(
                LiveTrafficSegment(
                    id = segmentId,
                    category = category,
                    speedRatio = effectiveRatio,
                    currentSpeedKmh = if (isClosure) 0 else currentKmh,
                    normalSpeedKmh = normalKmh,
                    estimatedDelaySeconds = estimatedDelaySec,
                    lengthMeters = max(combinedLength, matchedIncident?.lengthMeters ?: 0),
                    isRoadClosure = isClosure,
                    midpoint = midpoint,
                    polyline = if ((matchedIncident?.polyline?.size ?: 0) >= 2) {
                        matchedIncident!!.polyline
                    } else {
                        longest.points
                    },
                    incidentRoadName = incidentRoadName,
                    incidentLocality = incidentLocality,
                    incidentDescription = matchedIncident?.description,
                    resolvedName = nameCacheLookup(cacheKey),
                    updatedAtEpochMillis = nowMillis
                )
            )
        }

        // Also include any live TomTom Incidents in the viewport that weren't merged onto a vector segment
        incidents.forEach { inc ->
            if (mergedIncidentsUsed.contains(inc.id)) return@forEach
            val isClosure = inc.category == IncidentCategory.ROAD_CLOSED || inc.magnitudeOfDelay >= 4
            val normalKmh = 50
            val lengthM = inc.lengthMeters.coerceAtLeast(150)
            val freeFlowSec = lengthM / (normalKmh / 3.6)
            val ratio = when {
                isClosure -> 0.0
                inc.delaySeconds > 0 -> (freeFlowSec / (freeFlowSec + inc.delaySeconds)).coerceIn(0.05, 0.95)
                inc.magnitudeOfDelay == 3 -> 0.25
                inc.magnitudeOfDelay == 2 -> 0.55
                inc.magnitudeOfDelay == 1 -> 0.70
                else -> 0.80
            }
            val category = TrafficCategoryConfig.classify(ratio, isClosure)
            val currentKmh = if (isClosure) 0 else (normalKmh * ratio).roundToInt().coerceIn(2, normalKmh)

            val incRoadName = inc.roadNumbers.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: inc.fromRoad.takeIf { it.isNotBlank() }
            val incLocality = when {
                inc.fromRoad.isNotBlank() && inc.toRoad.isNotBlank() -> "${inc.fromRoad} → ${inc.toRoad}"
                inc.toRoad.isNotBlank() -> inc.toRoad
                inc.fromRoad.isNotBlank() && inc.fromRoad != incRoadName -> inc.fromRoad
                else -> null
            }

            val cacheKey = String.format(
                java.util.Locale.US,
                TrafficCategoryConfig.CACHE_COORD_PRECISION_FORMAT,
                inc.position.latitude,
                inc.position.longitude
            )

            results.add(
                LiveTrafficSegment(
                    id = "inc_${inc.id}",
                    category = category,
                    speedRatio = ratio,
                    currentSpeedKmh = currentKmh,
                    normalSpeedKmh = normalKmh,
                    estimatedDelaySeconds = inc.delaySeconds,
                    lengthMeters = lengthM,
                    isRoadClosure = isClosure,
                    midpoint = inc.position,
                    polyline = inc.polyline,
                    incidentRoadName = incRoadName,
                    incidentLocality = incLocality,
                    incidentDescription = inc.description,
                    resolvedName = nameCacheLookup(cacheKey),
                    updatedAtEpochMillis = nowMillis
                )
            )
        }

        return results.sortedByDescending { it.worstFirstScore }
    }

    private fun mapRouteDto(
        idx: Int,
        dto: TomTomRouteDto,
        origin: LatLngPoint,
        destination: LatLngPoint,
        destinationName: String,
        destinationAddress: String,
        nowMillis: Long
    ): RouteOption {
        val summary = dto.summary
        val dist = summary?.lengthInMeters ?: 0
        val travel = summary?.travelTimeInSeconds ?: 0
        val delay = summary?.trafficDelayInSeconds ?: 0
        val noTraffic = summary?.noTrafficTravelTimeInSeconds
            ?: (travel - delay).coerceAtLeast(1)

        val points = dto.legs.flatMap { leg ->
            leg.points.map { LatLngPoint(it.latitude, it.longitude) }
        }
        val cumulative = RouteMath.cumulativeDistancesMeters(points)
        val totalPolyMeters = cumulative.lastOrNull()?.coerceAtLeast(1.0) ?: dist.toDouble().coerceAtLeast(1.0)

        val instructions = dto.guidance?.instructions.orEmpty().map { inst ->
            ManeuverInstruction(
                routeOffsetMeters = inst.routeOffsetInMeters,
                travelTimeSeconds = inst.travelTimeInSeconds,
                maneuver = inst.maneuver ?: "STRAIGHT",
                message = inst.message ?: "Continue ahead",
                street = inst.street.orEmpty(),
                point = inst.point?.let { LatLngPoint(it.latitude, it.longitude) }
                    ?: points.firstOrNull()
                    ?: origin
            )
        }

        // Parse TomTom sections for real Traffic Ahead segments + Highway/City/Toll mix
        val trafficSegments = mutableListOf<RouteTrafficSegment>()
        var motorwayMeters = 0.0
        var urbanMeters = 0.0
        var tollRoadMeters = 0.0
        var hasToll = false

        dto.sections.forEach { sec ->
            val startIdx = sec.startPointIndex.coerceIn(0, (points.size - 1).coerceAtLeast(0))
            val endIdx = sec.endPointIndex.coerceIn(startIdx, (points.size - 1).coerceAtLeast(0))
            val startPoly = if (cumulative.isNotEmpty()) cumulative[startIdx] else 0.0
            val endPoly = if (cumulative.isNotEmpty()) cumulative[endIdx] else 0.0
            val segPolyLen = (endPoly - startPoly).coerceAtLeast(0.0)

            when (sec.sectionType.uppercase()) {
                "MOTORWAY", "CARPOOL" -> motorwayMeters += segPolyLen
                "URBAN" -> urbanMeters += segPolyLen
                "TOLL_ROAD" -> {
                    hasToll = true
                    tollRoadMeters += segPolyLen
                }
                "TRAFFIC" -> {
                    val startDistM = ((startPoly / totalPolyMeters) * dist).toInt().coerceIn(0, dist)
                    val endDistM = ((endPoly / totalPolyMeters) * dist).toInt().coerceIn(startDistM, dist)
                    val mag = sec.magnitudeOfDelay ?: 0
                    val secDelay = sec.delayInSeconds ?: 0
                    val simpleCat = sec.simpleCategory.orEmpty().uppercase()
                    val segLevel = when {
                        simpleCat == "ROAD_CLOSURE" || mag >= 4 -> TrafficLevel.BLOCKED
                        mag == 3 || secDelay >= 300 -> TrafficLevel.HEAVY
                        mag == 2 || mag == 1 || secDelay >= 60 -> TrafficLevel.SLOW
                        else -> TrafficLevel.FREE_FLOW
                    }
                    if (endDistM > startDistM) {
                        trafficSegments.add(
                            RouteTrafficSegment(
                                startDistanceMeters = startDistM,
                                endDistanceMeters = endDistM,
                                trafficLevel = segLevel,
                                delaySeconds = secDelay,
                                effectiveSpeedKmh = sec.effectiveSpeedInKmh,
                                categoryLabel = simpleCat.replace("_", " ").lowercase()
                                    .replaceFirstChar { it.uppercase() }
                                    .ifBlank { segLevel.label }
                            )
                        )
                    }
                }
            }
        }

        // Compute realistic Highway vs City mix from TomTom sections
        val highwayPct = when {
            motorwayMeters > 0.0 || urbanMeters > 0.0 -> {
                val denom = (motorwayMeters + urbanMeters).coerceAtLeast(1.0)
                val rawHwy = if (motorwayMeters > 0.0) {
                    (motorwayMeters / totalPolyMeters) * 100.0
                } else {
                    ((totalPolyMeters - urbanMeters).coerceAtLeast(0.0) / denom) * 100.0
                }
                rawHwy.roundToInt().coerceIn(0, 100)
            }
            else -> {
                // Fallback when a short local route has no motorway/urban tags: derive from average free-flow speed
                val avgKmh = if (noTraffic > 0) (dist / 1000.0) / (noTraffic / 3600.0) else 30.0
                when {
                    avgKmh >= 65.0 -> 75
                    avgKmh >= 48.0 -> 45
                    avgKmh >= 35.0 -> 20
                    else -> 5
                }
            }
        }
        val cityPct = (100 - highwayPct).coerceIn(0, 100)

        // Count major intersection / turn / roundabout maneuvers from real guidance instructions
        val signalTurnCount = instructions.count { inst ->
            val m = inst.maneuver.uppercase()
            m.contains("TURN") || m.contains("ROUNDABOUT") || m.contains("UTURN") || m.contains("EXIT")
        }

        val label = when (idx) {
            0 -> "Fastest"
            1 -> "Alternative 1"
            else -> "Alternative $idx"
        }

        return RouteOption(
            index = idx,
            label = label,
            destinationName = destinationName,
            destinationAddress = destinationAddress,
            origin = origin,
            destination = destination,
            distanceMeters = dist,
            travelTimeSeconds = travel,
            trafficDelaySeconds = delay,
            noTrafficTravelTimeSeconds = noTraffic,
            arrivalTimeIso = summary?.arrivalTime.orEmpty(),
            trafficLevel = TrafficLevel.fromDelay(travel, delay),
            polylinePoints = points,
            instructions = instructions,
            trafficSegments = trafficSegments.sortedBy { it.startDistanceMeters },
            highwayPercent = highwayPct,
            cityPercent = cityPct,
            hasTollRoad = hasToll,
            tollDistanceMeters = ((tollRoadMeters / totalPolyMeters) * dist).roundToInt().coerceIn(0, dist),
            signalTurnCount = signalTurnCount,
            fetchedAtEpochMillis = nowMillis,
            fromOfflineCache = false
        )
    }

    /**
     * Generates factual, comparative WHY headlines & verdicts strictly from TomTom telemetry.
     */
    private fun attachWhyComparisonVerdicts(routes: List<RouteOption>): List<RouteOption> {
        if (routes.isEmpty()) return routes
        val fastest = routes.minByOrNull { it.travelTimeSeconds } ?: routes.first()
        val shortest = routes.minByOrNull { it.distanceMeters } ?: routes.first()
        val secondFastest = routes.filter { it.index != fastest.index }.minByOrNull { it.travelTimeSeconds }

        return routes.map { route ->
            val delayMin = (route.trafficDelaySeconds + 30) / 60
            val diffFromFastestMin = ((route.travelTimeSeconds - fastest.travelTimeSeconds) + 30) / 60
            val diffDistKm = (route.distanceMeters - fastest.distanceMeters) / 1000.0

            val (headline, verdict) = when {
                route.index == fastest.index -> {
                    val savedMin = secondFastest?.let { ((it.travelTimeSeconds - route.travelTimeSeconds) + 30) / 60 } ?: 0
                    val reason = when {
                        savedMin >= 2 && route.highwayPercent >= 45 ->
                            "Saves $savedMin min vs alternative with ${route.highwayPercent}% highway flow and ${route.trafficLevel.label.lowercase()} traffic."
                        savedMin >= 2 ->
                            "Saves $savedMin min right now by avoiding slower corridors (${RouteMath.formatDelayBadge(route.trafficDelaySeconds)})."
                        delayMin == 0 ->
                            "Clear free-flow corridor matching normal travel time (${RouteMath.formatDuration(route.noTrafficTravelTimeSeconds)})."
                        else ->
                            "Fastest live ETA despite +${delayMin}m traffic delay across ${route.signalTurnCount} turns."
                    }
                    "RECOMMENDED" to reason
                }
                route.index == shortest.index && diffDistKm <= -0.5 -> {
                    val kmLess = String.format(java.util.Locale.US, "%.1f", abs(diffDistKm))
                    "SHORTER DISTANCE" to "$kmLess km shorter, but adds +${diffFromFastestMin.coerceAtLeast(1)} min with ${route.cityPercent}% city driving."
                }
                route.trafficDelaySeconds < fastest.trafficDelaySeconds - 120 -> {
                    val lessDelay = (fastest.trafficDelaySeconds - route.trafficDelaySeconds) / 60
                    "STEADIER FLOW" to "${lessDelay}m less congestion delay, though +${diffFromFastestMin.coerceAtLeast(1)} min total ETA."
                }
                else -> {
                    val distNote = if (abs(diffDistKm) >= 0.4) {
                        val sign = if (diffDistKm > 0) "+" else "-"
                        " ($sign${String.format(java.util.Locale.US, "%.1f", abs(diffDistKm))} km)"
                    } else ""
                    "ALTERNATIVE" to "+${diffFromFastestMin.coerceAtLeast(1)} min slower than fastest$distNote • ${route.highwayPercent}% highway / ${route.cityPercent}% city."
                }
            }

            route.copy(whyHeadline = headline, whyVerdict = verdict)
        }
    }

    private fun parseIncidentsJson(rawJson: String, route: RouteOption?): List<TrafficIncident> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("incidents") ?: return emptyList()
        val cumulative = route?.let { RouteMath.cumulativeDistancesMeters(it.polylinePoints) }
        val result = mutableListOf<TrafficIncident>()

        for (i in 0 until arr.length()) {
            val feature = arr.optJSONObject(i) ?: continue
            val geometry = feature.optJSONObject("geometry") ?: continue
            val props = feature.optJSONObject("properties") ?: continue

            val polyline = extractPolyline(geometry)
            val point = polyline.getOrNull(polyline.size / 2) ?: continue
            val iconCat = props.optInt("iconCategory", 0)
            val category = IncidentCategory.fromCode(iconCat)
            val magnitude = props.optInt("magnitudeOfDelay", 0)
            val delaySec = props.optInt("delay", 0).coerceAtLeast(0)
            val lengthM = props.optInt("length", 0).coerceAtLeast(0)

            val eventsArr = props.optJSONArray("events")
            val desc = buildString {
                if (eventsArr != null && eventsArr.length() > 0) {
                    val firstDesc = eventsArr.optJSONObject(0)?.optString("description").orEmpty()
                    append(firstDesc)
                }
            }.ifBlank { category.label }

            val roadNumbers = mutableListOf<String>()
            val roadsArr = props.optJSONArray("roadNumbers")
            if (roadsArr != null) {
                for (r in 0 until roadsArr.length()) {
                    val rn = roadsArr.optString(r).trim()
                    if (rn.isNotBlank()) roadNumbers.add(rn)
                }
            }

            val id = props.optString("id").ifBlank { "${iconCat}_${point.latitude}_${point.longitude}" }
            val snappedDist = if (route != null && cumulative != null) {
                RouteMath.snapDistanceAlongRouteMeters(point, route, cumulative)
            } else {
                null
            }

            result.add(
                TrafficIncident(
                    id = id,
                    category = category,
                    magnitudeOfDelay = magnitude,
                    trafficLevel = TrafficIncident.levelFromMagnitude(magnitude, category, delaySec),
                    description = desc,
                    fromRoad = props.optString("from").trim(),
                    toRoad = props.optString("to").trim(),
                    roadNumbers = roadNumbers,
                    delaySeconds = delaySec,
                    lengthMeters = lengthM,
                    startTimeIso = props.optString("startTime").trim(),
                    endTimeIso = props.optString("endTime").trim(),
                    position = point,
                    polyline = polyline,
                    distanceAlongRouteMeters = snappedDist
                )
            )
        }

        // Prioritize route-snapped and highest-severity incidents first (cap at 60 markers for crisp map rendering)
        return result
            .sortedWith(
                compareByDescending<TrafficIncident> { it.distanceAlongRouteMeters != null }
                    .thenByDescending { it.magnitudeOfDelay }
                    .thenByDescending { it.delaySeconds }
            )
            .take(60)
    }

    private fun extractPolyline(geometry: JSONObject): List<LatLngPoint> {
        val type = geometry.optString("type")
        val coords = geometry.optJSONArray("coordinates") ?: return emptyList()
        return when (type) {
            "Point" -> {
                if (coords.length() < 2) emptyList()
                else listOf(LatLngPoint(coords.getDouble(1), coords.getDouble(0)))
            }
            "LineString" -> {
                val list = ArrayList<LatLngPoint>(coords.length())
                for (i in 0 until coords.length()) {
                    val pair = coords.optJSONArray(i) ?: continue
                    if (pair.length() >= 2) {
                        list.add(LatLngPoint(pair.getDouble(1), pair.getDouble(0)))
                    }
                }
                list
            }
            "MultiPoint" -> {
                val first = coords.optJSONArray(0) ?: return emptyList()
                if (first.length() < 2) emptyList()
                else listOf(LatLngPoint(first.getDouble(1), first.getDouble(0)))
            }
            else -> emptyList()
        }
    }

    private fun RouteOption.toEntity(): CachedRouteEntity {
        val polyArr = JSONArray()
        polylinePoints.forEach { pt ->
            polyArr.put(JSONArray().put(pt.latitude).put(pt.longitude))
        }
        val instArr = JSONArray()
        instructions.forEach { inst ->
            instArr.put(
                JSONObject().apply {
                    put("offset", inst.routeOffsetMeters)
                    put("time", inst.travelTimeSeconds)
                    put("maneuver", inst.maneuver)
                    put("message", inst.message)
                    put("street", inst.street)
                    put("lat", inst.point.latitude)
                    put("lng", inst.point.longitude)
                }
            )
        }
        return CachedRouteEntity(
            id = 1,
            destinationName = destinationName,
            destinationAddress = destinationAddress,
            originLat = origin.latitude,
            originLng = origin.longitude,
            destinationLat = destination.latitude,
            destinationLng = destination.longitude,
            distanceMeters = distanceMeters,
            travelTimeSeconds = travelTimeSeconds,
            trafficDelaySeconds = trafficDelaySeconds,
            arrivalTimeIso = arrivalTimeIso,
            trafficLevelName = trafficLevel.name,
            polylineJson = polyArr.toString(),
            instructionsJson = instArr.toString(),
            cachedAtEpochMillis = fetchedAtEpochMillis
        )
    }

    private fun CachedRouteEntity.toDomainModel(): RouteOption {
        val points = mutableListOf<LatLngPoint>()
        runCatching {
            val arr = JSONArray(polylineJson)
            for (i in 0 until arr.length()) {
                val pair = arr.getJSONArray(i)
                points.add(LatLngPoint(pair.getDouble(0), pair.getDouble(1)))
            }
        }
        val instructions = mutableListOf<ManeuverInstruction>()
        runCatching {
            val arr = JSONArray(instructionsJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                instructions.add(
                    ManeuverInstruction(
                        routeOffsetMeters = obj.optInt("offset", 0),
                        travelTimeSeconds = obj.optInt("time", 0),
                        maneuver = obj.optString("maneuver", "STRAIGHT"),
                        message = obj.optString("message", "Continue ahead"),
                        street = obj.optString("street", ""),
                        point = LatLngPoint(
                            obj.optDouble("lat", originLat),
                            obj.optDouble("lng", originLng)
                        )
                    )
                )
            }
        }
        val level = TrafficLevel.entries.firstOrNull { it.name == trafficLevelName }
            ?: TrafficLevel.FREE_FLOW
        return RouteOption(
            index = 0,
            label = "Cached Route",
            destinationName = destinationName,
            destinationAddress = destinationAddress,
            origin = LatLngPoint(originLat, originLng),
            destination = LatLngPoint(destinationLat, destinationLng),
            distanceMeters = distanceMeters,
            travelTimeSeconds = travelTimeSeconds,
            trafficDelaySeconds = trafficDelaySeconds,
            noTrafficTravelTimeSeconds = (travelTimeSeconds - trafficDelaySeconds).coerceAtLeast(1),
            arrivalTimeIso = arrivalTimeIso,
            trafficLevel = level,
            polylinePoints = points,
            instructions = instructions,
            fetchedAtEpochMillis = cachedAtEpochMillis,
            fromOfflineCache = true
        )
    }
}
