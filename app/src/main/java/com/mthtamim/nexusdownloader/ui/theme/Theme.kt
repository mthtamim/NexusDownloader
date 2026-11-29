package com.mthtamim.nexusdownloader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// NEXUS brand: emerald on near-black (same family as Tamim's other apps).
private val Emerald = Color(0xFF10B981)
private val EmeraldDark = Color(0xFF0B8A5F)
private val SurfaceDark = Color(0xFF101415)
private val CardDark = Color(0xFF171B1C)

/**
 * AMOLED dark theme: true-black background so pixels stay off on AMOLED
 * panels (Infinix Hot 60i). Dynamic colour is deliberately OFF so the
 * brand palette stays identical on every device.
 */
private val DarkColors = darkColorScheme(
    primary = Emerald,
    secondary = EmeraldDark,
    tertiary = Emerald,
    background = Color.Black,
    surface = SurfaceDark,
    surfaceVariant = CardDark,
    onBackground = Color.White,
    onSurface = Color.White,
    onPrimary = Color.Black,
)

private val LightColors = lightColorScheme(
    primary = EmeraldDark,
    secondary = Emerald,
    tertiary = EmeraldDark,
    background = Color(0xFFF4F6F5),
    surface = Color.White,
    surfaceVariant = Color(0xFFE8EDEB),
    onBackground = Color(0xFF101415),
    onSurface = Color(0xFF101415),
    onPrimary = Color.White,
)

@Composable
fun NexusTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
