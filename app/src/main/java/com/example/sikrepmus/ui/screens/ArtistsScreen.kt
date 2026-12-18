package com.example.sikrepmus.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ArtistsScreen(
    songs: List<Song>,
    onArtistClick: (String) -> Unit,
    onBack: () -> Unit,
    showTopBar: Boolean = true,
    favoriteArtists: Set<String> = emptySet(),
    onToggleFavoriteArtist: (String) -> Unit = {},
    onPlaySelectedArtists: (List<Song>) -> Unit = {},
    onShuffleSelectedArtists: (List<Song>) -> Unit = {},
    onSelectionModeChanged: (Boolean) -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ#".toList()

    var query by remember { mutableStateOf("") }
    var selectedArtists by remember(songs) { mutableStateOf<List<String>>(emptyList()) }
    val inSelectionMode = selectedArtists.isNotEmpty()
    BackHandler(enabled = inSelectionMode) { selectedArtists = emptyList() }
    LaunchedEffect(inSelectionMode) { onSelectionModeChanged(inSelectionMode) }
    DisposableEffect(Unit) { onDispose { onSelectionModeChanged(false) } }

    fun toggleSelect(name: String) {
        selectedArtists = if (name in selectedArtists) selectedArtists - name else selectedArtists + name
    }

    val artists = remember(songs, query) {
        songs.groupBy { it.artist.trim().lowercase() }
            .map { (_, list) ->
                val displayName = list.groupingBy { it.artist.trim() }
                    .eachCount()
                    .maxByOrNull { it.value }?.key ?: list.first().artist.trim()
                val albumCount = list.map { it.album.trim().lowercase() }.distinct().size
                Triple(displayName, list, albumCount)
            }
            .filter { (artist, _, _) ->
                query.isBlank() || artist.contains(query, ignoreCase = true)
            }
            .sortedBy { it.first.lowercase() }
    }

    var activeLetter by remember { mutableStateOf<Char?>(null) }
    var columnHeight by remember { mutableFloatStateOf(0f) }

    fun scrollToArtistLetter(letter: Char?) {
        if (letter == null) return
        val idx = artists.indexOfFirst { (name, _, _) ->
            val t = name.trim()
            if (t.isEmpty()) false
            else if (letter == '#') t.first().isDigit()
            else t.first().equals(letter, ignoreCase = true)
        }
        if (idx >= 0) {
            scope.launch { listState.scrollToItem(idx) }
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
                    placeholder = { Text("Buscar artista...") },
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

                if (artists.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (query.isBlank()) "No se encontraron artistas." else "Sin resultados para \"$query\"",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Row(modifier = Modifier.fillMaxSize()) {
                        // A-Z Fast Scroller
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(26.dp)
                                .padding(vertical = 8.dp)
                                .onGloballyPositioned { columnHeight = it.size.height.toFloat() }
                                .pointerInput(artists) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            val letter = artistsLetterFromOffset(offset.y, columnHeight, alphabet)
                                            activeLetter = letter
                                            scrollToArtistLetter(letter)
                                        },
                                        onDrag = { change, _ ->
                                            val letter = artistsLetterFromOffset(change.position.y, columnHeight, alphabet)
                                            if (letter != activeLetter) {
                                                activeLetter = letter
                                                scrollToArtistLetter(letter)
                                            }
                                        },
                                        onDragEnd = { activeLetter = null },
                                        onDragCancel = { activeLetter = null }
                                    )
                                }
                                .pointerInput(artists) {
                                    detectTapGestures { offset ->
                                        val letter = artistsLetterFromOffset(offset.y, columnHeight, alphabet)
                                        activeLetter = letter
                                        scrollToArtistLetter(letter)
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

                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            contentPadding = PaddingValues(end = 12.dp, bottom = 104.dp)
                        ) {
                            items(artists, key = { it.first }) { (artist, list, albumCount) ->
                                val orderIndex = selectedArtists.indexOf(artist)
                                val isMultiSel = orderIndex >= 0
                                val isFav = artist in favoriteArtists
                                val coverModel = rememberSongCoverModel(list.first())

                                Surface(
                                    color = if (isMultiSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            onClick = {
                                                if (inSelectionMode) toggleSelect(artist) else onArtistClick(artist)
                                            },
                                            onLongClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                toggleSelect(artist)
                                            }
                                        )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(modifier = Modifier.size(48.dp)) {
                                            AsyncImage(
                                                model = coverModel,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(CircleShape)
                                                    .background(SurfaceGrey),
                                                contentScale = ContentScale.Crop
                                            )
                                            if (isMultiSel) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${orderIndex + 1}",
                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                        fontWeight = FontWeight.Black,
                                                        fontSize = 15.sp
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = artist,
                                                color = if (isMultiSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "$albumCount álbumes · ${list.size} pistas",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 12.sp
                                            )
                                        }
                                        IconButton(onClick = { onToggleFavoriteArtist(artist) }) {
                                            Icon(
                                                imageVector = if (isFav) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                                                contentDescription = "Favorito",
                                                tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Ordered multi-artist action bar
            AnimatedVisibility(
                visible = inSelectionMode,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(14.dp)
            ) {
                val combinedSongs = remember(selectedArtists, songs) {
                    selectedArtists.flatMap { name ->
                        songs.filter { it.artist.trim().equals(name.trim(), ignoreCase = true) }
                            .sortedWith(compareBy({ it.album.lowercase() }, { it.trackNumber }, { it.title.lowercase() }))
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
                        IconButton(onClick = { selectedArtists = emptyList() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancelar")
                        }
                        Text(
                            text = "${selectedArtists.size} art. (${combinedSongs.size})",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                onPlaySelectedArtists(combinedSongs)
                                selectedArtists = emptyList()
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
                                onShuffleSelectedArtists(combinedSongs)
                                selectedArtists = emptyList()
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
                    title = { Text("Artistas") },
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

private fun artistsLetterFromOffset(y: Float, height: Float, alphabet: List<Char>): Char? {
    if (height <= 0f) return null
    val idx = ((y / height).coerceIn(0f, 0.99f) * alphabet.size).toInt()
    return alphabet.getOrNull(idx)
}
