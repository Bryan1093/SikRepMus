package com.example.sikrepmus.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.sikrepmus.data.model.Song
import com.example.sikrepmus.ui.theme.HairlineBorder
import com.example.sikrepmus.ui.theme.SurfaceGrey
import com.example.sikrepmus.ui.theme.SurfaceLevel1
import com.example.sikrepmus.util.rememberSongCoverModel

private const val ALBUM_PREFS = "sikrepmus_ui_prefs"
private const val KEY_ALBUM_COLS = "album_grid_cols"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsScreen(
    songs: List<Song>,
    onAlbumClick: (String) -> Unit,
    onBack: () -> Unit,
    showTopBar: Boolean = true
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    var query by remember { mutableStateOf("") }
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

    val content: @Composable (PaddingValues) -> Unit = { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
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
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(activeCols),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(albums, key = { it.first }) { (albumName, firstSong, count) ->
                            val coverModel = rememberSongCoverModel(firstSong)
                            if (activeCols == 1) {
                                Surface(
                                    color = SurfaceLevel1,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, HairlineBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onAlbumClick(albumName) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = coverModel,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(SurfaceGrey),
                                            contentScale = ContentScale.Crop
                                        )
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
                                    }
                                }
                            } else {
                                AlbumGridItem(
                                    name = albumName,
                                    subtitle = "$count pistas",
                                    coverModel = coverModel,
                                    onClick = { onAlbumClick(albumName) }
                                )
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

@Composable
fun AlbumGridItem(
    name: String,
    subtitle: String = "",
    coverModel: Any?,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        color = SurfaceGrey,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable { onClick() }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = coverModel,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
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
