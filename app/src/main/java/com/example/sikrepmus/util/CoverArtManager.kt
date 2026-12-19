package com.example.sikrepmus.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.sikrepmus.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class OnlineCoverCandidate(
    val title: String,
    val artist: String,
    val previewUrl: String,
    val highResUrl: String
)

object CoverArtManager {
    private const val MAX_COVER_DIMENSION = 800

    private val _coverVersion = MutableStateFlow(0)
    val coverVersion: StateFlow<Int> = _coverVersion.asStateFlow()

    private val noEmbeddedCache = Collections.synchronizedSet(HashSet<Long>())
    private val folderCoverCache = ConcurrentHashMap<String, String>()
    private val resolvedCoverCache = ConcurrentHashMap<Long, Any>()
    private var lastMbRequestMs = 0L

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun customCoverFile(context: Context, songId: Long): File {
        val dir = File(context.filesDir, "covers")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$songId.jpg")
    }

    fun embeddedCoverCacheFile(context: Context, songId: Long): File {
        val dir = File(context.cacheDir, "embedded_covers")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$songId.jpg")
    }

    fun hasCustomCover(context: Context, songId: Long): Boolean {
        val file = customCoverFile(context, songId)
        return file.exists() && file.isFile && file.length() > 0L
    }

    fun getCoverModel(context: Context, song: Song): Any? {
        return resolvedCoverCache[song.id] ?: song.albumArtUri
    }

    fun getCoverSourceLabel(context: Context, song: Song): String {
        val cached = resolvedCoverCache[song.id]
        return when {
            hasCustomCover(context, song.id) -> "Portada personalizada"
            embeddedCoverCacheFile(context, song.id).let { it.exists() && it.length() > 0L } ->
                "Portada incrustada en el archivo"
            cached is File -> "Imagen en carpeta (${cached.name})"
            else -> "Portada del sistema (MediaStore)"
        }
    }

    fun findFolderCoverFile(songPath: String): File? {
        if (songPath.isBlank()) return null
        val audioFile = File(songPath)
        val parent = audioFile.parentFile ?: return null
        val parentKey = parent.absolutePath
        folderCoverCache[parentKey]?.let { cachedPath ->
            return if (cachedPath.isEmpty()) null else File(cachedPath)
        }
        if (!parent.exists() || !parent.isDirectory) {
            folderCoverCache[parentKey] = ""
            return null
        }
        val files = runCatching { parent.listFiles() }.getOrNull() ?: return null
        val priorityNames = listOf(
            "cover.jpg", "cover.jpeg", "cover.png",
            "folder.jpg", "folder.jpeg", "folder.png",
            "front.jpg", "front.jpeg", "front.png",
            "album.jpg", "album.jpeg", "album.png",
            "albumart.jpg", "albumartlarge.jpg"
        )
        for (name in priorityNames) {
            val match = files.firstOrNull { it.isFile && it.length() > 0L && it.name.equals(name, ignoreCase = true) }
            if (match != null) {
                folderCoverCache[parentKey] = match.absolutePath
                return match
            }
        }
        val baseName = audioFile.nameWithoutExtension
        val fallback = files.firstOrNull { f ->
            f.isFile && f.length() > 0L && (
                f.extension.equals("jpg", ignoreCase = true) ||
                    f.extension.equals("jpeg", ignoreCase = true) ||
                    f.extension.equals("png", ignoreCase = true)
                ) && (
                f.name.startsWith("AlbumArt", ignoreCase = true) ||
                    f.nameWithoutExtension.equals(baseName, ignoreCase = true)
                )
        }
        folderCoverCache[parentKey] = fallback?.absolutePath ?: ""
        return fallback
    }

    suspend fun ensureEmbeddedCoverExtracted(context: Context, song: Song): File? =
        withContext(Dispatchers.IO) {
            val custom = customCoverFile(context, song.id)
            if (custom.exists() && custom.isFile && custom.length() > 0L) {
                resolvedCoverCache[song.id] = custom
                return@withContext custom
            }

            val cached = embeddedCoverCacheFile(context, song.id)
            if (cached.exists() && cached.isFile && cached.length() > 0L) {
                resolvedCoverCache[song.id] = cached
                return@withContext cached
            }

            if (!noEmbeddedCache.contains(song.id)) {
                val pictureBytes = extractEmbeddedPictureBytes(context, song)
                if (pictureBytes != null && pictureBytes.isNotEmpty()) {
                    val ok = runCatching {
                        FileOutputStream(cached).use { it.write(pictureBytes) }
                        true
                    }.getOrDefault(false)
                    if (ok && cached.length() > 0L) {
                        resolvedCoverCache[song.id] = cached
                        return@withContext cached
                    }
                }
                noEmbeddedCache.add(song.id)
            }
            val folderCover = findFolderCoverFile(song.path)
            if (folderCover != null) {
                resolvedCoverCache[song.id] = folderCover
            }
            folderCover
        }

    private fun extractEmbeddedPictureBytes(context: Context, song: Song): ByteArray? {
        // 1. Native FLAC METADATA_BLOCK_PICTURE parser (handles FLAC files where MediaMetadataRetriever returns null)
        extractFlacEmbeddedPicture(context, song)?.let { return it }

        // 2. Fallback to Android MediaMetadataRetriever (MP3, M4A, OGG, etc.)
        val retriever = MediaMetadataRetriever()
        val fromRetriever = try {
            val loadedFromUri = runCatching {
                retriever.setDataSource(context, song.contentUri)
                true
            }.getOrDefault(false)

            if (!loadedFromUri && song.path.isNotBlank()) {
                runCatching { retriever.setDataSource(song.path) }.getOrNull()
            }

            retriever.embeddedPicture
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
        if (fromRetriever != null && fromRetriever.isNotEmpty()) return fromRetriever

        // 3. Android 10+ MediaStore ContentResolver.loadThumbnail fallback
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val thumbBytes = runCatching {
                val bmp = context.contentResolver.loadThumbnail(song.contentUri, Size(600, 600), null)
                ByteArrayOutputStream().use { baos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                    bmp.recycle()
                    baos.toByteArray()
                }
            }.getOrNull()
            if (thumbBytes != null && thumbBytes.isNotEmpty()) return thumbBytes
        }

        return null
    }

    private fun openSongInputStream(context: Context, song: Song): InputStream? {
        val fromUri = runCatching { context.contentResolver.openInputStream(song.contentUri) }.getOrNull()
        if (fromUri != null) return fromUri
        if (song.path.isNotBlank()) {
            val file = File(song.path)
            if (file.exists() && file.canRead()) {
                return runCatching { file.inputStream() }.getOrNull()
            }
        }
        return null
    }

    private fun extractFlacEmbeddedPicture(context: Context, song: Song): ByteArray? {
        val stream = openSongInputStream(context, song) ?: return null
        return try {
            DataInputStream(BufferedInputStream(stream, 16 * 1024)).use { dis ->
                val magic = ByteArray(4)
                dis.readFully(magic)

                // Handle optional prepended ID3v2 header before "fLaC"
                if (magic[0] == 'I'.code.toByte() &&
                    magic[1] == 'D'.code.toByte() &&
                    magic[2] == '3'.code.toByte()
                ) {
                    val restOfId3Header = ByteArray(6)
                    dis.readFully(restOfId3Header)
                    val id3Size = ((restOfId3Header[2].toInt() and 0x7F) shl 21) or
                        ((restOfId3Header[3].toInt() and 0x7F) shl 14) or
                        ((restOfId3Header[4].toInt() and 0x7F) shl 7) or
                        (restOfId3Header[5].toInt() and 0x7F)
                    if (id3Size > 0) skipFullyBytes(dis, id3Size.toLong())
                    dis.readFully(magic)
                }

                if (magic[0] != 'f'.code.toByte() ||
                    magic[1] != 'L'.code.toByte() ||
                    magic[2] != 'a'.code.toByte() ||
                    magic[3] != 'C'.code.toByte()
                ) {
                    return null
                }

                var fallbackPicture: ByteArray? = null
                while (true) {
                    val header = dis.readUnsignedByte()
                    val isLast = (header and 0x80) != 0
                    val blockType = header and 0x7F
                    val b1 = dis.readUnsignedByte()
                    val b2 = dis.readUnsignedByte()
                    val b3 = dis.readUnsignedByte()
                    val blockSize = (b1 shl 16) or (b2 shl 8) or b3

                    if (blockType == 6 && blockSize in 32..(12 * 1024 * 1024)) {
                        val blockBytes = ByteArray(blockSize)
                        dis.readFully(blockBytes)
                        parseFlacPictureBlock(blockBytes)?.let { (picType, picBytes) ->
                            if (picType == 3) return picBytes
                            if (fallbackPicture == null) fallbackPicture = picBytes
                        }
                    } else if (blockType == 4 && blockSize in 8..(8 * 1024 * 1024)) {
                        val vorbisBytes = ByteArray(blockSize)
                        dis.readFully(vorbisBytes)
                        extractVorbisPicture(vorbisBytes)?.let { (picType, picBytes) ->
                            if (picType == 3) return picBytes
                            if (fallbackPicture == null) fallbackPicture = picBytes
                        }
                    } else if (blockSize > 0) {
                        skipFullyBytes(dis, blockSize.toLong())
                    }

                    if (isLast) break
                }
                fallbackPicture
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseFlacPictureBlock(blockBytes: ByteArray): Pair<Int, ByteArray>? {
        return runCatching {
            DataInputStream(ByteArrayInputStream(blockBytes)).use { dis ->
                val picType = dis.readInt()
                val mimeLen = dis.readInt()
                if (mimeLen < 0 || mimeLen > blockBytes.size) return null
                skipFullyBytes(dis, mimeLen.toLong())

                val descLen = dis.readInt()
                if (descLen < 0 || descLen > blockBytes.size) return null
                skipFullyBytes(dis, descLen.toLong())

                skipFullyBytes(dis, 16L)

                val picDataLen = dis.readInt()
                if (picDataLen !in 1..(12 * 1024 * 1024)) return null
                val picBytes = ByteArray(picDataLen)
                dis.readFully(picBytes)
                picType to picBytes
            }
        }.getOrNull()
    }

    private fun extractVorbisPicture(data: ByteArray): Pair<Int, ByteArray>? {
        var pos = 0
        if (pos + 4 > data.size) return null
        val vendorLen = littleEndianInt(data, pos)
        pos += 4 + vendorLen.coerceAtLeast(0)
        if (pos + 4 > data.size) return null
        val count = littleEndianInt(data, pos)
        pos += 4

        for (i in 0 until count.coerceAtMost(256)) {
            if (pos + 4 > data.size) break
            val len = littleEndianInt(data, pos)
            pos += 4
            if (len <= 0 || pos + len > data.size) break
            val entry = String(data, pos, len, StandardCharsets.UTF_8)
            pos += len
            if (entry.startsWith("METADATA_BLOCK_PICTURE=", ignoreCase = true)) {
                val b64 = entry.substringAfter('=')
                val decoded = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: continue
                parseFlacPictureBlock(decoded)?.let { return it }
            }
        }
        return null
    }

    private fun littleEndianInt(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8) or
            ((data[offset + 2].toInt() and 0xFF) shl 16) or
            ((data[offset + 3].toInt() and 0xFF) shl 24)

    private fun skipFullyBytes(dis: DataInputStream, count: Long) {
        var remaining = count
        while (remaining > 0L) {
            val skipped = dis.skipBytes(remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            if (skipped <= 0) {
                dis.readByte()
                remaining -= 1L
            } else {
                remaining -= skipped.toLong()
            }
        }
    }

    suspend fun saveCoverFromUri(context: Context, songId: Long, uri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull() ?: return@withContext false

            saveScaledJpeg(context, songId, bytes)
        }

    suspend fun saveCoverFromUrl(context: Context, songId: Long, imageUrl: String): Boolean =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(imageUrl)
                .header("User-Agent", "SikRepMus/1.2.0")
                .get()
                .build()

            val bytes = runCatching {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    response.body?.bytes()
                }
            }.getOrNull() ?: return@withContext false

            saveScaledJpeg(context, songId, bytes)
        }

    fun removeCustomCover(context: Context, songId: Long) {
        val file = customCoverFile(context, songId)
        if (file.exists()) {
            file.delete()
        }
        _coverVersion.value++
    }

    suspend fun searchOnlineCovers(
        query: String,
        title: String = "",
        artist: String = ""
    ): List<OnlineCoverCandidate> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()

            val combined = mutableListOf<OnlineCoverCandidate>()
            val seen = HashSet<String>()

            fun appendUnique(items: List<OnlineCoverCandidate>) {
                for (item in items) {
                    if (seen.add(item.highResUrl)) {
                        combined.add(item)
                    }
                }
            }

            val cleanT = cleanAggressive(title)
            val cleanA = cleanAggressive(artist)
            if (cleanT.isNotBlank() && cleanA.isNotBlank() &&
                !cleanA.equals("<unknown>", ignoreCase = true) &&
                !cleanA.equals("Artista Desconocido", ignoreCase = true)
            ) {
                appendUnique(searchRecordings("recording:\"$cleanT\" AND artist:\"$cleanA\"", limit = 15))
            }

            if (combined.size < 8) {
                appendUnique(searchReleaseGroups(trimmed, limit = 15))
            }

            if (combined.size < 8) {
                appendUnique(searchCoverArtArchive(trimmed, limit = 20))
            }

            if (combined.isEmpty()) {
                val fallback = cleanAggressive(trimmed).ifBlank { trimmed }
                if (title.isBlank() || !fallback.equals(trimmed, ignoreCase = true)) {
                    appendUnique(searchRecordings(fallback, limit = 15))
                }
            }

            combined.take(40)
        }

    fun buildDefaultQuery(title: String, artist: String): String {
        val cleanTitle = cleanQueryPart(title)
        val cleanArtist = cleanQueryPart(artist)
        return if (cleanArtist.isNotBlank() &&
            !cleanArtist.equals("<unknown>", ignoreCase = true) &&
            !cleanArtist.equals("Artista Desconocido", ignoreCase = true)
        ) {
            "$cleanTitle $cleanArtist".trim()
        } else {
            cleanTitle
        }
    }

    private fun cleanQueryPart(raw: String): String = raw
        .replace(Regex("""\([^)]*(?:official|video|audio|lyric|hd|4k|remaster)[^)]*\)""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\[[^]]*]"""), "")
        .trim()

    private fun cleanAggressive(raw: String): String = raw
        .replace(Regex("""\([^)]*\)"""), "")
        .replace(Regex("""\[[^]]*]"""), "")
        .replace(Regex("""\b(?:feat\.?|ft\.?|featuring|remix|version|edit)\b.*""", RegexOption.IGNORE_CASE), "")
        .trim()

    private suspend fun throttleMusicBrainz() {
        val now = System.currentTimeMillis()
        val elapsed = now - lastMbRequestMs
        if (elapsed in 0..1049L) {
            delay(1050L - elapsed)
        }
        lastMbRequestMs = System.currentTimeMillis()
    }

    private suspend fun searchRecordings(queryStr: String, limit: Int): List<OnlineCoverCandidate> {
        throttleMusicBrainz()
        return runCatching {
            val encoded = URLEncoder.encode(queryStr, "UTF-8")
            val url = "https://musicbrainz.org/ws/2/recording/?query=$encoded&fmt=json&limit=$limit"
            val body = executeGet(url) ?: return emptyList()
            val recordings = JSONObject(body).optJSONArray("recordings") ?: return emptyList()
            val list = mutableListOf<OnlineCoverCandidate>()
            for (i in 0 until recordings.length()) {
                val rec = recordings.optJSONObject(i) ?: continue
                val artistCredits = rec.optJSONArray("artist-credit")
                val recArtist = artistCredits?.optJSONObject(0)?.optString("name", "") ?: ""
                val releases = rec.optJSONArray("releases") ?: continue
                for (j in 0 until minOf(releases.length(), 3)) {
                    val rel = releases.optJSONObject(j) ?: continue
                    val mbid = rel.optString("id", "").trim()
                    if (mbid.isEmpty()) continue
                    val relTitle = rel.optString("title", "").ifBlank { rec.optString("title", "") }
                    list.add(
                        OnlineCoverCandidate(
                            title = relTitle,
                            artist = recArtist,
                            previewUrl = "https://coverartarchive.org/release/$mbid/front-250",
                            highResUrl = "https://coverartarchive.org/release/$mbid/front-500"
                        )
                    )
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    private suspend fun searchCoverArtArchive(query: String, limit: Int): List<OnlineCoverCandidate> {
        throttleMusicBrainz()
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://musicbrainz.org/ws/2/release/?query=$encoded&fmt=json&limit=$limit"
            val body = executeGet(url) ?: return emptyList()
            val releases = JSONObject(body).optJSONArray("releases") ?: return emptyList()
            val list = mutableListOf<OnlineCoverCandidate>()
            for (i in 0 until releases.length()) {
                val rel = releases.optJSONObject(i) ?: continue
                val mbid = rel.optString("id", "").trim()
                if (mbid.isEmpty()) continue
                val caa = rel.optJSONObject("cover-art-archive")
                if (caa != null && !caa.optBoolean("front", false)) continue
                val title = rel.optString("title", "")
                val artistCredits = rel.optJSONArray("artist-credit")
                val artist = artistCredits?.optJSONObject(0)?.optString("name", "") ?: ""
                list.add(
                    OnlineCoverCandidate(
                        title = title,
                        artist = artist,
                        previewUrl = "https://coverartarchive.org/release/$mbid/front-250",
                        highResUrl = "https://coverartarchive.org/release/$mbid/front-500"
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private suspend fun searchReleaseGroups(query: String, limit: Int): List<OnlineCoverCandidate> {
        throttleMusicBrainz()
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://musicbrainz.org/ws/2/release-group/?query=$encoded&fmt=json&limit=$limit"
            val body = executeGet(url) ?: return emptyList()
            val releaseGroups = JSONObject(body).optJSONArray("release-groups") ?: return emptyList()
            val list = mutableListOf<OnlineCoverCandidate>()
            for (i in 0 until releaseGroups.length()) {
                val rg = releaseGroups.optJSONObject(i) ?: continue
                val mbid = rg.optString("id", "").trim()
                if (mbid.isEmpty()) continue
                val title = rg.optString("title", "")
                val artistCredits = rg.optJSONArray("artist-credit")
                val artist = artistCredits?.optJSONObject(0)?.optString("name", "") ?: ""
                list.add(
                    OnlineCoverCandidate(
                        title = title,
                        artist = artist,
                        previewUrl = "https://coverartarchive.org/release-group/$mbid/front-250",
                        highResUrl = "https://coverartarchive.org/release-group/$mbid/front-500"
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SikRepMus/1.5.0 (https://github.com/Bryan1093/SikRepMus)")
            .header("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }

    private fun saveScaledJpeg(context: Context, songId: Long, rawBytes: ByteArray): Boolean {
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return false
        val scaled = scaleDownBitmap(decoded, MAX_COVER_DIMENSION)
        val outFile = customCoverFile(context, songId)
        val ok = runCatching {
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            true
        }.getOrDefault(false)

        if (scaled !== decoded) decoded.recycle()
        scaled.recycle()

        if (ok) {
            resolvedCoverCache[songId] = outFile
            _coverVersion.value++
        }
        return ok
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w.toFloat(), maxDim.toFloat() / h.toFloat())
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}

@Composable
fun rememberSongCoverModel(song: Song): Any? {
    val context = LocalContext.current
    val coverVersion by CoverArtManager.coverVersion.collectAsState()
    var model by remember(song.id, song.albumArtUri, coverVersion) {
        mutableStateOf(CoverArtManager.getCoverModel(context, song))
    }
    LaunchedEffect(song.id, coverVersion) {
        val extracted = CoverArtManager.ensureEmbeddedCoverExtracted(context, song)
        if (extracted != null) {
            model = extracted
        }
    }
    return model
}
