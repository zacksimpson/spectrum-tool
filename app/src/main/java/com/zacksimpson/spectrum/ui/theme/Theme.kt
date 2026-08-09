package com.zacksimpson.spectrum.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

private val RtaColorScheme = darkColorScheme(
    primary                 = White,
    onPrimary               = Black,
    primaryContainer        = Black,
    onPrimaryContainer      = White,
    secondary               = White,
    onSecondary             = Black,
    secondaryContainer      = Black,
    onSecondaryContainer    = White,
    tertiary                = White,
    onTertiary              = Black,
    tertiaryContainer       = Black,
    onTertiaryContainer     = White,
    error                   = White,
    onError                 = Black,
    errorContainer          = Black,
    onErrorContainer        = White,
    background              = Black,
    onBackground            = White,
    surface                 = Black,
    onSurface               = White,
    surfaceVariant          = Black,
    onSurfaceVariant        = White,
    outline                 = White,
    outlineVariant          = Black,
    scrim                   = Black,
    inverseSurface          = White,
    inverseOnSurface        = Black,
    inversePrimary          = Black,
    surfaceDim              = Black,
    surfaceBright           = Black,
    surfaceContainerLowest  = Black,
    surfaceContainerLow     = Black,
    surfaceContainer        = Black,
    surfaceContainerHigh    = Black,
    surfaceContainerHighest = Black,
)

private val RtaShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small      = RoundedCornerShape(0.dp),
    medium     = RoundedCornerShape(0.dp),
    large      = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp),
)

// locked to lp3's 408dpi so dp/sp render at the intended physical size regardless of device

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RtaTheme(content: @Composable () -> Unit) {
    val fontScale = LocalDensity.current.fontScale
    val designDensity = remember(fontScale) { Density(density = 408f / 160f, fontScale = fontScale) }
    CompositionLocalProvider(
        LocalDensity provides designDensity,
        LocalRippleConfiguration provides null,
    ) {
        MaterialTheme(
            colorScheme = RtaColorScheme,
            typography  = RtaTypography,
            shapes      = RtaShapes,
            content     = content,
        )
    }
}
