package com.hereip.herelist.player

import com.hereip.herelist.data.Track
import com.hereip.herelist.settings.EqPreset
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

actual fun createPlatformAudioPlayer(): PlatformAudioPlayer = DesktopPlatformAudioPlayer()

private class DesktopPlatformAudioPlayer : PlatformAudioPlayer {
    private var currentTrack: Track? = null
    private var currentStreamUrl: String? = null
    private var currentStreamHeaders: Map<String, String> = emptyMap()

    @Volatile private var isPlayingState: Boolean = false
    @Volatile private var positionMs: Long = 0L
    @Volatile private var durationMs: Long = 0L
    @Volatile private var hasKnownDuration: Boolean = false
    @Volatile private var completedTrackId: String? = null
    @Volatile private var statusMessage: String = "Выберите трек"

    @Volatile private var volume: Float = 0.85f
    @Volatile private var speed: Float = 1.0f
    @Volatile private var eqPreset: EqPreset = EqPreset.FLAT

    private val workerGeneration = AtomicLong(0L)
    private var workerThread: Thread? = null
    private var ffplayProcess: Process? = null
    private val ffplayExecutable: String? by lazy { resolveFfplayExecutable() }

    override fun loadStreamUrl(
        track: Track,
        streamUrl: String,
        headers: Map<String, String>,
        autoPlay: Boolean
    ) {
        stopPlaybackWorkers()
        currentTrack = track
        currentStreamUrl = streamUrl
        currentStreamHeaders = headers
        completedTrackId = null
        positionMs = 0L
        hasKnownDuration = track.durationMs > 0L
        durationMs = track.durationMs.coerceAtLeast(1000L)
        statusMessage = if (ffplayExecutable != null) {
            "Поток YouTube Music (ffplay)"
        } else {
            "Не найден ffplay/ffmpeg в системе для воспроизведения потока"
        }
        isPlayingState = autoPlay && ffplayExecutable != null
        if (isPlayingState) startWorker()
    }

    override fun play() {
        if (!isPlayingState && currentTrack != null && currentStreamUrl != null) {
            if (ffplayExecutable == null) {
                statusMessage = "Установите ffmpeg/ffplay для воспроизведения аудио на Windows"
                return
            }
            isPlayingState = true
            startWorker()
        }
    }

    override fun pause() {
        isPlayingState = false
        stopPlaybackWorkers()
    }

    override fun stop() {
        isPlayingState = false
        stopPlaybackWorkers()
        positionMs = 0L
    }

    override fun seekTo(positionMs: Long) {
        val target = positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
        this.positionMs = target
        if (isPlayingState && currentStreamUrl != null) {
            stopPlaybackWorkers()
            isPlayingState = true
            startWorker()
        }
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        val changed = kotlin.math.abs(this.volume - clamped) > 0.04f
        this.volume = clamped
        if (changed && isPlayingState && currentStreamUrl != null) {
            stopPlaybackWorkers()
            isPlayingState = true
            startWorker()
        }
    }

    override fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        val changed = kotlin.math.abs(this.speed - clamped) > 0.01f
        this.speed = clamped
        if (changed && isPlayingState && currentStreamUrl != null) {
            stopPlaybackWorkers()
            isPlayingState = true
            startWorker()
        }
    }

    override fun setEqPreset(preset: EqPreset) {
        val changed = this.eqPreset != preset
        this.eqPreset = preset
        if (changed && isPlayingState && currentStreamUrl != null) {
            stopPlaybackWorkers()
            isPlayingState = true
            startWorker()
        }
    }

    override fun snapshot(): AudioEngineSnapshot {
        return AudioEngineSnapshot(
            isPlaying = isPlayingState,
            positionMs = positionMs,
            durationMs = durationMs,
            statusMessage = statusMessage,
            completedTrackId = completedTrackId
        )
    }

    override fun release() {
        isPlayingState = false
        stopPlaybackWorkers()
    }

    private fun startWorker() {
        stopPlaybackWorkers()
        val myGen = workerGeneration.incrementAndGet()
        val track = currentTrack ?: return
        val streamUrl = currentStreamUrl ?: return
        val exe = ffplayExecutable ?: return

        val isHttpStream = streamUrl.startsWith("http://", ignoreCase = true) ||
            streamUrl.startsWith("https://", ignoreCase = true)
        val isLocalPathOrFileUri = !streamUrl.contains("://") ||
            streamUrl.startsWith("file://", ignoreCase = true)
        if (!isHttpStream && !isLocalPathOrFileUri) {
            isPlayingState = false
            statusMessage = "Неподдерживаемый протокол потока: ${streamUrl.substringBefore("://")}"
            return
        }

        val playbackTargetUrl = if (isHttpStream) {
            DesktopStreamProxy.register(streamUrl, currentStreamHeaders)
        } else {
            streamUrl
        }

        statusMessage = if (streamUrl.startsWith("file:", ignoreCase = true)) {
            "Офлайн • сохранённый трек"
        } else {
            "Поток YouTube Music (ffplay)"
        }

        val startSec = positionMs / 1000.0
        val volInt = (volume * 100).toInt().coerceIn(0, 100)
        val args = mutableListOf(
            exe,
            "-nodisp",
            "-nostats",
            "-hide_banner",
            "-autoexit",
            "-loglevel", "error"
        )

        if (playbackTargetUrl.startsWith("http", ignoreCase = true)) {
            args += listOf(
                "-reconnect", "1",
                "-reconnect_streamed", "1",
                "-reconnect_on_network_error", "1",
                "-reconnect_delay_max", "3"
            )
        }

        if (playbackTargetUrl == streamUrl) {
            val userAgent = currentStreamHeaders.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
            if (!userAgent.isNullOrBlank()) {
                args += listOf("-user_agent", userAgent)
            }
            val otherHeaders = currentStreamHeaders
                .filterKeys { !it.equals("User-Agent", ignoreCase = true) }
                .entries
                .joinToString("\r\n") { "${it.key}: ${it.value}" }
            if (otherHeaders.isNotBlank()) {
                args += listOf("-headers", "$otherHeaders\r\n")
            }
        }

        val audioFilters = mutableListOf<String>()
        if (kotlin.math.abs(speed - 1.0f) > 0.01f) {
            audioFilters += "atempo=$speed"
        }
        when (eqPreset) {
            EqPreset.BASS_BOOST -> audioFilters += "bass=g=6"
            EqPreset.VOCAL -> audioFilters += "equalizer=f=2200:t=q:w=1.2:g=4"
            EqPreset.NIGHT -> audioFilters += "acompressor=threshold=-18dB:ratio=3"
            EqPreset.FLAT -> Unit
        }
        if (audioFilters.isNotEmpty()) {
            args += listOf("-af", audioFilters.joinToString(","))
        }

        if (startSec > 0.2) {
            args += listOf("-ss", startSec.toString())
        }
        args += listOf("-volume", volInt.toString(), playbackTargetUrl)

        val proc = runCatching {
            ProcessBuilder(args)
                .redirectErrorStream(true)
                .start()
        }.getOrNull()

        if (proc == null) {
            isPlayingState = false
            statusMessage = "Не удалось запустить ffplay"
            return
        }
        ffplayProcess = proc

        val outputHolder = StringBuilder()
        thread(start = true, isDaemon = true, name = "HereListFfplayLog") {
            runCatching {
                proc.inputStream.bufferedReader().use { reader ->
                    outputHolder.append(reader.readText())
                }
            }
        }

        workerThread = thread(start = true, isDaemon = true, name = "HereListFfplayTracker") {
            var lastTickNs = System.nanoTime()
            while (workerGeneration.get() == myGen && isPlayingState && proc.isAlive && !Thread.currentThread().isInterrupted) {
                val nowNs = System.nanoTime()
                val elapsedMs = ((nowNs - lastTickNs) / 1_000_000.0 * speed).toLong()
                lastTickNs = nowNs
                positionMs = if (hasKnownDuration) {
                    (positionMs + elapsedMs).coerceAtMost(durationMs)
                } else {
                    positionMs + elapsedMs
                }
                if (!hasKnownDuration && positionMs + 1000L > durationMs) {
                    durationMs = positionMs + 1000L
                }
                if (hasKnownDuration && positionMs >= durationMs) {
                    if (workerGeneration.get() == myGen) {
                        isPlayingState = false
                        completedTrackId = track.id
                    }
                    break
                }
                try {
                    Thread.sleep(50)
                } catch (_: InterruptedException) {
                    break
                }
            }
            if (workerGeneration.get() != myGen) {
                return@thread
            }
            if (!proc.isAlive && isPlayingState) {
                val code = runCatching { proc.exitValue() }.getOrDefault(-1)
                val proxyErr = DesktopStreamProxy.lastErrorFor(playbackTargetUrl).orEmpty()
                val rawErrText = outputHolder.toString()
                    .replace(Regex("\u001B\\[[0-9;?]*[A-Za-z]"), "")
                    .replace("\r", "\n")
                    .lines()
                    .map { it.trim() }
                    .lastOrNull { it.isNotEmpty() }
                    .orEmpty()
                val finishedNaturally = if (hasKnownDuration) {
                    code == 0 && (positionMs >= durationMs - 2500L || (rawErrText.isEmpty() && proxyErr.isEmpty())) && positionMs > 1500L
                } else {
                    code == 0 && positionMs > 1500L
                }
                if (finishedNaturally) {
                    if (!hasKnownDuration) durationMs = positionMs
                    isPlayingState = false
                    completedTrackId = track.id
                } else {
                    isPlayingState = false
                    val detail = when {
                        proxyErr.isNotEmpty() -> proxyErr
                        rawErrText.isNotEmpty() -> rawErrText
                        else -> ""
                    }
                    statusMessage = if (detail.isNotEmpty()) {
                        "Ошибка потока: $detail"
                    } else {
                        "Воспроизведение остановлено (код $code)"
                    }
                }
            }
        }
    }

    private fun stopPlaybackWorkers() {
        workerGeneration.incrementAndGet()
        workerThread?.interrupt()
        workerThread = null
        ffplayProcess?.destroyForcibly()
        ffplayProcess = null
    }
}

internal fun resolveFfplayExecutable(): String? {
    val userHome = System.getProperty("user.home").orEmpty()
    val localAppData = System.getenv("LOCALAPPDATA").orEmpty()
    val candidates = buildList {
        add("ffplay")
        if (localAppData.isNotBlank()) {
            add("$localAppData\\Microsoft\\WinGet\\Links\\ffplay.exe")
        }
        if (userHome.isNotBlank()) {
            add("$userHome\\scoop\\shims\\ffplay.exe")
        }
        add("C:\\ffmpeg\\bin\\ffplay.exe")
        add("C:\\Program Files\\ffmpeg\\bin\\ffplay.exe")
    }
    for (candidate in candidates) {
        if (candidate != "ffplay" && !File(candidate).exists()) continue
        val ok = runCatching {
            val p = ProcessBuilder(candidate, "-version")
                .redirectErrorStream(true)
                .start()
            p.waitFor() == 0
        }.getOrDefault(false)
        if (ok) return candidate
    }
    return null
}
