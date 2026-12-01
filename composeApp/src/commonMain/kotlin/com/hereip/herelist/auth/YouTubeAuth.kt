package com.hereip.herelist.auth

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
data class YouTubeAccountSession(
    val isSignedIn: Boolean = false,
    val accountName: String = "",
    val accountHandle: String = "",
    val avatarUrl: String? = null,
    val isPremium: Boolean = false,
    val cookieHeader: String = "",
    val sapisid: String = "",
    val statusNote: String = ""
)

data class ParsedCookies(
    val cookieHeader: String,
    val sapisid: String
)

object CookieParser {
    private val keyValueRegex = Regex("""([A-Za-z0-9_.\-]+)=([^;\r\n]+)""")

    fun parseInput(rawInput: String): ParsedCookies? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val extractedCookieString = when {
            trimmed.contains("curl ", ignoreCase = true) -> extractCookieFromCurl(trimmed)
            trimmed.startsWith("cookie:", ignoreCase = true) -> trimmed.substringAfter(":").trim()
            trimmed.contains("\t") && (trimmed.contains(".youtube.com") || trimmed.contains(".google.com")) ->
                extractCookieFromNetscape(trimmed)
            else -> trimmed
        } ?: return null

        val pairs = linkedMapOf<String, String>()
        keyValueRegex.findAll(extractedCookieString).forEach { match ->
            val key = match.groupValues[1].trim()
            val value = match.groupValues[2].trim().trim('"', '\'')
            if (key.isNotEmpty() && value.isNotEmpty() && !key.equals("cookie", ignoreCase = true)) {
                pairs[key] = value
            }
        }

        val sapisid = pairs["SAPISID"]
            ?: pairs["__Secure-3PAPISID"]
            ?: pairs["__Secure-1PAPISID"]
            ?: return null

        val header = pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
        return ParsedCookies(cookieHeader = header, sapisid = sapisid)
    }

    private fun extractCookieFromCurl(curl: String): String? {
        val patterns = listOf(
            Regex("""-H\s+['"]cookie:\s*([^'"]+)['"]""", RegexOption.IGNORE_CASE),
            Regex("""--header\s+['"]cookie:\s*([^'"]+)['"]""", RegexOption.IGNORE_CASE),
            Regex("""(?:-b|--cookie)\s+['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
        )
        for (pattern in patterns) {
            val found = pattern.find(curl)?.groupValues?.getOrNull(1)?.trim()
            if (!found.isNullOrEmpty()) return found
        }
        return null
    }

    private fun extractCookieFromNetscape(text: String): String? {
        val pairs = mutableListOf<String>()
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { line ->
                val parts = line.split('\t')
                if (parts.size >= 7) {
                    val name = parts[5].trim()
                    val value = parts[6].trim()
                    if (name.isNotEmpty() && value.isNotEmpty()) {
                        pairs += "$name=$value"
                    }
                }
            }
        return if (pairs.isNotEmpty()) pairs.joinToString("; ") else null
    }
}

object SapisidAuth {
    private const val YT_MUSIC_ORIGIN = "https://music.youtube.com"

    fun buildAuthorizationHeader(sapisid: String, timestampSeconds: Long): String {
        val input = "$timestampSeconds $sapisid $YT_MUSIC_ORIGIN"
        val digest = sha1Hex(input)
        return "SAPISIDHASH ${timestampSeconds}_$digest"
    }

    /**
     * Pure-Kotlin SHA-1 implementation for SAPISIDHASH generation across all KMP targets.
     */
    fun sha1Hex(input: String): String {
        val bytes = input.encodeToByteArray()
        val bitLen = bytes.size.toLong() * 8L
        val paddedLength = ((bytes.size + 8) / 64 + 1) * 64
        val padded = ByteArray(paddedLength)
        bytes.copyInto(padded)
        padded[bytes.size] = 0x80.toByte()
        for (i in 0 until 8) {
            padded[paddedLength - 1 - i] = ((bitLen ushr (i * 8)) and 0xFF).toByte()
        }

        var h0 = 0x67452301
        var h1 = 0xEFCDAB89.toInt()
        var h2 = 0x98BADCFE.toInt()
        var h3 = 0x10325476
        var h4 = 0xC3D2E1F0.toInt()

        val w = IntArray(80)
        for (chunkStart in padded.indices step 64) {
            for (i in 0 until 16) {
                val idx = chunkStart + i * 4
                w[i] = ((padded[idx].toInt() and 0xFF) shl 24) or
                    ((padded[idx + 1].toInt() and 0xFF) shl 16) or
                    ((padded[idx + 2].toInt() and 0xFF) shl 8) or
                    (padded[idx + 3].toInt() and 0xFF)
            }
            for (i in 16 until 80) {
                val v = w[i - 3] xor w[i - 8] xor w[i - 14] xor w[i - 16]
                w[i] = (v shl 1) or (v ushr 31)
            }

            var a = h0
            var b = h1
            var c = h2
            var d = h3
            var e = h4

            for (i in 0 until 80) {
                val f: Int
                val k: Int
                when (i) {
                    in 0..19 -> {
                        f = (b and c) or (b.inv() and d)
                        k = 0x5A827999
                    }
                    in 20..39 -> {
                        f = b xor c xor d
                        k = 0x6ED9EBA1
                    }
                    in 40..59 -> {
                        f = (b and c) or (b and d) or (c and d)
                        k = 0x8F1BBCDC.toInt()
                    }
                    else -> {
                        f = b xor c xor d
                        k = 0xCA62C1D6.toInt()
                    }
                }
                val temp = ((a shl 5) or (a ushr 27)) + f + e + k + w[i]
                e = d
                d = c
                c = (b shl 30) or (b ushr 2)
                b = a
                a = temp
            }

            h0 += a
            h1 += b
            h2 += c
            h3 += d
            h4 += e
        }

        return listOf(h0, h1, h2, h3, h4).joinToString("") { value ->
            val unsigned = value.toLong() and 0xFFFFFFFFL
            unsigned.toString(16).padStart(8, '0')
        }
    }
}

fun formatTimestampSeconds(): Long = abs(currentEpochMillis() / 1000L)

expect fun currentEpochMillis(): Long
