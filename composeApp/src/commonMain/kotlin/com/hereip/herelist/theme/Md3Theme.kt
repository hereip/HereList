package com.hereip.herelist.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Generates full Material Design 3 tonal ColorSchemes from a single seed color.
 */
object Md3PaletteGenerator {

    fun createColorScheme(seed: Color, isDark: Boolean): ColorScheme {
        val (h, s, _) = rgbToHsl(seed)
        val primaryHue = h
        val secondaryHue = (h + 26f) % 360f
        val tertiaryHue = (h + 78f) % 360f

        val pSat = s.coerceIn(0.32f, 0.85f)
        val sSat = (pSat * 0.48f).coerceIn(0.16f, 0.44f)
        val tSat = (pSat * 0.62f).coerceIn(0.24f, 0.58f)
        val nSat = (pSat * 0.16f).coerceIn(0.05f, 0.14f)

        return if (isDark) {
            darkColorScheme(
                primary = hslToColor(primaryHue, pSat, 0.78f),
                onPrimary = hslToColor(primaryHue, pSat, 0.18f),
                primaryContainer = hslToColor(primaryHue, (pSat * 0.85f).coerceIn(0.25f, 0.75f), 0.30f),
                onPrimaryContainer = hslToColor(primaryHue, pSat, 0.90f),
                secondary = hslToColor(secondaryHue, sSat, 0.78f),
                onSecondary = hslToColor(secondaryHue, sSat, 0.20f),
                secondaryContainer = hslToColor(secondaryHue, sSat, 0.30f),
                onSecondaryContainer = hslToColor(secondaryHue, sSat, 0.90f),
                tertiary = hslToColor(tertiaryHue, tSat, 0.80f),
                onTertiary = hslToColor(tertiaryHue, tSat, 0.20f),
                tertiaryContainer = hslToColor(tertiaryHue, tSat, 0.31f),
                onTertiaryContainer = hslToColor(tertiaryHue, tSat, 0.92f),
                background = hslToColor(primaryHue, nSat, 0.065f),
                onBackground = hslToColor(primaryHue, nSat, 0.91f),
                surface = hslToColor(primaryHue, nSat, 0.085f),
                onSurface = hslToColor(primaryHue, nSat, 0.91f),
                surfaceVariant = hslToColor(primaryHue, nSat * 1.4f, 0.22f),
                onSurfaceVariant = hslToColor(primaryHue, nSat * 1.3f, 0.78f),
                surfaceContainerLowest = hslToColor(primaryHue, nSat, 0.05f),
                surfaceContainerLow = hslToColor(primaryHue, nSat, 0.105f),
                surfaceContainer = hslToColor(primaryHue, nSat, 0.135f),
                surfaceContainerHigh = hslToColor(primaryHue, nSat, 0.165f),
                surfaceContainerHighest = hslToColor(primaryHue, nSat, 0.205f),
                outline = hslToColor(primaryHue, nSat * 1.3f, 0.56f),
                outlineVariant = hslToColor(primaryHue, nSat * 1.2f, 0.28f),
                error = Color(0xFFFFB4AB),
                onError = Color(0xFF690005),
                errorContainer = Color(0xFF93000A),
                onErrorContainer = Color(0xFFFFDAD6)
            )
        } else {
            lightColorScheme(
                primary = hslToColor(primaryHue, pSat, 0.41f),
                onPrimary = Color.White,
                primaryContainer = hslToColor(primaryHue, pSat, 0.89f),
                onPrimaryContainer = hslToColor(primaryHue, pSat, 0.14f),
                secondary = hslToColor(secondaryHue, sSat, 0.42f),
                onSecondary = Color.White,
                secondaryContainer = hslToColor(secondaryHue, sSat, 0.89f),
                onSecondaryContainer = hslToColor(secondaryHue, sSat, 0.15f),
                tertiary = hslToColor(tertiaryHue, tSat, 0.43f),
                onTertiary = Color.White,
                tertiaryContainer = hslToColor(tertiaryHue, tSat, 0.90f),
                onTertiaryContainer = hslToColor(tertiaryHue, tSat, 0.15f),
                background = hslToColor(primaryHue, nSat, 0.975f),
                onBackground = hslToColor(primaryHue, nSat, 0.11f),
                surface = hslToColor(primaryHue, nSat, 0.985f),
                onSurface = hslToColor(primaryHue, nSat, 0.11f),
                surfaceVariant = hslToColor(primaryHue, nSat * 1.4f, 0.89f),
                onSurfaceVariant = hslToColor(primaryHue, nSat * 1.3f, 0.32f),
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = hslToColor(primaryHue, nSat, 0.96f),
                surfaceContainer = hslToColor(primaryHue, nSat, 0.94f),
                surfaceContainerHigh = hslToColor(primaryHue, nSat, 0.915f),
                surfaceContainerHighest = hslToColor(primaryHue, nSat, 0.885f),
                outline = hslToColor(primaryHue, nSat * 1.2f, 0.46f),
                outlineVariant = hslToColor(primaryHue, nSat * 1.2f, 0.78f),
                error = Color(0xFFBA1A1A),
                onError = Color.White,
                errorContainer = Color(0xFFFFDAD6),
                onErrorContainer = Color(0xFF410002)
            )
        }
    }

    private fun rgbToHsl(color: Color): Triple<Float, Float, Float> {
        val r = color.red
        val g = color.green
        val b = color.blue
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) / 2f
        val s = if (delta == 0f) 0f else delta / (1f - abs(2f * l - 1f))
        val h = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return Triple(h, s, l)
    }

    private fun hslToColor(h: Float, s: Float, l: Float): Color {
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = ((r1 + m).coerceIn(0f, 1f) * 255f).roundToInt(),
            green = ((g1 + m).coerceIn(0f, 1f) * 255f).roundToInt(),
            blue = ((b1 + m).coerceIn(0f, 1f) * 255f).roundToInt(),
            alpha = 255
        )
    }
}

val AccentSeedColors: List<Pair<String, Long>> = listOf(
    "Индиго" to 0xFF5468D4L,
    "Лаванда" to 0xFF8B5CF6L,
    "Изумруд" to 0xFF16866AL,
    "Малина" to 0xFFD05B78L,
    "Янтарь" to 0xFFCC8735L,
    "Океан" to 0xFF287FA3L,
    "Шалфей" to 0xFF4F7D5CL
)
