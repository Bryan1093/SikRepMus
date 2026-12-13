package com.example.sikrepmus.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LyricLine(
    val timeMs: Long?,
    val text: String
)

private val LRC_TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

suspend fun loadLyricsForSong(songPath: String): List<LyricLine> = withContext(Dispatchers.IO) {
    if (songPath.isBlank()) return@withContext emptyList()
    try {
        val audioFile = File(songPath)
        val parent = audioFile.parentFile ?: return@withContext emptyList()
        val baseName = audioFile.nameWithoutExtension
        val lrcFile = parent.listFiles()?.firstOrNull {
            it.isFile && it.extension.equals("lrc", ignoreCase = true) &&
                it.nameWithoutExtension.equals(baseName, ignoreCase = true)
        } ?: return@withContext emptyList()

        val parsed = mutableListOf<LyricLine>()
        lrcFile.readLines().forEach { rawLine ->
            val matches = LRC_TIMESTAMP_REGEX.findAll(rawLine).toList()
            val text = rawLine.replace(LRC_TIMESTAMP_REGEX, "").trim()
            if (matches.isEmpty()) {
                if (text.isNotBlank()) parsed.add(LyricLine(timeMs = null, text = text))
            } else if (text.isNotBlank()) {
                for (match in matches) {
                    val min = match.groupValues[1].toLongOrNull() ?: 0L
                    val sec = match.groupValues[2].toLongOrNull() ?: 0L
                    val fracStr = match.groupValues[3]
                    val ms = when (fracStr.length) {
                        0 -> 0L
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        else -> fracStr.take(3).toLongOrNull() ?: 0L
                    }
                    parsed.add(LyricLine(timeMs = min * 60_000L + sec * 1_000L + ms, text = text))
                }
            }
        }
        parsed.sortedBy { it.timeMs ?: Long.MAX_VALUE }
    } catch (_: Exception) {
        emptyList()
    }
}
