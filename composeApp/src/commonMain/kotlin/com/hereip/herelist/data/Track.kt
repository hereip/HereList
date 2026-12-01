package com.hereip.herelist.data

import kotlinx.serialization.Serializable

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val duration: String,
    val durationMs: Long,
    val thumbnailUrl: String? = null,
    val paletteColors: List<Long> = listOf(0xFF343B68L, 0xFF171A2CL),
    val lrcLyrics: String? = null
)

data class HomeChip(
    val title: String,
    val params: String
)

enum class HomeShelfKind {
    QUICK_PICKS,
    RECOMMENDED,
    OTHER
}

data class HomeCardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String? = null,
    val watchVideoId: String? = null,
    val browseId: String? = null,
    val browseParams: String? = null,
    val paletteColors: List<Long> = listOf(0xFF343B68L, 0xFF171A2CL)
)

data class HomeShelf(
    val id: String,
    val title: String,
    val kind: HomeShelfKind,
    val tracks: List<Track> = emptyList(),
    val cards: List<HomeCardItem> = emptyList()
)

data class HomeFeedData(
    val chips: List<HomeChip> = emptyList(),
    val shelves: List<HomeShelf> = emptyList()
)

@Serializable
data class BrowsePlaylistData(
    val title: String,
    val subtitle: String,
    val description: String = "",
    val secondSubtitle: String = "",
    val thumbnailUrl: String? = null,
    val tracks: List<Track> = emptyList()
)

@Serializable
data class DownloadedTrack(
    val track: Track,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val mimeType: String
)

@Serializable
data class UserPlaylist(
    val id: String,
    val title: String,
    val tracks: List<Track> = emptyList()
)
