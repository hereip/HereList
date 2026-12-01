package com.hereip.herelist.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hereip.herelist.network.rememberNetworkImage
import com.hereip.herelist.platform.isAndroidPlatform
import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.data.BrowsePlaylistData
import com.hereip.herelist.data.HomeCardItem
import com.hereip.herelist.data.HomeFeedData
import com.hereip.herelist.data.HomeShelfKind
import com.hereip.herelist.data.Track
import com.hereip.herelist.data.UserPlaylist
import com.hereip.herelist.settings.HomeSettings

@Composable
fun HomeScreen(
    isWideScreen: Boolean,
    session: YouTubeAccountSession,
    homeSettings: HomeSettings,
    homeFeed: HomeFeedData,
    userPlaylists: List<HomeCardItem>,
    localPlaylists: List<UserPlaylist>,
    selectedChipParams: String?,
    isLoadingFeed: Boolean,
    feedError: String?,
    isRefreshingAccount: Boolean,
    currentTrack: Track?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    onSelectChip: (String?) -> Unit,
    onRefreshFeed: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignInClick: () -> Unit,
    onRefreshAccount: () -> Unit,
    onSignOutClick: () -> Unit,
    onOpenCard: (HomeCardItem) -> Unit,
    onOpenLocalPlaylist: (UserPlaylist) -> Unit,
    onCreatePlaylist: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onDownloadOrDelete: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleShelves = homeFeed.shelves.filter { shelf ->
        when (shelf.kind) {
            HomeShelfKind.QUICK_PICKS -> homeSettings.showQuickPicks
            HomeShelfKind.RECOMMENDED -> homeSettings.showRecommended
            HomeShelfKind.OTHER -> homeSettings.showExtraShelves
        }
    }

    val homeListState = rememberLazyListState()

    LazyColumn(
        state = homeListState,
        modifier = modifier
            .fillMaxSize()
            .mouseDragScroll(homeListState, Orientation.Vertical),
        contentPadding = PaddingValues(
            start = if (isWideScreen) 32.dp else 20.dp,
            end = if (isWideScreen) 32.dp else 20.dp,
            top = 22.dp,
            bottom = 16.dp
        )
    ) {
        item(key = "home-top-bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "HereList",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "MD3",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(onClick = onOpenLibrary) {
                        Icon(Icons.Rounded.LibraryMusic, contentDescription = "Библиотека")
                    }
                    FilledTonalIconButton(onClick = onRefreshFeed, enabled = !isLoadingFeed) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Обновить главную")
                    }
                    FilledTonalIconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (homeSettings.showAccountCard) {
            item(key = "home-account") {
                AccountStatusCard(
                    session = session,
                    isRefreshing = isRefreshingAccount,
                    onSignInClick = onSignInClick,
                    onRefreshClick = onRefreshAccount,
                    onSignOutClick = onSignOutClick
                )
                Spacer(Modifier.height(16.dp))
            }
        }

        if (homeSettings.showMoodChips && homeFeed.chips.isNotEmpty()) {
            item(key = "home-chips") {
                ChipRowWithArrows(
                    showArrows = isWideScreen || !isAndroidPlatform,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item(key = "chip-all") {
                        FilterChip(
                            selected = selectedChipParams == null,
                            onClick = { onSelectChip(null) },
                            label = { Text("Все") }
                        )
                    }
                    items(homeFeed.chips, key = { it.params }) { chip ->
                        FilterChip(
                            selected = selectedChipParams == chip.params,
                            onClick = {
                                onSelectChip(if (selectedChipParams == chip.params) null else chip.params)
                            },
                            label = { Text(chip.title) }
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        // First section on Home: User-created playlists
        if (homeSettings.showUserPlaylists) {
            item(key = "home-user-playlists") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Ваши плейлисты",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FilledTonalButton(onClick = onCreatePlaylist) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Создать")
                    }
                }

                if (userPlaylists.isEmpty() && localPlaylists.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Плейлисты пользователя",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (session.isSignedIn) {
                                        "Создайте свой плейлист или обновите ленту YouTube Music"
                                    } else {
                                        "Войдите в YouTube или создайте локальный плейлист"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    HorizontalRowWithArrows(
                        showArrows = isWideScreen || !isAndroidPlatform,
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(localPlaylists, key = { "local_${it.id}" }) { playlist ->
                            val card = HomeCardItem(
                                id = playlist.id,
                                title = playlist.title,
                                subtitle = "Локальный плейлист • ${playlist.tracks.size} треков",
                                thumbnailUrl = playlist.tracks.firstOrNull()?.thumbnailUrl,
                                paletteColors = playlist.tracks.firstOrNull()?.paletteColors
                                    ?: listOf(0xFF4757A2L, 0xFF191F3BL)
                            )
                            HomeMediaCard(
                                item = card,
                                onClick = { onOpenLocalPlaylist(playlist) }
                            )
                        }
                        items(userPlaylists, key = { "yt_${it.id}" }) { card ->
                            HomeMediaCard(
                                item = card,
                                onClick = { onOpenCard(card) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }

        when {
            isLoadingFeed && homeFeed.shelves.isEmpty() -> {
                item(key = "home-loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "  Загрузка ленты YouTube Music…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            feedError != null && homeFeed.shelves.isEmpty() -> {
                item(key = "home-error") {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Не удалось загрузить главную YouTube Music",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = feedError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Button(onClick = onRefreshFeed) {
                                Text("Повторить")
                            }
                        }
                    }
                }
            }

            visibleShelves.isEmpty() -> {
                item(key = "home-empty") {
                    ElevatedCard(
                        shape = RoundedCornerShape(22.dp),
                        elevation = CardDefaults.elevatedCardElevation(
                            defaultElevation = if (isAndroidPlatform) 2.dp else 0.dp
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Дополнительные секции главной скрыты",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Включите нужные разделы в Настройках → Главный экран и интерфейс.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            else -> {
                visibleShelves.forEach { shelf ->
                    item(key = "shelf_title_${shelf.id}") {
                        Text(
                            text = shelf.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }

                    if (shelf.tracks.isNotEmpty()) {
                        items(shelf.tracks, key = { track -> "sh_${shelf.id}_${track.id}" }) { track ->
                            TrackListItem(
                                track = track,
                                isCurrent = currentTrack?.id == track.id,
                                isPlaying = isPlaying,
                                isFavorite = track.id in favoriteIds,
                                isDownloaded = track.id in downloadedIds,
                                downloadProgress = downloadProgress[track.id],
                                showQueueButton = homeSettings.showQueueButtonOnTracks,
                                onPlay = { onPlayTrack(track, shelf.tracks) },
                                onToggleFavorite = { onToggleFavorite(track) },
                                onDownloadOrDelete = { onDownloadOrDelete(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }
                    } else if (shelf.cards.isNotEmpty()) {
                        item(key = "shelf_cards_${shelf.id}") {
                            HorizontalRowWithArrows(
                                showArrows = isWideScreen || !isAndroidPlatform,
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(shelf.cards, key = { card -> "sc_${shelf.id}_${card.id}" }) { card ->
                                    HomeMediaCard(
                                        item = card,
                                        onClick = { onOpenCard(card) }
                                    )
                                }
                            }
                        }
                    }

                    item(key = "shelf_gap_${shelf.id}") {
                        Spacer(Modifier.height(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowseCollectionSheet(
    isLoading: Boolean,
    error: String?,
    collection: BrowsePlaylistData?,
    currentTrack: Track?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    showQueueButton: Boolean,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onDownloadOrDelete: (Track) -> Unit,
    onDownloadAll: (List<Track>) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                }
                Text(
                    text = collection?.title ?: "Подборка YouTube Music",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            val collectionListState = rememberLazyListState()

            LazyColumn(
                state = collectionListState,
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .weight(1f)
                    .fillMaxWidth()
                    .mouseDragScroll(collectionListState, Orientation.Vertical),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    isLoading -> {
                        item(key = "col-loading") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator()
                                Text("  Загрузка треков…", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    error != null -> {
                        item(key = "col-error") {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                            ) {
                                Text(
                                    text = error,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }

                    collection != null -> {
                        item(key = "col-hero") {
                            val heroThumbUrl = collection.thumbnailUrl
                                ?: collection.tracks.firstOrNull()?.thumbnailUrl
                            val heroBitmap = rememberNetworkImage(heroThumbUrl)
                            val totalDurationMs = collection.tracks.sumOf { it.durationMs }
                            val durationSummary = formatCollectionDuration(totalDurationMs)
                            val tracksLabel = formatRussianTrackCount(collection.tracks.size)
                            val metaSummary = listOfNotNull(
                                tracksLabel,
                                durationSummary.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(28.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(172.dp)
                                            .clip(RoundedCornerShape(26.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(
                                                        MaterialTheme.colorScheme.primaryContainer,
                                                        MaterialTheme.colorScheme.tertiaryContainer
                                                    )
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (heroBitmap != null) {
                                            Image(
                                                bitmap = heroBitmap,
                                                contentDescription = collection.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.LibraryMusic,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(64.dp)
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(2.dp))

                                    Text(
                                        text = collection.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (collection.subtitle.isNotBlank()) {
                                        Text(
                                            text = collection.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                                    ) {
                                        Text(
                                            text = if (collection.secondSubtitle.isNotBlank() && collection.tracks.isEmpty()) {
                                                collection.secondSubtitle
                                            } else {
                                                metaSummary
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                        )
                                    }

                                    if (collection.description.isNotBlank()) {
                                        Text(
                                            text = collection.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (collection.tracks.isNotEmpty()) {
                                        val allDownloaded = collection.tracks.all { it.id in downloadedIds }
                                        val isDownloadingCollection = collection.tracks.any {
                                            downloadProgress[it.id] != null
                                        }

                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { onPlayTrack(collection.tracks.first(), collection.tracks) },
                                                shape = RoundedCornerShape(18.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                                Spacer(Modifier.width(4.dp))
                                                Text("Слушать всё", fontSize = 13.sp, maxLines = 1, softWrap = false)
                                            }
                                            FilledTonalButton(
                                                onClick = {
                                                    val shuffled = collection.tracks.shuffled()
                                                    onPlayTrack(shuffled.first(), shuffled)
                                                },
                                                shape = RoundedCornerShape(18.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                            ) {
                                                Icon(Icons.Rounded.Shuffle, contentDescription = null)
                                                Spacer(Modifier.width(4.dp))
                                                Text("Перемешать", fontSize = 13.sp, maxLines = 1, softWrap = false)
                                            }
                                            FilledTonalButton(
                                                onClick = { onDownloadAll(collection.tracks) },
                                                enabled = !allDownloaded && !isDownloadingCollection,
                                                shape = RoundedCornerShape(18.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                            ) {
                                                when {
                                                    isDownloadingCollection -> CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp
                                                    )
                                                    allDownloaded -> Icon(
                                                        imageVector = Icons.Rounded.DownloadDone,
                                                        contentDescription = null
                                                    )
                                                    else -> Icon(
                                                        imageVector = Icons.Rounded.Download,
                                                        contentDescription = null
                                                    )
                                                }
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = when {
                                                        allDownloaded -> "Скачано"
                                                        isDownloadingCollection -> "Скачивание…"
                                                        else -> "Скачать всё"
                                                    },
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (collection.tracks.isNotEmpty()) {
                            items(collection.tracks, key = { it.id }) { track ->
                                TrackListItem(
                                    track = track,
                                    isCurrent = currentTrack?.id == track.id,
                                    isPlaying = isPlaying,
                                    isFavorite = track.id in favoriteIds,
                                    isDownloaded = track.id in downloadedIds,
                                    downloadProgress = downloadProgress[track.id],
                                    showQueueButton = showQueueButton,
                                    onPlay = { onPlayTrack(track, collection.tracks) },
                                    onToggleFavorite = { onToggleFavorite(track) },
                                    onDownloadOrDelete = { onDownloadOrDelete(track) },
                                    onAddToQueue = { onAddToQueue(track) }
                                )
                            }
                        } else {
                            item(key = "col-empty") {
                                Text(
                                    text = "В этой подборке не найдено воспроизводимых треков.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                item(key = "col-bottom-spacer") {
                    Spacer(Modifier.height(110.dp))
                }
            }
        }
    }
}

private fun formatRussianTrackCount(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val noun = when {
        mod100 in 11..14 -> "треков"
        mod10 == 1 -> "трек"
        mod10 in 2..4 -> "трека"
        else -> "треков"
    }
    return "$count $noun"
}

private fun formatCollectionDuration(totalMs: Long): String {
    val totalMinutes = (totalMs / 60_000L).toInt()
    if (totalMinutes <= 0) {
        val sec = (totalMs / 1000L).toInt()
        return if (sec > 0) "$sec сек" else ""
    }
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return if (hours > 0) "$hours ч $mins мин" else "$mins мин"
}
