package com.example.sikrepmus

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.sikrepmus.billing.ProManager
import com.example.sikrepmus.data.local.AppDatabase
import com.example.sikrepmus.data.model.Song
import com.example.sikrepmus.data.repository.MusicRepository
import com.example.sikrepmus.playback.AudioEffectsHolder
import com.example.sikrepmus.playback.AudioVisualizerBus
import com.example.sikrepmus.ui.components.ProUpgradeDialog
import com.example.sikrepmus.ui.theme.AppThemeManager
import com.example.sikrepmus.ui.theme.AppVisualTheme
import com.example.sikrepmus.ui.theme.ChristmasAtmosphereOverlay
import com.example.sikrepmus.ui.theme.HairlineBorder
import com.example.sikrepmus.ui.theme.ObsidianBg
import com.example.sikrepmus.ui.theme.SikRepMusTheme
import com.example.sikrepmus.ui.theme.rememberArtworkColors
import com.example.sikrepmus.ui.viewmodel.MusicViewModel
import com.example.sikrepmus.ui.screens.*
import com.example.sikrepmus.util.rememberSongCoverModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AudioEffectsHolder.init(applicationContext)
        AppThemeManager.init(applicationContext)
        ProManager.init(applicationContext)

        val database = AppDatabase.getDatabase(this)
        val repository = MusicRepository(
            this,
            database.songDao(),
            database.folderDao(),
            database.playlistDao()
        )
        val viewModelFactory = MusicViewModel.Factory(repository, database.folderDao())

        enableEdgeToEdge()
        setContent {
            val viewModel: MusicViewModel = viewModel(factory = viewModelFactory)
            val currentSong by viewModel.currentSong
            val activeCoverModel = currentSong?.let { rememberSongCoverModel(it) }
            val artworkColors = rememberArtworkColors(activeCoverModel)
            val activeTheme by AppThemeManager.theme.collectAsState()
            val resolvedAccent = AppThemeManager.resolveAccent(activeTheme, artworkColors.accent)
            val isPro by ProManager.isPro.collectAsState()
            val isChristmasTheme = activeTheme == AppVisualTheme.CHRISTMAS &&
                AppThemeManager.isChristmasSeason() &&
                isPro
            val appFontSize by viewModel.appFontSize.collectAsState()
            val coverSwipeAnimation by viewModel.coverSwipeAnimation.collectAsState()
            val progressBarStyle by viewModel.progressBarStyle.collectAsState()
            val bassHapticsEnabled by viewModel.bassHapticsEnabled.collectAsState()
            val baseDensity = LocalDensity.current
            var showProUpgrade by remember { mutableStateOf(false) }

            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * appFontSize.scale)
            ) {
            SikRepMusTheme(accentColor = resolvedAccent) {
                val songs by viewModel.songs.collectAsState()
                val playlists by viewModel.playlists.collectAsState()
                val sortOrder by viewModel.sortOrder.collectAsState()
                val queue by viewModel.queue.collectAsState()
                val sleepTimerRemainingMs by viewModel.sleepTimerRemainingMs.collectAsState()
                val searchQuery by viewModel.searchQuery.collectAsState()
                val searchResults by viewModel.searchResults.collectAsState()
                val favoriteArtists by viewModel.favoriteArtists.collectAsState()
                val favoriteAlbums by viewModel.favoriteAlbums.collectAsState()
                val openPlayerOnSelect by viewModel.openPlayerOnSelect.collectAsState()
                val hideLongTracks by viewModel.hideLongTracks.collectAsState()
                val isPlaying by viewModel.isPlaying
                val currentPosition by viewModel.currentPosition
                val totalDuration by viewModel.totalDuration
                val isShuffleEnabled by viewModel.isShuffleModeEnabled
                val repeatMode by viewModel.repeatMode

                var selectedTab by remember { mutableIntStateOf(0) }
                var isNowPlayingVisible by remember { mutableStateOf(false) }

                // Estados para navegación profunda desde el reproductor
                var libSubScreen by remember { mutableStateOf("Main") }
                var libFilterType by remember { mutableStateOf<String?>(null) }
                var libFilterValue by remember { mutableStateOf<String?>(null) }
                var infoDialogSong by remember { mutableStateOf<Song?>(null) }
                var playlistPickerSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
                var newPlaylistInPicker by remember { mutableStateOf("") }
                var pendingDeleteSong by remember { mutableStateOf<Song?>(null) }
                var legacyDeleteDialogSong by remember { mutableStateOf<Song?>(null) }
                var playbackBannerText by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(Unit) {
                    viewModel.playbackEventMessage.collect { msg ->
                        playbackBannerText = msg
                    }
                }
                LaunchedEffect(playbackBannerText) {
                    if (playbackBannerText != null) {
                        kotlinx.coroutines.delay(2600)
                        playbackBannerText = null
                    }
                }

                val deleteLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    if (result.resultCode == RESULT_OK) {
                        pendingDeleteSong?.let { deleted ->
                            viewModel.onSongDeleted(deleted)
                            Toast.makeText(this@MainActivity, "Canción eliminada", Toast.LENGTH_SHORT).show()
                        }
                    }
                    pendingDeleteSong = null
                }

                fun requestDeleteSong(song: Song) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        try {
                            pendingDeleteSong = song
                            val pendingIntent = MediaStore.createDeleteRequest(
                                contentResolver,
                                listOf(song.contentUri)
                            )
                            deleteLauncher.launch(
                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                            )
                        } catch (_: Exception) {
                            pendingDeleteSong = null
                            Toast.makeText(this@MainActivity, "No se pudo eliminar la canción", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        legacyDeleteDialogSong = song
                    }
                }

                // Launcher para seleccionar carpeta (SAF)
                val folderLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    uri?.let {
                        contentResolver.takePersistableUriPermission(
                            it,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                        viewModel.addFolder(it)
                    }
                }

                val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Manifest.permission.READ_MEDIA_AUDIO
                } else {
                    Manifest.permission.READ_EXTERNAL_STORAGE
                }

                val permissionsToRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    arrayOf(
                        Manifest.permission.READ_MEDIA_AUDIO,
                        Manifest.permission.POST_NOTIFICATIONS
                    )
                } else {
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    if (results[audioPermission] == true) {
                        viewModel.refreshSongs()
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.initController(this@MainActivity)
                    val audioGranted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        audioPermission
                    ) == PackageManager.PERMISSION_GRANTED
                    val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                    } else true

                    if (audioGranted) {
                        viewModel.refreshSongs()
                    }
                    if (!audioGranted || !notifGranted) {
                        permissionLauncher.launch(permissionsToRequest)
                    }
                }

                infoDialogSong?.let { song ->
                    SongInfoDialog(
                        song = song,
                        onDismiss = { infoDialogSong = null },
                        onSaveMetadata = { title, artist, album, genre, year, trackNumber ->
                            viewModel.updateSongMetadata(song.id, title, artist, album, genre, year, trackNumber)
                            infoDialogSong = song.copy(
                                title = title.ifBlank { song.title },
                                artist = artist.ifBlank { song.artist },
                                album = album.ifBlank { song.album },
                                genre = genre.ifBlank { null },
                                year = year,
                                trackNumber = trackNumber
                            )
                            Toast.makeText(this@MainActivity, "Información guardada", Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                if (showProUpgrade) {
                    ProUpgradeDialog(
                        isPro = isPro,
                        onDismiss = { showProUpgrade = false }
                    )
                }

                if (playlistPickerSongs.isNotEmpty()) {
                    val pickerSongs = playlistPickerSongs
                    AlertDialog(
                        onDismissRequest = { playlistPickerSongs = emptyList() },
                        title = {
                            Text(
                                if (pickerSongs.size == 1) "Agregar a playlist"
                                else "Agregar ${pickerSongs.size} canciones a playlist"
                            )
                        },
                        text = {
                            Column {
                                OutlinedTextField(
                                    value = newPlaylistInPicker,
                                    onValueChange = { newPlaylistInPicker = it },
                                    label = { Text("Nueva playlist") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (playlists.isNotEmpty()) {
                                    LazyColumn(modifier = Modifier.padding(top = 12.dp)) {
                                        items(playlists) { item ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        viewModel.addSongsToPlaylist(item.playlist.id, pickerSongs.map { it.id })
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            "Agregado a ${item.playlist.name}",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                        playlistPickerSongs = emptyList()
                                                    }
                                                    .padding(vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Rounded.PlaylistPlay,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(item.playlist.name)
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    if (newPlaylistInPicker.isNotBlank()) {
                                        val name = newPlaylistInPicker.trim()
                                        viewModel.createPlaylistWithSongs(name, pickerSongs.map { it.id })
                                        newPlaylistInPicker = ""
                                        playlistPickerSongs = emptyList()
                                        Toast.makeText(this@MainActivity, "Playlist \"$name\" creada", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Text("Crear y agregar")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { playlistPickerSongs = emptyList() }) {
                                Text("Cerrar")
                            }
                        }
                    )
                }

                legacyDeleteDialogSong?.let { songToDelete ->
                    AlertDialog(
                        onDismissRequest = { legacyDeleteDialogSong = null },
                        title = { Text("Eliminar canción") },
                        text = { Text("¿Seguro querés borrar \"${songToDelete.title}\" del dispositivo?") },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    legacyDeleteDialogSong = null
                                    val deletedRows = try {
                                        contentResolver.delete(songToDelete.contentUri, null, null)
                                    } catch (_: Exception) {
                                        0
                                    }
                                    val fileDeleted = if (deletedRows <= 0 && songToDelete.path.isNotBlank()) {
                                        java.io.File(songToDelete.path).delete()
                                    } else false
                                    if (deletedRows > 0 || fileDeleted) {
                                        viewModel.onSongDeleted(songToDelete)
                                        Toast.makeText(this@MainActivity, "Canción eliminada", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(this@MainActivity, "No se pudo eliminar el archivo", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Text("Eliminar", color = MaterialTheme.colorScheme.error)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { legacyDeleteDialogSong = null }) {
                                Text("Cancelar")
                            }
                        }
                    )
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            Column {
                                HorizontalDivider(color = HairlineBorder)
                                NavigationBar(
                                    containerColor = ObsidianBg
                                ) {
                                    val navColors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 0,
                                        onClick = {
                                            selectedTab = 0
                                            libSubScreen = "Main"
                                        },
                                        colors = navColors,
                                        icon = { Icon(Icons.Default.LibraryMusic, contentDescription = null) },
                                        label = { Text("Biblioteca") }
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 1,
                                        onClick = { selectedTab = 1 },
                                        colors = navColors,
                                        icon = { Icon(Icons.Default.Equalizer, contentDescription = null) },
                                        label = { Text("Ecu") }
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 2,
                                        onClick = { selectedTab = 2 },
                                        colors = navColors,
                                        icon = { Icon(Icons.Default.Search, contentDescription = null) },
                                        label = { Text("Buscar") }
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 3,
                                        onClick = { selectedTab = 3 },
                                        colors = navColors,
                                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                        label = { Text("Ajustes") }
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(modifier = Modifier.padding(innerPadding)) {
                            when (selectedTab) {
                                0 -> LibraryScreen(
                                    songs = songs,
                                    playlists = playlists,
                                    sortOrder = sortOrder,
                                    currentSong = currentSong,
                                    isPlaying = isPlaying,
                                    isChristmasTheme = isChristmasTheme,
                                    onSongClick = {
                                        viewModel.setQueueSourceIsPlaylist(false)
                                        viewModel.playSong(it)
                                        if (openPlayerOnSelect) isNowPlayingVisible = true
                                    },
                                    onPlayPlaylistSong = { list, s ->
                                        viewModel.playSongList(list, s)
                                        if (openPlayerOnSelect) isNowPlayingVisible = true
                                    },
                                    onPlayListInOrder = {
                                        viewModel.playListInOrder(it)
                                        if (openPlayerOnSelect) isNowPlayingVisible = true
                                    },
                                    onShuffleList = {
                                        viewModel.shuffleList(it)
                                        if (openPlayerOnSelect) isNowPlayingVisible = true
                                    },
                                    onMiniPlayerClick = { isNowPlayingVisible = true },
                                    onPlayPauseClick = { viewModel.togglePlayPause() },
                                    onPreviousClick = { viewModel.playPrevious() },
                                    onNextClick = { viewModel.playNext() },
                                    currentPosition = currentPosition,
                                    totalDuration = totalDuration,
                                    onSongInfoClick = { infoDialogSong = it },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                                    onPlayNext = {
                                        viewModel.playNextInQueue(it)
                                        Toast.makeText(this@MainActivity, "Se reproducirá siguiente", Toast.LENGTH_SHORT).show()
                                    },
                                    onAddToQueue = {
                                        viewModel.addToQueue(it)
                                        Toast.makeText(this@MainActivity, "Agregada a la cola", Toast.LENGTH_SHORT).show()
                                    },
                                    onAddToPlaylist = { playlistPickerSongs = listOf(it) },
                                    onDeleteSong = { requestDeleteSong(it) },
                                    onSortOrderChange = { viewModel.setSortOrder(it) },
                                    onCreatePlaylist = { viewModel.createPlaylist(it) },
                                    onDeletePlaylist = { viewModel.deletePlaylist(it) },
                                    initialSubScreen = libSubScreen,
                                    initialFilterType = libFilterType,
                                    initialFilterValue = libFilterValue,
                                    initialTab = viewModel.getLastLibraryTab(),
                                    onTabChanged = { viewModel.setLastLibraryTab(it) },
                                    favoriteArtists = favoriteArtists,
                                    favoriteAlbums = favoriteAlbums,
                                    onToggleFavoriteArtist = { viewModel.toggleFavoriteArtist(it) },
                                    onToggleFavoriteAlbum = { viewModel.toggleFavoriteAlbum(it) },
                                    onAddMultipleToPlaylist = { playlistPickerSongs = it },
                                    onFavoriteMultiple = { list ->
                                        viewModel.setSongsFavorite(list.map { it.id }, true)
                                        Toast.makeText(this@MainActivity, "${list.size} canciones en favoritos", Toast.LENGTH_SHORT).show()
                                    },
                                    onDeleteMultiple = { list ->
                                        list.firstOrNull()?.let { requestDeleteSong(it) }
                                    },
                                    onQueueSourceChanged = { viewModel.setQueueSourceIsPlaylist(it) },
                                    hideLongTracksFromMain = hideLongTracks
                                )
                                1 -> EqualizerScreen(onRequirePro = { showProUpgrade = true })
                                2 -> SearchScreen(
                                    query = searchQuery,
                                    onQueryChange = { viewModel.onSearchQueryChange(it) },
                                    results = searchResults,
                                    currentSong = currentSong,
                                    isPlaying = isPlaying,
                                    currentPosition = currentPosition,
                                    totalDuration = totalDuration,
                                    isChristmasTheme = isChristmasTheme,
                                    allSongs = songs,
                                    onArtistClick = { artist ->
                                        libFilterType = "Artist"
                                        libFilterValue = artist
                                        libSubScreen = "FilteredList"
                                        selectedTab = 0
                                    },
                                    onAlbumClick = { album ->
                                        libFilterType = "Album"
                                        libFilterValue = album
                                        libSubScreen = "FilteredList"
                                        selectedTab = 0
                                    },
                                    onSongClick = {
                                        viewModel.setQueueSourceIsPlaylist(false)
                                        viewModel.playSong(it)
                                        if (openPlayerOnSelect) isNowPlayingVisible = true
                                    },
                                    onMiniPlayerClick = { isNowPlayingVisible = true },
                                    onPlayPauseClick = { viewModel.togglePlayPause() },
                                    onPreviousClick = { viewModel.playPrevious() },
                                    onNextClick = { viewModel.playNext() },
                                    onSongInfoClick = { infoDialogSong = it },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                                    onPlayNext = {
                                        viewModel.playNextInQueue(it)
                                        Toast.makeText(this@MainActivity, "Se reproducirá siguiente", Toast.LENGTH_SHORT).show()
                                    },
                                    onAddToQueue = {
                                        viewModel.addToQueue(it)
                                        Toast.makeText(this@MainActivity, "Agregada a la cola", Toast.LENGTH_SHORT).show()
                                    },
                                    onAddToPlaylist = { playlistPickerSongs = listOf(it) },
                                    onDeleteSong = { requestDeleteSong(it) }
                                )
                                3 -> SettingsScreen(
                                    viewModel = viewModel,
                                    onAddFolderClick = { folderLauncher.launch(null) },
                                    onOpenProUpgrade = { showProUpgrade = true }
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = isNowPlayingVisible && currentSong != null,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ),
                        exit = slideOutVertically(targetOffsetY = { it })
                    ) {
                        currentSong?.let { activeSong ->
                            BackHandler { isNowPlayingVisible = false }
                            NowPlayingScreen(
                                song = activeSong,
                                isPlaying = isPlaying,
                                currentPosition = currentPosition,
                                totalDuration = totalDuration,
                                isShuffleEnabled = isShuffleEnabled,
                                repeatMode = repeatMode,
                                onPlayPauseClick = { viewModel.togglePlayPause() },
                                onNextClick = { viewModel.playNext() },
                                onPreviousClick = { viewModel.playPrevious() },
                                onShuffleClick = { viewModel.toggleShuffle() },
                                onRepeatClick = { viewModel.toggleRepeatMode() },
                                onSeek = { viewModel.seekTo(it) },
                                onClose = { isNowPlayingVisible = false },
                                artworkColors = artworkColors,
                                queue = queue,
                                sleepTimerRemainingMs = sleepTimerRemainingMs,
                                isChristmasTheme = isChristmasTheme,
                                isPro = isPro,
                                onRequirePro = { showProUpgrade = true },
                                onToggleFavorite = { viewModel.toggleFavorite(activeSong) },
                                onPlayQueueIndex = { viewModel.playQueueIndex(it) },
                                onRemoveQueueIndex = { viewModel.removeFromQueue(it) },
                                onMoveQueueItem = { from, to -> viewModel.moveQueueItem(from, to) },
                                onStartSleepTimer = { viewModel.startSleepTimer(it) },
                                onCancelSleepTimer = { viewModel.cancelSleepTimer() },
                                onAddToPlaylist = { playlistPickerSongs = listOf(activeSong) },
                                onOpenEqualizer = {
                                    isNowPlayingVisible = false
                                    selectedTab = 1
                                },
                                coverSwipeAnimation = coverSwipeAnimation,
                                progressBarStyle = progressBarStyle,
                                bassHapticsEnabled = bassHapticsEnabled,
                                onOptionClick = { option ->
                                    when (option) {
                                        "Artist" -> {
                                            libSubScreen = "FilteredList"
                                            libFilterType = "Artist"
                                            libFilterValue = activeSong.artist
                                            selectedTab = 0
                                            isNowPlayingVisible = false
                                        }
                                        "Album" -> {
                                            libSubScreen = "FilteredList"
                                            libFilterType = "Album"
                                            libFilterValue = activeSong.album
                                            selectedTab = 0
                                            isNowPlayingVisible = false
                                        }
                                        "Folder" -> {
                                            libSubScreen = "FilteredList"
                                            libFilterType = "Folder"
                                            libFilterValue = java.io.File(activeSong.path).parentFile?.name
                                            selectedTab = 0
                                            isNowPlayingVisible = false
                                        }
                                        "Genre" -> {
                                            libSubScreen = "FilteredList"
                                            libFilterType = "Genre"
                                            libFilterValue = activeSong.genre
                                            selectedTab = 0
                                            isNowPlayingVisible = false
                                        }
                                        "Info" -> {
                                            infoDialogSong = activeSong
                                        }
                                        "Delete" -> {
                                            requestDeleteSong(activeSong)
                                        }
                                    }
                                }
                            )
                        }
                    }

                    if (isChristmasTheme) {
                        ChristmasAtmosphereOverlay(modifier = Modifier.fillMaxSize())
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = playbackBannerText != null,
                        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                            shadowElevation = 10.dp
                        ) {
                            Text(
                                text = playbackBannerText.orEmpty(),
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
            }
        }
    }
}
