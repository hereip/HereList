package com.hereip.herelist.lyrics

data class LyricLine(
    val timestampMs: Long?,
    val text: String
)

data class ParsedLyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val offsetMs: Int = 0
)

object LrcParser {
    private val timestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val offsetRegex = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val metaRegex = Regex("""^\[[a-zA-Z]+:.*]$""")

    fun parse(rawText: String): ParsedLyrics {
        if (rawText.isBlank()) return ParsedLyrics(emptyList(), isSynced = false)

        var globalOffsetMs = 0
        val syncedEntries = mutableListOf<LyricLine>()
        val plainEntries = mutableListOf<LyricLine>()

        rawText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            val offsetMatch = offsetRegex.find(line)
            if (offsetMatch != null) {
                globalOffsetMs = offsetMatch.groupValues[1].toIntOrNull() ?: 0
                return@forEach
            }

            val timestamps = timestampRegex.findAll(line).toList()
            if (timestamps.isNotEmpty()) {
                val lyricContent = timestampRegex.replace(line, "").trim()
                val displayContent = lyricContent.ifEmpty { "• • •" }
                timestamps.forEach { match ->
                    val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                    val fracStr = match.groupValues[3]
                    val millis = when (fracStr.length) {
                        0 -> 0L
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        else -> fracStr.take(3).toLongOrNull() ?: 0L
                    }
                    val totalMs = minutes * 60_000L + seconds * 1_000L + millis
                    syncedEntries += LyricLine(timestampMs = totalMs, text = displayContent)
                }
            } else if (!metaRegex.matches(line)) {
                plainEntries += LyricLine(timestampMs = null, text = line)
            }
        }

        return if (syncedEntries.isNotEmpty()) {
            ParsedLyrics(
                lines = syncedEntries.sortedBy { it.timestampMs ?: 0L },
                isSynced = true,
                offsetMs = globalOffsetMs
            )
        } else {
            ParsedLyrics(lines = plainEntries, isSynced = false)
        }
    }

    fun findActiveLineIndex(
        parsed: ParsedLyrics,
        positionMs: Long,
        userOffsetMs: Int
    ): Int {
        if (!parsed.isSynced || parsed.lines.isEmpty()) return -1
        val adjustedPos = positionMs + parsed.offsetMs + userOffsetMs
        var active = -1
        for (i in parsed.lines.indices) {
            val ts = parsed.lines[i].timestampMs ?: continue
            if (ts <= adjustedPos) {
                active = i
            } else {
                break
            }
        }
        return active
    }

    fun formatTimestamp(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }
}
