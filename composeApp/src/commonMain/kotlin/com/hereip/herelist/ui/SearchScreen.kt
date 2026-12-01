package com.hereip.herelist.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.data.Track
import com.hereip.herelist.network.YouTubeMusicClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    isWideScreen: Boolean,
    session: YouTubeAccountSession,
    currentTrack: Track?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    showQueueButton: Boolean,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onDownloadOrDelete: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var lastCompletedQuery by remember { mutableStateOf("") }

    suspend fun performSearch(targetQuery: String) {
        val trimmed = targetQuery.trim()
        if (trimmed.isEmpty()) {
            results = emptyList()
            searchError = null
            lastCompletedQuery = ""
            return
        }
        isSearching = true
        searchError = null
        YouTubeMusicClient.searchSongs(trimmed, session)
            .onSuccess {
                results = it
                lastCompletedQuery = trimmed
            }
            .onFailure {
                searchError = it.message ?: "Не удалось выполнить поиск в YouTube Music"
            }
        isSearching = false
    }

    LaunchedEffect(query, session.isSignedIn) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            if (trimmed.isEmpty()) {
                results = emptyList()
                searchError = null
                lastCompletedQuery = ""
            }
            return@LaunchedEffect
        }
        if (trimmed == lastCompletedQuery) return@LaunchedEffect
        delay(420)
        performSearch(trimmed)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (isWideScreen) 32.dp else 20.dp)
    ) {
        Spacer(Modifier.height(22.dp))
        Text(
            text = "Поиск",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Каталог YouTube Music через InnerTubeX",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(22.dp),
                placeholder = { Text("Трек или артист", maxLines = 1) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            results = emptyList()
                            searchError = null
                            lastCompletedQuery = ""
                        }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Очистить")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (query.isNotBlank()) scope.launch { performSearch(query) }
                })
            )
            Button(
                onClick = { scope.launch { performSearch(query) } },
                enabled = query.isNotBlank() && !isSearching,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.height(54.dp)
            ) {
                Text("Найти")
            }
        }

        Spacer(Modifier.height(18.dp))

        when {
            isSearching -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "  Ищем в YouTube Music…",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            searchError != null -> {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = searchError!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            results.isEmpty() -> {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (lastCompletedQuery.isNotEmpty()) "Ничего не найдено" else "Поиск по YouTube Music",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Введите название трека или исполнителя (от 2 символов) — реальный список треков с обложками загрузится автоматически.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    results.forEach { track ->
                        TrackListItem(
                            track = track,
                            isCurrent = currentTrack?.id == track.id,
                            isPlaying = isPlaying,
                            isFavorite = track.id in favoriteIds,
                            isDownloaded = track.id in downloadedIds,
                            downloadProgress = downloadProgress[track.id],
                            showQueueButton = showQueueButton,
                            onPlay = { onPlayTrack(track, results) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onDownloadOrDelete = { onDownloadOrDelete(track) },
                            onAddToQueue = { onAddToQueue(track) }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }
}
