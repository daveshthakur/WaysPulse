package com.example.data.config

/**
 * Single source of truth for RoadPulse brand identity across the Android app.
 * Update APP_NAME, TAGLINE, or SITE_URL here to rename or re-point the app in one place.
 */
object BrandConfig {
    const val APP_NAME = "RoadPulse"
    const val TAGLINE = "Live traffic and speed camera alerts for every drive"

    // TODO: Replace with your production domain before web / store launch.
    const val SITE_URL = "https://YOUR-DOMAIN"

    const val THEME_COLOR_HEX = "#0B1220"
    const val LOGO_CONTENT_DESCRIPTION = "$APP_NAME logo"
    const val SEO_TITLE = "$APP_NAME: Live Traffic, Speed Camera Alerts and Navigation"
    const val SEO_DESCRIPTION =
        "$APP_NAME delivers live traffic categories, speed camera alerts, smart route comparison, and long-trip mode so every drive stays faster, safer, and informed."
}
