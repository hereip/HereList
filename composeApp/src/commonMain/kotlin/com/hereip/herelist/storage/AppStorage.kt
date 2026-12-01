package com.hereip.herelist.storage

import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.data.DownloadedTrack
import com.hereip.herelist.data.Track
import com.hereip.herelist.data.UserPlaylist
import com.hereip.herelist.settings.AppSettings
import com.hereip.herelist.stats.ListeningEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PersistedAppState(
    val settings: AppSettings = AppSettings(),
    val accountSession: YouTubeAccountSession = YouTubeAccountSession(),
    val onboardingCompleted: Boolean = false,
    val favoriteTracks: List<Track> = emptyList(),
    val recentTracks: List<Track> = emptyList(),
    val listeningHistory: List<ListeningEvent> = emptyList(),
    val downloadedTracks: List<DownloadedTrack> = emptyList(),
    val localPlaylists: List<UserPlaylist> = emptyList(),
    val konataActive: Boolean = false,
    val boykisserActive: Boolean = false
)

expect object PlatformStateStore {
    fun loadRawJson(): String?
    fun saveRawJson(json: String)
    fun clearAll()
}

object AppStateRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
    @OptIn(ExperimentalCoroutinesApi::class)
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    fun load(): PersistedAppState {
        val raw = PlatformStateStore.loadRawJson() ?: return PersistedAppState()
        return runCatching {
            json.decodeFromString<PersistedAppState>(raw)
        }.getOrDefault(PersistedAppState())
    }

    fun save(state: PersistedAppState) {
        val encoded = runCatching { json.encodeToString(state) }.getOrNull() ?: return
        saveScope.launch {
            runCatching {
                PlatformStateStore.saveRawJson(encoded)
            }
        }
    }

    fun resetSettingsOnly(current: PersistedAppState): PersistedAppState {
        val updated = current.copy(settings = AppSettings())
        save(updated)
        return updated
    }
}
