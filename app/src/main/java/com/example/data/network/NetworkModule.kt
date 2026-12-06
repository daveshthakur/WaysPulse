package com.example.data.network

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object ApiKeys {
    private const val PLACEHOLDER_MAPBOX = "YOUR_MAPBOX_PUBLIC_TOKEN"
    private const val PLACEHOLDER_TOMTOM = "YOUR_TOMTOM_API_KEY"
    private const val PLACEHOLDER_UNSET = "UNSET"

    private fun isRealSecret(value: String, placeholder: String): Boolean =
        value.isNotBlank() && value != placeholder && value != PLACEHOLDER_UNSET

    val mapboxToken: String
        get() {
            val primary = BuildConfig.MAPBOX_TOKEN.trim()
            if (isRealSecret(primary, PLACEHOLDER_MAPBOX)) return primary
            val alias = BuildConfig.VITE_MAPBOX_TOKEN.trim()
            return if (isRealSecret(alias, PLACEHOLDER_MAPBOX)) alias else ""
        }

    val tomtomKey: String
        get() {
            val primary = BuildConfig.TOMTOM_KEY.trim()
            if (isRealSecret(primary, PLACEHOLDER_TOMTOM)) return primary
            val alias = BuildConfig.VITE_TOMTOM_KEY.trim()
            return if (isRealSecret(alias, PLACEHOLDER_TOMTOM)) alias else ""
        }

    fun isMapboxConfigured(): Boolean = mapboxToken.isNotBlank()

    fun isTomTomConfigured(): Boolean = tomtomKey.isNotBlank()
}

object NetworkModule {
    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    val mapboxService: MapboxApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.mapbox.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(MapboxApiService::class.java)
    }

    val tomtomService: TomTomApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.tomtom.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TomTomApiService::class.java)
    }

    private val overpassOkHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(24, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "RoadPulse-Android/1.0 (Driving Navigation App)")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    val overpassService: OverpassApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://overpass-api.de/api/")
            .client(overpassOkHttpClient)
            .build()
            .create(OverpassApiService::class.java)
    }

    val overpassMirrorService: OverpassApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://overpass.kumi.systems/api/")
            .client(overpassOkHttpClient)
            .build()
            .create(OverpassApiService::class.java)
    }
}
