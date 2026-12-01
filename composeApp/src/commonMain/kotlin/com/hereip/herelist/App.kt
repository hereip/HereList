package com.hereip.herelist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.auth.YouTubeSignInDialog
import com.hereip.herelist.auth.clearPlatformYouTubeCookies
import com.hereip.herelist.auth.currentEpochMillis
import com.hereip.herelist.data.BrowsePlaylistData
import com.hereip.herelist.data.HomeCardItem
import com.hereip.herelist.data.HomeFeedData
import com.hereip.herelist.data.Track
import com.hereip.herelist.data.UserPlaylist
import com.hereip.herelist.network.NetworkImageCache
import com.hereip.herelist.network.YouTubeMusicClient
import com.hereip.herelist.offline.OfflineDownloadManager
import com.hereip.herelist.offline.PlatformOfflineStorage
import com.hereip.herelist.platform.BindPlatformContext
import com.hereip.herelist.platform.PlatformBackHandler
import com.hereip.herelist.platform.SyncPlatformSystemBars
import com.hereip.herelist.platform.rememberIsAppInForeground
import com.hereip.herelist.player.PlayerController
import com.hereip.herelist.settings.AppSettings
import com.hereip.herelist.settings.ColorSourceMode
import com.hereip.herelist.settings.ThemeMode
import com.hereip.herelist.stats.ListeningStatsCalculator
import com.hereip.herelist.storage.AppStateRepository
import com.hereip.herelist.storage.PersistedAppState
import com.hereip.herelist.theme.Md3ExpressiveBackdrop
import com.hereip.herelist.theme.Md3PaletteGenerator
import com.hereip.herelist.theme.isPlatformSystemInDarkTheme
import com.hereip.herelist.theme.rememberPlatformWallpaperColorScheme
import com.hereip.herelist.ui.BoykisserRunnerOverlay
import com.hereip.herelist.ui.BrowseCollectionSheet
import com.hereip.herelist.ui.FullScreenPlayerSheet
import com.hereip.herelist.ui.HomeScreen
import com.hereip.herelist.ui.KonataRunnerOverlay
import com.hereip.herelist.ui.LibraryScreen
import com.hereip.herelist.ui.MiniPlayer
import com.hereip.herelist.ui.OnboardingScreen
import com.hereip.herelist.ui.SearchScreen
import com.hereip.herelist.ui.SettingsFocusSection
import com.hereip.herelist.ui.SettingsScreen
import com.hereip.herelist.ui.StatsScreen
import kotlinx.coroutines.launch

private enum class AppTab(val title: String) {
    HOME("Главная"),
    SEARCH("Поиск"),
    LIBRARY("Библиотека"),
    STATS("Статистика")
}

@Composable
fun App() {
    BindPlatformContext()

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var persistedState by remember { mutableStateOf(AppStateRepository.load()) }
    var showOnboardingWizard by remember { mutableStateOf(!persistedState.onboardingCompleted) }
    var selectedTab by remember { mutableStateOf(AppTab.HOME) }
    var showPlayerSheet by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var settingsFocusSection by remember { mutableStateOf(SettingsFocusSection.ALL) }
    var showYouTubeSignIn by remember { mutableStateOf(false) }
    var isRefreshingAccount by remember { mutableStateOf(false) }
    var developerTapCount by remember { mutableIntStateOf(0) }
    var mePhoneTapCount by remember { mutableIntStateOf(0) }
    val konataActive = persistedState.konataActive
    val boykisserActive = persistedState.boykisserActive
    var downloadingCollectionIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    var homeFeed by remember { mutableStateOf(HomeFeedData()) }
    var userPlaylists by remember { mutableStateOf<List<HomeCardItem>>(emptyList()) }
    var selectedChipParams by remember { mutableStateOf<String?>(null) }
    var homeRefreshNonce by remember { mutableIntStateOf(0) }
    var isLoadingHomeFeed by remember { mutableStateOf(true) }
    var homeFeedError by remember { mutableStateOf<String?>(null) }

    var showCollectionSheet by remember { mutableStateOf(false) }
    var isLoadingCollection by remember { mutableStateOf(false) }
    var collectionError by remember { mutableStateOf<String?>(null) }
    var activeCollection by remember { mutableStateOf<BrowsePlaylistData?>(null) }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var trackToAddToPlaylist by remember { mutableStateOf<Track?>(null) }

    fun commitState(transform: (PersistedAppState) -> PersistedAppState) {
        val next = transform(persistedState)
        persistedState = next
        AppStateRepository.save(next)
    }

    val offlineDownloadManager = remember { OfflineDownloadManager(scope) }

    val playerController = remember {
        PlayerController(
            scope = scope,
            offlinePathProvider = { trackId ->
                persistedState.downloadedTracks.firstOrNull { it.track.id == trackId }?.localFilePath
            },
            onRecordTrackPlayed = { played ->
                val nowMs = currentEpochMillis()
                commitState { st ->
                    val updated = (listOf(played) + st.recentTracks.filterNot { it.id == played.id }).take(30)
                    val nextHistory = ListeningStatsCalculator.recordPlayStart(st.listeningHistory, played, nowMs)
                    st.copy(recentTracks = updated, listeningHistory = nextHistory)
                }
            },
            onRecordListeningDuration = { track, deltaMs ->
                val nowMs = currentEpochMillis()
                commitState { st ->
                    st.copy(
                        listeningHistory = ListeningStatsCalculator.addListenedDuration(
                            st.listeningHistory,
                            track,
                            deltaMs,
                            nowMs
                        )
                    )
                }
            }
        )
    }

    DisposableEffect(playerController) {
        onDispose { playerController.release() }
    }

    val isAppInForeground = rememberIsAppInForeground()
    LaunchedEffect(isAppInForeground) {
        playerController.setUiActive(isAppInForeground)
    }

    // Handle system Back button cleanly instead of exiting the app
    val canHandleBack = showYouTubeSignIn ||
        showCreatePlaylistDialog ||
        trackToAddToPlaylist != null ||
        showPlayerSheet ||
        showSettings ||
        showCollectionSheet ||
        selectedTab != AppTab.HOME

    PlatformBackHandler(enabled = canHandleBack && !showOnboardingWizard) {
        when {
            showYouTubeSignIn -> showYouTubeSignIn = false
            showCreatePlaylistDialog -> showCreatePlaylistDialog = false
            trackToAddToPlaylist != null -> trackToAddToPlaylist = null
            showPlayerSheet -> showPlayerSheet = false
            showSettings -> showSettings = false
            showCollectionSheet -> showCollectionSheet = false
            selectedTab != AppTab.HOME -> selectedTab = AppTab.HOME
        }
    }

    LaunchedEffect(persistedState.settings, persistedState.accountSession) {
        playerController.syncConfig(persistedState.settings, persistedState.accountSession)
    }

    LaunchedEffect(persistedState.accountSession, selectedChipParams, homeRefreshNonce) {
        isLoadingHomeFeed = true
        homeFeedError = null
        YouTubeMusicClient.fetchHomeFeed(
            session = persistedState.accountSession,
            params = selectedChipParams
        ).onSuccess { data ->
            homeFeed = data
        }.onFailure { err ->
            homeFeedError = err.message ?: "Ошибка подключения к YouTube Music"
        }
        if (persistedState.accountSession.isSignedIn) {
            YouTubeMusicClient.fetchUserPlaylists(persistedState.accountSession)
                .onSuccess { playlists -> userPlaylists = playlists }
        } else {
            userPlaylists = emptyList()
        }
        isLoadingHomeFeed = false
    }

    val systemDark = isPlatformSystemInDarkTheme()
    val isDarkTheme = when (persistedState.settings.appearance.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    SyncPlatformSystemBars(isDarkTheme)

    val wallpaperColorScheme = rememberPlatformWallpaperColorScheme(isDarkTheme)
    val activeColorScheme = resolveAppColorScheme(
        settings = persistedState.settings,
        isDarkTheme = isDarkTheme,
        wallpaperScheme = wallpaperColorScheme,
        currentTrack = playerController.currentTrack
    )

    val favoriteIds = remember(persistedState.favoriteTracks) {
        persistedState.favoriteTracks.map { it.id }.toSet()
    }
    val downloadedIds = remember(persistedState.downloadedTracks) {
        persistedState.downloadedTracks
            .filter { PlatformOfflineStorage.exists(it.localFilePath) }
            .map { it.track.id }
            .toSet()
    }

    fun toggleFavorite(track: Track) {
        val wasFavorite = persistedState.favoriteTracks.any { it.id == track.id }
        val nowFavorite = !wasFavorite
        commitState { st ->
            val nextFavs = if (wasFavorite) {
                st.favoriteTracks.filterNot { it.id == track.id }
            } else {
                listOf(track) + st.favoriteTracks
            }
            st.copy(favoriteTracks = nextFavs)
        }
        scope.launch {
            if (persistedState.accountSession.isSignedIn) {
                YouTubeMusicClient.setTrackLiked(track.id, nowFavorite, persistedState.accountSession)
            }
            snackbarHostState.showSnackbar(
                if (nowFavorite) "Добавлено в избранное: ${track.title}" else "Убрано из избранного: ${track.title}"
            )
        }
    }

    fun handleDownloadOrDelete(track: Track) {
        val existing = persistedState.downloadedTracks.firstOrNull { it.track.id == track.id }
        if (existing != null && PlatformOfflineStorage.exists(existing.localFilePath)) {
            PlatformOfflineStorage.delete(existing.localFilePath)
            commitState { st ->
                st.copy(downloadedTracks = st.downloadedTracks.filterNot { it.track.id == track.id })
            }
            scope.launch { snackbarHostState.showSnackbar("Удалено из офлайн: ${track.title}") }
            return
        }

        offlineDownloadManager.downloadTrack(
            track = track,
            session = persistedState.accountSession,
            quality = persistedState.settings.player.audioQuality,
            onComplete = { downloaded ->
                commitState { st ->
                    val filtered = st.downloadedTracks.filterNot { it.track.id == track.id }
                    st.copy(downloadedTracks = listOf(downloaded) + filtered)
                }
                scope.launch { snackbarHostState.showSnackbar("Скачано для офлайн: ${track.title}") }
            },
            onError = { reason ->
                scope.launch { snackbarHostState.showSnackbar("Скачивание недоступно: $reason") }
            }
        )
    }

    fun handleDownloadAll(tracks: List<Track>) {
        if (tracks.isEmpty()) {
            scope.launch { snackbarHostState.showSnackbar("В этой подборке нет треков для скачивания") }
            return
        }

        val missing = tracks.distinctBy { it.id }.filter { track ->
            track.id !in offlineDownloadManager.downloadingIds &&
                persistedState.downloadedTracks.none { entry ->
                    entry.track.id == track.id && PlatformOfflineStorage.exists(entry.localFilePath)
                }
        }

        if (missing.isEmpty()) {
            scope.launch { snackbarHostState.showSnackbar("Все треки этой подборки уже скачаны") }
            return
        }

        scope.launch {
            snackbarHostState.showSnackbar("Начинаю скачивание: ${missing.size} ${formatTrackWord(missing.size)}")
        }

        offlineDownloadManager.downloadTracks(
            tracks = missing,
            session = persistedState.accountSession,
            quality = persistedState.settings.player.audioQuality,
            onComplete = { downloaded ->
                commitState { st ->
                    val filtered = st.downloadedTracks.filterNot { it.track.id == downloaded.track.id }
                    st.copy(downloadedTracks = listOf(downloaded) + filtered)
                }
            },
            onFinished = { successes, failures ->
                val message = when {
                    failures == 0 -> "Скачано: $successes ${formatTrackWord(successes)}"
                    successes == 0 -> "Не удалось скачать: $failures ${formatTrackWord(failures)}"
                    else -> "Скачано: $successes, ошибок: $failures"
                }
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
        )
    }

    fun startPlayback(track: Track, sourceQueue: List<Track>) {
        playerController.playTrack(track, sourceQueue)
        if (persistedState.settings.player.openPlayerOnTrackStart) {
            showPlayerSheet = true
        }
    }

    fun handleDownloadCollectionCard(card: HomeCardItem) {
        val browseId = card.browseId ?: return
        if (card.id in downloadingCollectionIds) return
        downloadingCollectionIds = downloadingCollectionIds + card.id
        scope.launch {
            YouTubeMusicClient.fetchBrowseCollection(
                browseId = browseId,
                params = card.browseParams,
                fallbackTitle = card.title,
                fallbackSubtitle = card.subtitle,
                fallbackThumb = card.thumbnailUrl,
                session = persistedState.accountSession
            ).onSuccess { data ->
                handleDownloadAll(data.tracks)
            }.onFailure { err ->
                snackbarHostState.showSnackbar("Не удалось загрузить плейлист: ${err.message}")
            }
            downloadingCollectionIds = downloadingCollectionIds - card.id
        }
    }

    fun openHomeCard(card: HomeCardItem) {
        val watchId = card.watchVideoId
        if (!watchId.isNullOrBlank()) {
            val singleTrack = Track(
                id = watchId,
                title = card.title,
                artist = card.subtitle.ifBlank { "YouTube Music" },
                album = card.title,
                duration = "3:00",
                durationMs = 180_000L,
                thumbnailUrl = card.thumbnailUrl,
                paletteColors = card.paletteColors
            )
            startPlayback(singleTrack, listOf(singleTrack))
            return
        }

        val browseId = card.browseId ?: return
        showSettings = false
        showCollectionSheet = true
        isLoadingCollection = true
        collectionError = null
        activeCollection = BrowsePlaylistData(
            title = card.title,
            subtitle = card.subtitle,
            thumbnailUrl = card.thumbnailUrl
        )
        scope.launch {
            YouTubeMusicClient.fetchBrowseCollection(
                browseId = browseId,
                params = card.browseParams,
                fallbackTitle = card.title,
                fallbackSubtitle = card.subtitle,
                fallbackThumb = card.thumbnailUrl,
                session = persistedState.accountSession
            ).onSuccess { data ->
                activeCollection = data
            }.onFailure { err ->
                collectionError = err.message ?: "Не удалось загрузить подборку"
            }
            isLoadingCollection = false
        }
    }

    fun openLocalPlaylist(playlist: UserPlaylist) {
        showSettings = false
        showCollectionSheet = true
        isLoadingCollection = false
        collectionError = null
        activeCollection = BrowsePlaylistData(
            title = playlist.title,
            subtitle = "Локальный плейлист • ${playlist.tracks.size} треков",
            thumbnailUrl = playlist.tracks.firstOrNull()?.thumbnailUrl,
            tracks = playlist.tracks
        )
    }

    fun verifyAndSaveSession(cookieHeader: String, sapisid: String) {
        scope.launch {
            isRefreshingAccount = true
            val pending = YouTubeAccountSession(
                isSignedIn = true,
                cookieHeader = cookieHeader,
                sapisid = sapisid
            )
            val result = YouTubeMusicClient.fetchAccountInfo(pending)
            result.onSuccess { verified ->
                commitState { it.copy(accountSession = verified) }
                homeRefreshNonce += 1
                snackbarHostState.showSnackbar("Вход выполнен: ${verified.accountName}")
            }.onFailure { err ->
                val msg = err.message.orEmpty()
                val cookiesRejected = msg.contains("не подходят", ignoreCase = true) ||
                    msg.contains("устарели", ignoreCase = true)
                if (cookiesRejected) {
                    snackbarHostState.showSnackbar("Ошибка входа: $msg")
                } else {
                    commitState {
                        it.copy(
                            accountSession = pending.copy(
                                accountName = "Аккаунт YouTube (локально)",
                                statusNote = msg.ifBlank { "Не удалось проверить профиль онлайн" }
                            )
                        )
                    }
                    snackbarHostState.showSnackbar("Cookie сохранены; проверка профиля: $msg")
                }
            }
            isRefreshingAccount = false
        }
    }

    fun refreshAccount() {
        val current = persistedState.accountSession
        if (!current.isSignedIn) return
        scope.launch {
            isRefreshingAccount = true
            YouTubeMusicClient.fetchAccountInfo(current)
                .onSuccess { verified ->
                    commitState { it.copy(accountSession = verified) }
                    homeRefreshNonce += 1
                    snackbarHostState.showSnackbar(verified.statusNote)
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar("Ошибка обновления: ${err.message}")
                }
            isRefreshingAccount = false
        }
    }

    fun signOut() {
        clearPlatformYouTubeCookies()
        commitState { it.copy(accountSession = YouTubeAccountSession()) }
        userPlaylists = emptyList()
        homeRefreshNonce += 1
        scope.launch { snackbarHostState.showSnackbar("Вы вышли из аккаунта YouTube") }
    }

    val showMiniPlayer = !showPlayerSheet

    MaterialTheme(colorScheme = activeColorScheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Md3ExpressiveBackdrop(
                    enabled = persistedState.settings.appearance.backgroundShapesEnabled,
                    opacity = persistedState.settings.appearance.backgroundShapesOpacity,
                    animationsEnabled = persistedState.settings.appearance.animationsEnabled && isAppInForeground
                )

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWideScreen = maxWidth >= 760.dp

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (isWideScreen) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .statusBarsPadding()
                            ) {
                                Spacer(Modifier.height(16.dp))
                                AppTab.entries.forEach { tab ->
                                    NavigationRailItem(
                                        selected = selectedTab == tab && !showSettings && !showCollectionSheet,
                                        onClick = {
                                            showSettings = false
                                            showCollectionSheet = false
                                            selectedTab = tab
                                        },
                                        icon = { TabIcon(tab) },
                                        label = { Text(tab.title) }
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                NavigationRailItem(
                                    selected = showSettings,
                                    onClick = {
                                        settingsFocusSection = SettingsFocusSection.ALL
                                        showSettings = true
                                    },
                                    icon = { Icon(Icons.Rounded.Settings, contentDescription = "Настройки") },
                                    label = { Text("Настройки") }
                                )
                                Spacer(Modifier.height(12.dp))
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .statusBarsPadding()
                        ) {
                            // Main workspace area (Home/Search/Library + overlays like Collection & Settings)
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                when (selectedTab) {
                                    AppTab.HOME -> HomeScreen(
                                        isWideScreen = isWideScreen,
                                        session = persistedState.accountSession,
                                        homeSettings = persistedState.settings.home,
                                        homeFeed = homeFeed,
                                        userPlaylists = userPlaylists,
                                        localPlaylists = persistedState.localPlaylists,
                                        selectedChipParams = selectedChipParams,
                                        isLoadingFeed = isLoadingHomeFeed,
                                        feedError = homeFeedError,
                                        isRefreshingAccount = isRefreshingAccount,
                                        currentTrack = playerController.currentTrack,
                                        isPlaying = playerController.isPlaying,
                                        favoriteIds = favoriteIds,
                                        downloadedIds = downloadedIds,
                                        downloadProgress = offlineDownloadManager.progressByTrackId,
                                        onSelectChip = { selectedChipParams = it },
                                        onRefreshFeed = { homeRefreshNonce += 1 },
                                        onOpenLibrary = {
                                            showSettings = false
                                            showCollectionSheet = false
                                            selectedTab = AppTab.LIBRARY
                                        },
                                        onOpenSettings = {
                                            settingsFocusSection = SettingsFocusSection.ALL
                                            showSettings = true
                                        },
                                        onSignInClick = { showYouTubeSignIn = true },
                                        onRefreshAccount = ::refreshAccount,
                                        onSignOutClick = ::signOut,
                                        onOpenCard = ::openHomeCard,
                                        onOpenLocalPlaylist = ::openLocalPlaylist,
                                        onCreatePlaylist = { showCreatePlaylistDialog = true },
                                        onPlayTrack = ::startPlayback,
                                        onToggleFavorite = ::toggleFavorite,
                                        onDownloadOrDelete = ::handleDownloadOrDelete,
                                        onAddToQueue = { track ->
                                            playerController.addToQueue(track)
                                            scope.launch { snackbarHostState.showSnackbar("Добавлено в очередь: ${track.title}") }
                                        }
                                    )

                                    AppTab.SEARCH -> SearchScreen(
                                        isWideScreen = isWideScreen,
                                        session = persistedState.accountSession,
                                        currentTrack = playerController.currentTrack,
                                        isPlaying = playerController.isPlaying,
                                        favoriteIds = favoriteIds,
                                        downloadedIds = downloadedIds,
                                        downloadProgress = offlineDownloadManager.progressByTrackId,
                                        showQueueButton = persistedState.settings.home.showQueueButtonOnTracks,
                                        onPlayTrack = ::startPlayback,
                                        onToggleFavorite = ::toggleFavorite,
                                        onDownloadOrDelete = ::handleDownloadOrDelete,
                                        onAddToQueue = { track ->
                                            playerController.addToQueue(track)
                                            scope.launch { snackbarHostState.showSnackbar("Добавлено в очередь: ${track.title}") }
                                        }
                                    )

                                    AppTab.LIBRARY -> LibraryScreen(
                                        isWideScreen = isWideScreen,
                                        userPlaylists = userPlaylists,
                                        localPlaylists = persistedState.localPlaylists,
                                        favoriteTracks = persistedState.favoriteTracks,
                                        downloadedTracks = persistedState.downloadedTracks,
                                        recentTracks = persistedState.recentTracks,
                                        queue = playerController.queue,
                                        currentTrack = playerController.currentTrack,
                                        isPlaying = playerController.isPlaying,
                                        favoriteIds = favoriteIds,
                                        downloadedIds = downloadedIds,
                                        downloadProgress = offlineDownloadManager.progressByTrackId,
                                        downloadingCollectionIds = downloadingCollectionIds,
                                        showQueueButton = persistedState.settings.home.showQueueButtonOnTracks,
                                        onCreatePlaylist = { showCreatePlaylistDialog = true },
                                        onOpenCard = ::openHomeCard,
                                        onOpenLocalPlaylist = ::openLocalPlaylist,
                                        onPlayTrack = ::startPlayback,
                                        onToggleFavorite = ::toggleFavorite,
                                        onDownloadOrDelete = ::handleDownloadOrDelete,
                                        onDownloadAllTracks = ::handleDownloadAll,
                                        onDownloadCardCollection = ::handleDownloadCollectionCard,
                                        onAddToQueue = { track ->
                                            playerController.addToQueue(track)
                                            scope.launch { snackbarHostState.showSnackbar("Добавлено в очередь: ${track.title}") }
                                        }
                                    )

                                    AppTab.STATS -> StatsScreen(
                                        isWideScreen = isWideScreen,
                                        listeningHistory = persistedState.listeningHistory,
                                        currentTrack = playerController.currentTrack,
                                        isPlaying = playerController.isPlaying,
                                        onPlayTrack = ::startPlayback,
                                        onClearStats = {
                                            commitState { st -> st.copy(listeningHistory = emptyList()) }
                                            scope.launch { snackbarHostState.showSnackbar("Статистика прослушиваний очищена") }
                                        }
                                    )
                                }

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showCollectionSheet && !showSettings,
                                    enter = slideInVertically { it / 2 } + fadeIn(),
                                    exit = slideOutVertically { it / 2 } + fadeOut()
                                ) {
                                    BrowseCollectionSheet(
                                        isLoading = isLoadingCollection,
                                        error = collectionError,
                                        collection = activeCollection,
                                        currentTrack = playerController.currentTrack,
                                        isPlaying = playerController.isPlaying,
                                        favoriteIds = favoriteIds,
                                        downloadedIds = downloadedIds,
                                        downloadProgress = offlineDownloadManager.progressByTrackId,
                                        showQueueButton = persistedState.settings.home.showQueueButtonOnTracks,
                                        onPlayTrack = ::startPlayback,
                                        onToggleFavorite = ::toggleFavorite,
                                        onDownloadOrDelete = ::handleDownloadOrDelete,
                                        onDownloadAll = ::handleDownloadAll,
                                        onAddToQueue = { track ->
                                            playerController.addToQueue(track)
                                            scope.launch { snackbarHostState.showSnackbar("Добавлено в очередь: ${track.title}") }
                                        },
                                        onClose = { showCollectionSheet = false }
                                    )
                                }

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showSettings,
                                    enter = slideInVertically { it / 2 } + fadeIn(),
                                    exit = slideOutVertically { it / 2 } + fadeOut()
                                ) {
                                    SettingsScreen(
                                        settings = persistedState.settings,
                                        session = persistedState.accountSession,
                                        isRefreshingAccount = isRefreshingAccount,
                                        focusSection = settingsFocusSection,
                                        wallpaperPaletteAvailable = wallpaperColorScheme != null,
                                        konataActive = konataActive,
                                        boykisserActive = boykisserActive,
                                        onDeveloperTap = {
                                            developerTapCount += 1
                                            if (developerTapCount >= 5) {
                                                developerTapCount = 0
                                                val nextKonata = !persistedState.konataActive
                                                commitState { it.copy(konataActive = nextKonata) }
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        if (nextKonata) "Пасхалка: Коната вышла погулять!" else "Коната пошла спать"
                                                    )
                                                }
                                            }
                                        },
                                        onMePhoneTap = {
                                            mePhoneTapCount += 1
                                            if (mePhoneTapCount >= 5) {
                                                mePhoneTapCount = 0
                                                val nextBoykisser = !persistedState.boykisserActive
                                                commitState { it.copy(boykisserActive = nextBoykisser) }
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        if (nextBoykisser) "Пасхалка: Boykisser вышел погулять!" else "Boykisser пошёл спать"
                                                    )
                                                }
                                            }
                                        },
                                        onUpdateSettings = { updated ->
                                            commitState { it.copy(settings = updated) }
                                        },
                                        onSignInClick = { showYouTubeSignIn = true },
                                        onRefreshAccount = ::refreshAccount,
                                        onSignOutClick = ::signOut,
                                        onClearImageCache = {
                                            NetworkImageCache.clear()
                                            scope.launch { snackbarHostState.showSnackbar("Кэш обложек очищен") }
                                        },
                                        onResetSettings = {
                                            persistedState = AppStateRepository.resetSettingsOnly(persistedState)
                                            scope.launch { snackbarHostState.showSnackbar("Настройки сброшены") }
                                        },
                                        onOpenOnboarding = { showOnboardingWizard = true },
                                        onClose = { showSettings = false }
                                    )
                                }
                            }

                            // MiniPlayer stays visible everywhere (Home, Search, Library, Collections, Settings)
                            if (showMiniPlayer) {
                                MiniPlayer(
                                    controller = playerController,
                                    isFavorite = playerController.currentTrack?.id in favoriteIds,
                                    animationsEnabled = persistedState.settings.appearance.animationsEnabled,
                                    onToggleFavorite = { playerController.currentTrack?.let(::toggleFavorite) },
                                    onExpand = { showPlayerSheet = true },
                                    modifier = if (isWideScreen || showSettings || showCollectionSheet) {
                                        Modifier.navigationBarsPadding()
                                    } else {
                                        Modifier
                                    }
                                )
                            }

                            if (!isWideScreen && !showSettings && !showCollectionSheet) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
                                    modifier = Modifier.navigationBarsPadding()
                                ) {
                                    AppTab.entries.forEach { tab ->
                                        NavigationBarItem(
                                            selected = selectedTab == tab,
                                            onClick = { selectedTab = tab },
                                            icon = { TabIcon(tab) },
                                            label = { Text(tab.title) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showPlayerSheet,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut()
                ) {
                    val activeTrack = playerController.currentTrack
                    FullScreenPlayerSheet(
                        controller = playerController,
                        settings = persistedState.settings,
                        isFavorite = activeTrack?.id in favoriteIds,
                        isDownloaded = activeTrack?.id in downloadedIds,
                        downloadProgress = activeTrack?.id?.let { offlineDownloadManager.progressByTrackId[it] },
                        onToggleFavorite = { activeTrack?.let(::toggleFavorite) },
                        onDownloadOrDelete = { activeTrack?.let(::handleDownloadOrDelete) },
                        onAddToPlaylist = {
                            if (activeTrack != null) {
                                trackToAddToPlaylist = activeTrack
                            }
                        },
                        onUpdateSettings = { updated ->
                            commitState { it.copy(settings = updated) }
                        },
                        onOpenFullSettings = {
                            settingsFocusSection = SettingsFocusSection.LYRICS
                            showPlayerSheet = false
                            showSettings = true
                        },
                        onClose = { showPlayerSheet = false }
                    )
                }

                KonataRunnerOverlay(
                    visible = konataActive && !showOnboardingWizard,
                    isPlaying = playerController.isPlaying,
                    isForeground = isAppInForeground,
                    currentTrackTitle = playerController.currentTrack?.title,
                    onDismiss = { commitState { it.copy(konataActive = false) } },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = if (showMiniPlayer) 72.dp else 8.dp)
                )

                BoykisserRunnerOverlay(
                    visible = boykisserActive && !showOnboardingWizard,
                    isPlaying = playerController.isPlaying,
                    isForeground = isAppInForeground,
                    currentTrackTitle = playerController.currentTrack?.title,
                    onDismiss = { commitState { it.copy(boykisserActive = false) } },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = if (showMiniPlayer) 72.dp else 8.dp)
                )

                AnimatedVisibility(
                    visible = showOnboardingWizard,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    PlatformBackHandler(enabled = showOnboardingWizard && persistedState.onboardingCompleted) {
                        showOnboardingWizard = false
                    }
                    OnboardingScreen(
                        settings = persistedState.settings,
                        session = persistedState.accountSession,
                        wallpaperPaletteAvailable = wallpaperColorScheme != null,
                        animationsActive = persistedState.settings.appearance.animationsEnabled && isAppInForeground,
                        onUpdateSettings = { updated ->
                            commitState { it.copy(settings = updated) }
                        },
                        onSignInClick = { showYouTubeSignIn = true },
                        onComplete = {
                            commitState { it.copy(onboardingCompleted = true) }
                            showOnboardingWizard = false
                        }
                    )
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 86.dp, start = 16.dp, end = 16.dp)
                )
            }
        }
    }

    if (showYouTubeSignIn) {
        YouTubeSignInDialog(
            onCookiesCaptured = { cookieHeader, sapisid ->
                showYouTubeSignIn = false
                verifyAndSaveSession(cookieHeader, sapisid)
            },
            onDismiss = { showYouTubeSignIn = false }
        )
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onCreate = { title ->
                val created = UserPlaylist(
                    id = "local-${currentEpochMillis()}",
                    title = title.trim()
                )
                commitState { st ->
                    st.copy(localPlaylists = listOf(created) + st.localPlaylists)
                }
                showCreatePlaylistDialog = false
                scope.launch { snackbarHostState.showSnackbar("Плейлист создан: ${created.title}") }
            },
            onDismiss = { showCreatePlaylistDialog = false }
        )
    }

    trackToAddToPlaylist?.let { targetTrack ->
        AddToPlaylistDialog(
            track = targetTrack,
            playlists = persistedState.localPlaylists,
            onSelectPlaylist = { playlist ->
                commitState { st ->
                    val updated = st.localPlaylists.map { pl ->
                        if (pl.id == playlist.id && pl.tracks.none { it.id == targetTrack.id }) {
                            pl.copy(tracks = pl.tracks + targetTrack)
                        } else {
                            pl
                        }
                    }
                    st.copy(localPlaylists = updated)
                }
                trackToAddToPlaylist = null
                scope.launch { snackbarHostState.showSnackbar("Добавлено в «${playlist.title}»") }
            },
            onCreateNew = {
                trackToAddToPlaylist = null
                showCreatePlaylistDialog = true
            },
            onDismiss = { trackToAddToPlaylist = null }
        )
    }
}

@Composable
private fun CreatePlaylistDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый плейлист") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                label = { Text("Название плейлиста") },
                placeholder = { Text("Например: Вечерний микс") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title) },
                enabled = title.trim().isNotEmpty()
            ) { Text("Создать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun AddToPlaylistDialog(
    track: Track,
    playlists: List<UserPlaylist>,
    onSelectPlaylist: (UserPlaylist) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить в плейлист") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${track.title} — ${track.artist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (playlists.isEmpty()) {
                    Text(
                        text = "У вас пока нет локальных плейлистов.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    playlists.forEach { pl ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectPlaylist(pl) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(pl.title, fontWeight = FontWeight.Medium)
                                Text(
                                    "${pl.tracks.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCreateNew) { Text("+ Новый плейлист") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

@Composable
private fun TabIcon(tab: AppTab) {
    val icon = when (tab) {
        AppTab.HOME -> Icons.Rounded.Home
        AppTab.SEARCH -> Icons.Rounded.Search
        AppTab.LIBRARY -> Icons.Rounded.LibraryMusic
        AppTab.STATS -> Icons.Rounded.BarChart
    }
    Icon(icon, contentDescription = tab.title)
}

private fun formatTrackWord(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> "треков"
        mod10 == 1 -> "трек"
        mod10 in 2..4 -> "трека"
        else -> "треков"
    }
}

private fun resolveAppColorScheme(
    settings: AppSettings,
    isDarkTheme: Boolean,
    wallpaperScheme: ColorScheme?,
    currentTrack: Track?
): ColorScheme {
    val customSeed = Color(settings.appearance.customAccentArgb)
    return when (settings.appearance.colorSourceMode) {
        ColorSourceMode.WALLPAPER -> {
            wallpaperScheme ?: Md3PaletteGenerator.createColorScheme(customSeed, isDarkTheme)
        }
        ColorSourceMode.DYNAMIC_TRACK -> {
            val trackSeed = currentTrack?.paletteColors?.firstOrNull()?.let { Color(it) } ?: customSeed
            Md3PaletteGenerator.createColorScheme(trackSeed, isDarkTheme)
        }
        ColorSourceMode.CUSTOM -> {
            Md3PaletteGenerator.createColorScheme(customSeed, isDarkTheme)
        }
    }
}
