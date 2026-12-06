package com.example.data.billing

/**
 * Single source of truth for RoadPulse Pro pricing, trial duration, and feature gating metadata.
 * Edit amounts or currency here to update the Paywall and Waitlist sheets across the app.
 */
data class PricingTier(
    val id: String,               // "monthly" or "yearly" — matches Firestore pro_waitlist.selectedTier
    val title: String,
    val displayPrice: String,
    val periodLabel: String,
    val amountPaise: Long,        // Ready for Razorpay Checkout `amount` parameter (INR paise)
    val subtitle: String,
    val badge: String? = null
)

enum class ProFeature(
    val title: String,
    val tagline: String,
    val description: String,
    val previewTitle: String,
    val previewMetrics: List<String>
) {
    ROUTE_COMPARISON_WHY(
        title = "Route Comparison with \"Why\"",
        tagline = "Understand every minute saved",
        description = "See exactly why one route beats another: live delay vs. normal traffic, traffic light count, highway vs. city split, and a clear driver verdict.",
        previewTitle = "NH-48 vs. MG Road • Live Verdict",
        previewMetrics = listOf(
            "Delay vs normal: +4 min vs +19 min",
            "Highway mix: 78% expressway • 3 signals",
            "Verdict: NH-48 saves 15 min right now"
        )
    ),
    ALL_ALTERNATIVE_ROUTES(
        title = "All Alternative Routes",
        tagline = "Compare 2–3 live TomTom routes",
        description = "Unlock every live TomTom alternative route on the map and carousel so you can tap-to-switch around sudden bottlenecks.",
        previewTitle = "3 Live Corridors Ready",
        previewMetrics = listOf(
            "Fastest • 34 min • Free flow",
            "Alternative 1 • 38 min • Fewer signals",
            "Alternative 2 • 41 min • Avoids toll plaza"
        )
    ),
    SMART_DEPARTURE_PLANNER(
        title = "Smart Departure Planner",
        tagline = "Beat peak congestion before you leave",
        description = "Scrub departure times ahead using TomTom live departAt predictions to pick the fastest window for your commute.",
        previewTitle = "Best Window: Leave at 07:15 AM",
        previewMetrics = listOf(
            "Leave now: 52 min (Heavy)",
            "Leave in 30m: 36 min (Free flow)",
            "Saves 16 min on Delhi → Gurugram"
        )
    ),
    LONG_TRIP_MODE(
        title = "Long-Trip Mode",
        tagline = "Built for 100+ km highway drives",
        description = "Automatic fuel & EV charger POI stops along your highway corridor, 2-hour driver fatigue break reminders, and editable fuel/toll cost estimates.",
        previewTitle = "Delhi → Jaipur • 274 km Corridor",
        previewMetrics = listOf(
            "12 Highway Fuel & EV Fast Chargers",
            "2h fatigue break reminder armed",
            "Est. Trip Cost: ₹1,640 fuel + ₹425 tolls"
        )
    ),
    CAMERA_ALERTS_DRIVING(
        title = "Speed Camera Alerts While Driving",
        tagline = "1 km • 500 m • 200 m spoken radar alerts",
        description = "Get progressive audio and cockpit HUD alerts for fixed, average-speed, and red-light cameras with overspeed highlighting and quiet mode.",
        previewTitle = "Fixed Speed Camera • 500 m Ahead",
        previewMetrics = listOf(
            "Zone Limit: 70 km/h • Overspeed alert",
            "Progressive chime at 1 km / 500 m / 200 m",
            "Community-verified confidence score"
        )
    ),
    OFFLINE_MAPS(
        title = "Offline Maps & Area Cache",
        tagline = "Navigate through dead zones & basements",
        description = "Download full map tile pyramids for your city or highway corridor and keep turn-by-turn routes available without mobile data.",
        previewTitle = "Delhi NCR Corridor • Offline Ready",
        previewMetrics = listOf(
            "Zoom 10–13 Dark & Day Cockpit tiles",
            "Instant cached last-route recovery",
            "Zero data usage in tunnels & highways"
        )
    )
}

object BillingConfig {
    const val TRIAL_DURATION_DAYS = 7
    const val CURRENCY_CODE = "INR"
    const val RAZORPAY_MERCHANT_NAME = "RoadPulse Navigation"

    val monthlyTier = PricingTier(
        id = "monthly",
        title = "Monthly",
        displayPrice = "₹149",
        periodLabel = "/ month",
        amountPaise = 14900L,
        subtitle = "Cancel anytime • Full Pro cockpit"
    )

    val yearlyTier = PricingTier(
        id = "yearly",
        title = "Yearly",
        displayPrice = "₹999",
        periodLabel = "/ year",
        amountPaise = 99900L,
        subtitle = "₹83/mo billed annually",
        badge = "SAVE 44%"
    )

    val allTiers: List<PricingTier> = listOf(yearlyTier, monthlyTier)
}
