package com.example.sikrepmus.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sikrepmus.data.model.Song
import com.example.sikrepmus.ui.theme.HairlineBorder
import com.example.sikrepmus.ui.theme.MonoTabularStyle
import com.example.sikrepmus.ui.theme.SurfaceLevel1
import com.example.sikrepmus.ui.theme.SurfaceLevel2
import com.example.sikrepmus.ui.viewmodel.PlaylistWithSongs
import com.example.sikrepmus.ui.viewmodel.SortOrder
import com.example.sikrepmus.util.normalizeGenre
import kotlinx.coroutines.launch
import java.io.File

private val libraryTabs = listOf(
    "Canciones",
    "Playlists",
    "Álbumes",
    "Artistas",
    "Carpetas",
    "Géneros",
    "Favoritos",
    "Recientes"
)

@Composable
fun LibraryScreen(
    songs: List<Song>,
    playlists: List<PlaylistWithSongs> = emptyList(),
    sortOrder: SortOrder = SortOrder.TITLE_ASC,
    currentSong: Song?,
    isPlaying: Boolean,
    isChristmasTheme: Boolean = false,
    onSongClick: (Song) -> Unit,
    onPlayPlaylistSong: (List<Song>, Song) -> Unit = { _, s -> onSongClick(s) },
    onMiniPlayerClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    currentPosition: Long = 0L,
    totalDuration: Long = 0L,
    onSongInfoClick: (Song) -> Unit = {},
    onToggleFavorite: (Song) -> Unit = {},
    onPlayNext: (Song) -> Unit = {},
    onAddToQueue: (Song) -> Unit = {},
    onAddToPlaylist: (Song) -> Unit = {},
    onDeleteSong: (Song) -> Unit = {},
    onSortOrderChange: (SortOrder) -> Unit = {},
    onCreatePlaylist: (String) -> Unit = {},
    onDeletePlaylist: (Long) -> Unit = {},
    initialSubScreen: String = "Main",
    initialFilterType: String? = null,
    initialFilterValue: String? = null
) {
    var currentSubScreen by remember(initialSubScreen) { mutableStateOf(initialSubScreen) }
    var filterType by remember(initialFilterType) { mutableStateOf(initialFilterType) }
    var filterValue by remember(initialFilterValue) { mutableStateOf(initialFilterValue) }
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val pagerState = rememberPagerState(pageCount = { libraryTabs.size })
    val scope = rememberCoroutineScope()

    if (showNewPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showNewPlaylistDialog = false },
            title = { Text("Nueva playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Nombre") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            onCreatePlaylist(newPlaylistName.trim())
                            newPlaylistName = ""
                            showNewPlaylistDialog = false
                        }
                    }
                ) {
                    Text("Crear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewPlaylistDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (currentSubScreen == "FilteredList") {
            val filteredSongs = when (filterType) {
                "Album" -> songs.filter { it.album == filterValue }
                "Artist" -> songs.filter { it.artist == filterValue }
                "Folder" -> songs.filter { File(it.path).parentFile?.name == filterValue }
                "Genre" -> songs.filter { normalizeGenre(it.genre) == filterValue }
                "Playlist" -> playlists.find { it.playlist.id == selectedPlaylistId }?.songs ?: emptyList()
                else -> songs
            }
            MusicListScreen(
                songs = filteredSongs,
                currentSong = currentSong,
                isPlaying = isPlaying,
                currentPosition = currentPosition,
                totalDuration = totalDuration,
                title = filterValue ?: "Biblioteca",
                showTopBar = true,
                showMiniPlayer = true,
                isChristmasTheme = isChristmasTheme,
                onSongClick = { song ->
                    if (filterType == "Playlist") onPlayPlaylistSong(filteredSongs, song) else onSongClick(song)
                },
                onMiniPlayerClick = onMiniPlayerClick,
                onPlayPauseClick = onPlayPauseClick,
                onSongInfoClick = onSongInfoClick,
                onToggleFavorite = onToggleFavorite,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onDeleteSong = onDeleteSong,
                onBack = { currentSubScreen = "Main" }
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                // Editorial Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Biblioteca",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${songs.size} pistas · ${sortOrder.label}",
                            style = MonoTabularStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(
                                    Icons.Rounded.Sort,
                                    contentDescription = "Ordenar",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                SortOrder.entries.forEach { order ->
                                    val selected = order == sortOrder
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                order.label,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        trailingIcon = if (selected) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = {
                                            onSortOrderChange(order)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        if (songs.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = { onSongClick(songs.random()) },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Shuffle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Aleatorio",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Pill Tabs synced with HorizontalPager
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(libraryTabs) { index, label ->
                        val selected = pagerState.currentPage == index
                        FilterChip(
                            selected = selected,
                            onClick = {
                                scope.launch { pagerState.animateScrollToPage(index) }
                            },
                            label = {
                                Text(
                                    text = label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = SurfaceLevel2,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outline,
                                selectedBorderColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }

                // Swipeable Pager
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { page ->
                    when (page) {
                        0 -> MusicListScreen(
                            songs = songs,
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            showTopBar = false,
                            showMiniPlayer = false,
                            isChristmasTheme = isChristmasTheme,
                            onSongClick = onSongClick,
                            onSongInfoClick = onSongInfoClick,
                            onToggleFavorite = onToggleFavorite,
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onAddToPlaylist = onAddToPlaylist,
                            onDeleteSong = onDeleteSong
                        )
                        1 -> PlaylistsTabContent(
                            playlists = playlists,
                            onCreateClick = { showNewPlaylistDialog = true },
                            onPlaylistClick = { pl ->
                                selectedPlaylistId = pl.playlist.id
                                filterType = "Playlist"
                                filterValue = pl.playlist.name
                                currentSubScreen = "FilteredList"
                            },
                            onDeletePlaylist = onDeletePlaylist
                        )
                        2 -> AlbumsScreen(
                            songs = songs,
                            showTopBar = false,
                            onAlbumClick = {
                                filterType = "Album"
                                filterValue = it
                                currentSubScreen = "FilteredList"
                            },
                            onBack = {}
                        )
                        3 -> ArtistsScreen(
                            songs = songs,
                            showTopBar = false,
                            onArtistClick = {
                                filterType = "Artist"
                                filterValue = it
                                currentSubScreen = "FilteredList"
                            },
                            onBack = {}
                        )
                        4 -> FoldersScreen(
                            songs = songs,
                            showTopBar = false,
                            onFolderClick = {
                                filterType = "Folder"
                                filterValue = it
                                currentSubScreen = "FilteredList"
                            },
                            onBack = {}
                        )
                        5 -> GenresScreen(
                            songs = songs,
                            showTopBar = false,
                            onGenreClick = {
                                filterType = "Genre"
                                filterValue = it
                                currentSubScreen = "FilteredList"
                            },
                            onBack = {}
                        )
                        6 -> MusicListScreen(
                            songs = songs.filter { it.isFavorite },
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            showTopBar = false,
                            showMiniPlayer = false,
                            isChristmasTheme = isChristmasTheme,
                            onSongClick = onSongClick,
                            onSongInfoClick = onSongInfoClick,
                            onToggleFavorite = onToggleFavorite,
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onAddToPlaylist = onAddToPlaylist,
                            onDeleteSong = onDeleteSong
                        )
                        7 -> MusicListScreen(
                            songs = songs.sortedByDescending { it.dateAdded },
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            showTopBar = false,
                            showMiniPlayer = false,
                            isChristmasTheme = isChristmasTheme,
                            onSongClick = onSongClick,
                            onSongInfoClick = onSongInfoClick,
                            onToggleFavorite = onToggleFavorite,
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onAddToPlaylist = onAddToPlaylist,
                            onDeleteSong = onDeleteSong
                        )
                    }
                }
            }

            if (currentSong != null) {
                val progress = if (totalDuration > 0L) {
                    (currentPosition.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
                } else 0f
                MiniPlayer(
                    song = currentSong,
                    isPlaying = isPlaying,
                    progress = progress,
                    isChristmasTheme = isChristmasTheme,
                    onPlayPauseClick = onPlayPauseClick,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                        .clickable { onMiniPlayerClick() }
                )
            }
        }
    }
}

@Composable
private fun PlaylistsTabContent(
    playlists: List<PlaylistWithSongs>,
    onCreateClick: () -> Unit,
    onPlaylistClick: (PlaylistWithSongs) -> Unit,
    onDeletePlaylist: (Long) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedButton(
                onClick = onCreateClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Crear nueva playlist", fontWeight = FontWeight.Bold)
            }
        }

        if (playlists.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Todavía no creaste ninguna playlist.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(playlists, key = { it.playlist.id }) { item ->
                Surface(
                    color = SurfaceLevel1,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlaylistClick(item) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.PlaylistPlay,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.playlist.name,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${item.songs.size} canciones",
                                style = MonoTabularStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeletePlaylist(item.playlist.id) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Eliminar playlist",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}
