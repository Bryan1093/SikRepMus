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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.sikrepmus.data.model.Song
import com.example.sikrepmus.ui.theme.HairlineBorder
import com.example.sikrepmus.ui.theme.MonoTabularStyle
import com.example.sikrepmus.ui.theme.SurfaceGrey
import com.example.sikrepmus.ui.theme.SurfaceLevel1
import com.example.sikrepmus.ui.theme.SurfaceLevel2
import com.example.sikrepmus.ui.viewmodel.PlaylistWithSongs
import com.example.sikrepmus.ui.viewmodel.SortOrder
import com.example.sikrepmus.util.normalizeGenre
import com.example.sikrepmus.util.rememberSongCoverModel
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
    "Recientes",
    "Pistas largas"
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
    onTabChanged: (Int) -> Unit = {},
    favoriteArtists: Set<String> = emptySet(),
    favoriteAlbums: Set<String> = emptySet(),
    onToggleFavoriteArtist: (String) -> Unit = {},
    onToggleFavoriteAlbum: (String) -> Unit = {},
    onAddMultipleToPlaylist: (List<Song>) -> Unit = {},
    onFavoriteMultiple: (List<Song>) -> Unit = {},
    onDeleteMultiple: (List<Song>) -> Unit = {},
    onQueueSourceChanged: (Boolean) -> Unit = {},
    hideLongTracksFromMain: Boolean = false
) {
    var currentSubScreen by remember(initialSubScreen) { mutableStateOf(initialSubScreen) }
    var filterType by remember(initialFilterType) { mutableStateOf(initialFilterType) }
    var filterValue by remember(initialFilterValue) { mutableStateOf(initialFilterValue) }
    var parentArtistForAlbum by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var favoritesTabFilter by remember { mutableIntStateOf(0) } // 0=Canciones, 1=Artistas, 2=Álbumes
    var showSortMenu by remember { mutableStateOf(false) }
    var showLibrarySearch by remember { mutableStateOf(false) }
    var libraryQuery by remember { mutableStateOf("") }
    var librarySearchFilter by remember { mutableStateOf(SearchFilter.ALL) }
    var isChildSelecting by remember { mutableStateOf(false) }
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
        isChildSelecting = false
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
        if (filterType == "Album" && parentArtistForAlbum != null) {
            filterType = "Artist"
            filterValue = parentArtistForAlbum
            parentArtistForAlbum = null
        } else {
            currentSubScreen = "Main"
        }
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
            if (filterType == "Artist") {
                val artistName = filterValue.orEmpty()
                val artistSongs = remember(songs, artistName) {
                    songs.filter { it.artist.trim().equals(artistName.trim(), ignoreCase = true) }
                }
                val artistAlbums = remember(artistSongs) {
                    artistSongs.groupBy { it.album }
                        .map { (albumName, list) -> Triple(albumName, list.first(), list.size) }
                        .sortedBy { it.first.lowercase() }
                }
                val isArtistFav = artistName in favoriteArtists
                ArtistDetailScreen(
                    artistName = artistName,
                    artistSongs = artistSongs,
                    artistAlbums = artistAlbums,
                    isFavorite = isArtistFav,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    currentPosition = currentPosition,
                    totalDuration = totalDuration,
                    isChristmasTheme = isChristmasTheme,
                    onBack = { currentSubScreen = "Main" },
                    onToggleFavoriteArtist = { onToggleFavoriteArtist(artistName) },
                    onPlayAll = { onPlayListInOrder(artistSongs) },
                    onShuffleAll = { onShuffleList(artistSongs) },
                    onAlbumClick = { albumName ->
                        parentArtistForAlbum = artistName
                        filterType = "Album"
                        filterValue = albumName
                    },
                    onSongClick = { song -> onPlayPlaylistSong(artistSongs, song) },
                    onToggleFavorite = onToggleFavorite,
                    onSongInfoClick = onSongInfoClick,
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onAddToPlaylist = onAddToPlaylist,
                    onDeleteSong = onDeleteSong,
                    onMiniPlayerClick = onMiniPlayerClick,
                    onPlayPauseClick = onPlayPauseClick,
                    onPreviousClick = onPreviousClick,
                    onNextClick = onNextClick
                )
            } else {
            val filteredSongs = when (filterType) {
                "Album" -> {
                    val base = songs.filter { it.album == filterValue }
                    if (parentArtistForAlbum != null) {
                        base.filter { it.artist.trim().equals(parentArtistForAlbum!!.trim(), ignoreCase = true) }
                    } else base
                }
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
                onSongClick = { song ->
                    onQueueSourceChanged(filterType == "Playlist")
                    onPlayPlaylistSong(filteredSongs, song)
                },
                onPlayAll = {
                    onQueueSourceChanged(filterType == "Playlist")
                    onPlayListInOrder(filteredSongs)
                },
                onShuffleAll = {
                    onQueueSourceChanged(filterType == "Playlist")
                    onShuffleList(filteredSongs)
                },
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
                onPlaySelected = onPlayListInOrder,
                onShuffleSelected = onShuffleList,
                onAddMultipleToPlaylist = onAddMultipleToPlaylist,
                onFavoriteSelected = onFavoriteMultiple,
                onDeleteSelected = onDeleteMultiple,
                onBack = {
                    if (filterType == "Album" && parentArtistForAlbum != null) {
                        filterType = "Artist"
                        filterValue = parentArtistForAlbum
                        parentArtistForAlbum = null
                    } else {
                        currentSubScreen = "Main"
                    }
                }
            )
            }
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
                    Column(modifier = Modifier.fillMaxWidth()) {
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
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(SearchFilter.entries) { filter ->
                                val selected = librarySearchFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { librarySearchFilter = filter },
                                    label = {
                                        Text(
                                            text = filter.label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    shape = RoundedCornerShape(50)
                                )
                            }
                        }
                    }
                }

                if (showLibrarySearch && libraryQuery.isNotBlank()) {
                    val libArtists = remember(songs, libraryQuery) {
                        songs.groupBy { it.artist.trim().lowercase() }
                            .map { (_, list) ->
                                val displayName = list.groupingBy { it.artist.trim() }
                                    .eachCount()
                                    .maxByOrNull { it.value }?.key ?: list.first().artist.trim()
                                Triple(displayName, list.first(), list.map { it.album.trim().lowercase() }.distinct().size to list.size)
                            }
                            .filter { (artist, _, _) -> artist.contains(libraryQuery, ignoreCase = true) }
                            .sortedBy { it.first.lowercase() }
                    }
                    val libAlbums = remember(songs, libraryQuery) {
                        songs.groupBy { it.album }
                            .filter { (album, list) ->
                                album.contains(libraryQuery, ignoreCase = true) ||
                                    list.any { it.artist.contains(libraryQuery, ignoreCase = true) }
                            }
                            .map { (album, list) -> Triple(album, list.first(), list.size) }
                            .sortedBy { it.first.lowercase() }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 104.dp)
                    ) {
                        if ((librarySearchFilter == SearchFilter.ALL || librarySearchFilter == SearchFilter.ARTISTS) && libArtists.isNotEmpty()) {
                            item(key = "lib_hdr_art") {
                                Text(
                                    text = "Artistas (${libArtists.size})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                            items(libArtists, key = { "lib_art_${it.first}" }) { (artist, firstSong, counts) ->
                                val coverModel = rememberSongCoverModel(firstSong)
                                Surface(
                                    color = SurfaceLevel1,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, HairlineBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                        .clickable {
                                            parentArtistForAlbum = null
                                            filterType = "Artist"
                                            filterValue = artist
                                            currentSubScreen = "FilteredList"
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = coverModel,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .background(SurfaceGrey),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = artist,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${counts.first} álbumes · ${counts.second} pistas",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if ((librarySearchFilter == SearchFilter.ALL || librarySearchFilter == SearchFilter.ALBUMS) && libAlbums.isNotEmpty()) {
                            item(key = "lib_hdr_alb") {
                                Text(
                                    text = "Álbumes (${libAlbums.size})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp)
                                )
                            }
                            items(libAlbums, key = { "lib_alb_${it.first}" }) { (album, firstSong, count) ->
                                val coverModel = rememberSongCoverModel(firstSong)
                                Surface(
                                    color = SurfaceLevel1,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, HairlineBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                        .clickable {
                                            parentArtistForAlbum = null
                                            filterType = "Album"
                                            filterValue = album
                                            currentSubScreen = "FilteredList"
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = coverModel,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(SurfaceGrey),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = album,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${firstSong.artist} · $count pistas",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if ((librarySearchFilter == SearchFilter.ALL || librarySearchFilter == SearchFilter.SONGS) && displayedSongs.isNotEmpty()) {
                            item(key = "lib_hdr_sng") {
                                Text(
                                    text = "Canciones (${displayedSongs.size})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp)
                                )
                            }
                            items(displayedSongs, key = { it.id }) { song ->
                                SongItem(
                                    song = song,
                                    isSelected = song.id == currentSong?.id,
                                    onClick = { onPlayPlaylistSong(displayedSongs, song) },
                                    onToggleFavorite = { onToggleFavorite(song) },
                                    onInfoClick = { onSongInfoClick(song) },
                                    onPlayNextClick = { onPlayNext(song) },
                                    onAddToQueueClick = { onAddToQueue(song) },
                                    onAddToPlaylistClick = { onAddToPlaylist(song) },
                                    onDeleteClick = { onDeleteSong(song) }
                                )
                            }
                        }
                    }
                } else {

                // Pill Tabs synced with HorizontalPager
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(libraryTabs) { index, label ->
                        val selected = pagerState.targetPage == index
                        FilterChip(
                            selected = selected,
                            onClick = {
                                scope.launch {
                                    if (kotlin.math.abs(index - pagerState.currentPage) <= 1) {
                                        pagerState.animateScrollToPage(index)
                                    } else {
                                        pagerState.scrollToPage(index)
                                    }
                                }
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
                        0 -> {
                            val mainTabSongs = remember(displayedSongs, hideLongTracksFromMain) {
                                if (!hideLongTracksFromMain) displayedSongs
                                else displayedSongs.filter { it.duration < 15L * 60L * 1000L }
                            }
                            MusicListScreen(
                                songs = mainTabSongs,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                                showTopBar = false,
                                showMiniPlayer = false,
                                showPlaybackHeader = true,
                                isChristmasTheme = isChristmasTheme,
                                onSongClick = {
                                    onQueueSourceChanged(false)
                                    onPlayPlaylistSong(mainTabSongs, it)
                                },
                                onPlayAll = {
                                    onQueueSourceChanged(false)
                                    onPlayListInOrder(mainTabSongs)
                                },
                                onShuffleAll = {
                                    onQueueSourceChanged(false)
                                    onShuffleList(mainTabSongs)
                                },
                                onSongInfoClick = onSongInfoClick,
                                onToggleFavorite = onToggleFavorite,
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                onAddToPlaylist = onAddToPlaylist,
                                onDeleteSong = onDeleteSong,
                                onPlaySelected = onPlayListInOrder,
                                onShuffleSelected = onShuffleList,
                                onAddMultipleToPlaylist = onAddMultipleToPlaylist,
                                onFavoriteSelected = onFavoriteMultiple,
                                onDeleteSelected = onDeleteMultiple,
                                onSelectionModeChanged = { isChildSelecting = it }
                            )
                        }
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
                            favoriteAlbums = favoriteAlbums,
                            onToggleFavoriteAlbum = onToggleFavoriteAlbum,
                            onPlaySelectedAlbums = onPlayListInOrder,
                            onShuffleSelectedAlbums = onShuffleList,
                            onSelectionModeChanged = { isChildSelecting = it },
                            onAlbumClick = {
                                parentArtistForAlbum = null
                                filterType = "Album"
                                filterValue = it
                                currentSubScreen = "FilteredList"
                            },
                            onBack = {}
                        )
                        3 -> ArtistsScreen(
                            songs = displayedSongs,
                            showTopBar = false,
                            favoriteArtists = favoriteArtists,
                            onToggleFavoriteArtist = onToggleFavoriteArtist,
                            onPlaySelectedArtists = onPlayListInOrder,
                            onShuffleSelectedArtists = onShuffleList,
                            onSelectionModeChanged = { isChildSelecting = it },
                            onArtistClick = {
                                parentArtistForAlbum = null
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
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("Canciones", "Artistas", "Álbumes").forEachIndexed { idx, label ->
                                        val sel = favoritesTabFilter == idx
                                        FilterChip(
                                            selected = sel,
                                            onClick = { favoritesTabFilter = idx },
                                            label = { Text(label) },
                                            shape = RoundedCornerShape(50)
                                        )
                                    }
                                }
                                when (favoritesTabFilter) {
                                    0 -> {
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
                                            onDeleteSong = onDeleteSong,
                                            onPlaySelected = onPlayListInOrder,
                                            onShuffleSelected = onShuffleList,
                                            onAddMultipleToPlaylist = onAddMultipleToPlaylist,
                                            onFavoriteSelected = onFavoriteMultiple,
                                            onDeleteSelected = onDeleteMultiple,
                                            onSelectionModeChanged = { isChildSelecting = it }
                                        )
                                    }
                                    1 -> {
                                        val favArtistSongs = remember(displayedSongs, favoriteArtists) {
                                            displayedSongs.filter { s ->
                                                favoriteArtists.any { it.trim().equals(s.artist.trim(), ignoreCase = true) }
                                            }
                                        }
                                        ArtistsScreen(
                                            songs = favArtistSongs,
                                            showTopBar = false,
                                            favoriteArtists = favoriteArtists,
                                            onToggleFavoriteArtist = onToggleFavoriteArtist,
                                            onPlaySelectedArtists = onPlayListInOrder,
                                            onShuffleSelectedArtists = onShuffleList,
                                            onSelectionModeChanged = { isChildSelecting = it },
                                            onArtistClick = {
                                                parentArtistForAlbum = null
                                                filterType = "Artist"
                                                filterValue = it
                                                currentSubScreen = "FilteredList"
                                            },
                                            onBack = {}
                                        )
                                    }
                                    else -> {
                                        val favAlbumSongs = remember(displayedSongs, favoriteAlbums) {
                                            displayedSongs.filter { it.album in favoriteAlbums }
                                        }
                                        AlbumsScreen(
                                            songs = favAlbumSongs,
                                            showTopBar = false,
                                            favoriteAlbums = favoriteAlbums,
                                            onToggleFavoriteAlbum = onToggleFavoriteAlbum,
                                            onPlaySelectedAlbums = onPlayListInOrder,
                                            onShuffleSelectedAlbums = onShuffleList,
                                            onSelectionModeChanged = { isChildSelecting = it },
                                            onAlbumClick = {
                                                parentArtistForAlbum = null
                                                filterType = "Album"
                                                filterValue = it
                                                currentSubScreen = "FilteredList"
                                            },
                                            onBack = {}
                                        )
                                    }
                                }
                            }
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
                                onDeleteSong = onDeleteSong,
                                onPlaySelected = onPlayListInOrder,
                                onShuffleSelected = onShuffleList,
                                onAddMultipleToPlaylist = onAddMultipleToPlaylist,
                                onFavoriteSelected = onFavoriteMultiple,
                                onDeleteSelected = onDeleteMultiple,
                                onSelectionModeChanged = { isChildSelecting = it }
                            )
                        }
                        8 -> {
                            val longTracks = remember(displayedSongs) {
                                displayedSongs
                                    .filter { it.duration >= 15L * 60L * 1000L }
                                    .sortedByDescending { it.duration }
                            }
                            MusicListScreen(
                                songs = longTracks,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                                showTopBar = false,
                                showMiniPlayer = false,
                                showPlaybackHeader = true,
                                isChristmasTheme = isChristmasTheme,
                                onSongClick = {
                                    onQueueSourceChanged(false)
                                    onPlayPlaylistSong(longTracks, it)
                                },
                                onPlayAll = {
                                    onQueueSourceChanged(false)
                                    onPlayListInOrder(longTracks)
                                },
                                onShuffleAll = {
                                    onQueueSourceChanged(false)
                                    onShuffleList(longTracks)
                                },
                                onSongInfoClick = onSongInfoClick,
                                onToggleFavorite = onToggleFavorite,
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                onAddToPlaylist = onAddToPlaylist,
                                onDeleteSong = onDeleteSong,
                                onPlaySelected = onPlayListInOrder,
                                onShuffleSelected = onShuffleList,
                                onAddMultipleToPlaylist = onAddMultipleToPlaylist,
                                onFavoriteSelected = onFavoriteMultiple,
                                onDeleteSelected = onDeleteMultiple,
                                onSelectionModeChanged = { isChildSelecting = it }
                            )
                        }
                    }
                }
                }
            }

            if (currentSong != null && !isChildSelecting) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtistDetailScreen(
    artistName: String,
    artistSongs: List<Song>,
    artistAlbums: List<Triple<String, Song, Int>>,
    isFavorite: Boolean,
    currentSong: Song?,
    isPlaying: Boolean,
    currentPosition: Long,
    totalDuration: Long,
    isChristmasTheme: Boolean,
    onBack: () -> Unit,
    onToggleFavoriteArtist: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onSongClick: (Song) -> Unit,
    onToggleFavorite: (Song) -> Unit,
    onSongInfoClick: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit,
    onMiniPlayerClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = artistName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFavoriteArtist) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorito",
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 104.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onPlayAll,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reproducir", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onShuffleAll,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Aleatorio", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (artistAlbums.isNotEmpty()) {
                    item {
                        Text(
                            text = "Álbumes (${artistAlbums.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(artistAlbums, key = { it.first }) { (albumName, firstSong, count) ->
                                val coverModel = rememberSongCoverModel(firstSong)
                                Surface(
                                    color = SurfaceLevel1,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, HairlineBorder),
                                    modifier = Modifier
                                        .width(136.dp)
                                        .clickable { onAlbumClick(albumName) }
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        AsyncImage(
                                            model = coverModel,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(SurfaceGrey),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = albumName,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$count pistas",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Canciones (${artistSongs.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                    )
                }

                items(artistSongs, key = { it.id }) { song ->
                    SongItem(
                        song = song,
                        isSelected = song.id == currentSong?.id,
                        onClick = { onSongClick(song) },
                        onToggleFavorite = { onToggleFavorite(song) },
                        onInfoClick = { onSongInfoClick(song) },
                        onPlayNextClick = { onPlayNext(song) },
                        onAddToQueueClick = { onAddToQueue(song) },
                        onAddToPlaylistClick = { onAddToPlaylist(song) },
                        onDeleteClick = { onDeleteSong(song) }
                    )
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
