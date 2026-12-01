package com.hereip.herelist.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.data.Track
import com.hereip.herelist.lyrics.LrcParser
import com.hereip.herelist.lyrics.ParsedLyrics
import com.hereip.herelist.network.NetworkImageCache
import com.hereip.herelist.network.StreamResolution
import com.hereip.herelist.network.YouTubeMusicClient
import com.hereip.herelist.offline.PlatformOfflineStorage
import com.hereip.herelist.settings.AppSettings
import com.hereip.herelist.settings.EqPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class RepeatMode(val label: String) {
    OFF("Повтор выкл."),
    ALL("Повтор очереди"),
    ONE("Повтор трека")
}

@Stable
class PlayerController(
    private val scope: CoroutineScope,
    private val offlinePathProvider: (String) -> String?,
    private val onRecordTrackPlayed: (Track) -> Unit,
    private val onRecordListeningDuration: (Track, Long) -> Unit = { _, _ -> }
) {
    private val audioPlayer = createPlatformAudioPlayer()

    var queue by mutableStateOf<List<Track>>(emptyList())
        private set
    var currentIndex by mutableStateOf(-1)
        private set
    val currentTrack: Track?
        get() = queue.getOrNull(currentIndex)

    var isPlaying by mutableStateOf(false)
        private set
    var isResolvingStream by mutableStateOf(false)
        private set
    val hasError: Boolean
        get() = streamLoadFailed && !isResolvingStream
    var positionMs by mutableStateOf(0L)
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var statusMessage by mutableStateOf("Выберите трек для воспроизведения")
        private set

    var repeatMode by mutableStateOf(RepeatMode.OFF)
        private set
    var shuffleEnabled by mutableStateOf(false)
        private set
    var playbackSpeed by mutableStateOf(1.0f)
        private set
    var volume by mutableStateOf(0.85f)
        private set
    var eqPreset by mutableStateOf(EqPreset.FLAT)
        private set
    var sleepTimerRemainingMs by mutableStateOf<Long?>(null)
        private set

    var parsedLyrics by mutableStateOf(ParsedLyrics(emptyList(), isSynced = false))
        private set
    var lyricsSourceLabel by mutableStateOf<String?>(null)
        private set
    var isLoadingLyrics by mutableStateOf(false)
        private set

    private var tickerJob: Job? = null
    private var playJob: Job? = null
    private var lyricsJob: Job? = null
    private var lastHandledCompletionId: String? = null
    private var streamLoadFailed: Boolean = false
    private var pendingListenedTrack: Track? = null
    private var pendingListenedMs: Long = 0L
    private var uiActive: Boolean = true
    private var unshuffledQueue: List<Track> = emptyList()
    private var pendingAutoPlay: Boolean = true
    private var currentSettings = AppSettings()
    private var currentSession = YouTubeAccountSession()

    init {
        audioPlayer.setSkipHandlers(
            onSkipNext = { skipNext() },
            onSkipPrevious = { skipPrevious() }
        )
        startTicker()
    }

    fun syncConfig(settings: AppSettings, session: YouTubeAccountSession) {
        val oldSpeed = currentSettings.player.defaultSpeed
        val oldVol = currentSettings.player.defaultVolume
        val oldEq = currentSettings.player.eqPreset
        val oldNorm = currentSettings.player.normalizeVolume
        currentSettings = settings
        currentSession = session
        if (oldSpeed != settings.player.defaultSpeed) setSpeed(settings.player.defaultSpeed)
        if (oldVol != settings.player.defaultVolume) updateVolume(settings.player.defaultVolume)
        if (oldEq != settings.player.eqPreset) updateEqPreset(settings.player.eqPreset)
        if (oldNorm != settings.player.normalizeVolume) audioPlayer.setNormalizeVolume(settings.player.normalizeVolume)
    }

    private fun flushListenedDuration(minThresholdMs: Long = 1_000L) {
        val tracked = pendingListenedTrack ?: return
        val accumulated = pendingListenedMs
        if (accumulated >= minThresholdMs) {
            pendingListenedMs = 0L
            onRecordListeningDuration(tracked, accumulated)
        }
    }

    fun playTrack(track: Track, sourceQueue: List<Track> = queue) {
        flushListenedDuration()
        pendingListenedTrack = track
        pendingListenedMs = 0L
        if (sourceQueue === queue && queue.any { it.id == track.id }) {
            currentIndex = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        } else {
            val normalizedQueue = if (sourceQueue.any { it.id == track.id }) {
                sourceQueue
            } else {
                listOf(track) + sourceQueue
            }
            unshuffledQueue = normalizedQueue
            if (shuffleEnabled) {
                val remaining = normalizedQueue.filterNot { it.id == track.id }.shuffled()
                queue = listOf(track) + remaining
                currentIndex = 0
            } else {
                queue = normalizedQueue
                currentIndex = normalizedQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            }
        }
        lastHandledCompletionId = null
        onRecordTrackPlayed(track)
        loadCurrentTrack(autoPlay = true)
    }

    fun addToQueue(track: Track) {
        if (queue.none { it.id == track.id }) {
            queue = queue + track
        }
        if (unshuffledQueue.none { it.id == track.id }) {
            unshuffledQueue = unshuffledQueue + track
        }
    }

    fun togglePlayPause() {
        val track = currentTrack
        if (track == null) {
            if (queue.isNotEmpty()) {
                playTrack(queue.first(), queue)
            }
            return
        }
        if (isResolvingStream) {
            pendingAutoPlay = !pendingAutoPlay
            isPlaying = pendingAutoPlay
            return
        }
        if (hasError) {
            retryCurrentTrack()
            return
        }
        if (isPlaying) {
            flushListenedDuration()
            audioPlayer.pause()
            isPlaying = false
        } else {
            audioPlayer.play()
            isPlaying = true
        }
    }

    fun seekTo(ms: Long) {
        positionMs = ms.coerceIn(0L, durationMs.coerceAtLeast(1L))
        audioPlayer.seekTo(positionMs)
    }

    fun skipNext() {
        if (queue.isEmpty()) return
        val nextIndex = if (currentIndex + 1 < queue.size) {
            currentIndex + 1
        } else if (repeatMode == RepeatMode.ALL) {
            if (shuffleEnabled && queue.size > 1) {
                val lastPlayedId = currentTrack?.id
                val reshuffled = queue.shuffled()
                queue = if (reshuffled.firstOrNull()?.id == lastPlayedId && reshuffled.size > 1) {
                    reshuffled.drop(1) + reshuffled.first()
                } else {
                    reshuffled
                }
            }
            0
        } else {
            return
        }
        flushListenedDuration()
        currentIndex = nextIndex
        lastHandledCompletionId = null
        currentTrack?.let {
            pendingListenedTrack = it
            pendingListenedMs = 0L
            onRecordTrackPlayed(it)
        }
        loadCurrentTrack(autoPlay = true)
    }

    fun skipPrevious() {
        if (queue.isEmpty()) return
        if (positionMs > 3500L) {
            seekTo(0L)
            return
        }
        val prevIndex = if (currentIndex - 1 >= 0) {
            currentIndex - 1
        } else if (repeatMode == RepeatMode.ALL) {
            queue.lastIndex
        } else {
            0
        }
        flushListenedDuration()
        currentIndex = prevIndex
        lastHandledCompletionId = null
        currentTrack?.let {
            pendingListenedTrack = it
            pendingListenedMs = 0L
            onRecordTrackPlayed(it)
        }
        loadCurrentTrack(autoPlay = true)
    }

    fun retryCurrentTrack() {
        if (currentTrack != null) {
            loadCurrentTrack(autoPlay = true)
        }
    }

    fun shuffleQueueFromCurrent() {
        val cur = currentTrack
        if (!shuffleEnabled) {
            unshuffledQueue = queue
            if (cur != null) {
                val remaining = queue.filterNot { it.id == cur.id }.shuffled()
                queue = listOf(cur) + remaining
                currentIndex = 0
            } else if (queue.isNotEmpty()) {
                queue = queue.shuffled()
                currentIndex = 0
            }
            shuffleEnabled = true
        } else {
            val restored = (unshuffledQueue + queue.filter { q -> unshuffledQueue.none { it.id == q.id } })
                .ifEmpty { queue }
            queue = restored
            currentIndex = if (cur != null) {
                restored.indexOfFirst { it.id == cur.id }.coerceAtLeast(0)
            } else {
                0
            }
            shuffleEnabled = false
        }
    }

    fun cycleRepeatMode() {
        repeatMode = when (repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
    }

    fun setSpeed(speed: Float) {
        playbackSpeed = speed.coerceIn(0.5f, 2.0f)
        audioPlayer.setSpeed(playbackSpeed)
    }

    fun updateVolume(vol: Float) {
        volume = vol.coerceIn(0f, 1f)
        audioPlayer.setVolume(volume)
    }

    fun updateEqPreset(preset: EqPreset) {
        eqPreset = preset
        audioPlayer.setEqPreset(preset)
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerRemainingMs = minutes?.takeIf { it > 0 }?.let { it * 60_000L }
    }

    private fun loadCurrentTrack(autoPlay: Boolean) {
        val track = currentTrack ?: return
        playJob?.cancel()
        streamLoadFailed = false
        pendingAutoPlay = autoPlay
        audioPlayer.setVolume(volume)
        audioPlayer.setSpeed(playbackSpeed)
        audioPlayer.setEqPreset(eqPreset)

        positionMs = 0L
        durationMs = track.durationMs.coerceAtLeast(1000L)
        loadLyricsFor(track)

        val offlinePath = offlinePathProvider(track.id)?.takeIf { PlatformOfflineStorage.exists(it) }
        if (offlinePath != null) {
            isResolvingStream = false
            statusMessage = "Офлайн • сохранённый трек"
            audioPlayer.loadStreamUrl(
                track = track,
                streamUrl = PlatformOfflineStorage.toPlayableUri(offlinePath),
                headers = emptyMap(),
                autoPlay = pendingAutoPlay
            )
            isPlaying = pendingAutoPlay
            return
        }

        playJob = scope.launch {
            isResolvingStream = true
            isPlaying = pendingAutoPlay
            statusMessage = "Получение аудиопотока через YouTubeCipherService…"
            val artworkPrefetch = track.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { thumbUrl ->
                async(Dispatchers.IO) { NetworkImageCache.loadBytes(thumbUrl) }
            }
            when (
                val res = YouTubeMusicClient.resolvePlayableAudioUrl(
                    videoId = track.id,
                    session = currentSession,
                    quality = currentSettings.player.audioQuality
                )
            ) {
                is StreamResolution.Ready -> {
                    withTimeoutOrNull(450L) { artworkPrefetch?.await() }
                    isResolvingStream = false
                    streamLoadFailed = false
                    val shouldPlay = pendingAutoPlay
                    statusMessage = "YouTube Music • ${res.bitrate / 1000} kbps"
                    audioPlayer.loadStreamUrl(
                        track = track,
                        streamUrl = res.url,
                        headers = res.headers,
                        autoPlay = shouldPlay
                    )
                    isPlaying = shouldPlay
                }
                is StreamResolution.Unavailable -> {
                    streamLoadFailed = true
                    isResolvingStream = false
                    isPlaying = false
                    statusMessage = res.reason
                    println("HereListPlayer: resolvePlayableAudioUrl unavailable for ${track.id}: ${res.reason}")
                }
            }
        }
    }

    private fun loadLyricsFor(track: Track) {
        lyricsJob?.cancel()
        if (!track.lrcLyrics.isNullOrBlank()) {
            parsedLyrics = LrcParser.parse(track.lrcLyrics)
            lyricsSourceLabel = "Встроенный LRC"
            isLoadingLyrics = false
            return
        }
        if (!currentSettings.lyrics.autoFetchOnline) {
            parsedLyrics = ParsedLyrics(emptyList(), isSynced = false)
            lyricsSourceLabel = null
            isLoadingLyrics = false
            return
        }
        lyricsJob = scope.launch {
            isLoadingLyrics = true
            val result = YouTubeMusicClient.fetchLyricsForTrack(track, currentSession)
            if (result != null) {
                parsedLyrics = LrcParser.parse(result.text)
                lyricsSourceLabel = result.sourceLabel
            } else {
                parsedLyrics = ParsedLyrics(emptyList(), isSynced = false)
                lyricsSourceLabel = null
            }
            isLoadingLyrics = false
        }
    }

    fun setUiActive(active: Boolean) {
        uiActive = active
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val intervalMs = if (uiActive) 150L else 1000L
                delay(intervalMs)
                val snap = audioPlayer.snapshot()
                if (!isResolvingStream && !streamLoadFailed) {
                    if (isPlaying != snap.isPlaying) {
                        isPlaying = snap.isPlaying
                    }
                    if (positionMs != snap.positionMs) {
                        positionMs = snap.positionMs
                    }
                    if (snap.durationMs > 0L && durationMs != snap.durationMs) {
                        durationMs = snap.durationMs
                    }
                    if (snap.statusMessage.isNotBlank() && currentTrack != null && snap.statusMessage != "Выберите трек" && statusMessage != snap.statusMessage) {
                        statusMessage = snap.statusMessage
                    }
                    if (isPlaying) {
                        val activeTrack = currentTrack
                        if (activeTrack != null) {
                            if (pendingListenedTrack?.id != activeTrack.id) {
                                flushListenedDuration()
                                pendingListenedTrack = activeTrack
                                pendingListenedMs = 0L
                            }
                            pendingListenedMs += intervalMs
                            if (pendingListenedMs >= 5_000L) {
                                flushListenedDuration(minThresholdMs = 5_000L)
                            }
                        }
                    } else if (pendingListenedMs >= 1_000L) {
                        flushListenedDuration()
                    }
                }

                sleepTimerRemainingMs?.let { rem ->
                    if (isPlaying) {
                        val nextRem = rem - intervalMs
                        if (nextRem <= 0L) {
                            sleepTimerRemainingMs = null
                            audioPlayer.pause()
                            isPlaying = false
                            statusMessage = "Таймер сна остановил воспроизведение"
                        } else {
                            sleepTimerRemainingMs = nextRem
                        }
                    }
                }

                val finishedId = snap.completedTrackId
                if (finishedId != null && finishedId != lastHandledCompletionId && finishedId == currentTrack?.id) {
                    lastHandledCompletionId = finishedId
                    handleTrackCompleted()
                }
            }
        }
    }

    private fun handleTrackCompleted() {
        flushListenedDuration()
        when (repeatMode) {
            RepeatMode.ONE -> {
                lastHandledCompletionId = null
                currentTrack?.let(onRecordTrackPlayed)
                loadCurrentTrack(autoPlay = true)
            }
            RepeatMode.ALL -> skipNext()
            RepeatMode.OFF -> {
                if (currentSettings.player.autoplayQueue && currentIndex + 1 < queue.size) {
                    skipNext()
                } else {
                    isPlaying = false
                }
            }
        }
    }

    fun release() {
        flushListenedDuration()
        tickerJob?.cancel()
        playJob?.cancel()
        lyricsJob?.cancel()
        audioPlayer.release()
    }
}
