package com.hereip.herelist.player

import com.hereip.herelist.data.Track
import com.hereip.herelist.settings.EqPreset

data class AudioEngineSnapshot(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val statusMessage: String = "",
    val completedTrackId: String? = null
)

interface PlatformAudioPlayer {
    fun loadStreamUrl(
        track: Track,
        streamUrl: String,
        headers: Map<String, String> = emptyMap(),
        autoPlay: Boolean
    )
    fun play()
    fun pause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun setVolume(volume: Float)
    fun setSpeed(speed: Float)
    fun setEqPreset(preset: EqPreset)
    fun setNormalizeVolume(enabled: Boolean) {}
    fun setSkipHandlers(onSkipNext: () -> Unit, onSkipPrevious: () -> Unit) {}
    fun snapshot(): AudioEngineSnapshot
    fun release()
}

expect fun createPlatformAudioPlayer(): PlatformAudioPlayer
