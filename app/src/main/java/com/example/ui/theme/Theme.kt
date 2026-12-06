package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import java.util.Calendar

enum class CockpitThemeMode {
    DARK,
    DAY,
    AUTO
}

private val DarkCockpitColorScheme = darkColorScheme(
    primary = PulseCyan,
    onPrimary = CockpitVoid,
    primaryContainer = Color(0xFF0A3342),
    onPrimaryContainer = PulseCyan,
    secondary = PulseEmerald,
    onSecondary = CockpitVoid,
    secondaryContainer = Color(0xFF093822),
    onSecondaryContainer = PulseEmerald,
    tertiary = TrafficSlow,
    onTertiary = CockpitVoid,
    background = CockpitBase,
    onBackground = PulseTextPrimary,
    surface = CockpitSurface,
    onSurface = PulseTextPrimary,
    surfaceVariant = CockpitSurfaceElevated,
    onSurfaceVariant = PulseTextSecondary,
    outline = CockpitSurfaceOutline,
    error = TrafficHeavy,
    onError = Color.White,
    errorContainer = Color(0xFF4A121C),
    onErrorContainer = Color(0xFFFFB3BD)
)

private val DayCockpitColorScheme = lightColorScheme(
    primary = PulseCyanDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F5FA),
    onPrimaryContainer = Color(0xFF003B46),
    secondary = Color(0xFF008A48),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F7E6),
    onSecondaryContainer = Color(0xFF00381C),
    tertiary = Color(0xFFB37400),
    onTertiary = Color.White,
    background = DayBase,
    onBackground = DayOnSurface,
    surface = DaySurface,
    onSurface = DayOnSurface,
    surfaceVariant = DaySurfaceElevated,
    onSurfaceVariant = DayOnSurfaceMuted,
    outline = DaySurfaceOutline,
    error = Color(0xFFD32F2F),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

val RoadPulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

fun resolveIsDarkCockpit(mode: CockpitThemeMode): Boolean {
    return when (mode) {
        CockpitThemeMode.DARK -> true
        CockpitThemeMode.DAY -> false
        CockpitThemeMode.AUTO -> {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            hour < 6 || hour >= 18
        }
    }
}

@Composable
fun RoadPulseTheme(
    themeMode: CockpitThemeMode = CockpitThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = resolveIsDarkCockpit(themeMode)
    MaterialTheme(
        colorScheme = if (useDark) DarkCockpitColorScheme else DayCockpitColorScheme,
        typography = RoadPulseTypography,
        shapes = RoadPulseShapes,
        content = content
    )
}
