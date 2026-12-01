package com.hereip.herelist.player

import android.content.ComponentName
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.hereip.herelist.data.Track
import com.hereip.herelist.network.NetworkImageCache
import com.hereip.herelist.platform.AndroidContextHolder
import com.hereip.herelist.settings.EqPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

actual fun createPlatformAudioPlayer(): PlatformAudioPlayer = AndroidPlatformAudioPlayer()

private class AndroidPlatformAudioPlayer : PlatformAudioPlayer {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var localFallbackExo: ExoPlayer? = null
    private var activePlayer: ExoPlayer? = null
    private val attachedPlayers = mutableSetOf<ExoPlayer>()
    private var controllerBound = false
    private var pendingLoadAction: ((ExoPlayer) -> Unit)? = null

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    private var currentTrack: Track? = null
    @Volatile private var completedTrackId: String? = null
    @Volatile private var statusMessage: String = "Выберите трек"

    @Volatile private var cachedExoPlaying: Boolean = false
    @Volatile private var cachedExoPosMs: Long = 0L
    @Volatile private var cachedExoDurMs: Long = 0L

    @Volatile private var volume: Float = 0.85f
    @Volatile private var speed: Float = 1.0f
    @Volatile private var eqPreset: EqPreset = EqPreset.FLAT
    @Volatile private var normalizeVolume: Boolean = true

    init {
        SharedAndroidPlayerHolder.onAttached = { servicePlayer ->
            mainHandler.post {
                attachPlayerListenerIfNeeded(servicePlayer)
                val pending = pendingLoadAction
                if (pending != null) {
                    pendingLoadAction = null
                    pending(servicePlayer)
                }
            }
        }
        mainHandler.post { ensureServiceBound() }
    }

    override fun setSkipHandlers(onSkipNext: () -> Unit, onSkipPrevious: () -> Unit) {
        SharedAndroidPlayerHolder.onSkipNext = { mainHandler.post(onSkipNext) }
        SharedAndroidPlayerHolder.onSkipPrevious = { mainHandler.post(onSkipPrevious) }
    }

    private fun ensureServiceBound() {
        if (controllerBound) return
        controllerBound = true
        val ctx = runCatching { AndroidContextHolder.requireContext() }.getOrNull() ?: return
        runCatching {
            val token = SessionToken(ctx, ComponentName(ctx, HereListPlaybackService::class.java))
            MediaController.Builder(ctx, token).buildAsync()
        }
    }

    @OptIn(UnstableApi::class)
    private fun attachPlayerListenerIfNeeded(player: ExoPlayer) {
        if (!attachedPlayers.add(player)) return
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        statusMessage = "Буферизация потока…"
                    }
                    Player.STATE_READY -> {
                        statusMessage = "Воспроизведение YouTube Music"
                        ensureAudioEffectsAttached(player.audioSessionId)
                    }
                    Player.STATE_ENDED -> {
                        completedTrackId = currentTrack?.id
                        cachedExoPlaying = false
                    }
                    Player.STATE_IDLE -> Unit
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                cachedExoPlaying = isPlaying
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                ensureAudioEffectsAttached(audioSessionId)
            }

            override fun onPlayerError(error: PlaybackException) {
                statusMessage = "Ошибка воспроизведения: ${error.errorCodeName}"
                cachedExoPlaying = false
            }
        })
    }

    private fun ensureAudioEffectsAttached(sessionId: Int) {
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
        if (attachedAudioSessionId != sessionId) {
            releaseAudioEffects()
            attachedAudioSessionId = sessionId
            runCatching { equalizer = Equalizer(0, sessionId) }
            runCatching { bassBoost = BassBoost(0, sessionId) }
            runCatching { loudnessEnhancer = LoudnessEnhancer(sessionId) }
        }
        applyAudioEffects()
    }

    private fun applyAudioEffects() {
        runCatching {
            val eq = equalizer
            if (eq != null) {
                val bands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minLvl = range[0].toInt()
                val maxLvl = range[1].toInt()
                eq.enabled = eqPreset != EqPreset.FLAT
                for (b in 0 until bands) {
                    val centerHz = eq.getCenterFreq(b.toShort()) / 1000
                    val targetMb = when (eqPreset) {
                        EqPreset.FLAT -> 0
                        EqPreset.BASS_BOOST -> if (centerHz <= 250) 450 else if (centerHz <= 600) 150 else 0
                        EqPreset.VOCAL -> if (centerHz in 900..4000) 350 else -120
                        EqPreset.NIGHT -> if (centerHz <= 200) -250 else if (centerHz in 500..2500) 150 else -150
                    }.coerceIn(minLvl, maxLvl).toShort()
                    eq.setBandLevel(b.toShort(), targetMb)
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = eqPreset == EqPreset.BASS_BOOST
                if (bb.strengthSupported) {
                    bb.setStrength(if (eqPreset == EqPreset.BASS_BOOST) 550.toShort() else 0.toShort())
                }
            }
        }
        runCatching {
            loudnessEnhancer?.let { le ->
                le.enabled = normalizeVolume
                le.setTargetGain(if (normalizeVolume) 220 else 0)
            }
        }
    }

    private fun releaseAudioEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
        attachedAudioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    private fun getOrCreateFallbackPlayer(): ExoPlayer {
        val existing = localFallbackExo
        if (existing != null) {
            attachPlayerListenerIfNeeded(existing)
            return existing
        }
        val ctx = AndroidContextHolder.requireContext()
        return ExoPlayer.Builder(ctx)
            .setAudioAttributes(
                Media3AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { created ->
                attachPlayerListenerIfNeeded(created)
                localFallbackExo = created
            }
    }

    @OptIn(UnstableApi::class)
    override fun loadStreamUrl(
        track: Track,
        streamUrl: String,
        headers: Map<String, String>,
        autoPlay: Boolean
    ) {
        currentTrack = track
        completedTrackId = null
        cachedExoPosMs = 0L
        cachedExoDurMs = track.durationMs.coerceAtLeast(1000L)
        cachedExoPlaying = autoPlay
        statusMessage = "Загрузка потока YouTube Music…"

        val prepareOnPlayer: (ExoPlayer) -> Unit = { player ->
            val ctx = AndroidContextHolder.requireContext()
            if (activePlayer != null && activePlayer !== player) {
                activePlayer?.stop()
                localFallbackExo?.release()
                localFallbackExo = null
            }
            activePlayer = player
            attachPlayerListenerIfNeeded(player)

            val metadataBuilder = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
            val thumbUrl = track.thumbnailUrl?.takeIf { it.isNotBlank() }
            if (thumbUrl != null) {
                metadataBuilder.setArtworkUri(Uri.parse(thumbUrl))
                NetworkImageCache.getCachedBytes(thumbUrl)?.let { cachedBytes ->
                    metadataBuilder.setArtworkData(cachedBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }
            }

            val mediaItem = MediaItem.Builder()
                .setUri(streamUrl)
                .setMediaId(track.id)
                .setMediaMetadata(metadataBuilder.build())
                .build()

            val buildMediaSourceForItem: (MediaItem) -> androidx.media3.exoplayer.source.MediaSource = { item ->
                if (streamUrl.startsWith("file://")) {
                    DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx))
                        .createMediaSource(item)
                } else {
                    val userAgent = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                        ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/134.0.0.0 Mobile Safari/537.36"
                    val filteredHeaders = headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

                    val httpFactory = DefaultHttpDataSource.Factory()
                        .setUserAgent(userAgent)
                        .setAllowCrossProtocolRedirects(true)
                    if (filteredHeaders.isNotEmpty()) {
                        httpFactory.setDefaultRequestProperties(filteredHeaders)
                    }
                    DefaultMediaSourceFactory(ctx)
                        .setDataSourceFactory(httpFactory)
                        .createMediaSource(item)
                }
            }

            player.setMediaSource(buildMediaSourceForItem(mediaItem))
            player.volume = volume
            player.playbackParameters = PlaybackParameters(speed)
            player.prepare()
            player.playWhenReady = autoPlay

            // Fetch raw artwork bytes if not already pre-cached so system media notification always has cover art
            if (thumbUrl != null && NetworkImageCache.getCachedBytes(thumbUrl) == null) {
                ioScope.launch {
                    val bytes = NetworkImageCache.loadBytes(thumbUrl) ?: return@launch
                    mainHandler.post {
                        if (currentTrack?.id == track.id && player.mediaItemCount > 0) {
                            val currentItem = player.getMediaItemAt(0)
                            val updatedMeta = currentItem.mediaMetadata.buildUpon()
                                .setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                                .build()
                            val updatedItem = currentItem.buildUpon()
                                .setMediaMetadata(updatedMeta)
                                .build()
                            if (headers.isEmpty()) {
                                player.replaceMediaItem(0, updatedItem)
                            } else {
                                val resumePos = player.currentPosition
                                player.setMediaSource(buildMediaSourceForItem(updatedItem), resumePos)
                            }
                        }
                    }
                }
            }
        }

        mainHandler.post {
            ensureServiceBound()
            val shared = SharedAndroidPlayerHolder.exoPlayer
            if (shared != null) {
                pendingLoadAction = null
                prepareOnPlayer(shared)
            } else {
                // Wait for MediaSessionService to attach so system notification appears even for Track #1
                pendingLoadAction = prepareOnPlayer
                mainHandler.postDelayed({
                    val pending = pendingLoadAction
                    if (pending != null) {
                        pendingLoadAction = null
                        val target = SharedAndroidPlayerHolder.exoPlayer ?: getOrCreateFallbackPlayer()
                        pending(target)
                    }
                }, 2500L)
            }
        }
    }

    override fun play() {
        mainHandler.post {
            val player = activePlayer ?: SharedAndroidPlayerHolder.exoPlayer ?: getOrCreateFallbackPlayer()
            player.playWhenReady = true
            player.play()
        }
    }

    override fun pause() {
        mainHandler.post {
            activePlayer?.pause()
        }
    }

    override fun stop() {
        mainHandler.post {
            activePlayer?.stop()
        }
    }

    override fun seekTo(positionMs: Long) {
        mainHandler.post {
            activePlayer?.seekTo(positionMs)
        }
    }

    override fun setVolume(volume: Float) {
        this.volume = volume.coerceIn(0f, 1f)
        mainHandler.post {
            activePlayer?.volume = this.volume
        }
    }

    override fun setSpeed(speed: Float) {
        this.speed = speed.coerceIn(0.5f, 2.0f)
        mainHandler.post {
            activePlayer?.playbackParameters = PlaybackParameters(this.speed)
        }
    }

    override fun setEqPreset(preset: EqPreset) {
        this.eqPreset = preset
        mainHandler.post { applyAudioEffects() }
    }

    override fun setNormalizeVolume(enabled: Boolean) {
        this.normalizeVolume = enabled
        mainHandler.post { applyAudioEffects() }
    }

    @OptIn(UnstableApi::class)
    override fun snapshot(): AudioEngineSnapshot {
        val player = activePlayer
        if (player != null && Looper.myLooper() == Looper.getMainLooper()) {
            cachedExoPlaying = player.isPlaying ||
                (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
            cachedExoPosMs = player.currentPosition.coerceAtLeast(0L)
            val exoDur = player.duration
            if (exoDur > 0L) cachedExoDurMs = exoDur
            if (player.playbackState == Player.STATE_ENDED) {
                completedTrackId = currentTrack?.id
                cachedExoPlaying = false
            }
        }
        return AudioEngineSnapshot(
            isPlaying = cachedExoPlaying,
            positionMs = cachedExoPosMs,
            durationMs = cachedExoDurMs,
            statusMessage = statusMessage,
            completedTrackId = completedTrackId
        )
    }

    override fun release() {
        SharedAndroidPlayerHolder.onAttached = null
        mainHandler.post {
            releaseAudioEffects()
            localFallbackExo?.release()
            localFallbackExo = null
            activePlayer = null
            attachedPlayers.clear()
        }
    }
}
