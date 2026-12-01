package com.hereip.herelist

import com.hereip.herelist.auth.BrowserHostKind
import com.hereip.herelist.auth.CookieParser
import com.hereip.herelist.auth.DesktopWebViewSignInSession
import com.hereip.herelist.auth.SapisidAuth
import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.data.Track
import com.hereip.herelist.lyrics.LrcParser
import com.hereip.herelist.network.LyricsLookupResult
import com.hereip.herelist.network.StreamResolution
import com.hereip.herelist.network.YouTubeMusicClient
import com.hereip.herelist.player.PlayerController
import com.hereip.herelist.player.createPlatformAudioPlayer
import com.hereip.herelist.settings.AudioQuality
import com.hereip.herelist.settings.PlayerSettings
import com.hereip.herelist.stats.ListeningEvent
import com.hereip.herelist.stats.ListeningStatsCalculator
import com.hereip.herelist.storage.DesktopAppDirs
import com.hereip.herelist.storage.PersistedAppState
import com.hereip.herelist.theme.DesktopMatugenThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HereListTests {

    @Test
    fun parsesSyncedLrcAndFindsActiveLine() {
        val sample = """
            [ti:Test]
            [00:00.00]Intro
            [00:04.50]First line
            [00:10.00]Second line
        """.trimIndent()
        val parsed = LrcParser.parse(sample)
        assertTrue(parsed.isSynced)
        assertEquals(3, parsed.lines.size)
        assertEquals(0, LrcParser.findActiveLineIndex(parsed, 1200L, 0))
        assertEquals(1, LrcParser.findActiveLineIndex(parsed, 5000L, 0))
        assertEquals(2, LrcParser.findActiveLineIndex(parsed, 12000L, 0))
    }

    @Test
    fun parsesCookiesFromCurlAndComputesSapisidHash() {
        val curl = """curl 'https://music.youtube.com/youtubei/v1/browse' -H 'cookie: SID=abc; SAPISID=12345/xyz; HSID=def'"""
        val parsed = CookieParser.parseInput(curl)
        assertNotNull(parsed)
        assertEquals("12345/xyz", parsed.sapisid)
        val auth = SapisidAuth.buildAuthorizationHeader(parsed.sapisid, 1700000000L)
        assertTrue(auth.startsWith("SAPISIDHASH 1700000000_"))
        assertEquals(63, auth.length)

        // Firefox Copy as cURL (Windows cmd caret escapes + capitalized Cookie)
        val firefoxWinCurl = """
            curl ^"https://music.youtube.com/youtubei/v1/browse^" ^
              -H ^"User-Agent: Mozilla/5.0^" ^
              -H ^"Cookie: VISITOR_INFO1_LIVE=abc; __Secure-3PAPISID=ff_3p_123/xyz^"
        """.trimIndent()
        val parsedFfWin = CookieParser.parseInput(firefoxWinCurl)
        assertNotNull(parsedFfWin)
        assertEquals("ff_3p_123/xyz", parsedFfWin.sapisid)

        // Firefox Copy as cURL (POSIX with $'...') and multiline Copy Request Headers
        val firefoxHeaders = """
            POST /youtubei/v1/browse HTTP/2
            Host: music.youtube.com
            User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0
            Cookie: SID=s1; SAPISID=ff_hdr_999/abc
            X-Goog-AuthUser: 0
        """.trimIndent()
        val parsedFfHdr = CookieParser.parseInput(firefoxHeaders)
        assertNotNull(parsedFfHdr)
        assertEquals("ff_hdr_999/abc", parsedFfHdr.sapisid)

        // Firefox Cookie-Editor JSON export
        val firefoxJson = """[{"domain":".youtube.com","name":"__Secure-3PAPISID","value":"ff_json_777/pq"},{"domain":".youtube.com","name":"SID","value":"sid_json"}]"""
        val parsedFfJson = CookieParser.parseInput(firefoxJson)
        assertNotNull(parsedFfJson)
        assertEquals("ff_json_777/pq", parsedFfJson.sapisid)

        // Very long (>6000 chars) Linux Firefox cURL must not trigger Pattern StackOverflowError
        val paddingCookies = (1..120).joinToString("; ") { idx -> "EXTRA_COOKIE_$idx=${"x".repeat(45)}" }
        val longLinuxCurl = """
            curl 'https://music.youtube.com/youtubei/v1/browse' \
              -H 'User-Agent: Mozilla/5.0 (X11; Linux x86_64; rv:132.0) Gecko/20100101 Firefox/132.0' \
              -H 'Cookie: $paddingCookies; SID=long_sid; __Secure-3PAPISID=ff_long_3p/ok'
        """.trimIndent()
        val parsedLong = CookieParser.parseInput(longLinuxCurl)
        assertNotNull(parsedLong)
        assertEquals("ff_long_3p/ok", parsedLong.sapisid)
        assertTrue(parsedLong.cookieHeader.contains("SID=long_sid"))
    }

    @Test
    fun extractsPlaylistContinuationTokensFromBothFormats() {
        val modernJson = Json.parseToJsonElement(
            """{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"TOKEN_MODERN_172"}}}}"""
        ).jsonObject
        assertEquals("TOKEN_MODERN_172", YouTubeMusicClient.extractBrowseContinuationToken(modernJson))

        val legacyJson = Json.parseToJsonElement(
            """{"continuations":[{"nextContinuationData":{"continuation":"TOKEN_LEGACY_172"}}]}"""
        ).jsonObject
        assertEquals("TOKEN_LEGACY_172", YouTubeMusicClient.extractBrowseContinuationToken(legacyJson))
    }

    @Test
    fun parsesMatugenHexJsonColorScheme() {
        val sampleMatugen = """
            {
              "colors": {
                "primary": { "dark": { "color": "#bac3ff" }, "light": { "color": "#515b92" } },
                "on_primary": { "dark": { "color": "#222c61" }, "light": { "color": "#ffffff" } },
                "background": { "dark": { "color": "#121318" }, "light": { "color": "#fbf8ff" } },
                "surface": { "dark": { "color": "#121318" }, "light": { "color": "#fbf8ff" } },
                "surface_container_low": { "dark": { "color": "#1b1b21" }, "light": { "color": "#f2f0f7" } }
              }
            }
        """.trimIndent()
        val dark = DesktopMatugenThemeManager.parseMatugenColorScheme(sampleMatugen, isDarkTheme = true)
        val light = DesktopMatugenThemeManager.parseMatugenColorScheme(sampleMatugen, isDarkTheme = false)
        assertNotNull(dark)
        assertNotNull(light)
        assertEquals(0xFFBAC3FF.toInt(), dark.primary.value.toInt().let { ((dark.primary.alpha * 255).toInt() shl 24) or ((dark.primary.red * 255).toInt() shl 16) or ((dark.primary.green * 255).toInt() shl 8) or (dark.primary.blue * 255).toInt() })
    }

    @Test
    fun liveDesktopSearchHomeCipherAndPlayback() {
        if (System.getenv("HERELIST_LIVE_TEST") != "1") return
        System.setProperty("java.net.preferIPv4Stack", "true")

        runBlocking {
            val session = YouTubeAccountSession()
            val home = YouTubeMusicClient.fetchHomeFeed(session).getOrThrow()
            println("LIVE HOME OK: chips=${home.chips.size}, shelves=${home.shelves.size}")
            assertTrue(home.shelves.isNotEmpty(), "Expected FEmusic_home shelves")

            val tracks = YouTubeMusicClient.searchSongs("Daft Punk Veridis Quo", session).getOrThrow()
            assertTrue(tracks.isNotEmpty(), "Expected innertubex search to return real tracks")
            var resolvedTrack = tracks.first()
            var ready: StreamResolution.Ready? = null
            var lastReason = ""
            for (candidate in tracks.take(5)) {
                val res = YouTubeMusicClient.resolvePlayableAudioUrl(candidate.id, session, AudioQuality.AUTO)
                if (res is StreamResolution.Ready) {
                    resolvedTrack = candidate
                    ready = res
                    break
                } else if (res is StreamResolution.Unavailable) {
                    lastReason = res.reason
                }
            }
            assertNotNull(resolvedTrack.thumbnailUrl, "Expected real thumbnail URL")
            println("LIVE SEARCH OK: ${resolvedTrack.title} - ${resolvedTrack.artist} (${resolvedTrack.id})")

            val lyrics: LyricsLookupResult? = YouTubeMusicClient.fetchLyricsForTrack(resolvedTrack, session)
            println("LIVE LYRICS OK: ${lyrics?.sourceLabel ?: "none"}")

            if (ready != null) {
                println("LIVE STREAM OK: bitrate=${ready.bitrate}, mime=${ready.mimeType}")
                val player = createPlatformAudioPlayer()
                try {
                    player.loadStreamUrl(resolvedTrack, ready.url, ready.headers, autoPlay = true)
                    Thread.sleep(2500)
                    val snap = player.snapshot()
                    println("LIVE DESKTOP PLAYBACK: isPlaying=${snap.isPlaying}, posMs=${snap.positionMs}, msg=${snap.statusMessage}")
                    assertTrue(snap.isPlaying, "Expected Desktop player to be playing: ${snap.statusMessage}")
                    assertTrue(snap.positionMs > 500L, "Expected Desktop playback position to advance, got ${snap.positionMs}")
                } finally {
                    player.stop()
                    player.release()
                }
            } else {
                // Anonymous desktop VPN exit IPs may trigger LOGIN_REQUIRED on Google watch endpoints;
                // verify a clean Unavailable reason rather than crashing/swallowing.
                assertTrue(
                    lastReason.isNotBlank(),
                    "Expected descriptive Unavailable reason when stream requires login"
                )
                println("LIVE STREAM SKIPPED (server gate on unauth IP): $lastReason")
            }
        }
    }

    @Test
    fun desktopStreamProxyResumesDroppedRangeStreamsAndPropagatesHttpErrors() {
        val wavBytes = buildSilentWavBytes(durationSec = 4)
        val droppedOnce = java.util.concurrent.atomic.AtomicBoolean(false)
        val sawCustomHeaders = java.util.concurrent.atomic.AtomicBoolean(false)
        val sawRangeResume = java.util.concurrent.atomic.AtomicBoolean(false)

        val server = java.net.ServerSocket(0, 16, java.net.InetAddress.getLoopbackAddress())
        val acceptThread = kotlin.concurrent.thread(start = true, isDaemon = true) {
            while (!server.isClosed) {
                val sock = runCatching { server.accept() }.getOrNull() ?: break
                kotlin.concurrent.thread(start = true, isDaemon = true) {
                    sock.use { s ->
                        val reader = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                        val reqLine = reader.readLine() ?: return@use
                        val reqHeaders = mutableMapOf<String, String>()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            val idx = line.indexOf(':')
                            if (idx > 0) {
                                reqHeaders[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                            }
                        }
                        val parts = reqLine.split(" ")
                        val path = parts.getOrNull(1).orEmpty()
                        val out = s.getOutputStream()

                        if (path.startsWith("/forbidden")) {
                            out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            out.flush()
                            return@use
                        }

                        if (reqHeaders["user-agent"] == "HereListTestUA/1.0" && reqHeaders["referer"] == "https://music.youtube.com/") {
                            sawCustomHeaders.set(true)
                        } else {
                            out.write("HTTP/1.1 403 Missing Headers\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            out.flush()
                            return@use
                        }

                        val rangeHdr = reqHeaders["range"]
                        val rangeMatch = rangeHdr?.let { Regex("bytes=(\\d+)-(\\d*)").find(it) }
                        val start = rangeMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        val end = (rangeMatch?.groupValues?.get(2)?.takeIf { it.isNotEmpty() }?.toIntOrNull()
                            ?: (wavBytes.size - 1)).coerceAtMost(wavBytes.size - 1)
                        if (start > 0) sawRangeResume.set(true)

                        val sliceLen = (end - start + 1).coerceAtLeast(0)
                        val header = if (rangeMatch != null) {
                            "HTTP/1.1 206 Partial Content\r\nContent-Type: audio/wav\r\nAccept-Ranges: bytes\r\nContent-Range: bytes $start-$end/${wavBytes.size}\r\nContent-Length: $sliceLen\r\nConnection: close\r\n\r\n"
                        } else {
                            "HTTP/1.1 200 OK\r\nContent-Type: audio/wav\r\nAccept-Ranges: bytes\r\nContent-Length: ${wavBytes.size}\r\nConnection: close\r\n\r\n"
                        }
                        out.write(header.toByteArray(Charsets.ISO_8859_1))
                        out.flush()

                        if (parts.firstOrNull() == "HEAD") return@use

                        // Deliberately drop the very first stream connection mid-transfer after 16 KB
                        val dropMidStream = start == 0 && droppedOnce.compareAndSet(false, true)
                        val bytesToSend = if (dropMidStream) minOf(16_384, sliceLen) else sliceLen
                        out.write(wavBytes, start, bytesToSend)
                        out.flush()
                    }
                }
            }
        }

        val player = createPlatformAudioPlayer()
        try {
            val testTrack = Track(
                id = "proxy-test-1",
                title = "Proxy Test",
                artist = "HereList",
                album = "Test",
                duration = "0:04",
                durationMs = 4_000L
            )
            val streamHeaders = mapOf(
                "User-Agent" to "HereListTestUA/1.0",
                "Referer" to "https://music.youtube.com/"
            )
            player.loadStreamUrl(
                track = testTrack,
                streamUrl = "http://127.0.0.1:${server.localPort}/audio.wav",
                headers = streamHeaders,
                autoPlay = true
            )
            Thread.sleep(2200)
            val playingSnap = player.snapshot()
            assertTrue(playingSnap.isPlaying, "Expected ffplay to play resumed stream: ${playingSnap.statusMessage}")
            assertTrue(playingSnap.positionMs > 500L, "Expected playback progress > 500ms, got ${playingSnap.positionMs}")
            assertTrue(sawCustomHeaders.get(), "Expected proxy to forward exact stream headers")
            assertTrue(sawRangeResume.get(), "Expected proxy to recover dropped transfer via Range resume")

            // Rapidly restart worker via volume/seek changes and verify no stale worker corrupts state
            player.setVolume(0.6f)
            player.seekTo(1200L)
            Thread.sleep(600)
            val afterRestartSnap = player.snapshot()
            assertTrue(afterRestartSnap.isPlaying, "Expected playback to remain active after restart: ${afterRestartSnap.statusMessage}")
            assertTrue(afterRestartSnap.positionMs >= 1500L, "Expected position to advance after seek, got ${afterRestartSnap.positionMs}")
            assertFalse(afterRestartSnap.statusMessage.contains("Ошибка"), "Did not expect false stream error: ${afterRestartSnap.statusMessage}")

            // Verify HTTP 403 upstream rejection is surfaced cleanly instead of silent completion
            val forbiddenTrack = testTrack.copy(id = "proxy-test-403")
            player.loadStreamUrl(
                track = forbiddenTrack,
                streamUrl = "http://127.0.0.1:${server.localPort}/forbidden",
                headers = streamHeaders,
                autoPlay = true
            )
            Thread.sleep(1500)
            val errSnap = player.snapshot()
            assertEquals(null, errSnap.completedTrackId, "HTTP 403 failure must not mark track as completed")
            assertTrue(
                errSnap.statusMessage.contains("403") || errSnap.statusMessage.contains("Ошибка"),
                "Expected clear HTTP error status message, got '${errSnap.statusMessage}'"
            )
        } finally {
            player.stop()
            player.release()
            runCatching { server.close() }
            acceptThread.interrupt()
        }
    }

    @Test
    fun parsesCdpCookiesForDesktopWebViewSignIn() {
        val incompleteCdp = """
            {"id":1,"result":{"cookies":[
              {"name":"VISITOR_INFO1_LIVE","value":"abc","domain":".youtube.com","session":true},
              {"name":"SAPISID","value":"123/xyz","domain":".youtube.com","session":true}
            ]}}
        """.trimIndent()
        assertNull(
            DesktopWebViewSignInSession.parseCdpCookiesResponse(incompleteCdp, requireLoginSidCookie = true),
            "Should wait until SID/PSID cookie exists before auto-completing sign-in"
        )

        val validCdp = """
            {"id":1,"result":{"cookies":[
              {"name":"SAPISID","value":"google_old/1","domain":".google.com","session":true},
              {"name":"SAPISID","value":"yt_music_999/abc","domain":".youtube.com","session":true},
              {"name":"__Secure-3PSID","value":"psid_token_123","domain":".youtube.com","session":true},
              {"name":"PREF","value":"ignored_other","domain":".example.com","session":true}
            ]}}
        """.trimIndent()
        val parsed = DesktopWebViewSignInSession.parseCdpCookiesResponse(validCdp, requireLoginSidCookie = true)
        assertNotNull(parsed)
        assertEquals("yt_music_999/abc", parsed.sapisid)
        assertTrue(parsed.cookieHeader.contains("__Secure-3PSID=psid_token_123"))
        assertTrue(!parsed.cookieHeader.contains("ignored_other"))

        // Firefox WebDriver BiDi storage.getCookies format: value is {"type":"string","value":"..."} and field is "expiry"
        val firefoxBiDi = """
            {"type":"success","id":3,"result":{"cookies":[
              {"name":"SAPISID","value":{"type":"string","value":"ff_bidi_999/xyz"},"domain":".youtube.com","expiry":1999999999},
              {"name":"__Secure-3PSID","value":{"type":"string","value":"ff_psid_abc"},"domain":".youtube.com","expiry":1999999999}
            ]}}
        """.trimIndent()
        val parsedBiDi = DesktopWebViewSignInSession.parseCdpCookiesResponse(firefoxBiDi, requireLoginSidCookie = true)
        assertNotNull(parsedBiDi)
        assertEquals("ff_bidi_999/xyz", parsedBiDi.sapisid)
        assertTrue(parsedBiDi.cookieHeader.contains("__Secure-3PSID=ff_psid_abc"))
    }

    @Test
    fun computesWeeklyStatsForArtistsTracksAlbumsAndDailyBuckets() {
        val nowMs = 1_764_590_400_000L // arbitrary fixed UTC timestamp
        val dayMs = 24L * 60L * 60L * 1000L

        val daft1 = Track("t1", "Veridis Quo", "Daft Punk", "Discovery", "5:45", 345_000L)
        val daft2 = Track("t2", "Digital Love", "Daft Punk", "Discovery", "4:58", 298_000L)
        val weeknd = Track("t3", "Blinding Lights", "The Weeknd", "After Hours", "3:20", 200_000L)
        val genericSingle = Track("t4", "Live Clip", "M83", "YouTube Music", "3:10", 190_000L)

        var history = emptyList<ListeningEvent>()
        // 10 days ago (outside 7-day window — must be excluded)
        history = ListeningStatsCalculator.recordPlayStart(history, weeknd, nowMs - 10 * dayMs)
        history = ListeningStatsCalculator.addListenedDuration(history, weeknd, 600_000L, nowMs - 10 * dayMs)

        // 5 days ago
        history = ListeningStatsCalculator.recordPlayStart(history, daft1, nowMs - 5 * dayMs)
        history = ListeningStatsCalculator.addListenedDuration(history, daft1, 180_000L, nowMs - 5 * dayMs)

        // 2 days ago
        history = ListeningStatsCalculator.recordPlayStart(history, daft2, nowMs - 2 * dayMs)
        history = ListeningStatsCalculator.addListenedDuration(history, daft2, 120_000L, nowMs - 2 * dayMs)

        // Today (repeat play + generic album track)
        history = ListeningStatsCalculator.recordPlayStart(history, daft1, nowMs - 120_000L)
        history = ListeningStatsCalculator.addListenedDuration(history, daft1, 90_000L, nowMs - 60_000L)
        history = ListeningStatsCalculator.recordPlayStart(history, genericSingle, nowMs - 30_000L)

        val summary = ListeningStatsCalculator.computeWeeklySummary(history, nowMs)
        assertEquals(4, summary.totalPlays)
        assertEquals(390_000L, summary.totalListenedMs)
        assertEquals(2, summary.uniqueArtists)
        assertEquals(3, summary.uniqueTracks)
        assertEquals(1, summary.uniqueAlbums)
        assertEquals(7, summary.dailyActivity.size)
        assertEquals("Daft Punk", summary.topArtists.first().artist)
        assertEquals(3, summary.topArtists.first().playCount)
        assertEquals("t1", summary.topTracks.first().track.id)
        assertEquals("Discovery", summary.topAlbums.first().album)
        assertEquals(2, summary.topAlbums.first().uniqueTracksCount)
        assertEquals("6 мин", ListeningStatsCalculator.formatDuration(390_000L))
    }

    @Test
    fun edgeCdpWebSocketReadsCookiesFromJvmHttpClient() {
        val host = DesktopWebViewSignInSession.findWebViewHost() ?: return
        if (host.kind != BrowserHostKind.CHROMIUM) return
        val exe = host.executable
        val port = java.net.ServerSocket(0).use { it.localPort }
        val tmpDir = java.io.File(
            System.getProperty("java.io.tmpdir"),
            "herelist_cdp_test_${java.util.UUID.randomUUID().toString().replace("-", "")}"
        )
        tmpDir.mkdirs()

        // Local loopback HTTP server that sets a cookie on load
        val cookieServer = java.net.ServerSocket(0, 8, java.net.InetAddress.getLoopbackAddress())
        val serverThread = kotlin.concurrent.thread(start = true, isDaemon = true) {
            while (!cookieServer.isClosed) {
                val sock = runCatching { cookieServer.accept() }.getOrNull() ?: break
                runCatching {
                    sock.use { s ->
                        val br = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                        while (true) {
                            val line = br.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val resp = "HTTP/1.1 200 OK\r\n" +
                            "Set-Cookie: hl_cdp_probe=ok; Path=/\r\n" +
                            "Content-Type: text/html\r\n" +
                            "Content-Length: 12\r\n" +
                            "Connection: close\r\n\r\n<html></html>"
                        s.getOutputStream().write(resp.toByteArray(Charsets.ISO_8859_1))
                        s.getOutputStream().flush()
                    }
                }
            }
        }

        val proc = ProcessBuilder(
            listOf(
                exe,
                "--headless=new",
                "--no-first-run",
                "--no-default-browser-check",
                "--user-data-dir=${tmpDir.absolutePath}",
                "--remote-debugging-port=$port",
                "--remote-allow-origins=*",
                "http://127.0.0.1:${cookieServer.localPort}/"
            )
        ).start()

        try {
            val http = java.net.http.HttpClient.newBuilder()
                .proxy(java.net.ProxySelector.of(null))
                .connectTimeout(java.time.Duration.ofSeconds(3))
                .build()

            var reply: String? = null
            val deadline = System.currentTimeMillis() + 8_000L
            while (System.currentTimeMillis() < deadline && reply == null) {
                val targets = DesktopWebViewSignInSession.fetchCdpTargets(http, port)
                val pageWs = targets.firstOrNull { !it.second.isNullOrBlank() }?.second
                if (!pageWs.isNullOrBlank()) {
                    val raw = DesktopWebViewSignInSession.queryCdpCommand(http, pageWs, "Network.getAllCookies")
                    if (!raw.isNullOrBlank() && raw.contains("hl_cdp_probe")) {
                        reply = raw
                        break
                    }
                }
                Thread.sleep(250)
            }
            assertNotNull(reply, "Expected JVM CDP WebSocket to read cookies from Edge/Chrome page target")
            assertTrue(reply.contains("hl_cdp_probe"))
        } finally {
            runCatching {
                proc.destroy()
                if (!proc.waitFor(1200, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    proc.destroyForcibly()
                }
            }
            runCatching { cookieServer.close() }
            serverThread.interrupt()
            runCatching { tmpDir.deleteRecursively() }
        }
    }

    @Test
    fun persistedStatePreservesKonataAndOpenPlayerSettings() {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
        val original = PersistedAppState(
            konataActive = true,
            boykisserActive = true,
            settings = com.hereip.herelist.settings.AppSettings(
                player = PlayerSettings(openPlayerOnTrackStart = true)
            )
        )
        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<PersistedAppState>(encoded)
        assertTrue(decoded.konataActive)
        assertTrue(decoded.boykisserActive)
        assertTrue(decoded.settings.player.openPlayerOnTrackStart)

        val tempRoot = java.io.File(
            System.getProperty("java.io.tmpdir"),
            "herelist_portable_test_${java.util.UUID.randomUUID().toString().replace("-", "")}"
        )
        val appDir = java.io.File(tempRoot, "app")
        val homeDir = java.io.File(tempRoot, "home")
        appDir.mkdirs()
        homeDir.mkdirs()
        try {
            val standardDir = DesktopAppDirs.resolveDataDir(appDirOverride = appDir, userHomeOverride = homeDir.absolutePath)
            assertEquals(java.io.File(homeDir, ".herelist").absolutePath, standardDir.absolutePath)

            java.io.File(appDir, "portable.txt").writeText("portable")
            val portableDir = DesktopAppDirs.resolveDataDir(appDirOverride = appDir, userHomeOverride = homeDir.absolutePath)
            assertEquals(java.io.File(appDir, "data").absolutePath, portableDir.absolutePath)
        } finally {
            runCatching { tempRoot.deleteRecursively() }
        }
    }

    @Test
    fun shuffleQueueFromCurrentStartsAtCurrentTrackAndRestoresOrderOnToggleOff() {
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = PlayerController(
            scope = testScope,
            offlinePathProvider = { null },
            onRecordTrackPlayed = {}
        )
        try {
            val tracks = (1..8).map { i ->
                Track("id-$i", "Track $i", "Artist", "Album", "3:00", 180_000L)
            }
            controller.playTrack(tracks[3], tracks)
            assertEquals("id-4", controller.currentTrack?.id)
            assertEquals(3, controller.currentIndex)

            controller.shuffleQueueFromCurrent()
            assertTrue(controller.shuffleEnabled)
            assertEquals(0, controller.currentIndex)
            assertEquals("id-4", controller.currentTrack?.id)
            assertEquals(tracks.map { it.id }.toSet(), controller.queue.map { it.id }.toSet())

            val expectedNextId = controller.queue[1].id
            controller.skipNext()
            assertEquals(1, controller.currentIndex)
            assertEquals(expectedNextId, controller.currentTrack?.id)

            controller.shuffleQueueFromCurrent()
            assertFalse(controller.shuffleEnabled)
            assertEquals(tracks.map { it.id }, controller.queue.map { it.id })
            assertEquals(expectedNextId, controller.currentTrack?.id)
        } finally {
            controller.release()
            testScope.cancel()
        }
    }

    @Test
    fun rejectsNonHttpStreamSchemesAndUnsupportedPlayerUrls() {
        assertTrue(YouTubeMusicClient.isHttpStreamUrl("https://rr1---sn.googlevideo.com/videoplayback?itag=251"))
        assertTrue(YouTubeMusicClient.isHttpStreamUrl("HTTP://127.0.0.1:8080/stream"))
        assertFalse(YouTubeMusicClient.isHttpStreamUrl("sabr://dQw4w9WgXcQ"))
        assertFalse(YouTubeMusicClient.isHttpStreamUrl("sabr-video://dQw4w9WgXcQ"))
        assertFalse(YouTubeMusicClient.isHttpStreamUrl(""))
        assertFalse(YouTubeMusicClient.isHttpStreamUrl(null))

        val player = createPlatformAudioPlayer()
        try {
            val track = Track("sabrTest", "Test", "Artist", "Album", "3:00", 180_000L)
            player.loadStreamUrl(track, "sabr://dQw4w9WgXcQ", emptyMap(), autoPlay = true)
            val snap = player.snapshot()
            assertFalse(snap.isPlaying)
            assertTrue(
                snap.statusMessage.contains("Неподдерживаемый протокол") ||
                    snap.statusMessage.contains("Не найден ffplay"),
                "Unexpected status message: ${snap.statusMessage}"
            )
        } finally {
            player.stop()
            player.release()
        }
    }

    private fun buildSilentWavBytes(durationSec: Int, sampleRate: Int = 22050): ByteArray {
        val numSamples = durationSec * sampleRate
        val dataSize = numSamples * 2
        val totalSize = 44 + dataSize
        val out = java.io.ByteArrayOutputStream(totalSize)
        fun writeLeInt(v: Int) {
            out.write(v and 0xff)
            out.write((v ushr 8) and 0xff)
            out.write((v ushr 16) and 0xff)
            out.write((v ushr 24) and 0xff)
        }
        fun writeLeShort(v: Int) {
            out.write(v and 0xff)
            out.write((v ushr 8) and 0xff)
        }
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeLeInt(36 + dataSize)
        out.write("WAVE".toByteArray(Charsets.US_ASCII))
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        writeLeInt(16)
        writeLeShort(1)
        writeLeShort(1)
        writeLeInt(sampleRate)
        writeLeInt(sampleRate * 2)
        writeLeShort(2)
        writeLeShort(16)
        out.write("data".toByteArray(Charsets.US_ASCII))
        writeLeInt(dataSize)
        out.write(ByteArray(dataSize))
        return out.toByteArray()
    }
}
