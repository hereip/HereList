package com.hereip.herelist.settings

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("Системная"),
    DARK("Тёмная"),
    LIGHT("Светлая")
}

@Serializable
enum class ColorSourceMode(val label: String, val description: String) {
    WALLPAPER("С обоев", "Material You / Matugen (ПК)"),
    DYNAMIC_TRACK("Обложка трека", "Палитра активного трека"),
    CUSTOM("Вручную", "Выбранный акцентный цвет")
}

@Serializable
enum class AudioQuality(val label: String, val subtitle: String) {
    AUTO("Авто", "Баланс качества и сети"),
    HIGH("Высокое", "Максимум, доступный аккаунту"),
    DATA_SAVER("Экономия", "Низкий битрейт для мобильной сети")
}

@Serializable
enum class EqPreset(val label: String) {
    FLAT("Стандарт"),
    BASS_BOOST("Бас +"),
    VOCAL("Вокал"),
    NIGHT("Ночной")
}

@Serializable
enum class LyricsAlignment(val label: String) {
    CENTER("По центру"),
    START("По левому краю")
}

@Serializable
data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val colorSourceMode: ColorSourceMode = ColorSourceMode.WALLPAPER,
    val customAccentArgb: Long = 0xFF5468D4L,
    val animationsEnabled: Boolean = true,
    val backgroundShapesEnabled: Boolean = true,
    val backgroundShapesOpacity: Float = 0.22f
)

@Serializable
data class HomeSettings(
    val showAccountCard: Boolean = true,
    val showMoodChips: Boolean = true,
    val showUserPlaylists: Boolean = true,
    val showQuickPicks: Boolean = true,
    val showRecommended: Boolean = true,
    val showExtraShelves: Boolean = true,
    val showQueueButtonOnTracks: Boolean = true,
    val showMiniPlayerWhenIdle: Boolean = true
)

@Serializable
data class PlayerSettings(
    val audioQuality: AudioQuality = AudioQuality.AUTO,
    val defaultSpeed: Float = 1.0f,
    val autoplayQueue: Boolean = true,
    val normalizeVolume: Boolean = true,
    val eqPreset: EqPreset = EqPreset.FLAT,
    val defaultVolume: Float = 0.85f,
    val openPlayerOnTrackStart: Boolean = false
)

@Serializable
data class LyricsSettings(
    val syncEnabled: Boolean = true,
    val autoScroll: Boolean = true,
    val fontSizeSp: Int = 22,
    val alignment: LyricsAlignment = LyricsAlignment.CENTER,
    val inactiveOpacity: Float = 0.42f,
    val tapToSeek: Boolean = true,
    val showTimestamps: Boolean = false,
    val syncOffsetMs: Int = 0,
    val autoFetchOnline: Boolean = true
)

@Serializable
data class AppSettings(
    val appearance: AppearanceSettings = AppearanceSettings(),
    val home: HomeSettings = HomeSettings(),
    val player: PlayerSettings = PlayerSettings(),
    val lyrics: LyricsSettings = LyricsSettings()
)
