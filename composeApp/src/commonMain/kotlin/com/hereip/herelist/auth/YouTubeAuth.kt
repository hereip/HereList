package com.hereip.herelist.auth

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
    private val keyValueRegex = Regex("""([A-Za-z0-9_.\-]+)\s*=\s*([^;\r\n]+)""")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseInput(rawInput: String): ParsedCookies? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val extractedCookieString = when {
            trimmed.startsWith("[") || trimmed.startsWith("{") ->
                extractCookieFromJson(trimmed) ?: trimmed
            trimmed.contains("curl", ignoreCase = true) &&
                (trimmed.contains("http", ignoreCase = true) || trimmed.contains("-H", ignoreCase = true) || trimmed.contains("--header", ignoreCase = true) || trimmed.contains("-b ", ignoreCase = true) || trimmed.contains("--cookie", ignoreCase = true)) ->
                extractCookieFromCurl(trimmed) ?: extractCookieFromHeaders(trimmed) ?: trimmed
            hasCookieHeaderLine(trimmed) ->
                extractCookieFromHeaders(trimmed)
            trimmed.contains("\t") ->
                extractCookieFromTsvOrNetscape(trimmed) ?: trimmed
            else -> trimmed
        } ?: return null

        val pairs = linkedMapOf<String, String>()
        keyValueRegex.findAll(extractedCookieString).forEach { match ->
            val key = match.groupValues[1].trim()
            val value = match.groupValues[2].trim().trim('"', '\'', '`')
            if (key.isNotEmpty() && value.isNotEmpty() &&
                !key.equals("cookie", ignoreCase = true) &&
                !key.equals("path", ignoreCase = true) &&
                !key.equals("domain", ignoreCase = true) &&
                !key.equals("expires", ignoreCase = true) &&
                !key.equals("max-age", ignoreCase = true) &&
                !key.equals("samesite", ignoreCase = true)
            ) {
                pairs[key] = value
            }
        }

        val sapisid = findSapisid(pairs) ?: run {
            // Fallback: try TSV/JSON even if input had noise headers around it
            val fallback = extractCookieFromTsvOrNetscape(trimmed)
                ?: extractCookieFromHeaders(trimmed)
            if (fallback != null && fallback != extractedCookieString) {
                keyValueRegex.findAll(fallback).forEach { match ->
                    val key = match.groupValues[1].trim()
                    val value = match.groupValues[2].trim().trim('"', '\'', '`')
                    if (key.isNotEmpty() && value.isNotEmpty()) {
                        pairs[key] = value
                    }
                }
                findSapisid(pairs)
            } else {
                null
            }
        } ?: return null

        val header = pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
        return ParsedCookies(cookieHeader = header, sapisid = sapisid)
    }

    private fun findSapisid(pairs: Map<String, String>): String? {
        return pairs["SAPISID"]
            ?: pairs["__Secure-3PAPISID"]
            ?: pairs["__Secure-1PAPISID"]
            ?: pairs.entries.firstOrNull {
                it.key.equals("SAPISID", ignoreCase = true) ||
                    it.key.equals("__Secure-3PAPISID", ignoreCase = true) ||
                    it.key.equals("__Secure-1PAPISID", ignoreCase = true)
            }?.value
    }

    private val curlFlagQuoteRegex = Regex(
        """(?:^|\s)(-H|--header|-b|--cookie)\s+(\$?['"])""",
        RegexOption.IGNORE_CASE
    )
    private val curlInlineCookieRegex = Regex("""cookie\s*:\s*([^\r\n'"]+)""", RegexOption.IGNORE_CASE)

    private fun extractCookieFromCurl(rawCurl: String): String? {
        // Normalize Windows cmd (Firefox "Copy as cURL (Windows)") & POSIX line continuations
        val normalized = rawCurl
            .replace(Regex("""\^\r?\n\s*"""), " ")
            .replace(Regex("""\\\r?\n\s*"""), " ")
            .replace("^\\\"", "\"")
            .replace("^\"", "\"")
            .replace("^^", "^")
            .replace(Regex("""\^([&|<>%!()])"""), "$1")

        // Iterative scan instead of (?:\\.|[^'])+ to avoid Java Regex StackOverflowError on long cookies
        for (match in curlFlagQuoteRegex.findAll(normalized)) {
            val flag = match.groupValues[1].lowercase()
            val quoteToken = match.groupValues[2]
            val quoteChar = quoteToken.last()
            val startIdx = match.range.last + 1
            val extracted = readQuotedCurlArg(normalized, startIdx, quoteChar) ?: continue
            val value = extracted.first.trim()
            if (flag == "-b" || flag == "--cookie") {
                if (value.isNotEmpty()) return value
            } else {
                val colonIdx = value.indexOf(':')
                if (colonIdx > 0 && value.substring(0, colonIdx).trim().equals("cookie", ignoreCase = true)) {
                    val cookiePart = value.substring(colonIdx + 1).trim()
                    if (cookiePart.isNotEmpty()) return cookiePart
                }
            }
        }

        val fallback = curlInlineCookieRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim()
        return fallback?.takeIf { it.isNotEmpty() }
    }

    private fun readQuotedCurlArg(text: String, contentStart: Int, quoteChar: Char): Pair<String, Int>? {
        val sb = StringBuilder()
        var i = contentStart
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < text.length) {
                val next = text[i + 1]
                if (next == quoteChar || next == '\\') {
                    sb.append(next)
                    i += 2
                    continue
                }
            }
            if (ch == quoteChar) {
                return sb.toString() to (i + 1)
            }
            sb.append(ch)
            i += 1
        }
        return null
    }

    private fun hasCookieHeaderLine(text: String): Boolean {
        return text.lineSequence().any { line ->
            val t = line.trim()
            t.startsWith("cookie:", ignoreCase = true) ||
                t.startsWith("cookie\t", ignoreCase = true) ||
                t.equals("cookie", ignoreCase = true)
        }
    }

    private fun extractCookieFromHeaders(text: String): String? {
        val lines = text.lines()
        for (i in lines.indices) {
            val trimmedLine = lines[i].trim()
            val match = Regex("""^cookie\s*[:\t]\s*(.+)$""", RegexOption.IGNORE_CASE).find(trimmedLine)
            if (match != null) {
                val value = match.groupValues[1].trim()
                if (value.isNotEmpty()) return value
            }
            if (trimmedLine.equals("cookie", ignoreCase = true) || trimmedLine.equals("cookie:", ignoreCase = true)) {
                val nextLine = lines.drop(i + 1).firstOrNull { it.isNotBlank() }?.trim()
                if (!nextLine.isNullOrEmpty() && !nextLine.contains(": ")) return nextLine
            }
        }
        return null
    }

    private fun extractCookieFromJson(text: String): String? {
        val elem = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return null
        val pairs = mutableListOf<String>()
        when (elem) {
            is JsonArray -> {
                for (item in elem) {
                    val obj = item as? JsonObject ?: continue
                    val domain = obj["domain"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (domain.isNotEmpty() &&
                        !domain.contains("youtube", ignoreCase = true) &&
                        !domain.contains("google", ignoreCase = true)
                    ) {
                        continue
                    }
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    val value = obj["value"]?.jsonPrimitive?.contentOrNull?.trim()
                    if (!name.isNullOrEmpty() && !value.isNullOrEmpty()) {
                        pairs += "$name=$value"
                    }
                }
            }
            is JsonObject -> {
                // Single cookie object {"name": "...", "value": "..."} OR map {"SAPISID": "..."}
                val singleName = (elem["name"] as? JsonPrimitive)?.contentOrNull?.trim()
                val singleVal = (elem["value"] as? JsonPrimitive)?.contentOrNull?.trim()
                if (!singleName.isNullOrEmpty() && !singleVal.isNullOrEmpty()) {
                    pairs += "$singleName=$singleVal"
                } else {
                    for ((k, v) in elem) {
                        val prim = (v as? JsonPrimitive)?.contentOrNull?.trim()
                        if (!prim.isNullOrEmpty()) {
                            pairs += "${k.trim()}=$prim"
                        }
                    }
                }
            }
            else -> Unit
        }
        return if (pairs.isNotEmpty()) pairs.joinToString("; ") else null
    }

    private fun extractCookieFromTsvOrNetscape(text: String): String? {
        val pairs = mutableListOf<String>()
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { line ->
                val parts = line.split('\t')
                when {
                    parts.size >= 7 && (parts[0].contains('.') || parts[1].equals("TRUE", true) || parts[1].equals("FALSE", true)) -> {
                        val name = parts[5].trim()
                        val value = parts[6].trim()
                        if (name.isNotEmpty() && value.isNotEmpty()) pairs += "$name=$value"
                    }
                    parts.size >= 2 -> {
                        // Firefox DevTools Storage -> Cookies table copies "Name\tValue\tDomain..."
                        val name = parts[0].trim().trim('"')
                        val value = parts[1].trim().trim('"')
                        if (name.matches(Regex("[A-Za-z0-9_.\\-]+")) && value.isNotEmpty()) {
                            pairs += "$name=$value"
                        }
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
