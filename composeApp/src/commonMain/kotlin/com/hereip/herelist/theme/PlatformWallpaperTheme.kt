package com.hereip.herelist.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/**
 * Extracts a Material Design 3 ColorScheme from the current platform wallpaper or system accent.
 * Returns null if dynamic wallpaper extraction is unavailable on the current OS/device.
 */
@Composable
expect fun rememberPlatformWallpaperColorScheme(isDarkTheme: Boolean): ColorScheme?

@Composable
expect fun isPlatformSystemInDarkTheme(): Boolean
