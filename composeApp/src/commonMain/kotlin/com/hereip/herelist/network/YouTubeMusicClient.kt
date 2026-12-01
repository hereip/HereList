package com.hereip.herelist.network

import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.data.BrowsePlaylistData
import com.hereip.herelist.data.HomeCardItem
import com.hereip.herelist.data.HomeChip
import com.hereip.herelist.data.HomeFeedData
import com.hereip.herelist.data.HomeShelf
import com.hereip.herelist.data.HomeShelfKind
import com.hereip.herelist.data.Track
import com.hereip.herelist.settings.AudioQuality
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality as InnerTubeAudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.PlayerConfig
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeClient
import com.metrolist.innertubex.models.response.PlayerResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface StreamResolution {
    data class Ready(
        val url: String,
        val headers: Map<String, String>,
        val mimeType: String,
        val bitrate: Int
    ) : StreamResolution

    data class Unavailable(val reason: String) : StreamResolution
}

data class LyricsLookupResult(
    val text: String,
    val sourceLabel: String
)

object YouTubeMusicClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient = createPlatformYouTubeHttpClient(json)

    private val innerTube = InnerTube(httpClient = httpClient)

    private val configStore = RemotePlayerConfigStore(
        httpClient = innerTube.httpClient,
        repository = PlayerConfigRepository.disabled()
    )

    private val cipherService = YouTubeCipherService(
        httpClient = innerTube.httpClient,
        remotePlayerConfigStore = configStore
    )

    private val configParser = YtConfigParserImpl(
        httpClient = innerTube.httpClient,
        innerTube = innerTube,
        remotePlayerConfigStore = configStore,
        cipherService = cipherService
    )

    private val extractor = InnerTubeExtractor(
        configParser = configParser,
        cipherService = cipherService,
        innerTube = innerTube
    )

    private fun syncSessionCookies(session: YouTubeAccountSession) {
        val targetCookie = if (session.isSignedIn && session.cookieHeader.isNotBlank()) {
            session.cookieHeader
        } else {
            null
        }
        if (innerTube.cookie != targetCookie) {
            innerTube.cookie = targetCookie
        }
        innerTube.useLoginForBrowse = session.isSignedIn
    }

    suspend fun fetchAccountInfo(session: YouTubeAccountSession): Result<YouTubeAccountSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (session.cookieHeader.isBlank() || session.sapisid.isBlank()) {
                    error("Отсутствуют данные авторизации")
                }
                syncSessionCookies(session)
                val responseText = innerTube.accountMenu(YouTubeClient.WEB_REMIX).bodyAsText()
                val root = json.parseToJsonElement(responseText).jsonObject
                val header = findObjectByKey(root, "activeAccountHeaderRenderer")
                    ?: error("Эти cookie не подходят или устарели — выполните вход на music.youtube.com заново")

                val accountName = extractRunsText(header["accountName"])
                    ?.takeIf { it.isNotBlank() }
                    ?: "Пользователь YouTube"
                val handle = extractRunsText(header["channelHandle"])
                    ?: extractRunsText(header["email"])
                    ?: ""
                val avatarUrl = header["accountPhoto"]
                    ?.jsonObject
                    ?.get("thumbnails")
                    ?.jsonArray
                    ?.lastOrNull()
                    ?.jsonObject
                    ?.get("url")
                    ?.jsonPrimitive
                    ?.contentOrNull

                val allText = collectAllStrings(root).joinToString(" ")
                val isPremium = allText.contains("Music Premium", ignoreCase = true) ||
                    allText.contains("YouTube Premium", ignoreCase = true) ||
                    allText.contains("Premium membership", ignoreCase = true) ||
                    allText.contains("Преимущества Premium", ignoreCase = true)

                session.copy(
                    isSignedIn = true,
                    accountName = accountName,
                    accountHandle = handle,
                    avatarUrl = avatarUrl,
                    isPremium = isPremium,
                    statusNote = if (isPremium) {
                        "Аккаунт подтверждён (Premium на сервере Google)"
                    } else {
                        "Аккаунт подтверждён (Free-аккаунт на сервере Google)"
                    }
                )
            }
        }

    suspend fun fetchUserPlaylists(session: YouTubeAccountSession): Result<List<HomeCardItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!session.isSignedIn) return@runCatching emptyList()
                syncSessionCookies(session)
                val responseText = innerTube.browse(
                    client = YouTubeClient.WEB_REMIX,
                    browseId = "FEmusic_liked_playlists",
                    setLogin = true
                ).bodyAsText()
                val root = json.parseToJsonElement(responseText).jsonObject
                val twoRowItems = mutableListOf<JsonObject>()
                collectObjectsByKey(root, "musicTwoRowItemRenderer", twoRowItems)
                twoRowItems.mapNotNull(::parseTwoRowCard)
                    .filter { it.browseId != null && !it.browseId.startsWith("FEmusic_") }
                    .distinctBy { it.id }
            }
        }

    suspend fun setTrackLiked(
        videoId: String,
        liked: Boolean,
        session: YouTubeAccountSession
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!session.isSignedIn) return@runCatching
            syncSessionCookies(session)
            if (liked) {
                innerTube.likeVideo(YouTubeClient.WEB_REMIX, videoId)
            } else {
                innerTube.unlikeVideo(YouTubeClient.WEB_REMIX, videoId)
            }
            Unit
        }
    }

    suspend fun fetchHomeFeed(
        session: YouTubeAccountSession,
        params: String? = null
    ): Result<HomeFeedData> = withContext(Dispatchers.IO) {
        runCatching {
            syncSessionCookies(session)
            val responseText = innerTube.browse(
                client = YouTubeClient.WEB_REMIX,
                browseId = "FEmusic_home",
                params = params,
                setLogin = session.isSignedIn
            ).bodyAsText()

            val root = json.parseToJsonElement(responseText).jsonObject

            val chipObjects = mutableListOf<JsonObject>()
            collectObjectsByKey(root, "chipCloudChipRenderer", chipObjects)
            val chips = chipObjects.mapNotNull { chip ->
                val title = extractRunsText(chip["text"])?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val chipParams = chip["navigationEndpoint"]?.jsonObject
                    ?.get("browseEndpoint")?.jsonObject
                    ?.get("params")?.jsonPrimitive?.contentOrNull
                    ?: return@mapNotNull null
                HomeChip(title = title, params = chipParams)
            }.distinctBy { it.params }

            val shelves = mutableListOf<HomeShelf>()
            val carouselShelves = mutableListOf<JsonObject>()
            collectObjectsByKey(root, "musicCarouselShelfRenderer", carouselShelves)
            val regularShelves = mutableListOf<JsonObject>()
            collectObjectsByKey(root, "musicShelfRenderer", regularShelves)

            var quickPicksAssigned = false
            var recommendedAssigned = false

            (carouselShelves + regularShelves).forEachIndexed { idx, shelf ->
                val headerTitle = shelf["header"]?.jsonObject
                    ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject
                    ?.get("title")?.let(::extractRunsText)
                    ?: extractRunsText(shelf["title"])
                    ?: "Подборка YouTube Music"

                val contents = shelf["contents"]?.jsonArray.orEmpty()
                val tracks = mutableListOf<Track>()
                val cards = mutableListOf<HomeCardItem>()

                contents.forEach { entry ->
                    val entryObj = entry as? JsonObject ?: return@forEach
                    entryObj["musicResponsiveListItemRenderer"]?.jsonObject?.let { item ->
                        parseResponsiveTrack(item)?.let(tracks::add)
                    }
                    entryObj["musicTwoRowItemRenderer"]?.jsonObject?.let { item ->
                        parseTwoRowCard(item)?.let(cards::add)
                    }
                }

                if (tracks.isNotEmpty()) {
                    val kind = if (!quickPicksAssigned || headerTitle.contains("быстр", true) || headerTitle.contains("quick", true)) {
                        quickPicksAssigned = true
                        HomeShelfKind.QUICK_PICKS
                    } else {
                        HomeShelfKind.OTHER
                    }
                    shelves += HomeShelf(
                        id = "shelf-tracks-$idx",
                        title = headerTitle,
                        kind = kind,
                        tracks = tracks.distinctBy { it.id }
                    )
                } else if (cards.isNotEmpty()) {
                    val kind = if (!recommendedAssigned) {
                        recommendedAssigned = true
                        HomeShelfKind.RECOMMENDED
                    } else {
                        HomeShelfKind.OTHER
                    }
                    shelves += HomeShelf(
                        id = "shelf-cards-$idx",
                        title = headerTitle,
                        kind = kind,
                        cards = cards.distinctBy { it.id }
                    )
                }
            }

            HomeFeedData(chips = chips, shelves = shelves)
        }
    }

    suspend fun fetchBrowseCollection(
        browseId: String,
        params: String?,
        fallbackTitle: String,
        fallbackSubtitle: String,
        fallbackThumb: String?,
        session: YouTubeAccountSession
    ): Result<BrowsePlaylistData> = withContext(Dispatchers.IO) {
        runCatching {
            syncSessionCookies(session)
            val responseText = innerTube.browse(
                client = YouTubeClient.WEB_REMIX,
                browseId = browseId,
                params = params,
                setLogin = session.isSignedIn
            ).bodyAsText()
            val root = json.parseToJsonElement(responseText).jsonObject

            val headerRenderer = findObjectByKey(root, "musicResponsiveHeaderRenderer")
                ?: findObjectByKey(root, "musicDetailHeaderRenderer")

            val title = extractRunsText(headerRenderer?.get("title"))?.takeIf { it.isNotBlank() } ?: fallbackTitle
            val subtitle = extractRunsText(headerRenderer?.get("subtitle"))?.takeIf { it.isNotBlank() } ?: fallbackSubtitle
            val secondSubtitle = extractRunsText(headerRenderer?.get("secondSubtitle")).orEmpty()
            val description = (
                extractRunsText(
                    headerRenderer?.get("description")?.jsonObject
                        ?.get("musicDescriptionShelfRenderer")?.jsonObject
                        ?.get("description")
                ) ?: extractRunsText(headerRenderer?.get("description"))
                ).orEmpty()
            val thumb = headerRenderer?.get("thumbnail")?.jsonObject
                ?.let { findLastThumbnailUrl(it) }
                ?: fallbackThumb

            val firstShelfRenderers = mutableListOf<JsonObject>()
            val playlistShelf = findObjectByKey(root, "musicPlaylistShelfRenderer")
            if (playlistShelf != null) {
                collectObjectsByKey(playlistShelf, "musicResponsiveListItemRenderer", firstShelfRenderers)
            } else {
                collectObjectsByKey(root, "musicResponsiveListItemRenderer", firstShelfRenderers)
            }

            val allTracks = linkedMapOf<String, Track>()
            firstShelfRenderers.forEach { item ->
                parseResponsiveTrack(item, defaultAlbum = title, defaultThumb = thumb)?.let { track ->
                    allTracks.putIfAbsent(track.id, track)
                }
            }

            var nextContinuation = extractBrowseContinuationToken(playlistShelf ?: root)
            val seenTokens = hashSetOf<String>()
            var pageCount = 1
            while (nextContinuation != null && seenTokens.add(nextContinuation) && pageCount < 25) {
                pageCount += 1
                val contText = innerTube.browse(
                    client = YouTubeClient.WEB_REMIX,
                    browseId = null,
                    params = null,
                    continuation = nextContinuation,
                    setLogin = session.isSignedIn
                ).bodyAsText()
                val contRoot = json.parseToJsonElement(contText).jsonObject
                val contContainer = findObjectByKey(contRoot, "musicPlaylistShelfContinuation")
                    ?: findObjectByKey(contRoot, "continuationContents")
                    ?: contRoot
                val pageItems = mutableListOf<JsonObject>()
                collectObjectsByKey(contContainer, "musicResponsiveListItemRenderer", pageItems)
                val beforeSize = allTracks.size
                pageItems.forEach { item ->
                    parseResponsiveTrack(item, defaultAlbum = title, defaultThumb = thumb)?.let { track ->
                        allTracks.putIfAbsent(track.id, track)
                    }
                }
                if (allTracks.size == beforeSize) break
                nextContinuation = extractBrowseContinuationToken(contContainer)
                    ?: extractBrowseContinuationToken(contRoot)
            }

            BrowsePlaylistData(
                title = title,
                subtitle = subtitle,
                description = description,
                secondSubtitle = secondSubtitle,
                thumbnailUrl = thumb,
                tracks = allTracks.values.toList()
            )
        }
    }

    suspend fun searchSongs(query: String, session: YouTubeAccountSession): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = query.trim()
                if (trimmed.isEmpty()) return@runCatching emptyList()

                syncSessionCookies(session)
                val responseText = innerTube.search(
                    client = YouTubeClient.WEB_REMIX,
                    query = trimmed,
                    params = "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D"
                ).bodyAsText()

                val root = json.parseToJsonElement(responseText).jsonObject
                val renderers = mutableListOf<JsonObject>()
                collectObjectsByKey(root, "musicResponsiveListItemRenderer", renderers)

                renderers.mapNotNull { parseResponsiveTrack(it) }
                    .distinctBy { it.id }
                    .take(30)
            }
        }

    suspend fun fetchLyricsForTrack(track: Track, session: YouTubeAccountSession): LyricsLookupResult? =
        withContext(Dispatchers.IO) {
            if (!track.lrcLyrics.isNullOrBlank()) {
                return@withContext LyricsLookupResult(track.lrcLyrics, "Встроенный LRC")
            }

            val lrclib = runCatching { fetchFromLrcLib(track) }.getOrNull()
            if (lrclib != null) return@withContext lrclib

            val ytmLyrics = runCatching { fetchFromYouTubeMusic(track.id, session) }.getOrNull()
            if (!ytmLyrics.isNullOrBlank()) {
                return@withContext LyricsLookupResult(ytmLyrics, "YouTube Music")
            }
            null
        }

    private suspend fun fetchFromLrcLib(track: Track): LyricsLookupResult? {
        val getResp = httpClient.get("https://lrclib.net/api/get") {
            parameter("track_name", track.title)
            parameter("artist_name", track.artist)
            if (track.durationMs > 0) {
                parameter("duration", (track.durationMs / 1000L).toInt())
            }
        }
        if (getResp.status.value in 200..299) {
            val obj = json.parseToJsonElement(getResp.bodyAsText()).jsonObject
            val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
            if (!synced.isNullOrBlank()) return LyricsLookupResult(synced, "LRCLIB (Синхр. LRC)")
            val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull
            if (!plain.isNullOrBlank()) return LyricsLookupResult(plain, "LRCLIB")
        }

        val searchResp = httpClient.get("https://lrclib.net/api/search") {
            parameter("q", "${track.artist} ${track.title}")
        }
        if (searchResp.status.value in 200..299) {
            val arr = json.parseToJsonElement(searchResp.bodyAsText()).jsonArray
            val first = arr.firstOrNull()?.jsonObject ?: return null
            val synced = first["syncedLyrics"]?.jsonPrimitive?.contentOrNull
            if (!synced.isNullOrBlank()) return LyricsLookupResult(synced, "LRCLIB (Синхр. LRC)")
            val plain = first["plainLyrics"]?.jsonPrimitive?.contentOrNull
            if (!plain.isNullOrBlank()) return LyricsLookupResult(plain, "LRCLIB")
        }
        return null
    }

    private suspend fun fetchFromYouTubeMusic(videoId: String, session: YouTubeAccountSession): String? {
        syncSessionCookies(session)
        val nextText = innerTube.next(
            client = YouTubeClient.WEB_REMIX,
            videoId = videoId
        ).bodyAsText()
        val nextObj = json.parseToJsonElement(nextText).jsonObject
        val tabs = mutableListOf<JsonObject>()
        collectObjectsByKey(nextObj, "tabRenderer", tabs)
        val lyricsBrowseId = tabs.firstNotNullOfOrNull { tab ->
            val title = tab["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val browseId = tab["endpoint"]?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull
            if (browseId != null && (title.contains("Lyrics", true) || title.contains("Текст", true) || browseId.startsWith("MPLY"))) {
                browseId
            } else {
                null
            }
        } ?: return null

        val browseText = innerTube.browse(
            client = YouTubeClient.WEB_REMIX,
            browseId = lyricsBrowseId
        ).bodyAsText()
        val browseObj = json.parseToJsonElement(browseText).jsonObject
        val shelf = findObjectByKey(browseObj, "musicDescriptionShelfRenderer") ?: return null
        return extractRunsText(shelf["description"])
    }

    suspend fun resolvePlayableAudioUrl(
        videoId: String,
        session: YouTubeAccountSession,
        quality: AudioQuality
    ): StreamResolution = withContext(Dispatchers.IO) {
        try {
            syncSessionCookies(session)
            if (!session.isSignedIn && innerTube.visitorData.isNullOrBlank()) {
                val bootstrapConfig = runCatching {
                    configParser.fetchConfig(videoId, false)
                }.getOrNull()
                val fetchedVisitor = bootstrapConfig?.visitorData
                if (!fetchedVisitor.isNullOrBlank()) {
                    innerTube.visitorData = fetchedVisitor
                }
            }

            val mappedQuality = when (quality) {
                AudioQuality.AUTO -> InnerTubeAudioQuality.AUTO
                AudioQuality.HIGH -> InnerTubeAudioQuality.HIGH
                AudioQuality.DATA_SAVER -> InnerTubeAudioQuality.LOW
            }

            // Force direct HTTP(S) progressive/range streams: ffplay, ExoPlayer, and offline
            // downloads cannot consume innertubex virtual schemes such as sabr:// directly.
            val directHints = ContentHints(wantVideo = false).withStreamCapabilities(
                allowHls = false,
                allowSabr = false,
                allowBoundedRange = true,
                allowProgressive = true
            )

            var extractorFailureReason: String? = null
            val extracted = try {
                extractor.extract(
                    videoId = videoId,
                    hints = directHints,
                    audioQuality = mappedQuality
                )
            } catch (e: StreamResolveException) {
                println("YouTubeMusicClient: StreamResolveException(${e.reason}) for $videoId: ${e.message} | diag=${e.diagnostics}")
                extractorFailureReason = e.message
                null
            } catch (t: Throwable) {
                println("YouTubeMusicClient: primary extractor error for $videoId: ${t::class.simpleName}: ${t.message}")
                extractorFailureReason = t.message
                null
            }

            if (extracted != null && isHttpStreamUrl(extracted.audioUrl)) {
                val probeCode = probeStreamPlayable(extracted.audioUrl, extracted.headers)
                if (probeCode == null || probeCode in 200..299) {
                    return@withContext StreamResolution.Ready(
                        url = extracted.audioUrl,
                        headers = extracted.headers,
                        mimeType = extracted.mimeType ?: "audio/mp4",
                        bitrate = extracted.bitrate ?: 128_000
                    )
                }
                println("YouTubeMusicClient: primary extracted URL failed HTTP probe ($probeCode) for $videoId, trying fallback clients")
            } else if (extracted != null && extracted.audioUrl.isNotBlank()) {
                println("YouTubeMusicClient: skipping non-HTTP extracted URL (${extracted.audioUrl.substringBefore(':')}) for $videoId")
            }

            resolveViaFallbackClients(
                videoId = videoId,
                session = session,
                quality = quality,
                primaryFailure = extractorFailureReason
            )
        } catch (t: Throwable) {
            println("YouTubeMusicClient: error resolving $videoId: ${t::class.simpleName}: ${t.message}")
            StreamResolution.Unavailable(t.message ?: "Ошибка извлечения аудиопотока")
        }
    }

    private suspend fun resolveViaFallbackClients(
        videoId: String,
        session: YouTubeAccountSession,
        quality: AudioQuality,
        primaryFailure: String?
    ): StreamResolution {
        val playerConfig: PlayerConfig? = runCatching {
            configParser.fetchConfig(videoId, session.isSignedIn)
        }.getOrNull() ?: runCatching {
            configParser.fetchEmbeddedConfig(videoId, session.isSignedIn)
        }.getOrNull()

        if (!session.isSignedIn && innerTube.visitorData.isNullOrBlank()) {
            playerConfig?.visitorData?.takeIf { it.isNotBlank() }?.let { innerTube.visitorData = it }
        }

        val clients = if (session.isSignedIn) {
            listOf(
                YouTubeClient.WEB_REMIX,
                YouTubeClient.TVHTML5,
                YouTubeClient.TVHTML5_DOWNGRADED,
                YouTubeClient.VISIONOS,
                YouTubeClient.ANDROID_VR_NO_AUTH,
                YouTubeClient.ANDROID_VR_1_61_48,
                YouTubeClient.ANDROID_VR_1_43_32,
                YouTubeClient.WEB,
                YouTubeClient.MWEB,
                YouTubeClient.ANDROID,
                YouTubeClient.IOS
            )
        } else {
            listOf(
                YouTubeClient.VISIONOS,
                YouTubeClient.ANDROID_VR_NO_AUTH,
                YouTubeClient.ANDROID_VR_1_61_48,
                YouTubeClient.ANDROID_VR_1_43_32,
                YouTubeClient.TVHTML5_DOWNGRADED,
                YouTubeClient.IOS,
                YouTubeClient.ANDROID,
                YouTubeClient.WEB_REMIX,
                YouTubeClient.TVHTML5,
                YouTubeClient.WEB_EMBEDDED_PLAYER
            )
        }

        var lastStatus: String? = null
        var lastServerReason: String? = null
        var sawLoginRequired = false

        try {
            for (client in clients) {
                val useAuthForClient = session.isSignedIn && client.loginSupported
                innerTube.cookie = if (useAuthForClient) session.cookieHeader else null
                val responseText = runCatching {
                    innerTube.player(
                        client = client,
                        videoId = videoId,
                        signatureTimestamp = if (client.useSignatureTimestamp) playerConfig?.signatureTimestamp else null
                    ).bodyAsText()
                }.getOrNull() ?: continue

                val parsed = runCatching {
                    json.decodeFromString<PlayerResponse>(responseText)
                }.getOrNull() ?: continue

                val status = parsed.playabilityStatus?.status
                val reason = parsed.playabilityStatus?.reason
                if (!status.isNullOrBlank() && status != "OK") {
                    lastStatus = status
                    if (!reason.isNullOrBlank()) lastServerReason = reason
                    if (status == "LOGIN_REQUIRED") sawLoginRequired = true
                    if (parsed.streamingData == null) continue
                }

                val rawFormats = (parsed.streamingData?.adaptiveFormats.orEmpty() +
                    parsed.streamingData?.formats.orEmpty())
                    .filter { it.isAudio || it.mimeType.startsWith("audio/", ignoreCase = true) }
                if (rawFormats.isEmpty()) continue

                val processedFormats = if (!playerConfig?.playerUrl.isNullOrBlank()) {
                    runCatching {
                        cipherService.processFormats(playerConfig!!.playerUrl!!, rawFormats)
                    }.getOrDefault(rawFormats)
                } else {
                    rawFormats
                }

                val rankedFormats = selectRankedAudioFormats(processedFormats, quality)
                if (rankedFormats.isEmpty()) continue

                val clientHeaders = buildHeadersForClient(client)
                for (fmt in rankedFormats.take(5)) {
                    val streamUrl = fmt.url ?: continue
                    val probeCode = probeStreamPlayable(streamUrl, clientHeaders)
                    if (probeCode == null || probeCode in 200..299) {
                        println("YouTubeMusicClient: fallback client ${client.clientName}(${client.friendlyName}) succeeded for $videoId")
                        return StreamResolution.Ready(
                            url = streamUrl,
                            headers = clientHeaders,
                            mimeType = fmt.mimeType.ifBlank { "audio/mp4" },
                            bitrate = fmt.bitrate.takeIf { it > 0 } ?: 128_000
                        )
                    }
                    println("YouTubeMusicClient: fallback client ${client.clientName} format ${fmt.itag} rejected HTTP $probeCode for $videoId")
                }
            }
        } finally {
            syncSessionCookies(session)
        }

        val finalMessage = when {
            sawLoginRequired && !session.isSignedIn ->
                "YouTube запросил подтверждение аккаунта (проверка VPN/бота): войдите через Настройки или смените узел VPN"
            sawLoginRequired && session.isSignedIn ->
                "YouTube отклонил сессию для этого трека (проверьте или обновите cookie в Настройках): ${lastServerReason ?: "LOGIN_REQUIRED"}"
            !lastServerReason.isNullOrBlank() -> lastServerReason!!
            !primaryFailure.isNullOrBlank() -> primaryFailure
            else -> "Не удалось получить рабочий аудиопоток (${lastStatus ?: "UNAVAILABLE"})"
        }
        return StreamResolution.Unavailable(finalMessage)
    }

    internal fun isHttpStreamUrl(url: String?): Boolean {
        val trimmed = url?.trim() ?: return false
        return trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
    }

    private fun selectRankedAudioFormats(
        formats: List<PlayerResponse.StreamingData.Format>,
        quality: AudioQuality
    ): List<PlayerResponse.StreamingData.Format> {
        val directOnly = formats.filter { isHttpStreamUrl(it.url) }
        if (directOnly.isEmpty()) return emptyList()
        return when (quality) {
            AudioQuality.DATA_SAVER -> directOnly.sortedWith(
                compareBy<PlayerResponse.StreamingData.Format> { it.bitrate < 32_000 }
                    .thenBy { it.bitrate }
            )
            AudioQuality.HIGH -> directOnly.sortedWith(
                compareByDescending<PlayerResponse.StreamingData.Format> { it.bitrate }
                    .thenByDescending { it.mimeType.contains("opus", ignoreCase = true) || it.mimeType.contains("webm", ignoreCase = true) }
            )
            AudioQuality.AUTO -> directOnly.sortedWith(
                compareByDescending<PlayerResponse.StreamingData.Format> {
                    it.mimeType.contains("webm", ignoreCase = true) || it.mimeType.contains("opus", ignoreCase = true)
                }.thenByDescending { it.bitrate }
            )
        }
    }

    private fun buildHeadersForClient(client: YouTubeClient): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        if (client.userAgent.isNotBlank()) {
            headers["User-Agent"] = client.userAgent
        }
        when (client.clientName) {
            "WEB_REMIX" -> {
                headers["Origin"] = YouTubeClient.ORIGIN_YOUTUBE_MUSIC
                headers["Referer"] = YouTubeClient.REFERER_YOUTUBE_MUSIC
            }
            "WEB", "MWEB", "TVHTML5", "TVHTML5_SIMPLY", "WEB_EMBEDDED_PLAYER" -> {
                headers["Origin"] = "https://www.youtube.com"
                headers["Referer"] = "https://www.youtube.com/"
            }
        }
        return headers
    }

    private suspend fun probeStreamPlayable(
        url: String,
        headers: Map<String, String>
    ): Int? {
        if (!isHttpStreamUrl(url)) return -1
        return withTimeoutOrNull(5_000L) {
            runCatching {
                innerTube.httpClient.prepareGet(url) {
                    headers.forEach { (k, v) -> header(k, v) }
                    header("Range", "bytes=0-1")
                }.execute { resp -> resp.status.value }
            }.getOrNull()
        }
    }

    private fun parseTwoRowCard(item: JsonObject): HomeCardItem? {
        val title = extractRunsText(item["title"])?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val subtitle = extractRunsText(item["subtitle"])?.trim().orEmpty()
        val nav = item["navigationEndpoint"]?.jsonObject
        val watchVideoId = nav?.get("watchEndpoint")?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
        val browseEndpoint = nav?.get("browseEndpoint")?.jsonObject
        val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
        val browseParams = browseEndpoint?.get("params")?.jsonPrimitive?.contentOrNull

        if (watchVideoId == null && browseId == null) return null

        val thumbUrl = item["thumbnailRenderer"]?.jsonObject?.let(::findLastThumbnailUrl)
        val stableId = watchVideoId ?: browseId ?: title
        return HomeCardItem(
            id = stableId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbUrl,
            watchVideoId = watchVideoId,
            browseId = browseId,
            browseParams = browseParams,
            paletteColors = paletteFromHash(stableId.hashCode())
        )
    }

    private fun parseResponsiveTrack(
        item: JsonObject,
        defaultAlbum: String = "YouTube Music",
        defaultThumb: String? = null
    ): Track? {
        val videoId = item["playlistItemData"]?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: findNavigationVideoId(item)
            ?: return null

        val flexColumns = item["flexColumns"]?.jsonArray.orEmpty()
        val title = flexColumns.getOrNull(0)
            ?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")
            ?.let(::extractRunsText)
            ?.takeIf { it.isNotBlank() }
            ?: return null

        val subtitleRuns = flexColumns.getOrNull(1)
            ?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")?.jsonObject
            ?.get("runs")?.jsonArray
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            .orEmpty()

        val fixedDuration = item["fixedColumns"]?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("musicResponsiveListItemFixedColumnRenderer")?.jsonObject
            ?.get("text")?.let(::extractRunsText)
            ?.trim()

        val cleanParts = subtitleRuns
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "•" && it != "·" && it != "," && it != "&" }

        val durationText = fixedDuration?.takeIf { it.matches(Regex("""\d{1,2}:\d{2}(:\d{2})?""")) }
            ?: cleanParts.lastOrNull { it.matches(Regex("""\d{1,2}:\d{2}(:\d{2})?""")) }
            ?: "3:00"
        val nonDuration = cleanParts.filter { it != durationText }
        val artist = nonDuration.firstOrNull() ?: "YouTube Music"
        val album = nonDuration.drop(1).firstOrNull() ?: defaultAlbum

        val thumbUrl = item["thumbnail"]?.jsonObject?.let(::findLastThumbnailUrl) ?: defaultThumb
        val durationMs = parseDurationLabelToMs(durationText)
        val palette = paletteFromHash(videoId.hashCode())

        return Track(
            id = videoId,
            title = title,
            artist = artist,
            album = album,
            duration = durationText,
            durationMs = durationMs,
            thumbnailUrl = thumbUrl,
            paletteColors = palette
        )
    }

    private fun findLastThumbnailUrl(container: JsonObject): String? {
        val thumbs = findObjectByKey(container, "thumbnail")?.get("thumbnails")?.jsonArray ?: return null
        val raw = thumbs.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull ?: return null
        return raw.replace(Regex("""w\d+-h\d+"""), "w544-h544")
    }

    private fun parseDurationLabelToMs(label: String): Long {
        val parts = label.split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 180_000L
        }
    }

    private fun paletteFromHash(hash: Int): List<Long> {
        val palettes = listOf(
            listOf(0xFF4757A2L, 0xFF191F3BL),
            listOf(0xFF287283L, 0xFF132D36L),
            listOf(0xFF8C4973L, 0xFF2C1833L),
            listOf(0xFF3E755AL, 0xFF182C24L),
            listOf(0xFF8B6239L, 0xFF2E2014L)
        )
        val idx = (hash and 0x7FFFFFFF) % palettes.size
        return palettes[idx]
    }

    internal fun extractBrowseContinuationToken(container: JsonElement): String? {
        findObjectByKey(container, "nextContinuationData")
            ?.get("continuation")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        val contItems = mutableListOf<JsonObject>()
        collectObjectsByKey(container, "continuationItemRenderer", contItems)
        for (item in contItems) {
            val token = findObjectByKey(item, "continuationCommand")
                ?.get("token")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
            if (token != null) return token
        }

        val contCommands = mutableListOf<JsonObject>()
        collectObjectsByKey(container, "continuationCommand", contCommands)
        return contCommands.firstNotNullOfOrNull { cmd ->
            cmd["token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }
    }

    private fun findNavigationVideoId(element: JsonElement): String? {
        return findObjectByKey(element, "watchEndpoint")
            ?.get("videoId")?.jsonPrimitive?.contentOrNull
    }

    private fun extractRunsText(element: JsonElement?): String? {
        if (element == null) return null
        val obj = element as? JsonObject ?: return null
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return null
        return runs.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
    }

    private fun findObjectByKey(element: JsonElement, key: String): JsonObject? {
        when (element) {
            is JsonObject -> {
                element[key]?.let { if (it is JsonObject) return it }
                for (value in element.values) {
                    findObjectByKey(value, key)?.let { return it }
                }
            }
            is JsonArray -> {
                for (item in element) {
                    findObjectByKey(item, key)?.let { return it }
                }
            }
            else -> Unit
        }
        return null
    }

    private fun collectObjectsByKey(element: JsonElement, key: String, out: MutableList<JsonObject>) {
        when (element) {
            is JsonObject -> {
                element[key]?.let { if (it is JsonObject) out += it }
                for (value in element.values) {
                    collectObjectsByKey(value, key, out)
                }
            }
            is JsonArray -> {
                for (item in element) {
                    collectObjectsByKey(item, key, out)
                }
            }
            else -> Unit
        }
    }

    private fun collectAllStrings(element: JsonElement, out: MutableList<String> = mutableListOf()): List<String> {
        when (element) {
            is JsonPrimitive -> if (element.isString) out += element.content
            is JsonObject -> element.values.forEach { collectAllStrings(it, out) }
            is JsonArray -> element.forEach { collectAllStrings(it, out) }
        }
        return out
    }
}
