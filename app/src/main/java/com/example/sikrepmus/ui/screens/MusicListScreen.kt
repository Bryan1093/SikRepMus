package com.example.sikrepmus.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.sikrepmus.data.model.Song
import com.example.sikrepmus.ui.theme.HairlineBorder
import com.example.sikrepmus.ui.theme.SantaHatOverlay
import com.example.sikrepmus.ui.theme.SurfaceGrey
import com.example.sikrepmus.ui.theme.SurfaceLevel2
import com.example.sikrepmus.util.CoverArtManager
import com.example.sikrepmus.util.rememberSongCoverModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class SongListDensity(val label: String) {
    COMPACT("Lista compacta"),
    LIST("Lista estándar"),
    GRID("Portadas grandes")
}

private const val UI_PREFS_NAME = "sikrepmus_ui_prefs"
private const val KEY_SONG_DENSITY = "song_list_density"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicListScreen(
    songs: List<Song>,
    currentSong: Song?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    currentPosition: Long = 0L,
    totalDuration: Long = 0L,
    title: String = "SikRep Mus",
    showTopBar: Boolean = true,
    showMiniPlayer: Boolean = true,
    showPlaybackHeader: Boolean = false,
    isChristmasTheme: Boolean = false,
    onSongClick: (Song) -> Unit = {},
    onPlayAll: (() -> Unit)? = null,
    onShuffleAll: (() -> Unit)? = null,
    onMiniPlayerClick: () -> Unit = {},
    onPlayPauseClick: () -> Unit = {},
    onPreviousClick: () -> Unit = {},
    onNextClick: () -> Unit = {},
    onSongInfoClick: (Song) -> Unit = {},
    onToggleFavorite: (Song) -> Unit = {},
    onPlayNext: (Song) -> Unit = {},
    onAddToQueue: (Song) -> Unit = {},
    onAddToPlaylist: (Song) -> Unit = {},
    onDeleteSong: (Song) -> Unit = {},
    onPlaySelected: ((List<Song>) -> Unit)? = null,
    onShuffleSelected: ((List<Song>) -> Unit)? = null,
    onAddMultipleToPlaylist: ((List<Song>) -> Unit)? = null,
    onFavoriteSelected: ((List<Song>) -> Unit)? = null,
    onDeleteSelected: ((List<Song>) -> Unit)? = null,
    onSelectionModeChanged: (Boolean) -> Unit = {},
    onBack: () -> Unit = {}
) {
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ#".toList()

    var selectedSongIds by remember(songs) { mutableStateOf<List<Long>>(emptyList()) }
    val inSelectionMode = selectedSongIds.isNotEmpty()
    BackHandler(enabled = inSelectionMode) { selectedSongIds = emptyList() }
    LaunchedEffect(inSelectionMode) { onSelectionModeChanged(inSelectionMode) }
    DisposableEffect(Unit) { onDispose { onSelectionModeChanged(false) } }

    fun toggleSelect(songId: Long) {
        selectedSongIds = if (songId in selectedSongIds) {
            selectedSongIds - songId
        } else {
            selectedSongIds + songId
        }
    }

    var density by remember {
        val sp = context.applicationContext.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
        val saved = sp.getString(KEY_SONG_DENSITY, SongListDensity.LIST.name)
        val parsed = SongListDensity.entries.find { it.name == saved } ?: SongListDensity.LIST
        mutableStateOf(parsed)
    }
    var densityBadgeVisible by remember { mutableStateOf(false) }
    var livePinchScale by remember { mutableFloatStateOf(1f) }
    val animatedPinchScale by animateFloatAsState(
        targetValue = livePinchScale,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "songPinchScale"
    )

    fun updateDensity(newDensity: SongListDensity) {
        if (newDensity != density) {
            density = newDensity
            context.applicationContext.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SONG_DENSITY, newDensity.name)
                .apply()
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            densityBadgeVisible = true
        }
    }

    LaunchedEffect(densityBadgeVisible, density) {
        if (densityBadgeVisible) {
            delay(950)
            densityBadgeVisible = false
        }
    }

    var activeLetter by remember { mutableStateOf<Char?>(null) }
    var columnHeight by remember { mutableStateOf(0f) }

    val bodyContent: @Composable (PaddingValues) -> Unit = { padding ->
        Box(modifier = modifier.padding(padding).fillMaxSize()) {
            Row(modifier = Modifier.fillMaxSize()) {
                // Alphabet Sidebar
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(28.dp)
                        .padding(vertical = 8.dp)
                        .onGloballyPositioned { columnHeight = it.size.height.toFloat() }
                        .pointerInput(songs, density) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val letter = getLetterFromOffset(offset.y, columnHeight, alphabet)
                                    activeLetter = letter
                                    scrollToLetter(letter, songs, listState, gridState, density, scope)
                                },
                                onDrag = { change, _ ->
                                    val letter = getLetterFromOffset(change.position.y, columnHeight, alphabet)
                                    if (letter != activeLetter) {
                                        activeLetter = letter
                                        scrollToLetter(letter, songs, listState, gridState, density, scope)
                                    }
                                },
                                onDragEnd = { activeLetter = null },
                                onDragCancel = { activeLetter = null }
                            )
                        }
                        .pointerInput(songs, density) {
                            detectTapGestures { offset ->
                                val letter = getLetterFromOffset(offset.y, columnHeight, alphabet)
                                activeLetter = letter
                                scrollToLetter(letter, songs, listState, gridState, density, scope)
                                scope.launch {
                                    delay(200)
                                    activeLetter = null
                                }
                            }
                        }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        alphabet.forEach { char ->
                            val isSelected = activeLetter == char
                            val scale by animateFloatAsState(
                                targetValue = if (isSelected) 2.5f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "scale"
                            )
                            val color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)

                            Text(
                                text = char.toString(),
                                color = color,
                                fontSize = 9.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                modifier = Modifier
                                    .graphicsLayer(scaleX = scale, scaleY = scale)
                                    .fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                if (songs.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No hay música disponible", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pointerInput(density) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var zoomAccum = 1f
                                    var triggered = false
                                    try {
                                        do {
                                            val event = awaitPointerEvent()
                                            val pressedCount = event.changes.count { it.pressed }
                                            if (pressedCount >= 2) {
                                                val zoom = event.calculateZoom()
                                                zoomAccum *= zoom
                                                event.changes.forEach { it.consume() }
                                                if (!triggered) {
                                                    livePinchScale = zoomAccum.coerceIn(0.84f, 1.18f)
                                                    val entries = SongListDensity.entries
                                                    val curIdx = entries.indexOf(density)
                                                    if (zoomAccum > 1.18f && curIdx < entries.lastIndex) {
                                                        updateDensity(entries[curIdx + 1])
                                                        livePinchScale = 1f
                                                        triggered = true
                                                    } else if (zoomAccum < 0.84f && curIdx > 0) {
                                                        updateDensity(entries[curIdx - 1])
                                                        livePinchScale = 1f
                                                        triggered = true
                                                    }
                                                }
                                            }
                                        } while (event.changes.any { it.pressed })
                                    } finally {
                                        livePinchScale = 1f
                                    }
                                }
                            }
                    ) {
                        AnimatedContent(
                            targetState = density,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = animatedPinchScale
                                    scaleY = animatedPinchScale
                                },
                            transitionSpec = {
                                val zoomingIn = targetState.ordinal > initialState.ordinal
                                if (zoomingIn) {
                                    (fadeIn(tween(220)) + scaleIn(
                                        initialScale = 0.88f,
                                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                                    )) togetherWith (fadeOut(tween(170)) + scaleOut(
                                        targetScale = 1.12f,
                                        animationSpec = tween(170)
                                    ))
                                } else {
                                    (fadeIn(tween(220)) + scaleIn(
                                        initialScale = 1.12f,
                                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                                    )) togetherWith (fadeOut(tween(170)) + scaleOut(
                                        targetScale = 0.88f,
                                        animationSpec = tween(170)
                                    ))
                                }
                            },
                            label = "songDensityTransition"
                        ) { activeDensity ->
                            if (activeDensity == SongListDensity.GRID) {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    state = gridState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 104.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (showPlaybackHeader && (onPlayAll != null || onShuffleAll != null)) {
                                        item(key = "playback_header_grid", span = { GridItemSpan(maxLineSpan) }) {
                                            PlaybackHeaderRow(onPlayAll = onPlayAll, onShuffleAll = onShuffleAll)
                                        }
                                    }
                                    items(songs, key = { it.id }) { song ->
                                        val multiSelected = song.id in selectedSongIds
                                        SongGridItem(
                                            song = song,
                                            isSelected = song.id == currentSong?.id,
                                            inSelectionMode = inSelectionMode,
                                            isMultiSelected = multiSelected,
                                            onClick = {
                                                if (inSelectionMode) toggleSelect(song.id) else onSongClick(song)
                                            },
                                            onLongClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                toggleSelect(song.id)
                                            },
                                            onToggleFavorite = { onToggleFavorite(song) },
                                            onInfoClick = { onSongInfoClick(song) },
                                            onPlayNextClick = { onPlayNext(song) },
                                            onAddToQueueClick = { onAddToQueue(song) },
                                            onAddToPlaylistClick = { onAddToPlaylist(song) },
                                            onDeleteClick = { onDeleteSong(song) }
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = 100.dp, end = 8.dp)
                                ) {
                                    if (showPlaybackHeader && (onPlayAll != null || onShuffleAll != null)) {
                                        item(key = "playback_header") {
                                            PlaybackHeaderRow(onPlayAll = onPlayAll, onShuffleAll = onShuffleAll)
                                        }
                                    }
                                    items(songs, key = { it.id }) { song ->
                                        val multiSelected = song.id in selectedSongIds
                                        SongItem(
                                            song = song,
                                            isSelected = song.id == currentSong?.id,
                                            compact = activeDensity == SongListDensity.COMPACT,
                                            inSelectionMode = inSelectionMode,
                                            isMultiSelected = multiSelected,
                                            onClick = {
                                                if (inSelectionMode) toggleSelect(song.id) else onSongClick(song)
                                            },
                                            onLongClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                toggleSelect(song.id)
                                            },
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
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = densityBadgeVisible,
                            enter = fadeIn() + scaleIn(initialScale = 0.9f),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 12.dp)
                        ) {
                            Surface(
                                color = SurfaceLevel2.copy(alpha = 0.94f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                shadowElevation = 8.dp
                            ) {
                                Text(
                                    text = density.label,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Floating Letter Indicator
            AnimatedVisibility(
                visible = activeLetter != null,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    modifier = Modifier.size(90.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                    shadowElevation = 12.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = activeLetter?.toString() ?: "",
                            color = Color.Black,
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            // Mini Player with animation
            AnimatedVisibility(
                visible = showMiniPlayer && currentSong != null && !inSelectionMode,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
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
                        modifier = Modifier.clickable { onMiniPlayerClick() }
                    )
                }
            }

            // Multi-select action bar
            AnimatedVisibility(
                visible = inSelectionMode,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(14.dp)
            ) {
                val chosen = remember(selectedSongIds, songs) {
                    selectedSongIds.mapNotNull { id -> songs.find { it.id == id } }
                }
                Surface(
                    color = SurfaceLevel2,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selectedSongIds = emptyList() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancelar")
                        }
                        Text(
                            text = "${chosen.size}",
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (onPlaySelected != null) {
                            IconButton(onClick = { onPlaySelected(chosen); selectedSongIds = emptyList() }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir")
                            }
                        }
                        if (onShuffleSelected != null) {
                            IconButton(onClick = { onShuffleSelected(chosen); selectedSongIds = emptyList() }) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = "Aleatorio")
                            }
                        }
                        if (onFavoriteSelected != null) {
                            IconButton(onClick = { onFavoriteSelected(chosen); selectedSongIds = emptyList() }) {
                                Icon(Icons.Default.Favorite, contentDescription = "Favoritos", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        if (onAddMultipleToPlaylist != null) {
                            IconButton(onClick = { onAddMultipleToPlaylist(chosen); selectedSongIds = emptyList() }) {
                                Icon(Icons.Rounded.PlaylistAdd, contentDescription = "A playlist")
                            }
                        }
                        if (onDeleteSelected != null) {
                            IconButton(onClick = { onDeleteSelected(chosen); selectedSongIds = emptyList() }) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTopBar) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = null)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
            content = bodyContent
        )
    } else {
        bodyContent(PaddingValues(0.dp))
    }
}

private fun getLetterFromOffset(y: Float, height: Float, alphabet: List<Char>): Char? {
    if (height <= 0) return null
    val proportion = (y / height).coerceIn(0f, 0.99f)
    val index = (proportion * alphabet.size).toInt()
    return alphabet.getOrNull(index)
}

private fun scrollToLetter(
    char: Char?,
    songs: List<Song>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    gridState: LazyGridState,
    density: SongListDensity,
    scope: kotlinx.coroutines.CoroutineScope
) {
    if (char == null) return
    val index = songs.indexOfFirst { song ->
        val title = song.title.trim()
        if (title.isEmpty()) return@indexOfFirst false
        val firstChar = title.first()
        if (char == '#') {
            firstChar.isDigit()
        } else {
            firstChar.equals(char, ignoreCase = true)
        }
    }
    if (index >= 0) {
        scope.launch {
            if (density == SongListDensity.GRID) {
                gridState.scrollToItem(index)
            } else {
                listState.scrollToItem(index)
            }
        }
    }
}

@Composable
private fun PlaybackHeaderRow(
    onPlayAll: (() -> Unit)?,
    onShuffleAll: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (onPlayAll != null) {
            Button(
                onClick = onPlayAll,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reproducir", fontWeight = FontWeight.Bold)
            }
        }
        if (onShuffleAll != null) {
            OutlinedButton(
                onClick = onShuffleAll,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
            ) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "Aleatorio",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongGridItem(
    song: Song,
    isSelected: Boolean,
    inSelectionMode: Boolean = false,
    isMultiSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onInfoClick: () -> Unit = {},
    onPlayNextClick: () -> Unit = {},
    onAddToQueueClick: () -> Unit = {},
    onAddToPlaylistClick: () -> Unit = {},
    onDeleteClick: () -> Unit = {}
) {
    val coverModel = rememberSongCoverModel(song)
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isSelected || isMultiSelected) 2.dp else 1.dp,
            color = if (isSelected || isMultiSelected) MaterialTheme.colorScheme.primary else HairlineBorder
        ),
        color = SurfaceGrey,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = coverModel,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            if (inSelectionMode) {
                Icon(
                    imageVector = if (isMultiSelected) Icons.Default.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isMultiSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(22.dp)
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier
                        .size(28.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                SongDropdownMenu(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    isFavorite = song.isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onPlayNext = onPlayNextClick,
                    onAddToQueue = onAddToQueueClick,
                    onAddToPlaylist = onAddToPlaylistClick,
                    onInfo = onInfoClick,
                    onDelete = onDeleteClick
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Column {
                    Text(
                        text = song.title,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SongDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        DropdownMenuItem(
            text = { Text(if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos") },
            onClick = { onDismiss(); onToggleFavorite() }
        )
        DropdownMenuItem(
            text = { Text("Reproducir siguiente") },
            onClick = { onDismiss(); onPlayNext() }
        )
        DropdownMenuItem(
            text = { Text("Agregar a la cola") },
            onClick = { onDismiss(); onAddToQueue() }
        )
        DropdownMenuItem(
            text = { Text("Agregar a playlist") },
            onClick = { onDismiss(); onAddToPlaylist() }
        )
        DropdownMenuItem(
            text = { Text("Información") },
            onClick = { onDismiss(); onInfo() }
        )
        DropdownMenuItem(
            text = { Text("Eliminar", color = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); onDelete() }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongItem(
    song: Song,
    isSelected: Boolean,
    compact: Boolean = false,
    inSelectionMode: Boolean = false,
    isMultiSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onInfoClick: () -> Unit = {},
    onPlayNextClick: () -> Unit = {},
    onAddToQueueClick: () -> Unit = {},
    onAddToPlaylistClick: () -> Unit = {},
    onDeleteClick: () -> Unit = {}
) {
    val backgroundColor by animateColorAsState(
        when {
            isMultiSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f)
            else -> Color.Transparent
        },
        label = "bgColor"
    )
    var showMenu by remember { mutableStateOf(false) }
    val coverModel = rememberSongCoverModel(song)

    Surface(
        color = backgroundColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier
                .padding(vertical = if (compact) 5.dp else 8.dp, horizontal = 12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (inSelectionMode) {
                Icon(
                    imageVector = if (isMultiSelected) Icons.Default.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isMultiSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            if (!compact) {
                AsyncImage(
                    model = coverModel,
                    contentDescription = null,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceGrey),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(16.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = if (compact) 14.sp else 16.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (compact) song.artist else "${song.artist} • ${song.album}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (song.isFavorite) "Quitar de favoritos" else "Me gusta",
                    tint = if (song.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SongDropdownMenu(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    isFavorite = song.isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onPlayNext = onPlayNextClick,
                    onAddToQueue = onAddToQueueClick,
                    onAddToPlaylist = onAddToPlaylistClick,
                    onInfo = onInfoClick,
                    onDelete = onDeleteClick
                )
            }
        }
    }
}

@Composable
fun MiniPlayer(
    song: Song,
    isPlaying: Boolean,
    onPlayPauseClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float = 0f,
    isChristmasTheme: Boolean = false,
    onPreviousClick: () -> Unit = {},
    onNextClick: () -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "miniPlayerSwipe"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(74.dp)
            .graphicsLayer {
                translationX = animatedOffsetX
            }
            .pointerInput(song.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            dragOffsetX < -70f -> {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNextClick()
                            }
                            dragOffsetX > 70f -> {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPreviousClick()
                            }
                        }
                        dragOffsetX = 0f
                    },
                    onDragCancel = { dragOffsetX = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-140f, 140f)
                    }
                )
            },
        color = SurfaceLevel2.copy(alpha = 0.96f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        tonalElevation = 8.dp,
        shadowElevation = 12.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(52.dp)) {
                    val coverModel = rememberSongCoverModel(song)
                    AsyncImage(
                        model = coverModel,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                    if (isChristmasTheme) {
                        SantaHatOverlay(
                            modifier = Modifier
                                .size(24.dp)
                                .align(Alignment.TopStart)
                                .offset(x = (-6).dp, y = (-7).dp)
                        )
                    }
                }
                
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp)
                ) {
                    Text(
                        song.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        song.artist,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onPlayPauseClick,
                    modifier = Modifier
                        .size(46.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            
            // Linear Progress bar at the bottom
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.BottomCenter)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}
