package com.example.sikrepmus.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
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
    onPlayListInOrder: (List<Song>) -> Unit = {},
    onShuffleList: (List<Song>) -> Unit = {},
    onMiniPlayerClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit = {},
    onNextClick: () -> Unit = {},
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
    initialFilterValue: String? = null,
    initialTab: Int = 0,
    onTabChanged: (Int) -> Unit = {}
) {
    var currentSubScreen by remember(initialSubScreen) { mutableStateOf(initialSubScreen) }
    var filterType by remember(initialFilterType) { mutableStateOf(initialFilterType) }
    var filterValue by remember(initialFilterValue) { mutableStateOf(initialFilterValue) }
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showLibrarySearch by remember { mutableStateOf(false) }
    var libraryQuery by remember { mutableStateOf("") }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val displayedSongs = remember(songs, libraryQuery) {
        if (libraryQuery.isBlank()) songs
        else songs.filter {
            it.title.contains(libraryQuery, ignoreCase = true) ||
                it.artist.contains(libraryQuery, ignoreCase = true) ||
                it.album.contains(libraryQuery, ignoreCase = true)
        }
    }

    val pagerState = rememberPagerState(
        initialPage = initialTab.coerceIn(0, libraryTabs.lastIndex),
        pageCount = { libraryTabs.size }
    )
    LaunchedEffect(pagerState.currentPage) {
        onTabChanged(pagerState.currentPage)
    }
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

    BackHandler(enabled = currentSubScreen == "FilteredList") {
        currentSubScreen = "Main"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AnimatedContent(
            targetState = currentSubScreen,
            transitionSpec = {
                if (targetState == "FilteredList") {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 0.92f, animationSpec = tween(240))) togetherWith
                        (fadeOut(tween(180)) + scaleOut(targetScale = 1.06f, animationSpec = tween(180)))
                } else {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 1.06f, animationSpec = tween(240))) togetherWith
                        (fadeOut(tween(180)) + scaleOut(targetScale = 0.92f, animationSpec = tween(180)))
                }
            },
            label = "libraryZoomTransition"
        ) { subScreen ->
        if (subScreen == "FilteredList") {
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
                showPlaybackHeader = true,
                isChristmasTheme = isChristmasTheme,
                onSongClick = { song -> onPlayPlaylistSong(filteredSongs, song) },
                onPlayAll = { onPlayListInOrder(filteredSongs) },
                onShuffleAll = { onShuffleList(filteredSongs) },
                onMiniPlayerClick = onMiniPlayerClick,
                onPlayPauseClick = onPlayPauseClick,
                onPreviousClick = onPreviousClick,
                onNextClick = onNextClick,
                onSongInfoClick = onSongInfoClick,
                onToggleFavorite = onToggleFavorite,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onDeleteSong = onDeleteSong,
                onBack = { currentSubScreen = "Main" }
            )
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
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
                        IconButton(
                            onClick = {
                                showLibrarySearch = !showLibrarySearch
                                if (!showLibrarySearch) libraryQuery = ""
                            }
                        ) {
                            Icon(
                                imageVector = if (showLibrarySearch) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Buscar en biblioteca",
                                tint = if (showLibrarySearch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground
                            )
                        }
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
                    }
                }

                AnimatedVisibility(visible = showLibrarySearch) {
                    OutlinedTextField(
                        value = libraryQuery,
                        onValueChange = { libraryQuery = it },
                        placeholder = { Text("Buscar canción, artista o álbum...") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (libraryQuery.isNotEmpty()) {
                                IconButton(onClick = { libraryQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Limpiar")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceLevel1,
                            unfocusedContainerColor = SurfaceLevel1,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = HairlineBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    )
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
                            songs = displayedSongs,
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            showTopBar = false,
                            showMiniPlayer = false,
                            showPlaybackHeader = true,
                            isChristmasTheme = isChristmasTheme,
                            onSongClick = { onPlayPlaylistSong(displayedSongs, it) },
                            onPlayAll = { onPlayListInOrder(displayedSongs) },
                            onShuffleAll = { onShuffleList(displayedSongs) },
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
                            songs = displayedSongs,
                            showTopBar = false,
                            onAlbumClick = {
                                filterType = "Album"
                                filterValue = it
                                currentSubScreen = "FilteredList"
                            },
                            onBack = {}
                        )
                        3 -> ArtistsScreen(
                            songs = displayedSongs,
                            showTopBar = false,
                            onArtistClick = {
                                filterType = "Artist"
                                filterValue = it
                                currentSubScreen = "FilteredList"
                            },
                            onBack = {}
                        )
                        4 -> FoldersScreen(
                            songs = displayedSongs,
                            showTopBar = false,
                            onFolderClick = {
                                filterType = "Folder"
                                filterValue = it
                                currentSubScreen = "FilteredList"
                            },
                            onBack = {}
                        )
                        5 -> GenresScreen(
                            songs = displayedSongs,
                            showTopBar = false,
                            onGenreClick = {
                                filterType = "Genre"
                                filterValue = it
                                currentSubScreen = "FilteredList"
                            },
                            onBack = {}
                        )
                        6 -> {
                            val favoriteSongs = remember(displayedSongs) { displayedSongs.filter { it.isFavorite } }
                            MusicListScreen(
                                songs = favoriteSongs,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                                showTopBar = false,
                                showMiniPlayer = false,
                                showPlaybackHeader = true,
                                isChristmasTheme = isChristmasTheme,
                                onSongClick = { onPlayPlaylistSong(favoriteSongs, it) },
                                onPlayAll = { onPlayListInOrder(favoriteSongs) },
                                onShuffleAll = { onShuffleList(favoriteSongs) },
                                onSongInfoClick = onSongInfoClick,
                                onToggleFavorite = onToggleFavorite,
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                onAddToPlaylist = onAddToPlaylist,
                                onDeleteSong = onDeleteSong
                            )
                        }
                        7 -> {
                            val recentSongs = remember(displayedSongs) {
                                displayedSongs.sortedByDescending { it.dateAdded }.take(75)
                            }
                            MusicListScreen(
                                songs = recentSongs,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                                showTopBar = false,
                                showMiniPlayer = false,
                                showPlaybackHeader = true,
                                isChristmasTheme = isChristmasTheme,
                                onSongClick = { onPlayPlaylistSong(recentSongs, it) },
                                onPlayAll = { onPlayListInOrder(recentSongs) },
                                onShuffleAll = { onShuffleList(recentSongs) },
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
                    onPreviousClick = onPreviousClick,
                    onNextClick = onNextClick,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                        .clickable { onMiniPlayerClick() }
                )
            }
            }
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
