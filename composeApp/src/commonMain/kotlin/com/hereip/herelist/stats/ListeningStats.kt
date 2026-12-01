package com.hereip.herelist.stats

import com.hereip.herelist.data.Track
import kotlinx.serialization.Serializable

@Serializable
data class ListeningEvent(
    val track: Track,
    val timestampMs: Long,
    val listenedMs: Long = 0L
)

data class DaySlot(
    val dayKey: Long,
    val shortLabel: String,
    val startOfDayMs: Long
)

data class ArtistStat(
    val artist: String,
    val playCount: Int,
    val listenedMs: Long,
    val topTrack: Track,
    val share: Float
)

data class TrackStat(
    val track: Track,
    val playCount: Int,
    val listenedMs: Long,
    val share: Float
)

data class AlbumStat(
    val album: String,
    val artist: String,
    val playCount: Int,
    val uniqueTracksCount: Int,
    val listenedMs: Long,
    val thumbnailUrl: String?,
    val sampleTrack: Track,
    val share: Float
)

data class DailyListeningStat(
    val dayKey: Long,
    val label: String,
    val playCount: Int,
    val listenedMs: Long,
    val isToday: Boolean
)

data class WeeklyListeningSummary(
    val totalPlays: Int = 0,
    val totalListenedMs: Long = 0L,
    val uniqueArtists: Int = 0,
    val uniqueTracks: Int = 0,
    val uniqueAlbums: Int = 0,
    val dailyActivity: List<DailyListeningStat> = emptyList(),
    val topArtists: List<ArtistStat> = emptyList(),
    val topTracks: List<TrackStat> = emptyList(),
    val topAlbums: List<AlbumStat> = emptyList()
)

expect fun buildRecentWeekDaySlots(nowMs: Long): List<DaySlot>

expect fun resolveLocalDayKey(epochMs: Long): Long

object ListeningStatsCalculator {
    private const val MAX_STORED_EVENTS = 2000
    private const val RETENTION_MS = 60L * 24L * 60L * 60L * 1000L

    private val genericAlbumPlaceholders = setOf(
        "",
        "youtube music",
        "youtube",
        "плейлист",
        "главная",
        "поиск",
        "unknown album",
        "неизвестный альбом"
    )

    fun recordPlayStart(
        history: List<ListeningEvent>,
        track: Track,
        nowMs: Long
    ): List<ListeningEvent> {
        val newest = history.firstOrNull()
        if (newest != null && newest.track.id == track.id && (nowMs - newest.timestampMs) in 0L..4_000L) {
            return history
        }
        val minKeepTs = nowMs - RETENTION_MS
        val filtered = history.filter { it.timestampMs >= minKeepTs }
        return (listOf(ListeningEvent(track = track, timestampMs = nowMs, listenedMs = 0L)) + filtered)
            .take(MAX_STORED_EVENTS)
    }

    fun addListenedDuration(
        history: List<ListeningEvent>,
        track: Track,
        deltaMs: Long,
        nowMs: Long
    ): List<ListeningEvent> {
        if (deltaMs <= 0L) return history
        val twoHoursMs = 2L * 60L * 60L * 1000L
        val idx = history.indexOfFirst {
            it.track.id == track.id && (nowMs - it.timestampMs) in 0L..twoHoursMs
        }
        if (idx >= 0) {
            val mutable = history.toMutableList()
            val cur = mutable[idx]
            mutable[idx] = cur.copy(listenedMs = cur.listenedMs + deltaMs)
            return mutable
        }
        return (listOf(ListeningEvent(track = track, timestampMs = nowMs, listenedMs = deltaMs)) + history)
            .take(MAX_STORED_EVENTS)
    }

    fun computeWeeklySummary(
        history: List<ListeningEvent>,
        nowMs: Long
    ): WeeklyListeningSummary {
        val slots = buildRecentWeekDaySlots(nowMs)
        val startOfWindowMs = slots.firstOrNull()?.startOfDayMs ?: (nowMs - 7L * 24L * 60L * 60L * 1000L)
        val weeklyEvents = history.filter { it.timestampMs in startOfWindowMs..nowMs }
        if (weeklyEvents.isEmpty()) {
            return WeeklyListeningSummary(
                dailyActivity = slots.mapIndexed { idx, slot ->
                    DailyListeningStat(
                        dayKey = slot.dayKey,
                        label = slot.shortLabel,
                        playCount = 0,
                        listenedMs = 0L,
                        isToday = idx == slots.lastIndex
                    )
                }
            )
        }

        val totalPlays = weeklyEvents.size
        val totalListenedMs = weeklyEvents.sumOf { it.listenedMs }

        val eventsByDay = weeklyEvents.groupBy { resolveLocalDayKey(it.timestampMs) }
        val dailyActivity = slots.mapIndexed { idx, slot ->
            val dayEvents = eventsByDay[slot.dayKey].orEmpty()
            DailyListeningStat(
                dayKey = slot.dayKey,
                label = slot.shortLabel,
                playCount = dayEvents.size,
                listenedMs = dayEvents.sumOf { it.listenedMs },
                isToday = idx == slots.lastIndex
            )
        }

        // Top artists ("Кого слушал")
        val artistBuckets = linkedMapOf<String, MutableList<ListeningEvent>>()
        for (ev in weeklyEvents) {
            val cleanArtist = ev.track.artist.trim().ifBlank { "Неизвестный исполнитель" }
            if (cleanArtist.equals("YouTube Music", ignoreCase = true)) continue
            artistBuckets.getOrPut(cleanArtist) { mutableListOf() }.add(ev)
        }
        val rawArtists = artistBuckets.map { (artist, evs) ->
            val topTrack = evs
                .groupBy { it.track.id }
                .values
                .maxWithOrNull(compareBy<List<ListeningEvent>> { it.size }.thenBy { list -> list.sumOf { it.listenedMs } })
                ?.first()
                ?.track ?: evs.first().track
            ArtistStat(
                artist = artist,
                playCount = evs.size,
                listenedMs = evs.sumOf { it.listenedMs },
                topTrack = topTrack,
                share = 0f
            )
        }.sortedWith(compareByDescending<ArtistStat> { it.playCount }.thenByDescending { it.listenedMs })
        val maxArtistScore = rawArtists.firstOrNull()?.playCount?.coerceAtLeast(1) ?: 1
        val topArtists = rawArtists.take(15).map {
            it.copy(share = (it.playCount.toFloat() / maxArtistScore.toFloat()).coerceIn(0.08f, 1f))
        }

        // Top tracks ("Какие треки слушал")
        val rawTracks = weeklyEvents
            .groupBy { it.track.id }
            .values
            .map { evs ->
                val sample = evs.firstOrNull { !it.track.thumbnailUrl.isNullOrBlank() }?.track ?: evs.first().track
                TrackStat(
                    track = sample,
                    playCount = evs.size,
                    listenedMs = evs.sumOf { it.listenedMs },
                    share = 0f
                )
            }
            .sortedWith(compareByDescending<TrackStat> { it.playCount }.thenByDescending { it.listenedMs })
        val maxTrackScore = rawTracks.firstOrNull()?.playCount?.coerceAtLeast(1) ?: 1
        val topTracks = rawTracks.take(20).map {
            it.copy(share = (it.playCount.toFloat() / maxTrackScore.toFloat()).coerceIn(0.08f, 1f))
        }

        // Top albums ("Какие альбомы слушал")
        val albumBuckets = linkedMapOf<String, MutableList<ListeningEvent>>()
        for (ev in weeklyEvents) {
            val album = ev.track.album.trim()
            if (album.lowercase() in genericAlbumPlaceholders) continue
            albumBuckets.getOrPut(album) { mutableListOf() }.add(ev)
        }
        val rawAlbums = albumBuckets.map { (album, evs) ->
            val sample = evs.firstOrNull { !it.track.thumbnailUrl.isNullOrBlank() }?.track ?: evs.first().track
            val artist = evs
                .map { it.track.artist.trim() }
                .filter { it.isNotBlank() && !it.equals("YouTube Music", ignoreCase = true) }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key ?: sample.artist
            AlbumStat(
                album = album,
                artist = artist,
                playCount = evs.size,
                uniqueTracksCount = evs.map { it.track.id }.toSet().size,
                listenedMs = evs.sumOf { it.listenedMs },
                thumbnailUrl = sample.thumbnailUrl,
                sampleTrack = sample,
                share = 0f
            )
        }.sortedWith(compareByDescending<AlbumStat> { it.playCount }.thenByDescending { it.listenedMs })
        val maxAlbumScore = rawAlbums.firstOrNull()?.playCount?.coerceAtLeast(1) ?: 1
        val topAlbums = rawAlbums.take(15).map {
            it.copy(share = (it.playCount.toFloat() / maxAlbumScore.toFloat()).coerceIn(0.08f, 1f))
        }

        return WeeklyListeningSummary(
            totalPlays = totalPlays,
            totalListenedMs = totalListenedMs,
            uniqueArtists = rawArtists.size,
            uniqueTracks = rawTracks.size,
            uniqueAlbums = rawAlbums.size,
            dailyActivity = dailyActivity,
            topArtists = topArtists,
            topTracks = topTracks,
            topAlbums = topAlbums
        )
    }

    fun formatDuration(ms: Long): String {
        val totalMinutes = (ms / 60_000L).coerceAtLeast(0L)
        if (totalMinutes == 0L) {
            val secs = (ms / 1_000L).coerceAtLeast(0L)
            return if (secs > 0L) "$secs сек" else "0 мин"
        }
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours > 0L && mins > 0L -> "$hours ч $mins мин"
            hours > 0L -> "$hours ч"
            else -> "$mins мин"
        }
    }
}
