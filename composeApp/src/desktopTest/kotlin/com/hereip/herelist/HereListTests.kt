package com.hereip.herelist

import com.hereip.herelist.auth.CookieParser
import com.hereip.herelist.auth.SapisidAuth
import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.lyrics.LrcParser
import com.hereip.herelist.network.LyricsLookupResult
import com.hereip.herelist.network.StreamResolution
import com.hereip.herelist.network.YouTubeMusicClient
import com.hereip.herelist.player.createPlatformAudioPlayer
import com.hereip.herelist.settings.AudioQuality
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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
}
