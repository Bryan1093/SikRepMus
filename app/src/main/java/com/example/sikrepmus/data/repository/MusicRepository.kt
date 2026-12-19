package com.example.sikrepmus.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.sikrepmus.data.local.dao.PlaylistDao
import com.example.sikrepmus.data.local.dao.SongDao
import com.example.sikrepmus.data.local.dao.FolderDao
import com.example.sikrepmus.data.local.entities.PlaylistEntity
import com.example.sikrepmus.data.local.entities.PlaylistSongCrossRef
import com.example.sikrepmus.data.local.entities.SongEntity
import com.example.sikrepmus.data.local.entities.FolderEntity
import com.example.sikrepmus.data.model.Song
import com.example.sikrepmus.util.normalizeGenre
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

enum class CoverSwipeAnimation(val id: String, val label: String, val isPro: Boolean = false) {
    DESCENSO("drop", "Descenso", false),
    DESLIZAR("slide", "Deslizar", false),
    SOBRE_DESLIZAR("overslide", "Sobre-deslizar", true),
    CASCADA("cascade", "Cascada", true),
    CUBO("cube", "Cubo 3D", true),
    ROTAR("rotate", "Rotar", true)
}

enum class ProgressBarStyle(val id: String, val label: String, val isPro: Boolean) {
    CLASSIC("classic", "Clásica", false),
    HIFI_BARS("hifi_bars", "Barras", true),
    SQUIGGLY("squiggly", "Ondulada", true),
    NEON_GLOW("neon_glow", "Neón Glow", true),
    LED_HIFI("led_hifi", "LED", true)
}

enum class AppFontSize(val id: String, val label: String, val scale: Float) {
    SMALL("small", "Pequeño", 0.90f),
    MEDIUM("medium", "Mediano", 1.0f),
    LARGE("large", "Grande", 1.14f)
}

class MusicRepository(
    private val context: Context,
    private val songDao: SongDao,
    private val folderDao: FolderDao,
    private val playlistDao: PlaylistDao? = null
) {

    private val settingsPrefs = context.applicationContext.getSharedPreferences(
        "sikrepmus_settings",
        Context.MODE_PRIVATE
    )

    private val metadataOverridesPrefs = context.applicationContext.getSharedPreferences(
        "sikrepmus_metadata_overrides",
        Context.MODE_PRIVATE
    )

    fun getMinDurationSec(): Int = settingsPrefs.getInt("min_duration_sec", 30)

    suspend fun setMinDurationSec(seconds: Int) {
        settingsPrefs.edit().putInt("min_duration_sec", seconds).apply()
        refreshSongs()
    }

    fun getHideLongTracks(): Boolean = settingsPrefs.getBoolean("hide_long_tracks", false)

    suspend fun setHideLongTracks(enabled: Boolean) {
        settingsPrefs.edit().putBoolean("hide_long_tracks", enabled).apply()
        refreshSongs()
    }

    fun getExcludedFolders(): Set<String> =
        settingsPrefs.getStringSet("excluded_folders", emptySet())?.toSet() ?: emptySet()

    suspend fun excludeFolder(folderPath: String) {
        val next = getExcludedFolders().toMutableSet()
        next.add(folderPath)
        settingsPrefs.edit().putStringSet("excluded_folders", next).apply()
        refreshSongs()
    }

    suspend fun restoreExcludedFolder(folderPath: String) {
        val next = getExcludedFolders().toMutableSet()
        next.remove(folderPath)
        settingsPrefs.edit().putStringSet("excluded_folders", next).apply()
        refreshSongs()
    }

    fun saveLastPlayback(songId: Long, positionMs: Long, queueIds: List<Long>) {
        settingsPrefs.edit()
            .putLong("last_song_id", songId)
            .putLong("last_position_ms", positionMs.coerceAtLeast(0L))
            .putString("last_queue_ids", queueIds.take(500).joinToString(","))
            .apply()
    }

    fun getLastSongId(): Long = settingsPrefs.getLong("last_song_id", -1L)

    fun getLastPositionMs(): Long = settingsPrefs.getLong("last_position_ms", 0L)

    fun getLastQueueIds(): List<Long> =
        settingsPrefs.getString("last_queue_ids", "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }

    fun getLastLibraryTab(): Int = settingsPrefs.getInt("last_library_tab", 0)

    fun setLastLibraryTab(tabIndex: Int) {
        settingsPrefs.edit().putInt("last_library_tab", tabIndex).apply()
    }

    fun getAutoResumeHeadset(): Boolean = settingsPrefs.getBoolean("auto_resume_headset", true)

    fun setAutoResumeHeadset(enabled: Boolean) {
        settingsPrefs.edit().putBoolean("auto_resume_headset", enabled).apply()
    }

    fun getOpenPlayerOnSelect(): Boolean = settingsPrefs.getBoolean("open_player_on_select", true)

    fun setOpenPlayerOnSelect(enabled: Boolean) {
        settingsPrefs.edit().putBoolean("open_player_on_select", enabled).apply()
    }

    fun getCoverSwipeAnimation(): CoverSwipeAnimation {
        val id = settingsPrefs.getString("cover_swipe_anim", CoverSwipeAnimation.DESCENSO.id)
        return CoverSwipeAnimation.entries.find { it.id == id } ?: CoverSwipeAnimation.DESCENSO
    }

    fun setCoverSwipeAnimation(anim: CoverSwipeAnimation) {
        settingsPrefs.edit().putString("cover_swipe_anim", anim.id).apply()
    }

    fun getBassHapticsEnabled(): Boolean = settingsPrefs.getBoolean("bass_haptics_enabled", false)

    fun setBassHapticsEnabled(enabled: Boolean) {
        settingsPrefs.edit().putBoolean("bass_haptics_enabled", enabled).apply()
    }

    fun getAppFontSize(): AppFontSize {
        val id = settingsPrefs.getString("app_font_size", AppFontSize.MEDIUM.id)
        return AppFontSize.entries.find { it.id == id } ?: AppFontSize.MEDIUM
    }

    fun setAppFontSize(size: AppFontSize) {
        settingsPrefs.edit().putString("app_font_size", size.id).apply()
    }

    fun getProgressBarStyle(): ProgressBarStyle {
        val id = settingsPrefs.getString("progress_bar_style", ProgressBarStyle.CLASSIC.id)
        return ProgressBarStyle.entries.find { it.id == id } ?: ProgressBarStyle.CLASSIC
    }

    fun setProgressBarStyle(style: ProgressBarStyle) {
        settingsPrefs.edit().putString("progress_bar_style", style.id).apply()
    }

    suspend fun updateSongMetadata(
        songId: Long,
        title: String,
        artist: String,
        album: String,
        genre: String?,
        year: Int,
        trackNumber: Int
    ) {
        val cleanTitle = title.trim().ifBlank { "Desconocido" }
        val cleanArtist = artist.trim().ifBlank { "Artista Desconocido" }
        val cleanAlbum = album.trim().ifBlank { "Álbum Desconocido" }
        val cleanGenre = genre?.trim()?.takeIf { it.isNotBlank() }
        metadataOverridesPrefs.edit()
            .putString("${songId}_title", cleanTitle)
            .putString("${songId}_artist", cleanArtist)
            .putString("${songId}_album", cleanAlbum)
            .putString("${songId}_genre", cleanGenre ?: "")
            .putInt("${songId}_year", year)
            .putInt("${songId}_track", trackNumber)
            .apply()
        songDao.updateMetadata(songId, cleanTitle, cleanArtist, cleanAlbum, cleanGenre, year, trackNumber)
    }

    fun getFavoriteArtists(): Set<String> =
        settingsPrefs.getStringSet("favorite_artists", emptySet())?.toSet() ?: emptySet()

    fun toggleFavoriteArtist(artist: String): Set<String> {
        val next = getFavoriteArtists().toMutableSet()
        if (!next.add(artist)) next.remove(artist)
        settingsPrefs.edit().putStringSet("favorite_artists", next).apply()
        return next
    }

    fun getFavoriteAlbums(): Set<String> =
        settingsPrefs.getStringSet("favorite_albums", emptySet())?.toSet() ?: emptySet()

    fun toggleFavoriteAlbum(album: String): Set<String> {
        val next = getFavoriteAlbums().toMutableSet()
        if (!next.add(album)) next.remove(album)
        settingsPrefs.edit().putStringSet("favorite_albums", next).apply()
        return next
    }

    fun getPlaylistsFlow(): Flow<List<PlaylistEntity>> {
        return playlistDao?.getAllPlaylists() ?: flowOf(emptyList())
    }

    fun getPlaylistSongRefsFlow(): Flow<List<PlaylistSongCrossRef>> {
        return playlistDao?.getAllPlaylistSongRefs() ?: flowOf(emptyList())
    }

    suspend fun createPlaylist(name: String): Long {
        val dao = playlistDao ?: return 0L
        return dao.createPlaylist(PlaylistEntity(name = name.trim()))
    }

    suspend fun deletePlaylist(playlistId: Long) {
        playlistDao?.clearPlaylistSongs(playlistId)
        playlistDao?.deletePlaylist(playlistId)
    }

    suspend fun addSongToPlaylist(playlistId: Long, songId: Long) {
        playlistDao?.addSongToPlaylist(PlaylistSongCrossRef(playlistId = playlistId, songId = songId))
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        playlistDao?.removeSongFromPlaylist(playlistId, songId)
    }

    fun getSongsFlow(): Flow<List<Song>> {
        return songDao.getAllSongs().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    suspend fun addFolder(uri: Uri) {
        folderDao.insertFolder(FolderEntity(uri.toString()))
        refreshSongs()
    }

    suspend fun setFavorite(songId: Long, isFavorite: Boolean) {
        songDao.setFavorite(songId, isFavorite)
    }

    suspend fun recordPlay(songId: Long) {
        songDao.recordPlay(songId, System.currentTimeMillis())
    }

    suspend fun deleteSongFromDb(songId: Long) {
        songDao.deleteSongsByIds(listOf(songId))
    }

    suspend fun refreshSongs() = withContext(Dispatchers.IO) {
        val selectedFolders = folderDao.getAllFolders().first()
        val existingById = songDao.getAllSongsOnce().associateBy { it.id }
        val songsFromDevice = mutableListOf<SongEntity>()

        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.MIME_TYPE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.Audio.Media.GENRE)
            projectionList.add(MediaStore.Audio.Media.DISC_NUMBER)
        }
        val projection = projectionList.toTypedArray()

        val selection = buildString {
            append("${MediaStore.Audio.Media.IS_MUSIC} != 0")
            append(" AND ${MediaStore.Audio.Media.IS_RINGTONE} == 0")
            append(" AND ${MediaStore.Audio.Media.IS_NOTIFICATION} == 0")
            append(" AND ${MediaStore.Audio.Media.IS_ALARM} == 0")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                append(" AND ${MediaStore.Audio.Media.IS_RECORDING} == 0")
            }
        }

        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            null
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val dateAddedColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val trackColumn = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val yearColumn = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
            val mimeTypeColumn = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
            val genreColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else -1
            val discColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.DISC_NUMBER)
            } else -1

            while (cursor.moveToNext()) {
                val path = cursor.getString(dataColumn) ?: ""
                if (isVoiceOrSystemRecording(path)) continue
                val parentDir = java.io.File(path).parent ?: ""
                val excluded = getExcludedFolders()
                if (excluded.contains(parentDir)) continue

                if (selectedFolders.isNotEmpty()) {
                    val isInsideSelectedFolder = selectedFolders.any { folder ->
                        path.contains(folder.uri.split(":").last(), ignoreCase = true)
                    }
                    if (!isInsideSelectedFolder) continue
                }

                val id = cursor.getLong(idColumn)
                val title = cursor.getString(titleColumn) ?: "Desconocido"
                val artist = cursor.getString(artistColumn) ?: "Artista Desconocido"
                val album = cursor.getString(albumColumn) ?: "Álbum Desconocido"
                val duration = cursor.getLong(durationColumn)
                val minDurationMs = getMinDurationSec() * 1000L
                if (minDurationMs > 0L && (duration <= 0L || duration < minDurationMs)) continue
                val albumId = cursor.getLong(albumIdColumn)
                val dateAdded = cursor.getLong(dateAddedColumn)
                val trackNumber = if (trackColumn >= 0) cursor.getInt(trackColumn) else 0
                val year = if (yearColumn >= 0) cursor.getInt(yearColumn) else 0
                val mimeType = if (mimeTypeColumn >= 0) cursor.getString(mimeTypeColumn) ?: "" else ""
                val rawGenre = if (genreColumn >= 0) cursor.getString(genreColumn)?.takeIf { it.isNotBlank() } else null
                val genre = rawGenre?.let { normalizeGenre(it) }
                val discNumber = if (discColumn >= 0) cursor.getInt(discColumn) else 0

                val existing = existingById[id]
                val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                val albumArtUri = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId).toString()

                val hasOverride = metadataOverridesPrefs.contains("${id}_title")
                val finalTitle = if (hasOverride) metadataOverridesPrefs.getString("${id}_title", title) ?: title else title
                val finalArtist = if (hasOverride) metadataOverridesPrefs.getString("${id}_artist", artist) ?: artist else artist
                val finalAlbum = if (hasOverride) metadataOverridesPrefs.getString("${id}_album", album) ?: album else album
                val overrideGenre = if (hasOverride) metadataOverridesPrefs.getString("${id}_genre", "")?.takeIf { it.isNotBlank() } else null
                val finalYear = if (hasOverride) metadataOverridesPrefs.getInt("${id}_year", year) else year
                val finalTrack = if (hasOverride) metadataOverridesPrefs.getInt("${id}_track", trackNumber) else trackNumber

                songsFromDevice.add(
                    SongEntity(
                        id = id,
                        title = finalTitle,
                        artist = finalArtist,
                        album = finalAlbum,
                        duration = duration,
                        contentUri = contentUri,
                        albumArtUri = albumArtUri,
                        isFavorite = existing?.isFavorite ?: false,
                        lastPlayed = existing?.lastPlayed ?: 0L,
                        genre = overrideGenre ?: genre ?: existing?.genre,
                        dateAdded = dateAdded,
                        path = path,
                        playCount = existing?.playCount ?: 0,
                        trackNumber = finalTrack,
                        discNumber = discNumber,
                        year = finalYear,
                        mimeType = mimeType
                    )
                )
            }
        }

        if (songsFromDevice.isEmpty()) {
            songDao.deleteAllSongs()
        } else {
            songDao.insertSongs(songsFromDevice)
            val newIds = songsFromDevice.map { it.id }.toSet()
            val removedIds = (existingById.keys - newIds).toList()
            removedIds.chunked(500).forEach { chunk ->
                songDao.deleteSongsByIds(chunk)
            }
        }
    }

    private fun isVoiceOrSystemRecording(path: String): Boolean {
        val p = path.lowercase()
        if (p.endsWith(".amr") || p.endsWith(".3gp") || p.endsWith(".awb") || p.endsWith(".qcp")) {
            return true
        }
        if (p.endsWith(".opus") && (p.contains("whatsapp") || p.contains("voice") || p.contains("ptt-"))) {
            return true
        }
        val blockedFolders = listOf(
            "whatsapp voice notes",
            "whatsapp audio",
            "sound_recorder",
            "voice_recorder",
            "voicerecorder",
            "callrecordings",
            "call_rec",
            "/call/",
            "/recordings/",
            "/ringtones/",
            "/notifications/",
            "/alarms/"
        )
        return blockedFolders.any { p.contains(it) }
    }

    private fun SongEntity.toDomain(): Song {
        return Song(
            id = id,
            title = title,
            artist = artist,
            album = album,
            duration = duration,
            contentUri = Uri.parse(contentUri),
            albumArtUri = albumArtUri?.let { Uri.parse(it) },
            genre = genre,
            dateAdded = dateAdded,
            path = path,
            playCount = playCount,
            lastPlayed = lastPlayed,
            trackNumber = trackNumber,
            discNumber = discNumber,
            year = year,
            mimeType = mimeType,
            isFavorite = isFavorite
        )
    }
}
