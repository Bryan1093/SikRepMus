package com.example.sikrepmus.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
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

enum class SearchFilter(val label: String) {
    ALL("Todo"),
    ARTISTS("Artistas"),
    ALBUMS("Álbumes"),
    SONGS("Canciones")
}

@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<Song>,
    currentSong: Song?,
    isPlaying: Boolean,
    currentPosition: Long,
    totalDuration: Long,
    isChristmasTheme: Boolean = false,
    allSongs: List<Song> = results,
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onSongClick: (Song) -> Unit,
    onMiniPlayerClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit = {},
    onNextClick: () -> Unit = {},
    onSongInfoClick: (Song) -> Unit,
    onToggleFavorite: (Song) -> Unit,
    onPlayNext: (Song) -> Unit = {},
    onAddToQueue: (Song) -> Unit = {},
    onAddToPlaylist: (Song) -> Unit = {},
    onDeleteSong: (Song) -> Unit = {}
) {
    var activeFilter by remember { mutableStateOf(SearchFilter.ALL) }

    val matchingArtists = remember(allSongs, query) {
        if (query.isBlank()) emptyList()
        else allSongs.groupBy { it.artist.trim().lowercase() }
            .map { (_, list) ->
                val displayName = list.groupingBy { it.artist.trim() }
                    .eachCount()
                    .maxByOrNull { it.value }?.key ?: list.first().artist.trim()
                Triple(displayName, list.first(), list.map { it.album.trim().lowercase() }.distinct().size to list.size)
            }
            .filter { (artist, _, _) -> artist.contains(query, ignoreCase = true) }
            .sortedBy { it.first.lowercase() }
    }

    val matchingAlbums = remember(allSongs, query) {
        if (query.isBlank()) emptyList()
        else allSongs.groupBy { it.album }
            .filter { (album, list) ->
                album.contains(query, ignoreCase = true) ||
                    list.firstOrNull()?.artist?.contains(query, ignoreCase = true) == true
            }
            .map { (album, list) -> Triple(album, list.first(), list.size) }
            .sortedBy { it.first.lowercase() }
    }

    val hasResults = when (activeFilter) {
        SearchFilter.ALL -> matchingArtists.isNotEmpty() || matchingAlbums.isNotEmpty() || results.isNotEmpty()
        SearchFilter.ARTISTS -> matchingArtists.isNotEmpty()
        SearchFilter.ALBUMS -> matchingAlbums.isNotEmpty()
        SearchFilter.SONGS -> results.isNotEmpty()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = "Buscar",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )

            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Buscar canciones, artistas, álbumes...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = null)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedTextColor = MaterialTheme.colorScheme.onBackground,
                    unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                    focusedContainerColor = SurfaceLevel2,
                    unfocusedContainerColor = SurfaceLevel2
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchFilter.entries) { filter ->
                    val selected = activeFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { activeFilter = filter },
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

            when {
                query.isBlank() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Escribí para buscar por artista, álbum o canción",
                            color = Color.Gray
                        )
                    }
                }
                !hasResults -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Sin resultados para \"$query\"",
                            color = Color.Gray
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 104.dp)
                    ) {
                        if ((activeFilter == SearchFilter.ALL || activeFilter == SearchFilter.ARTISTS) && matchingArtists.isNotEmpty()) {
                            item(key = "hdr_artists") {
                                Text(
                                    text = "Artistas (${matchingArtists.size})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                            items(matchingArtists, key = { "art_${it.first}" }) { (artist, firstSong, counts) ->
                                val coverModel = rememberSongCoverModel(firstSong)
                                Surface(
                                    color = SurfaceLevel1,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, HairlineBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                        .clickable { onArtistClick(artist) }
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

                        if ((activeFilter == SearchFilter.ALL || activeFilter == SearchFilter.ALBUMS) && matchingAlbums.isNotEmpty()) {
                            item(key = "hdr_albums") {
                                Text(
                                    text = "Álbumes (${matchingAlbums.size})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp)
                                )
                            }
                            items(matchingAlbums, key = { "alb_${it.first}" }) { (album, firstSong, count) ->
                                val coverModel = rememberSongCoverModel(firstSong)
                                Surface(
                                    color = SurfaceLevel1,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, HairlineBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                        .clickable { onAlbumClick(album) }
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

                        if ((activeFilter == SearchFilter.ALL || activeFilter == SearchFilter.SONGS) && results.isNotEmpty()) {
                            item(key = "hdr_songs") {
                                Text(
                                    text = "Canciones (${results.size})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp)
                                )
                            }
                            items(results, key = { it.id }) { song ->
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
                    .padding(16.dp)
                    .clickable { onMiniPlayerClick() }
            )
        }
    }
}
