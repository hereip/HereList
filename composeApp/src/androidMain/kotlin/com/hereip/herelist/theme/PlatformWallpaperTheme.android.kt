package com.hereip.herelist.theme

import android.app.WallpaperManager
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberPlatformWallpaperColorScheme(isDarkTheme: Boolean): ColorScheme? {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return if (isDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    return remember(context, isDarkTheme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                val wallpaperColors = WallpaperManager.getInstance(context)
                    .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                val primaryArgb = wallpaperColors?.primaryColor?.toArgb() ?: return@runCatching null
                Md3PaletteGenerator.createColorScheme(Color(primaryArgb), isDarkTheme)
            }.getOrNull()
        } else {
            null
        }
    }
}

@Composable
actual fun isPlatformSystemInDarkTheme(): Boolean = isSystemInDarkTheme()
