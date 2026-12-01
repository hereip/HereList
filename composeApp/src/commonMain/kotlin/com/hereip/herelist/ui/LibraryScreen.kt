package com.hereip.herelist.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hereip.herelist.data.DownloadedTrack
import com.hereip.herelist.data.HomeCardItem
import com.hereip.herelist.data.Track
import com.hereip.herelist.data.UserPlaylist
import com.hereip.herelist.platform.isAndroidPlatform

@Composable
fun LibraryScreen(
    isWideScreen: Boolean,
    userPlaylists: List<HomeCardItem>,
    localPlaylists: List<UserPlaylist>,
    favoriteTracks: List<Track>,
    downloadedTracks: List<DownloadedTrack>,
    recentTracks: List<Track>,
    queue: List<Track>,
    currentTrack: Track?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    downloadingCollectionIds: Set<String> = emptySet(),
    showQueueButton: Boolean,
    onCreatePlaylist: () -> Unit,
    onOpenCard: (HomeCardItem) -> Unit,
    onOpenLocalPlaylist: (UserPlaylist) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onDownloadOrDelete: (Track) -> Unit,
    onDownloadAllTracks: (List<Track>) -> Unit,
    onDownloadCardCollection: (HomeCardItem) -> Unit,
    onAddToQueue: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    var tabIndex by remember { mutableIntStateOf(0) } // 0=Плейлисты, 1=Избранное, 2=Скачанные, 3=История, 4=Очередь
    val libraryListState = rememberLazyListState()

    LazyColumn(
        state = libraryListState,
        modifier = modifier
            .fillMaxSize()
            .mouseDragScroll(libraryListState, Orientation.Vertical),
        contentPadding = PaddingValues(
            start = if (isWideScreen) 32.dp else 20.dp,
            end = if (isWideScreen) 32.dp else 20.dp,
            top = 22.dp,
            bottom = 110.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "lib-header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Библиотека",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Ваши плейлисты, избранное, скачанные треки и история",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = onCreatePlaylist) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("  Плейлист")
                }
            }
        }

        item(key = "lib-chips") {
            ChipRowWithArrows(
                showArrows = isWideScreen || !isAndroidPlatform,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                item(key = "t0") {
                    FilterChip(
                        selected = tabIndex == 0,
                        onClick = { tabIndex = 0 },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("Плейлисты (${localPlaylists.size + userPlaylists.size})") }
                    )
                }
                item(key = "t1") {
                    FilterChip(
                        selected = tabIndex == 1,
                        onClick = { tabIndex = 1 },
                        leadingIcon = { Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("Избранное (${favoriteTracks.size})") }
                    )
                }
                item(key = "t2") {
                    FilterChip(
                        selected = tabIndex == 2,
                        onClick = { tabIndex = 2 },
                        leadingIcon = { Icon(Icons.Rounded.DownloadDone, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("Скачанные (${downloadedTracks.size})") }
                    )
                }
                item(key = "t3") {
                    FilterChip(
                        selected = tabIndex == 3,
                        onClick = { tabIndex = 3 },
                        leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("История (${recentTracks.size})") }
                    )
                }
                item(key = "t4") {
                    FilterChip(
                        selected = tabIndex == 4,
                        onClick = { tabIndex = 4 },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("Очередь (${queue.size})") }
                    )
                }
            }
        }

        if (tabIndex == 0) {
            if (localPlaylists.isEmpty() && userPlaylists.isEmpty()) {
                item(key = "lib-empty-playlists") {
                    EmptyLibraryCard(
                        title = "Нет плейлистов",
                        subtitle = "Нажмите «+ Плейлист» или войдите в аккаунт YouTube Music, чтобы видеть ваши плейлисты."
                    )
                }
            } else {
                items(localPlaylists, key = { "loc_${it.id}" }) { playlist ->
                    val allDownloaded = playlist.tracks.isNotEmpty() &&
                        playlist.tracks.all { it.id in downloadedIds }
                    val isDownloading = playlist.tracks.any { downloadProgress[it.id] != null }
                    PlaylistRowCard(
                        title = playlist.title,
                        subtitle = "Локальный плейлист • ${playlist.tracks.size} треков",
                        thumbTrack = playlist.tracks.firstOrNull(),
                        onClick = { onOpenLocalPlaylist(playlist) },
                        onDownloadAll = { onDownloadAllTracks(playlist.tracks) },
                        canDownload = playlist.tracks.isNotEmpty(),
                        isDownloaded = allDownloaded,
                        isDownloading = isDownloading
                    )
                }
                items(userPlaylists, key = { "ytp_${it.id}" }) { card ->
                    PlaylistRowCard(
                        title = card.title,
                        subtitle = card.subtitle.ifBlank { "Плейлист YouTube Music" },
                        thumbTrack = Track(
                            id = card.id,
                            title = card.title,
                            artist = card.subtitle,
                            album = card.title,
                            duration = "",
                            durationMs = 0L,
                            thumbnailUrl = card.thumbnailUrl,
                            paletteColors = card.paletteColors
                        ),
                        onClick = { onOpenCard(card) },
                        onDownloadAll = { onDownloadCardCollection(card) },
                        canDownload = !card.browseId.isNullOrBlank(),
                        isDownloaded = false,
                        isDownloading = card.id in downloadingCollectionIds
                    )
                }
            }
        } else {
            val displayed: List<Track> = when (tabIndex) {
                1 -> favoriteTracks
                2 -> downloadedTracks.map { it.track }
                3 -> recentTracks
                else -> queue
            }

            if (displayed.isEmpty()) {
                item(key = "lib-empty-tracks-$tabIndex") {
                    EmptyLibraryCard(
                        title = when (tabIndex) {
                            1 -> "Пока нет избранных треков"
                            2 -> "Нет скачанных треков"
                            3 -> "История прослушивания пуста"
                            else -> "Очередь пуста"
                        },
                        subtitle = when (tabIndex) {
                            2 -> "Нажмите на значок загрузки (↓) рядом с треком или в плеере, чтобы слушать его офлайн."
                            else -> "Отмечайте треки сердечком или запускайте воспроизведение, чтобы заполнить библиотеку."
                        }
                    )
                }
            } else {
                itemsIndexed(displayed, key = { index, track -> "lib_${tabIndex}_${index}_${track.id}" }) { _, track ->
                    TrackListItem(
                        track = track,
                        isCurrent = currentTrack?.id == track.id,
                        isPlaying = isPlaying,
                        isFavorite = track.id in favoriteIds,
                        isDownloaded = track.id in downloadedIds,
                        downloadProgress = downloadProgress[track.id],
                        showQueueButton = showQueueButton,
                        onPlay = { onPlayTrack(track, displayed) },
                        onToggleFavorite = { onToggleFavorite(track) },
                        onDownloadOrDelete = { onDownloadOrDelete(track) },
                        onAddToQueue = { onAddToQueue(track) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistRowCard(
    title: String,
    subtitle: String,
    thumbTrack: Track?,
    onClick: () -> Unit,
    onDownloadAll: () -> Unit = {},
    canDownload: Boolean = true,
    isDownloaded: Boolean = false,
    isDownloading: Boolean = false
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                TrackArtwork(track = thumbTrack, size = 54.dp, cornerRadius = 14.dp)
                Column(modifier = Modifier.padding(start = 14.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (canDownload) {
                IconButton(
                    onClick = onDownloadAll,
                    enabled = !isDownloaded && !isDownloading
                ) {
                    when {
                        isDownloading -> CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                        isDownloaded -> Icon(
                            imageVector = Icons.Rounded.DownloadDone,
                            contentDescription = "Скачано",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Скачать всё"
                        )
                    }
                }
            }
            IconButton(onClick = onClick) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Воспроизвести"
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(title: String, subtitle: String) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
