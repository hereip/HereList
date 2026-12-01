package com.hereip.herelist.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import javax.imageio.ImageIO

data class DesktopMatugenStatus(
    val matugenExecutable: String?,
    val matugenVersion: String?,
    val wallpaperPath: String?
)

object DesktopMatugenThemeManager {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    var refreshNonce by mutableIntStateOf(0)
        private set

    fun requestRefresh() {
        refreshNonce += 1
    }

    fun inspectStatus(): DesktopMatugenStatus {
        val exe = resolveMatugenExecutable()
        val version = exe?.let { path ->
            runCatching {
                val p = ProcessBuilder(path, "--version")
                    .redirectErrorStream(true)
                    .start()
                val text = p.inputStream.bufferedReader().readText().trim()
                if (p.waitFor() == 0 && text.isNotBlank()) text else null
            }.getOrNull()
        }
        return DesktopMatugenStatus(
            matugenExecutable = exe,
            matugenVersion = version,
            wallpaperPath = resolveDesktopWallpaperPath()
        )
    }

    fun resolveWallpaperScheme(isDarkTheme: Boolean): ColorScheme? {
        val wpPath = resolveDesktopWallpaperPath()
        val matugenExe = resolveMatugenExecutable()

        if (matugenExe != null) {
            if (wpPath != null) {
                runMatugen(matugenExe, listOf("image", wpPath, "--dry-run", "-j", "hex", "--source-color-index", "0", "-q"), isDarkTheme)
                    ?.let { return it }
            }
            detectWindowsDwmAccentColor()?.let { accent ->
                val hex = toHexRgb(accent)
                runMatugen(matugenExe, listOf("color", "hex", hex, "--dry-run", "-j", "hex", "-q"), isDarkTheme)
                    ?.let { return it }
            }
        }

        // Pure-Kotlin fallback from wallpaper pixels or DWM accent
        val fallbackSeed = wpPath?.let { sampleImageDominantColor(File(it)) }
            ?: detectWindowsDwmAccentColor()
        return fallbackSeed?.let { Md3PaletteGenerator.createColorScheme(it, isDarkTheme) }
    }

    private fun runMatugen(exe: String, args: List<String>, isDarkTheme: Boolean): ColorScheme? {
        return runCatching {
            val process = ProcessBuilder(listOf(exe) + args)
                .redirectErrorStream(false)
                .start()
            val stdout = process.inputStream.bufferedReader().readText()
            if (process.waitFor() != 0 || stdout.isBlank()) return@runCatching null
            parseMatugenColorScheme(stdout, isDarkTheme)
        }.getOrNull()
    }

    internal fun parseMatugenColorScheme(jsonText: String, isDarkTheme: Boolean): ColorScheme? {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null
        val colors = root["colors"]?.jsonObject ?: return null
        val variantKey = if (isDarkTheme) "dark" else "light"

        fun token(name: String): Color? {
            val entry = colors[name]?.jsonObject ?: return null
            val hex = entry[variantKey]?.jsonObject?.get("color")?.jsonPrimitive?.contentOrNull
                ?: entry["default"]?.jsonObject?.get("color")?.jsonPrimitive?.contentOrNull
                ?: return null
            return parseHexColor(hex)
        }

        val primary = token("primary") ?: return null
        val background = token("background") ?: return null
        val surface = token("surface") ?: background

        return if (isDarkTheme) {
            val base = darkColorScheme()
            darkColorScheme(
                primary = primary,
                onPrimary = token("on_primary") ?: base.onPrimary,
                primaryContainer = token("primary_container") ?: base.primaryContainer,
                onPrimaryContainer = token("on_primary_container") ?: base.onPrimaryContainer,
                inversePrimary = token("inverse_primary") ?: base.inversePrimary,
                secondary = token("secondary") ?: base.secondary,
                onSecondary = token("on_secondary") ?: base.onSecondary,
                secondaryContainer = token("secondary_container") ?: base.secondaryContainer,
                onSecondaryContainer = token("on_secondary_container") ?: base.onSecondaryContainer,
                tertiary = token("tertiary") ?: base.tertiary,
                onTertiary = token("on_tertiary") ?: base.onTertiary,
                tertiaryContainer = token("tertiary_container") ?: base.tertiaryContainer,
                onTertiaryContainer = token("on_tertiary_container") ?: base.onTertiaryContainer,
                background = background,
                onBackground = token("on_background") ?: base.onBackground,
                surface = surface,
                onSurface = token("on_surface") ?: base.onSurface,
                surfaceVariant = token("surface_variant") ?: base.surfaceVariant,
                onSurfaceVariant = token("on_surface_variant") ?: base.onSurfaceVariant,
                surfaceTint = token("surface_tint") ?: primary,
                inverseSurface = token("inverse_surface") ?: base.inverseSurface,
                inverseOnSurface = token("inverse_on_surface") ?: base.inverseOnSurface,
                error = token("error") ?: base.error,
                onError = token("on_error") ?: base.onError,
                errorContainer = token("error_container") ?: base.errorContainer,
                onErrorContainer = token("on_error_container") ?: base.onErrorContainer,
                outline = token("outline") ?: base.outline,
                outlineVariant = token("outline_variant") ?: base.outlineVariant,
                scrim = token("scrim") ?: base.scrim,
                surfaceBright = token("surface_bright") ?: base.surfaceBright,
                surfaceDim = token("surface_dim") ?: base.surfaceDim,
                surfaceContainer = token("surface_container") ?: base.surfaceContainer,
                surfaceContainerHigh = token("surface_container_high") ?: base.surfaceContainerHigh,
                surfaceContainerHighest = token("surface_container_highest") ?: base.surfaceContainerHighest,
                surfaceContainerLow = token("surface_container_low") ?: base.surfaceContainerLow,
                surfaceContainerLowest = token("surface_container_lowest") ?: base.surfaceContainerLowest
            )
        } else {
            val base = lightColorScheme()
            lightColorScheme(
                primary = primary,
                onPrimary = token("on_primary") ?: base.onPrimary,
                primaryContainer = token("primary_container") ?: base.primaryContainer,
                onPrimaryContainer = token("on_primary_container") ?: base.onPrimaryContainer,
                inversePrimary = token("inverse_primary") ?: base.inversePrimary,
                secondary = token("secondary") ?: base.secondary,
                onSecondary = token("on_secondary") ?: base.onSecondary,
                secondaryContainer = token("secondary_container") ?: base.secondaryContainer,
                onSecondaryContainer = token("on_secondary_container") ?: base.onSecondaryContainer,
                tertiary = token("tertiary") ?: base.tertiary,
                onTertiary = token("on_tertiary") ?: base.onTertiary,
                tertiaryContainer = token("tertiary_container") ?: base.tertiaryContainer,
                onTertiaryContainer = token("on_tertiary_container") ?: base.onTertiaryContainer,
                background = background,
                onBackground = token("on_background") ?: base.onBackground,
                surface = surface,
                onSurface = token("on_surface") ?: base.onSurface,
                surfaceVariant = token("surface_variant") ?: base.surfaceVariant,
                onSurfaceVariant = token("on_surface_variant") ?: base.onSurfaceVariant,
                surfaceTint = token("surface_tint") ?: primary,
                inverseSurface = token("inverse_surface") ?: base.inverseSurface,
                inverseOnSurface = token("inverse_on_surface") ?: base.inverseOnSurface,
                error = token("error") ?: base.error,
                onError = token("on_error") ?: base.onError,
                errorContainer = token("error_container") ?: base.errorContainer,
                onErrorContainer = token("on_error_container") ?: base.onErrorContainer,
                outline = token("outline") ?: base.outline,
                outlineVariant = token("outline_variant") ?: base.outlineVariant,
                scrim = token("scrim") ?: base.scrim,
                surfaceBright = token("surface_bright") ?: base.surfaceBright,
                surfaceDim = token("surface_dim") ?: base.surfaceDim,
                surfaceContainer = token("surface_container") ?: base.surfaceContainer,
                surfaceContainerHigh = token("surface_container_high") ?: base.surfaceContainerHigh,
                surfaceContainerHighest = token("surface_container_highest") ?: base.surfaceContainerHighest,
                surfaceContainerLow = token("surface_container_low") ?: base.surfaceContainerLow,
                surfaceContainerLowest = token("surface_container_lowest") ?: base.surfaceContainerLowest
            )
        }
    }

    private fun resolveMatugenExecutable(): String? {
        val home = System.getProperty("user.home").orEmpty()
        val localAppData = System.getenv("LOCALAPPDATA").orEmpty()
        val isWin = System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)
        val candidates = buildList {
            add(if (isWin) "matugen.exe" else "matugen")
            if (isWin) {
                add("matugen")
                if (home.isNotBlank()) {
                    add("$home\\.cargo\\bin\\matugen.exe")
                    add("$home\\scoop\\shims\\matugen.exe")
                }
                if (localAppData.isNotBlank()) {
                    add("$localAppData\\Microsoft\\WinGet\\Links\\matugen.exe")
                }
            } else {
                if (home.isNotBlank()) {
                    add("$home/.cargo/bin/matugen")
                    add("$home/.local/bin/matugen")
                }
                add("/usr/bin/matugen")
                add("/usr/local/bin/matugen")
            }
        }
        for (candidate in candidates) {
            val isBare = candidate == "matugen" || candidate == "matugen.exe"
            if (!isBare && !File(candidate).exists()) continue
            val ok = runCatching {
                val p = ProcessBuilder(candidate, "--version")
                    .redirectErrorStream(true)
                    .start()
                p.waitFor() == 0
            }.getOrDefault(false)
            if (ok) return candidate
        }
        return null
    }

    private fun resolveDesktopWallpaperPath(): String? {
        val os = System.getProperty("os.name").orEmpty()
        if (os.contains("Windows", ignoreCase = true)) {
            val regPath = queryRegistry("HKCU\\Control Panel\\Desktop", "WallPaper")
                ?.lines()
                ?.firstOrNull { it.contains("WallPaper", ignoreCase = true) }
                ?.substringAfter("REG_SZ")
                ?.trim()
                ?.takeIf { it.isNotEmpty() && File(it).let { f -> f.exists() && f.canRead() } }
            if (regPath != null) return regPath

            val appData = System.getenv("APPDATA").orEmpty()
            if (appData.isNotBlank()) {
                val transcoded = File("$appData\\Microsoft\\Windows\\Themes\\TranscodedWallpaper")
                if (transcoded.exists() && transcoded.canRead()) return transcoded.absolutePath
            }
            return null
        }

        // Linux (GNOME / KDE / Matugen setups) fallback
        val gnomeUri = runCatching {
            val p = ProcessBuilder("gsettings", "get", "org.gnome.desktop.background", "picture-uri")
                .redirectErrorStream(true)
                .start()
            val out = p.inputStream.bufferedReader().readText().trim().trim('\'')
            if (p.waitFor() == 0) out.removePrefix("file://") else null
        }.getOrNull()
        if (!gnomeUri.isNullOrBlank() && File(gnomeUri).exists()) return gnomeUri

        return null
    }
}

@Composable
actual fun rememberPlatformWallpaperColorScheme(isDarkTheme: Boolean): ColorScheme? {
    val refreshTick = DesktopMatugenThemeManager.refreshNonce
    var scheme by remember(isDarkTheme) { mutableStateOf<ColorScheme?>(null) }

    LaunchedEffect(isDarkTheme, refreshTick) {
        scheme = withContext(Dispatchers.IO) {
            DesktopMatugenThemeManager.resolveWallpaperScheme(isDarkTheme)
        }
    }
    return scheme
}

@Composable
actual fun isPlatformSystemInDarkTheme(): Boolean {
    return remember {
        detectWindowsDarkTheme()
    } ?: isSystemInDarkTheme()
}

private fun parseHexColor(raw: String): Color? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return if (clean.length == 6) {
        Color(0xFF000000L or rgb)
    } else {
        Color(rgb)
    }
}

private fun toHexRgb(color: Color): String {
    val r = (color.red * 255f).toInt().coerceIn(0, 255)
    val g = (color.green * 255f).toInt().coerceIn(0, 255)
    val b = (color.blue * 255f).toInt().coerceIn(0, 255)
    return "#%02x%02x%02x".format(r, g, b)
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

private fun detectWindowsDwmAccentColor(): Color? {
    if (!System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)) return null
    val dwmOutput = queryRegistry("HKCU\\Software\\Microsoft\\Windows\\DWM", "AccentColor")
        ?: queryRegistry("HKCU\\Software\\Microsoft\\Windows\\DWM", "ColorizationColor")
    val hex = dwmOutput?.let { Regex("0x([0-9a-fA-F]+)").find(it)?.groupValues?.getOrNull(1) } ?: return null
    val raw = hex.toLongOrNull(16)?.toInt() ?: return null
    val r = raw and 0xFF
    val g = (raw ushr 8) and 0xFF
    val b = (raw ushr 16) and 0xFF
    return if (dwmOutput.contains("AccentColor", ignoreCase = true)) {
        Color(r, g, b)
    } else {
        Color(b, g, r)
    }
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
