package com.hereip.herelist.offline

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.data.DownloadedTrack
import com.hereip.herelist.data.Track
import com.hereip.herelist.network.StreamResolution
import com.hereip.herelist.network.YouTubeMusicClient
import com.hereip.herelist.settings.AudioQuality
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

expect object PlatformOfflineStorage {
    fun buildOfflineFilePath(trackId: String, extension: String): String
    fun exists(path: String): Boolean
    fun delete(path: String): Boolean
    fun toPlayableUri(path: String): String
    suspend fun writeStreamToFile(
        path: String,
        totalBytesHint: Long?,
        onProgress: (Float) -> Unit,
        block: suspend (appendChunk: suspend (ByteArray, Int) -> Unit) -> Unit
    ): Long
}

@Stable
class OfflineDownloadManager(
    private val scope: CoroutineScope
) {
    private val httpClient = HttpClient()

    var downloadingIds by mutableStateOf<Set<String>>(emptySet())
        private set
    var progressByTrackId by mutableStateOf<Map<String, Float>>(emptyMap())
        private set

    fun downloadTrack(
        track: Track,
        session: YouTubeAccountSession,
        quality: AudioQuality,
        onComplete: (DownloadedTrack) -> Unit,
        onError: (String) -> Unit
    ) {
        if (track.id in downloadingIds) return
        downloadingIds = downloadingIds + track.id
        progressByTrackId = progressByTrackId + (track.id to 0.02f)

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                downloadSingleTrack(track, session, quality)
            }
            downloadingIds = downloadingIds - track.id
            progressByTrackId = progressByTrackId - track.id
            result
                .onSuccess { onComplete(it) }
                .onFailure { onError(it.message ?: "Ошибка скачивания трека") }
        }
    }

    /**
     * Downloads a batch of tracks sequentially so network/disk remain responsive
     * and per-track completion callbacks run safely on the main thread.
     */
    fun downloadTracks(
        tracks: List<Track>,
        session: YouTubeAccountSession,
        quality: AudioQuality,
        onComplete: (DownloadedTrack) -> Unit,
        onFinished: (successes: Int, failures: Int) -> Unit
    ) {
        val pending = tracks.distinctBy { it.id }.filter { it.id !in downloadingIds }
        if (pending.isEmpty()) {
            onFinished(0, 0)
            return
        }

        val pendingIds = pending.map { it.id }.toSet()
        downloadingIds = downloadingIds + pendingIds
        progressByTrackId = progressByTrackId + pendingIds.associateWith { 0.02f }

        scope.launch {
            var successes = 0
            var failures = 0
            for (track in pending) {
                val result = withContext(Dispatchers.IO) {
                    downloadSingleTrack(track, session, quality)
                }
                downloadingIds = downloadingIds - track.id
                progressByTrackId = progressByTrackId - track.id
                result
                    .onSuccess { downloaded ->
                        successes += 1
                        onComplete(downloaded)
                    }
                    .onFailure {
                        failures += 1
                    }
            }
            onFinished(successes, failures)
        }
    }

    private suspend fun downloadSingleTrack(
        track: Track,
        session: YouTubeAccountSession,
        quality: AudioQuality
    ): Result<DownloadedTrack> = runCatching {
        when (val res = YouTubeMusicClient.resolvePlayableAudioUrl(track.id, session, quality)) {
            is StreamResolution.Unavailable -> error(res.reason)
            is StreamResolution.Ready -> {
                val ext = when {
                    res.mimeType.contains("webm", true) || res.mimeType.contains("opus", true) -> "webm"
                    res.mimeType.contains("mp4", true) || res.mimeType.contains("m4a", true) -> "m4a"
                    else -> "audio"
                }
                val targetPath = PlatformOfflineStorage.buildOfflineFilePath(track.id, ext)
                var totalWritten = 0L

                httpClient.prepareGet(res.url) {
                    res.headers.forEach { (k, v) -> header(k, v) }
                }.execute { response ->
                    val contentLen = response.contentLength()
                    val channel = response.bodyAsChannel()
                    totalWritten = PlatformOfflineStorage.writeStreamToFile(
                        path = targetPath,
                        totalBytesHint = contentLen,
                        onProgress = { frac ->
                            scope.launch(Dispatchers.Main) {
                                if (track.id in downloadingIds) {
                                    progressByTrackId = progressByTrackId + (track.id to frac)
                                }
                            }
                        }
                    ) { appendChunk ->
                        val buffer = ByteArray(16 * 1024)
                        while (!channel.isClosedForRead) {
                            val read = channel.readAvailable(buffer, 0, buffer.size)
                            if (read <= 0) break
                            appendChunk(buffer, read)
                        }
                    }
                }

                if (totalWritten <= 0L) {
                    PlatformOfflineStorage.delete(targetPath)
                    error("Сервер вернул пустой аудиофайл")
                }

                DownloadedTrack(
                    track = track,
                    localFilePath = targetPath,
                    fileSizeBytes = totalWritten,
                    mimeType = res.mimeType
                )
            }
        }
    }
}
