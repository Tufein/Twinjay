package com.tsutsen.platformplayer.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// TwinJay brand colors: "arcade night" - deep indigo-black with the
// launcher icon's blue and cyan, plus a hot-pink arcade accent.
val TwinJayBlue = Color(0xFF3B82F6)
val TwinJayCyan = Color(0xFF22D3EE)
val TwinJayPink = Color(0xFFFF8FC4)
val TwinJayNight = Color(0xFF0B0B1E)
val TwinJayNightSurface = Color(0xFF12122B)
val TwinJayPaper = Color(0xFFF6F7FD)
val TwinJayInk = Color(0xFF14152A)

// Semantic roles M3 does not define. M3 already covers danger
// (error / errorContainer) and highlight (primaryContainer); warning
// (yellow) is the only one we need to provide ourselves.
data class SemanticColors(
    val warning: Color,
    val onWarning: Color,
)

val SemanticColorsLight =
    SemanticColors(
        warning = Color(0xFFFFE082),
        onWarning = Color(0xFF3E2C00),
    )

val SemanticColorsDark =
    SemanticColors(
        warning = Color(0xFF443B00),
        onWarning = Color(0xFFFFE082),
    )

// Contrast level color schemes
val LightColorScheme =
    androidx.compose.material3.lightColorScheme(
        primary = Color(0xFF1558D6),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD9E5FF),
        onPrimaryContainer = Color(0xFF001B44),
        secondary = Color(0xFF00677A),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFBCEEFB),
        onSecondaryContainer = Color(0xFF001F27),
        tertiary = Color(0xFFB0226F),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFD9EA),
        onTertiaryContainer = Color(0xFF3B0023),
        background = TwinJayPaper,
        onBackground = TwinJayInk,
        surface = Color(0xFFF9FAFF),
        onSurface = TwinJayInk,
        surfaceVariant = Color(0xFFE2E5F2),
        onSurfaceVariant = Color(0xFF454859),
        surfaceDim = Color(0xFFD8DBE9),
        surfaceBright = Color(0xFFF9FAFF),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF1F3FC),
        surfaceContainer = Color(0xFFEBEEF8),
        surfaceContainerHigh = Color(0xFFE4E8F4),
        surfaceContainerHighest = Color(0xFFDDE2F0),
        error = Color(0xFFB3261E),
        onError = Color.White,
        outline = Color(0xFF747790),
        outlineVariant = Color(0xFFC4C7DA),
    )

val DarkColorScheme =
    androidx.compose.material3.darkColorScheme(
        primary = Color(0xFF4FD8F0),
        onPrimary = Color(0xFF00363F),
        primaryContainer = Color(0xFF0E4F63),
        onPrimaryContainer = Color(0xFFBEEFFF),
        secondary = Color(0xFF8AB4FF),
        onSecondary = Color(0xFF002C6E),
        secondaryContainer = Color(0xFF1E3A78),
        onSecondaryContainer = Color(0xFFD9E5FF),
        tertiary = TwinJayPink,
        onTertiary = Color(0xFF55002F),
        tertiaryContainer = Color(0xFF7A1F4E),
        onTertiaryContainer = Color(0xFFFFD9EA),
        background = TwinJayNight,
        onBackground = Color(0xFFE6E7F5),
        surface = TwinJayNightSurface,
        onSurface = Color(0xFFE6E7F5),
        surfaceVariant = Color(0xFF24243F),
        onSurfaceVariant = Color(0xFFC5C7DA),
        surfaceDim = TwinJayNight,
        surfaceBright = Color(0xFF2C2C4C),
        surfaceContainerLowest = Color(0xFF0A0A19),
        surfaceContainerLow = Color(0xFF101026),
        surfaceContainer = Color(0xFF15152E),
        surfaceContainerHigh = Color(0xFF1D1D3A),
        surfaceContainerHighest = Color(0xFF262646),
        error = Color(0xFFF28B82),
        onError = Color.Black,
        outline = Color(0xFF8E90A8),
        outlineVariant = Color(0xFF3A3B5A),
    )

// High contrast variants
val HighContrastLightScheme =
    androidx.compose.material3.lightColorScheme(
        primary = Color(0xFF000080),
        onPrimary = Color.White,
        background = Color.White,
        onBackground = Color.Black,
        surface = Color.White,
        onSurface = Color.Black,
    )

val HighContrastDarkScheme =
    androidx.compose.material3.darkColorScheme(
        primary = Color(0xFFFFBF00),
        onPrimary = Color.Black,
        background = Color.Black,
        onBackground = Color.White,
        surface = Color.Black,
        onSurface = Color.White,
    )
