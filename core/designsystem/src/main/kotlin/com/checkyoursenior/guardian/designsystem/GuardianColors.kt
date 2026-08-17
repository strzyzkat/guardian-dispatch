@file:Suppress("MagicNumber")

package com.checkyoursenior.guardian.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class StatusPalette(
    val content: Color,
    val container: Color,
    val onContainer: Color,
)

@Immutable
data class GuardianStatusColors(
    val monitoring: StatusPalette,
    val paused: StatusPalette,
    val degraded: StatusPalette,
    val problem: StatusPalette,
)

@Immutable
data class GuardianAlarmColors(
    val surface: Color,
    val onSurface: Color,
    val action: Color,
    val onAction: Color,
)

val LocalGuardianStatusColors = staticCompositionLocalOf<GuardianStatusColors> {
    error("No GuardianStatusColors; wrap this content in GuardianTheme")
}

val LocalGuardianAlarmColors = staticCompositionLocalOf<GuardianAlarmColors> {
    error("No GuardianAlarmColors; wrap this content in GuardianTheme")
}

internal val GuardianLightColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF00639B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE5FF),
    onPrimaryContainer = Color(0xFF001D33),
    secondary = Color(0xFF4F606F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD3E4F6),
    onSecondaryContainer = Color(0xFF0B1D2A),
    tertiary = Color(0xFF63597C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE9DDFF),
    onTertiaryContainer = Color(0xFF1F1635),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFCFCFF),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFFCFCFF),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFDDE3EA),
    onSurfaceVariant = Color(0xFF41474D),
    outline = Color(0xFF71787E),
    outlineVariant = Color(0xFF888F96),
    inverseSurface = Color(0xFF2F3033),
    inverseOnSurface = Color(0xFFF1F0F4),
    inversePrimary = Color(0xFF94CCFF),
    scrim = Color(0xFF000000),
)

internal val GuardianDarkColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF94CCFF),
    onPrimary = Color(0xFF003354),
    primaryContainer = Color(0xFF004A77),
    onPrimaryContainer = Color(0xFFCDE5FF),
    secondary = Color(0xFFB7C9DA),
    onSecondary = Color(0xFF223240),
    secondaryContainer = Color(0xFF384857),
    onSecondaryContainer = Color(0xFFD3E4F6),
    tertiary = Color(0xFFCDC0E9),
    onTertiary = Color(0xFF342B4B),
    tertiaryContainer = Color(0xFF4B4163),
    onTertiaryContainer = Color(0xFFE9DDFF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1A1C1E),
    onBackground = Color(0xFFE2E2E6),
    surface = Color(0xFF1A1C1E),
    onSurface = Color(0xFFE2E2E6),
    surfaceVariant = Color(0xFF41474D),
    onSurfaceVariant = Color(0xFFC1C7CE),
    outline = Color(0xFF8B9198),
    outlineVariant = Color(0xFF6E757C),
    inverseSurface = Color(0xFFE2E2E6),
    inverseOnSurface = Color(0xFF2F3033),
    inversePrimary = Color(0xFF00639B),
    scrim = Color(0xFF000000),
)

internal val GuardianLightStatusColors = GuardianStatusColors(
    monitoring = StatusPalette(
        content = Color(0xFF006E1C),
        container = Color(0xFFB6F2B8),
        onContainer = Color(0xFF002204),
    ),
    paused = StatusPalette(
        content = Color(0xFF5B5F62),
        container = Color(0xFFDDE3E8),
        onContainer = Color(0xFF191C1E),
    ),
    degraded = StatusPalette(
        content = Color(0xFF8A5000),
        container = Color(0xFFFFDDB8),
        onContainer = Color(0xFF2C1600),
    ),
    problem = StatusPalette(
        content = Color(0xFFBA1A1A),
        container = Color(0xFFFFDAD6),
        onContainer = Color(0xFF410002),
    ),
)

internal val GuardianDarkStatusColors = GuardianStatusColors(
    monitoring = StatusPalette(
        content = Color(0xFF7BDB7E),
        container = Color(0xFF005313),
        onContainer = Color(0xFF96F992),
    ),
    paused = StatusPalette(
        content = Color(0xFFC2C7CB),
        container = Color(0xFF3F484D),
        onContainer = Color(0xFFDDE3E8),
    ),
    degraded = StatusPalette(
        content = Color(0xFFFFB870),
        container = Color(0xFF683D00),
        onContainer = Color(0xFFFFDDB8),
    ),
    problem = StatusPalette(
        content = Color(0xFFFFB4AB),
        container = Color(0xFF93000A),
        onContainer = Color(0xFFFFDAD6),
    ),
)

internal val GuardianAlarmPalette = GuardianAlarmColors(
    surface = Color(0xFFFFDAD6),
    onSurface = Color(0xFF410002),
    action = Color(0xFF0B5C1F),
    onAction = Color(0xFFFFFFFF),
)
