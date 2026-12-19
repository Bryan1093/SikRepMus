package com.example.sikrepmus.ui.viewmodel

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.sikrepmus.data.local.dao.FolderDao
import com.example.sikrepmus.data.local.entities.FolderEntity
import com.example.sikrepmus.data.local.entities.PlaylistEntity
import com.example.sikrepmus.data.model.Song
import com.example.sikrepmus.data.repository.AppFontSize
import com.example.sikrepmus.data.repository.CoverSwipeAnimation
import com.example.sikrepmus.data.repository.MusicRepository
import com.example.sikrepmus.data.repository.ProgressBarStyle
import com.example.sikrepmus.playback.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SortOrder(val label: String) {
    TITLE_ASC("Título A–Z"),
    RECENT("Agregado recientemente"),
    ARTIST("Artista"),
    MOST_PLAYED("Más escuchadas"),
    YEAR("Año")
}

data class PlaylistWithSongs(
    val playlist: PlaylistEntity,
    val songs: List<Song>
)

class MusicViewModel(
    private val repository: MusicRepository,
    private val folderDao: FolderDao
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.TITLE_ASC)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _minDurationSec = MutableStateFlow(repository.getMinDurationSec())
    val minDurationSec: StateFlow<Int> = _minDurationSec.asStateFlow()

    private val _hideLongTracks = MutableStateFlow(repository.getHideLongTracks())
    val hideLongTracks: StateFlow<Boolean> = _hideLongTracks.asStateFlow()

    private val _excludedFolders = MutableStateFlow(repository.getExcludedFolders())
    val excludedFolders: StateFlow<Set<String>> = _excludedFolders.asStateFlow()

    private val _autoResumeHeadset = MutableStateFlow(repository.getAutoResumeHeadset())
    val autoResumeHeadset: StateFlow<Boolean> = _autoResumeHeadset.asStateFlow()

    private val _openPlayerOnSelect = MutableStateFlow(repository.getOpenPlayerOnSelect())
    val openPlayerOnSelect: StateFlow<Boolean> = _openPlayerOnSelect.asStateFlow()

    private val _coverSwipeAnimation = MutableStateFlow(repository.getCoverSwipeAnimation())
    val coverSwipeAnimation: StateFlow<CoverSwipeAnimation> = _coverSwipeAnimation.asStateFlow()

    private val _bassHapticsEnabled = MutableStateFlow(repository.getBassHapticsEnabled())
    val bassHapticsEnabled: StateFlow<Boolean> = _bassHapticsEnabled.asStateFlow()

    private val _appFontSize = MutableStateFlow(repository.getAppFontSize())
    val appFontSize: StateFlow<AppFontSize> = _appFontSize.asStateFlow()

    private val _progressBarStyle = MutableStateFlow(repository.getProgressBarStyle())
    val progressBarStyle: StateFlow<ProgressBarStyle> = _progressBarStyle.asStateFlow()

    private val _playbackEventMessage = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val playbackEventMessage: SharedFlow<String> = _playbackEventMessage.asSharedFlow()

    private var activeQueueIsPlaylist = false

    private val _favoriteArtists = MutableStateFlow(repository.getFavoriteArtists())
    val favoriteArtists: StateFlow<Set<String>> = _favoriteArtists.asStateFlow()

    private val _favoriteAlbums = MutableStateFlow(repository.getFavoriteAlbums())
    val favoriteAlbums: StateFlow<Set<String>> = _favoriteAlbums.asStateFlow()

    private var unshuffledQueue: List<Song> = emptyList()

    private var hasRestoredPlayback = false

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    private val _sleepTimerRemainingMs = MutableStateFlow<Long?>(null)
    val sleepTimerRemainingMs: StateFlow<Long?> = _sleepTimerRemainingMs.asStateFlow()
    private var sleepTimerJob: Job? = null

    val songs: StateFlow<List<Song>> = repository.getSongsFlow()
        .combine(_sortOrder) { list, order ->
            when (order) {
                SortOrder.TITLE_ASC -> list.sortedBy { it.title.lowercase() }
                SortOrder.RECENT -> list.sortedByDescending { it.dateAdded }
                SortOrder.ARTIST -> list.sortedBy { it.artist.lowercase() }
                SortOrder.MOST_PLAYED -> list.sortedByDescending { it.playCount }
                SortOrder.YEAR -> list.sortedByDescending { it.year }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val playlists: StateFlow<List<PlaylistWithSongs>> = combine(
        repository.getPlaylistsFlow(),
        repository.getPlaylistSongRefsFlow(),
        repository.getSongsFlow()
    ) { playlistEntities, refs, allSongs ->
        val songsById = allSongs.associateBy { it.id }
        val refsByPlaylist = refs.groupBy { it.playlistId }
        playlistEntities.map { pl ->
            val plSongs = refsByPlaylist[pl.id].orEmpty().mapNotNull { songsById[it.songId] }
            PlaylistWithSongs(playlist = pl, songs = plSongs)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val searchResults: StateFlow<List<Song>> = repository.getSongsFlow()
        .combine(_searchQuery) { allSongs, query ->
            if (query.isBlank()) emptyList()
            else allSongs.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true) ||
                    it.album.contains(query, ignoreCase = true) ||
                    (it.genre?.contains(query, ignoreCase = true) == true)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val folders: StateFlow<List<FolderEntity>> = folderDao.getAllFolders()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    
    var currentSong = mutableStateOf<Song?>(null)
    var isPlaying = mutableStateOf(false)
    var currentPosition = mutableLongStateOf(0L)
    var totalDuration = mutableLongStateOf(0L)
    
    // Shuffle and Repeat states
    var isShuffleModeEnabled = mutableStateOf(false)
    var repeatMode = mutableIntStateOf(Player.REPEAT_MODE_OFF)

    fun initController(context: Context) {
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture?.addListener({
            mediaController = controllerFuture?.get()
            mediaController?.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                    isPlaying.value = isPlayingNow
                    if (isPlayingNow) {
                        startProgressTracker()
                    } else {
                        progressTrackerJob?.cancel()
                        persistCurrentPlayback()
                    }
                }
                
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        updateDuration()
                    } else if (playbackState == Player.STATE_ENDED &&
                        repeatMode.intValue == Player.REPEAT_MODE_OFF &&
                        _queue.value.isNotEmpty()
                    ) {
                        _playbackEventMessage.tryEmit(
                            if (activeQueueIsPlaylist) "Fin de la playlist" else "Fin de la cola"
                        )
                    }
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val songId = mediaItem?.mediaId?.toLongOrNull()
                    val songFromList = songs.value.find { it.id == songId }
                    
                    if (songFromList != null) {
                        currentSong.value = songFromList
                    }
                    currentPosition.longValue = mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L
                    updateDuration()
                    persistCurrentPlayback()
                }
                
                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int
                ) {
                    currentPosition.longValue = mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L
                    updateDuration()
                }

                override fun onRepeatModeChanged(newRepeatMode: Int) {
                    repeatMode.intValue = newRepeatMode
                }
            })
            // Sync initial state
            val ctrl = mediaController
            if (ctrl != null) {
                repeatMode.intValue = ctrl.repeatMode
                val playingNow = ctrl.isPlaying
                isPlaying.value = playingNow
                if (playingNow) {
                    currentPosition.longValue = ctrl.currentPosition.coerceAtLeast(0L)
                    updateDuration()
                    startProgressTracker()
                }
            }
            tryRestorePlayback()
        }, MoreExecutors.directExecutor())

        viewModelScope.launch {
            songs.collect { list ->
                if (list.isNotEmpty()) {
                    tryRestorePlayback()
                }
            }
        }
    }

    private fun tryRestorePlayback() {
        if (hasRestoredPlayback) return
        val controller = mediaController ?: return
        val allSongs = songs.value
        if (allSongs.isEmpty()) return
        hasRestoredPlayback = true

        if (controller.mediaItemCount > 0) {
            syncQueueFromController()
            val curId = controller.currentMediaItem?.mediaId?.toLongOrNull()
            allSongs.find { it.id == curId }?.let {
                currentSong.value = it
                currentPosition.longValue = controller.currentPosition.coerceAtLeast(0L)
                updateDuration()
            }
            val playingNow = controller.isPlaying
            isPlaying.value = playingNow
            if (playingNow) {
                startProgressTracker()
            }
            return
        }

        val lastSongId = repository.getLastSongId()
        if (lastSongId < 0L) return
        val songsById = allSongs.associateBy { it.id }
        val targetSong = songsById[lastSongId] ?: return
        val lastPos = repository.getLastPositionMs().coerceIn(0L, targetSong.duration.coerceAtLeast(0L))
        val restoredQueue = repository.getLastQueueIds().mapNotNull { songsById[it] }
            .let { if (it.contains(targetSong)) it else listOf(targetSong) }

        val idx = restoredQueue.indexOf(targetSong).coerceAtLeast(0)
        controller.setMediaItems(restoredQueue.map { it.toMediaItem() })
        controller.seekTo(idx, lastPos)
        controller.prepare()

        currentSong.value = targetSong
        currentPosition.longValue = lastPos
        totalDuration.longValue = targetSong.duration
        _queue.value = restoredQueue
    }

    private fun persistCurrentPlayback() {
        val song = currentSong.value ?: return
        val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: currentPosition.longValue
        val qIds = _queue.value.map { it.id }
        repository.saveLastPlayback(song.id, pos, qIds)
    }

    private fun updateDuration() {
        val duration = mediaController?.duration ?: 0L
        if (duration > 0) {
            totalDuration.longValue = duration
        } else {
            currentSong.value?.let {
                totalDuration.longValue = it.duration
            }
        }
    }

    private var progressTrackerJob: Job? = null

    private fun startProgressTracker() {
        progressTrackerJob?.cancel()
        progressTrackerJob = viewModelScope.launch {
            var tick = 0
            while (isPlaying.value) {
                currentPosition.longValue = mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L
                tick++
                if (tick >= 20) {
                    tick = 0
                    persistCurrentPlayback()
                }
                delay(100)
            }
        }
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        val nextShuffle = !isShuffleModeEnabled.value
        isShuffleModeEnabled.value = nextShuffle
        controller.shuffleModeEnabled = false

        val currentList = _queue.value
        if (currentList.isEmpty()) return
        val cur = currentSong.value ?: currentList.firstOrNull() ?: return
        val curIdx = controller.currentMediaItemIndex

        if (nextShuffle) {
            unshuffledQueue = currentList
            val rest = currentList.filter { it.id != cur.id }.shuffled()
            val newQueue = listOf(cur) + rest
            if (curIdx in 0 until controller.mediaItemCount) {
                if (curIdx + 1 < controller.mediaItemCount) {
                    controller.removeMediaItems(curIdx + 1, controller.mediaItemCount)
                }
                if (curIdx > 0) {
                    controller.removeMediaItems(0, curIdx)
                }
                if (rest.isNotEmpty()) {
                    controller.addMediaItems(rest.map { it.toMediaItem() })
                }
            }
            _queue.value = newQueue
            persistCurrentPlayback()
        } else {
            val baseList = if (unshuffledQueue.isNotEmpty() && unshuffledQueue.any { it.id == cur.id }) {
                unshuffledQueue
            } else {
                currentList
            }
            val targetIdx = baseList.indexOfFirst { it.id == cur.id }.coerceAtLeast(0)
            if (curIdx in 0 until controller.mediaItemCount) {
                if (curIdx + 1 < controller.mediaItemCount) {
                    controller.removeMediaItems(curIdx + 1, controller.mediaItemCount)
                }
                if (curIdx > 0) {
                    controller.removeMediaItems(0, curIdx)
                }
                val before = baseList.subList(0, targetIdx).map { it.toMediaItem() }
                val after = baseList.subList(targetIdx + 1, baseList.size).map { it.toMediaItem() }
                if (before.isNotEmpty()) {
                    controller.addMediaItems(0, before)
                }
                if (after.isNotEmpty()) {
                    controller.addMediaItems(after)
                }
            }
            _queue.value = baseList
            persistCurrentPlayback()
        }
    }

    fun toggleRepeatMode() {
        val controller = mediaController ?: return
        val nextMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_OFF
        }
        controller.repeatMode = nextMode
    }

    fun onSearchQueryChange(newQuery: String) {
        _searchQuery.value = newQuery
    }

    fun toggleFavoriteArtist(artist: String) {
        _favoriteArtists.value = repository.toggleFavoriteArtist(artist)
    }

    fun toggleFavoriteAlbum(album: String) {
        _favoriteAlbums.value = repository.toggleFavoriteAlbum(album)
    }

    fun setSongsFavorite(songIds: List<Long>, favorite: Boolean) {
        if (songIds.isEmpty()) return
        viewModelScope.launch {
            songIds.forEach { id -> repository.setFavorite(id, favorite) }
        }
        currentSong.value?.let { cur ->
            if (cur.id in songIds) {
                currentSong.value = cur.copy(isFavorite = favorite)
            }
        }
    }

    fun addSongsToPlaylist(playlistId: Long, songIds: List<Long>) {
        if (songIds.isEmpty()) return
        viewModelScope.launch {
            songIds.forEach { id -> repository.addSongToPlaylist(playlistId, id) }
        }
    }

    fun createPlaylistWithSongs(name: String, songIds: List<Long>) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.createPlaylist(name)
            if (id > 0L) {
                songIds.forEach { songId -> repository.addSongToPlaylist(id, songId) }
            }
        }
    }

    fun toggleFavorite(song: Song) {
        val newValue = !song.isFavorite
        viewModelScope.launch {
            repository.setFavorite(song.id, newValue)
        }
        if (currentSong.value?.id == song.id) {
            currentSong.value = currentSong.value?.copy(isFavorite = newValue)
        }
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun setMinDurationSec(seconds: Int) {
        _minDurationSec.value = seconds
        viewModelScope.launch {
            repository.setMinDurationSec(seconds)
        }
    }

    fun setHideLongTracks(enabled: Boolean) {
        _hideLongTracks.value = enabled
        viewModelScope.launch {
            repository.setHideLongTracks(enabled)
        }
    }

    fun excludeFolder(folderPath: String) {
        viewModelScope.launch {
            repository.excludeFolder(folderPath)
            _excludedFolders.value = repository.getExcludedFolders()
        }
    }

    fun restoreExcludedFolder(folderPath: String) {
        viewModelScope.launch {
            repository.restoreExcludedFolder(folderPath)
            _excludedFolders.value = repository.getExcludedFolders()
        }
    }

    fun getLastLibraryTab(): Int = repository.getLastLibraryTab()

    fun setLastLibraryTab(tabIndex: Int) {
        repository.setLastLibraryTab(tabIndex)
    }

    fun setAutoResumeHeadset(enabled: Boolean) {
        _autoResumeHeadset.value = enabled
        repository.setAutoResumeHeadset(enabled)
    }

    fun setOpenPlayerOnSelect(enabled: Boolean) {
        _openPlayerOnSelect.value = enabled
        repository.setOpenPlayerOnSelect(enabled)
    }

    fun setCoverSwipeAnimation(anim: CoverSwipeAnimation) {
        _coverSwipeAnimation.value = anim
        repository.setCoverSwipeAnimation(anim)
    }

    fun setBassHapticsEnabled(enabled: Boolean) {
        _bassHapticsEnabled.value = enabled
        repository.setBassHapticsEnabled(enabled)
    }

    fun setAppFontSize(size: AppFontSize) {
        _appFontSize.value = size
        repository.setAppFontSize(size)
    }

    fun setProgressBarStyle(style: ProgressBarStyle) {
        _progressBarStyle.value = style
        repository.setProgressBarStyle(style)
    }

    fun setQueueSourceIsPlaylist(isPlaylist: Boolean) {
        activeQueueIsPlaylist = isPlaylist
    }

    fun updateSongMetadata(
        songId: Long,
        title: String,
        artist: String,
        album: String,
        genre: String?,
        year: Int,
        trackNumber: Int
    ) {
        viewModelScope.launch {
            repository.updateSongMetadata(songId, title, artist, album, genre, year, trackNumber)
        }
        currentSong.value?.let { cur ->
            if (cur.id == songId) {
                currentSong.value = cur.copy(
                    title = title.trim().ifBlank { cur.title },
                    artist = artist.trim().ifBlank { cur.artist },
                    album = album.trim().ifBlank { cur.album },
                    genre = genre?.trim()?.takeIf { it.isNotBlank() },
                    year = year,
                    trackNumber = trackNumber
                )
            }
        }
    }

    fun createPlaylist(name: String, initialSongId: Long? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.createPlaylist(name)
            if (initialSongId != null && id > 0L) {
                repository.addSongToPlaylist(id, initialSongId)
            }
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
        }
    }

    fun addSongToPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, songId)
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            repository.removeSongFromPlaylist(playlistId, songId)
        }
    }

    private fun Song.toMediaItem(): MediaItem {
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(contentUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(albumArtUri)
                    .build()
            )
            .build()
    }

    private fun syncQueueFromController() {
        val controller = mediaController ?: return
        val songsById = songs.value.associateBy { it.id }
        val result = mutableListOf<Song>()
        for (i in 0 until controller.mediaItemCount) {
            val id = controller.getMediaItemAt(i).mediaId.toLongOrNull() ?: continue
            songsById[id]?.let { result.add(it) }
        }
        _queue.value = result
    }

    fun playSong(song: Song) {
        playSongList(songs.value, song, shuffle = false)
    }

    fun playListInOrder(list: List<Song>) {
        if (list.isEmpty()) return
        playSongList(list, list.first(), shuffle = false)
    }

    fun shuffleList(list: List<Song>) {
        if (list.isEmpty()) return
        unshuffledQueue = list
        val shuffled = list.shuffled()
        playSongListInternal(shuffled, shuffled.first(), shuffle = true, keepUnshuffled = true)
    }

    fun playSongList(list: List<Song>, startSong: Song, shuffle: Boolean? = null) {
        playSongListInternal(list, startSong, shuffle, keepUnshuffled = false)
    }

    private fun playSongListInternal(
        list: List<Song>,
        startSong: Song,
        shuffle: Boolean? = null,
        keepUnshuffled: Boolean = false
    ) {
        val controller = mediaController ?: return
        val effectiveList = if (list.contains(startSong)) list else listOf(startSong)
        val useShuffle = shuffle ?: isShuffleModeEnabled.value
        isShuffleModeEnabled.value = useShuffle
        controller.shuffleModeEnabled = false

        val finalQueue = if (useShuffle) {
            if (!keepUnshuffled) {
                unshuffledQueue = effectiveList
                listOf(startSong) + effectiveList.filter { it.id != startSong.id }.shuffled()
            } else {
                effectiveList
            }
        } else {
            unshuffledQueue = effectiveList
            effectiveList
        }

        val index = finalQueue.indexOfFirst { it.id == startSong.id }.coerceAtLeast(0)
        controller.setMediaItems(finalQueue.map { it.toMediaItem() })
        controller.seekTo(index, 0)
        controller.prepare()
        controller.play()

        currentSong.value = startSong
        currentPosition.longValue = 0L
        totalDuration.longValue = startSong.duration
        _queue.value = finalQueue
        persistCurrentPlayback()
        viewModelScope.launch {
            repository.recordPlay(startSong.id)
        }
    }

    fun playNextInQueue(song: Song) {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) {
            playSongList(listOf(song), song)
            return
        }
        val insertIndex = (controller.currentMediaItemIndex + 1).coerceIn(0, controller.mediaItemCount)
        controller.addMediaItem(insertIndex, song.toMediaItem())
        syncQueueFromController()
    }

    fun addToQueue(song: Song) {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) {
            playSongList(listOf(song), song)
            return
        }
        controller.addMediaItem(song.toMediaItem())
        syncQueueFromController()
    }

    fun playQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index in 0 until controller.mediaItemCount) {
            controller.seekTo(index, 0)
            controller.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val controller = mediaController ?: return
        if (index in 0 until controller.mediaItemCount) {
            controller.removeMediaItem(index)
            syncQueueFromController()
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val controller = mediaController ?: return
        if (fromIndex in 0 until controller.mediaItemCount && toIndex in 0 until controller.mediaItemCount && fromIndex != toIndex) {
            controller.moveMediaItem(fromIndex, toIndex)
            syncQueueFromController()
        }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        val totalMs = minutes * 60_000L
        _sleepTimerRemainingMs.value = totalMs
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalMs
            while (remaining > 0L) {
                delay(500L)
                remaining = (remaining - 500L).coerceAtLeast(0L)
                _sleepTimerRemainingMs.value = remaining
                if (remaining <= 5000L) {
                    mediaController?.volume = (remaining / 5000f).coerceIn(0f, 1f)
                }
            }
            mediaController?.pause()
            mediaController?.volume = 1f
            _sleepTimerRemainingMs.value = null
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        mediaController?.volume = 1f
        _sleepTimerRemainingMs.value = null
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) controller.pause() else controller.play()
    }

    fun seekTo(position: Long) {
        val safePos = position.coerceAtLeast(0L)
        currentPosition.longValue = safePos
        mediaController?.seekTo(safePos)
        persistCurrentPlayback()
    }

    fun playNext() {
        mediaController?.seekToNext()
    }

    fun playPrevious() {
        mediaController?.seekToPrevious()
    }

    fun onSongDeleted(song: Song) {
        if (currentSong.value?.id == song.id) {
            if (songs.value.size > 1) {
                playNext()
            } else {
                mediaController?.stop()
                currentSong.value = null
                isPlaying.value = false
            }
        }
        viewModelScope.launch {
            repository.deleteSongFromDb(song.id)
        }
    }

    fun addFolder(uri: Uri) {
        viewModelScope.launch {
            repository.addFolder(uri)
        }
    }

    fun removeFolder(folder: FolderEntity) {
        viewModelScope.launch {
            folderDao.deleteFolder(folder)
            repository.refreshSongs()
        }
    }

    fun refreshSongs() {
        viewModelScope.launch {
            repository.refreshSongs()
        }
    }

    override fun onCleared() {
        persistCurrentPlayback()
        super.onCleared()
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }

    class Factory(
        private val repository: MusicRepository,
        private val folderDao: FolderDao
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(MusicViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return MusicViewModel(repository, folderDao) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
