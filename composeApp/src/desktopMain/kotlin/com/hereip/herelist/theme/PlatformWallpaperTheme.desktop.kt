package com.hereip.herelist.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import java.io.File
import javax.imageio.ImageIO

@Composable
actual fun rememberPlatformWallpaperColorScheme(isDarkTheme: Boolean): ColorScheme? {
    val seedColor = remember { detectDesktopWallpaperSeedColor() }
    return remember(seedColor, isDarkTheme) {
        seedColor?.let { Md3PaletteGenerator.createColorScheme(it, isDarkTheme) }
    }
}

@Composable
actual fun isPlatformSystemInDarkTheme(): Boolean {
    return remember {
        detectWindowsDarkTheme()
    } ?: isSystemInDarkTheme()
}

private fun detectWindowsDarkTheme(): Boolean? {
    if (!System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)) return null
    val output = queryRegistry(
        "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
        "AppsUseLightTheme"
    ) ?: return null
    val hex = Regex("0x([0-9a-fA-F]+)").find(output)?.groupValues?.getOrNull(1) ?: return null
    return hex.toIntOrNull(16) == 0
}

private fun detectDesktopWallpaperSeedColor(): Color? {
    if (System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)) {
        val wallpaperPath = queryRegistry("HKCU\\Control Panel\\Desktop", "WallPaper")
            ?.lines()
            ?.firstOrNull { it.contains("WallPaper", ignoreCase = true) }
            ?.substringAfter("REG_SZ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        if (wallpaperPath != null) {
            sampleImageDominantColor(File(wallpaperPath))?.let { return it }
        }

        // Fallback to Windows DWM AccentColor / ColorizationColor
        val dwmOutput = queryRegistry("HKCU\\Software\\Microsoft\\Windows\\DWM", "AccentColor")
            ?: queryRegistry("HKCU\\Software\\Microsoft\\Windows\\DWM", "ColorizationColor")
        val hex = dwmOutput?.let { Regex("0x([0-9a-fA-F]+)").find(it)?.groupValues?.getOrNull(1) }
        if (hex != null) {
            val raw = hex.toLongOrNull(16)?.toInt()
            if (raw != null) {
                // AccentColor in DWM is ABGR, ColorizationColor is ARGB; extract colorful channel safely
                val r = raw and 0xFF
                val g = (raw ushr 8) and 0xFF
                val b = (raw ushr 16) and 0xFF
                if (dwmOutput.contains("AccentColor", ignoreCase = true)) {
                    return Color(r, g, b)
                }
                return Color(b, g, r)
            }
        }
    }
    return null
}

private fun sampleImageDominantColor(file: File): Color? {
    if (!file.exists() || !file.isFile || !file.canRead()) return null
    return runCatching {
        val image = ImageIO.read(file) ?: return null
        val stepX = (image.width / 24).coerceAtLeast(1)
        val stepY = (image.height / 24).coerceAtLeast(1)
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var totalWeight = 0.0

        var y = 0
        while (y < image.height) {
            var x = 0
            while (x < image.width) {
                val rgb = image.getRGB(x, y)
                val r = (rgb ushr 16) and 0xFF
                val g = (rgb ushr 8) and 0xFF
                val b = rgb and 0xFF
                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                val chroma = (maxC - minC) / 255.0
                val luma = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                if (luma in 0.12..0.88) {
                    val weight = 0.25 + chroma * 3.0
                    sumR += r * weight
                    sumG += g * weight
                    sumB += b * weight
                    totalWeight += weight
                }
                x += stepX
            }
            y += stepY
        }

        if (totalWeight <= 0.0) return null
        Color(
            red = (sumR / totalWeight).toInt().coerceIn(0, 255),
            green = (sumG / totalWeight).toInt().coerceIn(0, 255),
            blue = (sumB / totalWeight).toInt().coerceIn(0, 255)
        )
    }.getOrNull()
}

private fun queryRegistry(path: String, valueName: String): String? {
    return runCatching {
        val process = ProcessBuilder("reg", "query", path, "/v", valueName)
            .redirectErrorStream(true)
            .start()
        val text = process.inputStream.bufferedReader().readText()
        if (process.waitFor() == 0) text else null
    }.getOrNull()
}
