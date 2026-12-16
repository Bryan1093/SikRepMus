package com.example.sikrepmus.util

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URLEncoder
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

data class LyricLine(
    val timeMs: Long?,
    val text: String
)

enum class LyricsSource(val label: String) {
    USER_SAVED("Letra guardada en la app"),
    LOCAL_LRC("Archivo .lrc local"),
    SAF_FOLDER_LRC("Archivo .lrc (carpeta autorizada)"),
    EMBEDDED_TAGS("Letra incrustada en la canción"),
    NOT_FOUND("Sin archivo .lrc local")
}

data class LyricsResult(
    val lines: List<LyricLine>,
    val source: LyricsSource,
    val isSynced: Boolean
)

private val LRC_TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
private val LRC_OFFSET_TAG_REGEX = Regex("""^\[offset:([+-]?\d+)]$""", RegexOption.IGNORE_CASE)
private val NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}]""")
private const val MAX_SAF_DEPTH = 5
private const val MAX_TAG_READ_BYTES = 512 * 1024

object LyricsPrefs {
    private const val PREFS_NAME = "sikrepmus_lyrics_prefs"
    private const val KEY_OFFSET_MS = "lyrics_offset_ms"
    const val MIN_OFFSET_MS = -5000L
    const val MAX_OFFSET_MS = 5000L

    private val _offsetMs = MutableStateFlow(0L)
    val offsetMs: StateFlow<Long> = _offsetMs.asStateFlow()

    fun init(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _offsetMs.value = sp.getLong(KEY_OFFSET_MS, 0L).coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
    }

    fun getOffsetMs(context: Context): Long {
        init(context)
        return _offsetMs.value
    }

    fun setOffsetMs(context: Context, valueMs: Long) {
        val clamped = valueMs.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
        _offsetMs.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_OFFSET_MS, clamped)
            .apply()
    }

    fun getSongOffsetMs(context: Context, songId: Long): Long {
        if (songId < 0L) return 0L
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sp.getLong("song_offset_$songId", 0L).coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
    }

    fun setSongOffsetMs(context: Context, songId: Long, valueMs: Long) {
        if (songId < 0L) return
        val clamped = valueMs.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong("song_offset_$songId", clamped)
            .apply()
    }
}

fun parseLrcContent(rawContent: String): List<LyricLine> {
    if (rawContent.isBlank()) return emptyList()
    var tagOffsetMs = 0L
    val result = mutableListOf<LyricLine>()
    rawContent.lineSequence().forEach { rawLine ->
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) return@forEach

        val offsetMatch = LRC_OFFSET_TAG_REGEX.matchEntire(trimmed)
        if (offsetMatch != null) {
            tagOffsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
            return@forEach
        }

        val matches = LRC_TIMESTAMP_REGEX.findAll(trimmed).toList()
        if (matches.isEmpty()) {
            if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
                result.add(LyricLine(timeMs = null, text = trimmed))
            }
            return@forEach
        }

        val textOnly = LRC_TIMESTAMP_REGEX.replace(trimmed, "").trim()
        if (textOnly.isEmpty()) return@forEach

        matches.forEach { match ->
            val min = match.groupValues[1].toLongOrNull() ?: 0L
            val sec = match.groupValues[2].toLongOrNull() ?: 0L
            val fracRaw = match.groupValues[3]
            val millis = when (fracRaw.length) {
                0 -> 0L
                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                else -> fracRaw.take(3).toLongOrNull() ?: 0L
            }
            val totalMs = (min * 60_000L + sec * 1_000L + millis - tagOffsetMs).coerceAtLeast(0L)
            result.add(LyricLine(timeMs = totalMs, text = textOnly))
        }
    }

    return result.sortedWith(compareBy(nullsLast()) { it.timeMs })
}

fun userLyricsFile(context: Context, songId: Long): File {
    val dir = File(context.filesDir, "lyrics")
    if (!dir.exists()) dir.mkdirs()
    return File(dir, "$songId.lrc")
}

suspend fun saveUserLyrics(context: Context, songId: Long, rawContent: String): Boolean =
    withContext(Dispatchers.IO) {
        val cleaned = rawContent.trim()
        if (cleaned.isEmpty()) return@withContext false
        runCatching {
            userLyricsFile(context, songId).writeText(cleaned, StandardCharsets.UTF_8)
            true
        }.getOrDefault(false)
    }

suspend fun readRawUserLyrics(context: Context, songId: Long): String? =
    withContext(Dispatchers.IO) {
        val file = userLyricsFile(context, songId)
        if (!file.exists() || !file.isFile) return@withContext null
        runCatching { file.readText(StandardCharsets.UTF_8) }.getOrNull()
    }

fun formatLrcTimestamp(timeMs: Long): String {
    val safe = timeMs.coerceAtLeast(0L)
    val minutes = safe / 60_000L
    val seconds = (safe % 60_000L) / 1_000L
    val centis = (safe % 1_000L) / 10L
    return "[%02d:%02d.%02d]".format(minutes, seconds, centis)
}

fun buildExportLrcFileName(songPath: String, title: String): String {
    val base = File(songPath).nameWithoutExtension.ifBlank {
        title.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "letra" }
    }
    return "$base.lrc"
}

fun hasGrantedSafFolders(context: Context): Boolean =
    context.contentResolver.persistedUriPermissions.any { it.isReadPermission }

suspend fun loadLocalLyrics(
    context: Context,
    songPath: String,
    contentUri: Uri? = null,
    title: String = "",
    artist: String = "",
    songId: Long = -1L
): LyricsResult = withContext(Dispatchers.IO) {
    // 0. User-saved or synced lyrics inside app storage
    if (songId >= 0L) {
        val userFile = userLyricsFile(context, songId)
        if (userFile.exists() && userFile.isFile) {
            val parsed = runCatching { parseLrcContent(readFileWithCharsetFallback(userFile)) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                return@withContext LyricsResult(
                    lines = parsed,
                    source = LyricsSource.USER_SAVED,
                    isSynced = parsed.any { it.timeMs != null }
                )
            }
        }
    }

    val audioFile = File(songPath)
    val candidates = buildCandidateNames(audioFile.nameWithoutExtension, title, artist)

    // 1. Direct File lookup (Android <= 10 or accessible folders)
    findDirectLrcFile(audioFile, candidates)?.let { lrcFile ->
        val parsed = runCatching { parseLrcContent(readFileWithCharsetFallback(lrcFile)) }.getOrNull()
        if (!parsed.isNullOrEmpty()) {
            return@withContext LyricsResult(
                lines = parsed,
                source = LyricsSource.LOCAL_LRC,
                isSynced = parsed.any { it.timeMs != null }
            )
        }
    }

    // 2. SAF (Storage Access Framework) lookup across persisted granted folders (Android 11+)
    findLrcInSafFolders(context, audioFile.nameWithoutExtension, candidates)?.let { rawLrc ->
        val parsed = runCatching { parseLrcContent(rawLrc) }.getOrNull()
        if (!parsed.isNullOrEmpty()) {
            return@withContext LyricsResult(
                lines = parsed,
                source = LyricsSource.SAF_FOLDER_LRC,
                isSynced = parsed.any { it.timeMs != null }
            )
        }
    }

    // 3. Embedded lyrics inside audio tags (ID3v2 USLT or FLAC Vorbis Comment)
    extractEmbeddedLyrics(context, songPath, contentUri)?.let { embeddedRaw ->
        val parsed = runCatching { parseLrcContent(embeddedRaw) }.getOrNull()
        if (!parsed.isNullOrEmpty()) {
            return@withContext LyricsResult(
                lines = parsed,
                source = LyricsSource.EMBEDDED_TAGS,
                isSynced = parsed.any { it.timeMs != null }
            )
        }
    }

    LyricsResult(
        lines = emptyList(),
        source = LyricsSource.NOT_FOUND,
        isSynced = false
    )
}

suspend fun loadLyricsForSong(songPath: String): List<LyricLine> = withContext(Dispatchers.IO) {
    val audioFile = File(songPath)
    val candidates = buildCandidateNames(audioFile.nameWithoutExtension, "", "")
    val lrcFile = findDirectLrcFile(audioFile, candidates) ?: return@withContext emptyList()
    runCatching { parseLrcContent(readFileWithCharsetFallback(lrcFile)) }.getOrDefault(emptyList())
}

fun buildGoogleLyricsSearchUrl(title: String, artist: String): String {
    val cleanTitle = cleanTrackMetadata(title)
    val cleanArtist = cleanTrackMetadata(artist)
    val query = if (cleanArtist.isNotBlank() && !cleanArtist.equals("<unknown>", ignoreCase = true)) {
        "$cleanTitle $cleanArtist letra"
    } else {
        "$cleanTitle letra"
    }
    return "https://www.google.com/search?q=${URLEncoder.encode(query, "UTF-8")}"
}

private fun buildCandidateNames(baseFileName: String, title: String, artist: String): List<String> {
    val cleanTitle = cleanTrackMetadata(title)
    val cleanArtist = cleanTrackMetadata(artist)
    val rawCandidates = buildList {
        if (baseFileName.isNotBlank()) add(baseFileName)
        if (cleanTitle.isNotBlank()) add(cleanTitle)
        if (cleanArtist.isNotBlank() && !cleanArtist.equals("<unknown>", ignoreCase = true) && cleanTitle.isNotBlank()) {
            add("$cleanArtist - $cleanTitle")
            add("$cleanArtist $cleanTitle")
        }
    }
    return rawCandidates.map { normalizeName(it) }.filter { it.isNotEmpty() }.distinct()
}

private fun normalizeName(raw: String): String =
    NON_ALNUM_REGEX.replace(raw.lowercase(), "")

private fun findDirectLrcFile(audioFile: File, normalizedCandidates: List<String>): File? {
    val parent = audioFile.parentFile ?: return null
    val exactNames = listOf(
        "${audioFile.nameWithoutExtension}.lrc",
        "${audioFile.nameWithoutExtension}.LRC"
    )
    for (name in exactNames) {
        val candidate = File(parent, name)
        if (candidate.exists() && candidate.isFile && candidate.canRead()) {
            return candidate
        }
    }

    val searchDirs = listOf(parent, File(parent, "Lyrics"), File(parent, "lyrics"))
    for (dir in searchDirs) {
        val files = runCatching { dir.listFiles() }.getOrNull() ?: continue
        val lrcFiles = files.filter { it.isFile && it.extension.equals("lrc", ignoreCase = true) && it.canRead() }
        val exactIgnoreCase = lrcFiles.firstOrNull {
            it.nameWithoutExtension.equals(audioFile.nameWithoutExtension, ignoreCase = true)
        }
        if (exactIgnoreCase != null) return exactIgnoreCase

        val normalizedMatch = lrcFiles.firstOrNull { file ->
            val norm = normalizeName(file.nameWithoutExtension)
            normalizedCandidates.any { it == norm }
        }
        if (normalizedMatch != null) return normalizedMatch
    }
    return null
}

private fun findLrcInSafFolders(
    context: Context,
    baseFileName: String,
    normalizedCandidates: List<String>
): String? {
    val resolver = context.contentResolver
    val persisted = resolver.persistedUriPermissions.filter { it.isReadPermission }
    if (persisted.isEmpty()) return null

    val matchedUris = mutableListOf<Pair<String, Uri>>()
    for (perm in persisted) {
        val treeUri = perm.uri
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
        collectMatchingLrcFromTree(
            context = context,
            treeUri = treeUri,
            parentDocId = rootDocId,
            baseFileName = baseFileName,
            normalizedCandidates = normalizedCandidates,
            depth = 0,
            out = matchedUris
        )
        if (matchedUris.isNotEmpty()) break
    }

    val exact = matchedUris.firstOrNull { (name, _) ->
        name.substringBeforeLast('.').equals(baseFileName, ignoreCase = true)
    }?.second
    val chosenUri = exact ?: matchedUris.firstOrNull()?.second ?: return null

    return runCatching {
        resolver.openInputStream(chosenUri)?.use { stream ->
            readStreamWithCharsetFallback(stream)
        }
    }.getOrNull()
}

private fun collectMatchingLrcFromTree(
    context: Context,
    treeUri: Uri,
    parentDocId: String,
    baseFileName: String,
    normalizedCandidates: List<String>,
    depth: Int,
    out: MutableList<Pair<String, Uri>>
) {
    if (depth > MAX_SAF_DEPTH) return
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE
    )
    val subDirs = mutableListOf<String>()

    runCatching {
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val docId = cursor.getString(idCol) ?: continue
                val name = cursor.getString(nameCol) ?: continue
                val mime = cursor.getString(mimeCol) ?: ""

                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    subDirs.add(docId)
                } else if (name.endsWith(".lrc", ignoreCase = true)) {
                    val stem = name.substringBeforeLast('.')
                    val isMatch = stem.equals(baseFileName, ignoreCase = true) ||
                        normalizedCandidates.contains(normalizeName(stem))
                    if (isMatch) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        out.add(name to docUri)
                        if (stem.equals(baseFileName, ignoreCase = true)) return
                    }
                }
            }
        }
    }

    if (out.isEmpty()) {
        for (subId in subDirs) {
            collectMatchingLrcFromTree(
                context = context,
                treeUri = treeUri,
                parentDocId = subId,
                baseFileName = baseFileName,
                normalizedCandidates = normalizedCandidates,
                depth = depth + 1,
                out = out
            )
            if (out.isNotEmpty()) break
        }
    }
}

private fun extractEmbeddedLyrics(context: Context, songPath: String, contentUri: Uri?): String? {
    val headerBytes = readAudioHeaderBytes(context, songPath, contentUri) ?: return null
    if (headerBytes.size < 10) return null

    // MP3 ID3v2 ("ID3")
    if (headerBytes[0] == 'I'.code.toByte() &&
        headerBytes[1] == 'D'.code.toByte() &&
        headerBytes[2] == '3'.code.toByte()
    ) {
        return parseId3v2Uslt(headerBytes)
    }

    // FLAC ("fLaC")
    if (headerBytes[0] == 'f'.code.toByte() &&
        headerBytes[1] == 'L'.code.toByte() &&
        headerBytes[2] == 'a'.code.toByte() &&
        headerBytes[3] == 'C'.code.toByte()
    ) {
        return parseFlacVorbisLyrics(headerBytes)
    }

    return null
}

private fun readAudioHeaderBytes(context: Context, songPath: String, contentUri: Uri?): ByteArray? {
    val fromUri = contentUri?.let { uri ->
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { readUpTo(it, MAX_TAG_READ_BYTES) }
        }.getOrNull()
    }
    if (fromUri != null && fromUri.isNotEmpty()) return fromUri

    val file = File(songPath)
    if (!file.exists() || !file.canRead()) return null
    return runCatching {
        file.inputStream().use { readUpTo(it, MAX_TAG_READ_BYTES) }
    }.getOrNull()
}

private fun readUpTo(input: InputStream, maxBytes: Int): ByteArray {
    val buffer = ByteArray(8192)
    val out = ByteArrayOutputStream()
    var remaining = maxBytes
    while (remaining > 0) {
        val read = input.read(buffer, 0, minOf(buffer.size, remaining))
        if (read <= 0) break
        out.write(buffer, 0, read)
        remaining -= read
    }
    return out.toByteArray()
}

private fun parseId3v2Uslt(data: ByteArray): String? {
    val majorVersion = data[3].toInt() and 0xFF
    if (majorVersion < 3 || majorVersion > 4) return null

    val tagSize = syncSafeInt(data, 6)
    val limit = minOf(data.size, 10 + tagSize)
    var offset = 10

    // Skip extended header if present (bit 6 of flags byte)
    val flags = data[5].toInt() and 0xFF
    if ((flags and 0x40) != 0 && offset + 4 <= limit) {
        val extSize = if (majorVersion == 4) syncSafeInt(data, offset) else bigEndianInt(data, offset)
        offset += extSize.coerceAtLeast(4)
    }

    while (offset + 10 <= limit) {
        val frameId = String(data, offset, 4, StandardCharsets.US_ASCII)
        if (frameId.all { it == '\u0000' }) break
        val frameSize = if (majorVersion == 4) syncSafeInt(data, offset + 4) else bigEndianInt(data, offset + 4)
        offset += 10
        if (frameSize <= 0 || offset + frameSize > limit) break

        if (frameId == "USLT") {
            val payload = decodeUsltPayload(data, offset, frameSize)
            if (!payload.isNullOrBlank()) return payload
        }
        offset += frameSize
    }
    return null
}

private fun decodeUsltPayload(data: ByteArray, start: Int, size: Int): String? {
    if (size <= 4) return null
    val encoding = data[start].toInt() and 0xFF
    val charset: Charset = when (encoding) {
        0 -> StandardCharsets.ISO_8859_1
        1 -> StandardCharsets.UTF_16
        2 -> StandardCharsets.UTF_16BE
        3 -> StandardCharsets.UTF_8
        else -> StandardCharsets.UTF_8
    }
    // Skip encoding (1 byte) + language (3 bytes)
    var pos = start + 4
    val end = start + size
    val isDoubleByte = encoding == 1 || encoding == 2

    // Skip null-terminated content descriptor
    if (isDoubleByte) {
        while (pos + 1 < end) {
            if (data[pos] == 0.toByte() && data[pos + 1] == 0.toByte()) {
                pos += 2
                break
            }
            pos += 2
        }
    } else {
        while (pos < end) {
            if (data[pos] == 0.toByte()) {
                pos += 1
                break
            }
            pos += 1
        }
    }
    if (pos >= end) return null
    return String(data, pos, end - pos, charset).trim().ifEmpty { null }
}

private fun parseFlacVorbisLyrics(data: ByteArray): String? {
    var offset = 4
    while (offset + 4 <= data.size) {
        val header = data[offset].toInt() and 0xFF
        val isLast = (header and 0x80) != 0
        val blockType = header and 0x7F
        val blockSize = ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
        offset += 4
        if (blockSize < 0 || offset + blockSize > data.size) break

        if (blockType == 4) {
            val lyrics = extractVorbisCommentLyrics(data, offset, offset + blockSize)
            if (!lyrics.isNullOrBlank()) return lyrics
        }
        offset += blockSize
        if (isLast) break
    }
    return null
}

private fun extractVorbisCommentLyrics(data: ByteArray, start: Int, end: Int): String? {
    var pos = start
    if (pos + 4 > end) return null
    val vendorLen = littleEndianInt(data, pos)
    pos += 4 + vendorLen.coerceAtLeast(0)
    if (pos + 4 > end) return null
    val count = littleEndianInt(data, pos)
    pos += 4

    var unsyncedFallback: String? = null
    for (i in 0 until count.coerceAtMost(256)) {
        if (pos + 4 > end) break
        val len = littleEndianInt(data, pos)
        pos += 4
        if (len <= 0 || pos + len > end) break
        val entry = String(data, pos, len, StandardCharsets.UTF_8)
        pos += len
        val eqIdx = entry.indexOf('=')
        if (eqIdx > 0) {
            val key = entry.substring(0, eqIdx).uppercase()
            val value = entry.substring(eqIdx + 1).trim()
            if (key == "LYRICS" && value.isNotEmpty()) return value
            if ((key == "UNSYNCEDLYRICS" || key == "UNSYNCED LYRICS") && value.isNotEmpty() && unsyncedFallback == null) {
                unsyncedFallback = value
            }
        }
    }
    return unsyncedFallback
}

private fun syncSafeInt(data: ByteArray, offset: Int): Int =
    ((data[offset].toInt() and 0x7F) shl 21) or
        ((data[offset + 1].toInt() and 0x7F) shl 14) or
        ((data[offset + 2].toInt() and 0x7F) shl 7) or
        (data[offset + 3].toInt() and 0x7F)

private fun bigEndianInt(data: ByteArray, offset: Int): Int =
    ((data[offset].toInt() and 0xFF) shl 24) or
        ((data[offset + 1].toInt() and 0xFF) shl 16) or
        ((data[offset + 2].toInt() and 0xFF) shl 8) or
        (data[offset + 3].toInt() and 0xFF)

private fun littleEndianInt(data: ByteArray, offset: Int): Int =
    (data[offset].toInt() and 0xFF) or
        ((data[offset + 1].toInt() and 0xFF) shl 8) or
        ((data[offset + 2].toInt() and 0xFF) shl 16) or
        ((data[offset + 3].toInt() and 0xFF) shl 24)

private fun readFileWithCharsetFallback(file: File): String =
    file.inputStream().use { readStreamWithCharsetFallback(it) }

private fun readStreamWithCharsetFallback(stream: InputStream): String {
    val bytes = stream.readBytes()
    val utf8 = String(bytes, StandardCharsets.UTF_8)
    return if (utf8.contains('\uFFFD')) {
        String(bytes, StandardCharsets.ISO_8859_1)
    } else {
        utf8
    }
}

private fun cleanTrackMetadata(raw: String): String {
    return raw
        .replace(Regex("""\([^)]*(?:official|video|audio|lyric|hd|4k|remaster)[^)]*\)""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\[[^]]*]"""), "")
        .trim()
}
