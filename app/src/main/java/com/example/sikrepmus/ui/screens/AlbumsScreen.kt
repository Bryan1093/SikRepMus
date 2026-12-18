package com.example.sikrepmus.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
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
import com.example.sikrepmus.ui.theme.SurfaceGrey
import com.example.sikrepmus.ui.theme.SurfaceLevel1
import com.example.sikrepmus.ui.theme.SurfaceLevel2
import com.example.sikrepmus.util.rememberSongCoverModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val ALBUM_PREFS = "sikrepmus_ui_prefs"
private const val KEY_ALBUM_COLS = "album_grid_cols"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AlbumsScreen(
    songs: List<Song>,
    onAlbumClick: (String) -> Unit,
    onBack: () -> Unit,
    showTopBar: Boolean = true,
    favoriteAlbums: Set<String> = emptySet(),
    onToggleFavoriteAlbum: (String) -> Unit = {},
    onPlaySelectedAlbums: (List<Song>) -> Unit = {},
    onShuffleSelectedAlbums: (List<Song>) -> Unit = {},
    onSelectionModeChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ#".toList()

    var query by remember { mutableStateOf("") }
    var selectedAlbums by remember(songs) { mutableStateOf<List<String>>(emptyList()) }
    val inSelectionMode = selectedAlbums.isNotEmpty()
    BackHandler(enabled = inSelectionMode) { selectedAlbums = emptyList() }
    LaunchedEffect(inSelectionMode) { onSelectionModeChanged(inSelectionMode) }
    DisposableEffect(Unit) { onDispose { onSelectionModeChanged(false) } }

    fun toggleSelect(name: String) {
        selectedAlbums = if (name in selectedAlbums) selectedAlbums - name else selectedAlbums + name
    }

    var activeLetter by remember { mutableStateOf<Char?>(null) }
    var columnHeight by remember { mutableFloatStateOf(0f) }
    var columns by remember {
        val sp = context.applicationContext.getSharedPreferences(ALBUM_PREFS, Context.MODE_PRIVATE)
        mutableIntStateOf(sp.getInt(KEY_ALBUM_COLS, 2).coerceIn(1, 3))
    }
    var livePinchScale by remember { mutableFloatStateOf(1f) }
    val animatedPinchScale by animateFloatAsState(
        targetValue = livePinchScale,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "albumPinchScale"
    )

    val albums = remember(songs, query) {
        songs.groupBy { it.album }
            .map { (albumName, albumSongs) ->
                Triple(albumName, albumSongs.first(), albumSongs.size)
            }
            .filter { (albumName, firstSong, _) ->
                query.isBlank() ||
                    albumName.contains(query, ignoreCase = true) ||
                    firstSong.artist.contains(query, ignoreCase = true)
            }
            .sortedBy { it.first.lowercase() }
    }

    fun updateColumns(newCols: Int) {
        val clamped = newCols.coerceIn(1, 3)
        if (clamped != columns) {
            columns = clamped
            context.applicationContext.getSharedPreferences(ALBUM_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_ALBUM_COLS, clamped)
                .apply()
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun scrollToAlbumLetter(letter: Char?) {
        if (letter == null) return
        val idx = albums.indexOfFirst { (albumName, _, _) ->
            val t = albumName.trim()
            if (t.isEmpty()) false
            else if (letter == '#') t.first().isDigit()
            else t.first().equals(letter, ignoreCase = true)
        }
        if (idx >= 0) {
            scope.launch { gridState.scrollToItem(idx) }
        }
    }

    val content: @Composable (PaddingValues) -> Unit = { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
        Column(modifier = Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Buscar álbum...") },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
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
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (albums.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (query.isBlank()) "No se encontraron álbumes." else "Sin resultados para \"$query\"",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                AnimatedContent(
                    targetState = columns,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = animatedPinchScale
                            scaleY = animatedPinchScale
                        }
                        .pointerInput(columns) {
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
                                                if (zoomAccum > 1.18f) {
                                                    updateColumns(columns - 1)
                                                    livePinchScale = 1f
                                                    triggered = true
                                                } else if (zoomAccum < 0.84f) {
                                                    updateColumns(columns + 1)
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
                        },
                    transitionSpec = {
                        val zoomingIn = targetState < initialState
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
                    label = "albumColumnsTransition"
                ) { activeCols ->
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(26.dp)
                                .padding(vertical = 8.dp)
                                .onGloballyPositioned { columnHeight = it.size.height.toFloat() }
                                .pointerInput(albums) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            val l = albumLetterFromOffset(offset.y, columnHeight, alphabet)
                                            activeLetter = l
                                            scrollToAlbumLetter(l)
                                        },
                                        onDrag = { change, _ ->
                                            val l = albumLetterFromOffset(change.position.y, columnHeight, alphabet)
                                            if (l != activeLetter) {
                                                activeLetter = l
                                                scrollToAlbumLetter(l)
                                            }
                                        },
                                        onDragEnd = { activeLetter = null },
                                        onDragCancel = { activeLetter = null }
                                    )
                                }
                                .pointerInput(albums) {
                                    detectTapGestures { offset ->
                                        val l = albumLetterFromOffset(offset.y, columnHeight, alphabet)
                                        activeLetter = l
                                        scrollToAlbumLetter(l)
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
                                    val isSel = activeLetter == char
                                    Text(
                                        text = char.toString(),
                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        fontSize = 9.sp,
                                        fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(activeCols),
                            contentPadding = PaddingValues(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 104.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            items(albums, key = { it.first }) { (albumName, firstSong, count) ->
                                val coverModel = rememberSongCoverModel(firstSong)
                                val orderIdx = selectedAlbums.indexOf(albumName)
                                val isMultiSel = orderIdx >= 0
                                val isFav = albumName in favoriteAlbums

                                if (activeCols == 1) {
                                    Surface(
                                        color = if (isMultiSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else SurfaceLevel1,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(
                                            width = if (isMultiSel) 2.dp else 1.dp,
                                            color = if (isMultiSel) MaterialTheme.colorScheme.primary else HairlineBorder
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    if (inSelectionMode) toggleSelect(albumName) else onAlbumClick(albumName)
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    toggleSelect(albumName)
                                                }
                                            )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(modifier = Modifier.size(64.dp)) {
                                                AsyncImage(
                                                    model = coverModel,
                                                    contentDescription = null,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(SurfaceGrey),
                                                    contentScale = ContentScale.Crop
                                                )
                                                if (isMultiSel) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            "${orderIdx + 1}",
                                                            color = MaterialTheme.colorScheme.onPrimary,
                                                            fontWeight = FontWeight.Black,
                                                            fontSize = 18.sp
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = albumName,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${firstSong.artist} · $count pistas",
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(onClick = { onToggleFavoriteAlbum(albumName) }) {
                                                Icon(
                                                    imageVector = if (isFav) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                                                    contentDescription = "Favorito",
                                                    tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    AlbumGridItem(
                                        name = albumName,
                                        subtitle = "$count pistas",
                                        coverModel = coverModel,
                                        isFavorite = isFav,
                                        selectionOrder = if (isMultiSel) orderIdx + 1 else null,
                                        onToggleFavorite = { onToggleFavoriteAlbum(albumName) },
                                        onClick = {
                                            if (inSelectionMode) toggleSelect(albumName) else onAlbumClick(albumName)
                                        },
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            toggleSelect(albumName)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

            AnimatedVisibility(
                visible = inSelectionMode,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(14.dp)
            ) {
                val combinedSongs = remember(selectedAlbums, songs) {
                    selectedAlbums.flatMap { name ->
                        songs.filter { it.album == name }
                            .sortedWith(compareBy({ it.trackNumber }, { it.title.lowercase() }))
                    }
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
                        IconButton(onClick = { selectedAlbums = emptyList() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancelar")
                        }
                        Text(
                            text = "${selectedAlbums.size} álb. (${combinedSongs.size})",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                onPlaySelectedAlbums(combinedSongs)
                                selectedAlbums = emptyList()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reproducir", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        OutlinedButton(
                            onClick = {
                                onShuffleSelectedAlbums(combinedSongs)
                                selectedAlbums = emptyList()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = "Aleatorio", modifier = Modifier.size(16.dp))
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
                    title = { Text("Álbumes") },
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
            content = content
        )
    } else {
        content(PaddingValues(0.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumGridItem(
    name: String,
    subtitle: String = "",
    coverModel: Any?,
    isFavorite: Boolean = false,
    selectionOrder: Int? = null,
    onToggleFavorite: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (selectionOrder != null) 2.dp else 1.dp,
            color = if (selectionOrder != null) MaterialTheme.colorScheme.primary else HairlineBorder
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
            if (selectionOrder != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "$selectionOrder",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(28.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Favorito",
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.86f)
                            )
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Column {
                    Text(
                        text = name,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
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
}

private fun albumLetterFromOffset(y: Float, height: Float, alphabet: List<Char>): Char? {
    if (height <= 0f) return null
    val idx = ((y / height).coerceIn(0f, 0.99f) * alphabet.size).toInt()
    return alphabet.getOrNull(idx)
}
