package com.example.sikrepmus.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.example.sikrepmus.data.model.Song
import com.example.sikrepmus.playback.VisualizerData
import com.example.sikrepmus.ui.components.MusicVisualizer
import com.example.sikrepmus.ui.components.VisualizerStyle
import com.example.sikrepmus.ui.theme.ArtworkColors
import com.example.sikrepmus.ui.theme.HairlineBorder
import com.example.sikrepmus.ui.theme.MonoTabularStyle
import com.example.sikrepmus.ui.theme.ObsidianBg
import com.example.sikrepmus.ui.theme.SantaHatOverlay
import com.example.sikrepmus.ui.theme.SurfaceLevel2
import com.example.sikrepmus.ui.visualizer.GpuVisualPreset
import com.example.sikrepmus.ui.visualizer.OpenGLMusicVisualizer
import com.example.sikrepmus.ui.visualizer.VisualAutoChangeMode
import com.example.sikrepmus.ui.visualizer.VisualCategory
import com.example.sikrepmus.ui.visualizer.VisualPrefs
import com.example.sikrepmus.ui.visualizer.VisualPresetsCatalog
import com.example.sikrepmus.util.LyricLine
import com.example.sikrepmus.util.loadLyricsForSong
import kotlinx.coroutines.delay

sealed interface ActiveVisualMode {
    data class Gpu(val preset: GpuVisualPreset) : ActiveVisualMode
    data object Bars2D : ActiveVisualMode
    data object Wave2D : ActiveVisualMode
    data object Off : ActiveVisualMode

    val label: String
        get() = when (this) {
            is Gpu -> preset.label
            Bars2D -> "Barras 2D"
            Wave2D -> "Ondas 2D"
            Off -> "Apagado"
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    song: Song,
    isPlaying: Boolean,
    currentPosition: Long,
    totalDuration: Long,
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onRepeatClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
    visualizerData: VisualizerData = VisualizerData(),
    artworkColors: ArtworkColors = ArtworkColors(),
    queue: List<Song> = emptyList(),
    sleepTimerRemainingMs: Long? = null,
    isChristmasTheme: Boolean = false,
    isPro: Boolean = false,
    onRequirePro: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onPlayQueueIndex: (Int) -> Unit = {},
    onRemoveQueueIndex: (Int) -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onStartSleepTimer: (Int) -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onOptionClick: (String) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var isDragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableLongStateOf(0L) }
    val displayPosition = if (isDragging) dragPosition else currentPosition

    var showMenu by remember { mutableStateOf(false) }
    var showVisualSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var visualMode by remember {
        mutableStateOf<ActiveVisualMode>(ActiveVisualMode.Gpu(VisualPresetsCatalog.all.first()))
    }
    var autoChangeMode by remember {
        mutableStateOf(VisualPrefs.getAutoChangeMode(context))
    }
    var isImmersiveVisuals by remember { mutableStateOf(false) }

    val gpuPreset = (visualMode as? ActiveVisualMode.Gpu)?.preset

    fun pickRandomUnlockedPreset(excludeId: String?): GpuVisualPreset? {
        val unlocked = VisualPresetsCatalog.all.filter { !it.isPro || isPro }
        if (unlocked.isEmpty()) return null
        val candidates = if (unlocked.size > 1 && excludeId != null) {
            unlocked.filter { it.id != excludeId }
        } else unlocked
        return candidates.randomOrNull()
    }

    var lastTrackedSongId by remember { mutableLongStateOf(song.id) }
    LaunchedEffect(song.id, autoChangeMode) {
        if (song.id != lastTrackedSongId) {
            lastTrackedSongId = song.id
            if (autoChangeMode == VisualAutoChangeMode.ON_TRACK && gpuPreset != null) {
                pickRandomUnlockedPreset(gpuPreset.id)?.let {
                    visualMode = ActiveVisualMode.Gpu(it)
                }
            }
        }
    }

    LaunchedEffect(autoChangeMode, isPlaying, gpuPreset != null, isPro) {
        val sec = autoChangeMode.intervalSec ?: return@LaunchedEffect
        if (!isPlaying || gpuPreset == null) return@LaunchedEffect
        while (true) {
            delay(sec * 1000L)
            val currentId = (visualMode as? ActiveVisualMode.Gpu)?.preset?.id
            pickRandomUnlockedPreset(currentId)?.let {
                visualMode = ActiveVisualMode.Gpu(it)
            }
        }
    }

    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .clickable(
                enabled = isImmersiveVisuals,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                isImmersiveVisuals = false
            }
    ) {
        // Background Layer: OpenGL ES GPU Shaders OR Dynamic Artwork Ambient Gradient
        if (gpuPreset != null) {
            OpenGLMusicVisualizer(
                preset = gpuPreset,
                accentColor = artworkColors.accent,
                isPlaying = isPlaying,
                modifier = Modifier.fillMaxSize()
            )
            if (!isImmersiveVisuals) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ObsidianBg.copy(alpha = 0.72f),
                                    ObsidianBg.copy(alpha = 0.48f),
                                    ObsidianBg.copy(alpha = 0.90f)
                                )
                            )
                        )
                )
            }
        } else {
            val ambientTop by animateColorAsState(
                targetValue = artworkColors.ambientMid,
                animationSpec = tween(600),
                label = "ambientTop"
            )
            val ambientMid by animateColorAsState(
                targetValue = artworkColors.ambientDark,
                animationSpec = tween(600),
                label = "ambientMid"
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(ambientTop, ambientMid, ObsidianBg)
                        )
                    )
            )
        }

        AnimatedVisibility(
            visible = !isImmersiveVisuals,
            enter = fadeIn(tween(250)),
            exit = fadeOut(tween(250))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Cerrar",
                            modifier = Modifier.size(30.dp),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = SurfaceLevel2.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.clickable { showVisualSheet = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = if (visualMode != ActiveVisualMode.Off) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                val suffix = when (autoChangeMode) {
                                    VisualAutoChangeMode.FIXED -> ""
                                    VisualAutoChangeMode.ON_TRACK -> " · ♫"
                                    else -> " · ${autoChangeMode.intervalSec}s"
                                }
                                Text(
                                    text = "${visualMode.label}$suffix",
                                    style = MonoTabularStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 155.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Icon(
                                    Icons.Rounded.ArrowDropDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                val unlocked = VisualPresetsCatalog.all.filter { !it.isPro || isPro }
                                if (unlocked.isNotEmpty()) {
                                    val curIdx = unlocked.indexOfFirst { it.id == gpuPreset?.id }
                                    val next = unlocked[(curIdx + 1) % unlocked.size]
                                    visualMode = ActiveVisualMode.Gpu(next)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = "Siguiente efecto",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (gpuPreset != null) {
                            IconButton(
                                onClick = {
                                    if (!isPro) {
                                        onRequirePro()
                                    } else {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isImmersiveVisuals = true
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.Fullscreen,
                                    contentDescription = "Visuales en pantalla completa",
                                    tint = primary
                                )
                            }
                        }

                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Información") },
                                    leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                    onClick = { showMenu = false; onOptionClick("Info") }
                                )
                                DropdownMenuItem(
                                    text = { Text("Agregar a playlist") },
                                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null) },
                                    onClick = { showMenu = false; onAddToPlaylist() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Ir al artista") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                    onClick = { showMenu = false; onOptionClick("Artist") }
                                )
                                DropdownMenuItem(
                                    text = { Text("Ir al álbum") },
                                    leadingIcon = { Icon(Icons.Default.Album, contentDescription = null) },
                                    onClick = { showMenu = false; onOptionClick("Album") }
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = HairlineBorder)
                                DropdownMenuItem(
                                    text = { Text("Eliminar", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { showMenu = false; onOptionClick("Delete") }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(0.08f))

                // Album Art with Swipe-to-Skip Gesture & Bass-Reactive Scale
                var dragOffsetX by remember(song.id) { mutableFloatStateOf(0f) }
                val animatedOffsetX by animateFloatAsState(
                    targetValue = dragOffsetX,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "artDragX"
                )
                val bassPulse = if (isPlaying && visualMode != ActiveVisualMode.Off) {
                    visualizerData.bass * 0.04f
                } else 0f
                val albumScale by animateFloatAsState(
                    targetValue = if (isPlaying) (0.98f + bassPulse) else 0.88f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "albumScale"
                )

                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .aspectRatio(1f)
                        .padding(10.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = albumScale
                                scaleY = albumScale
                                translationX = animatedOffsetX
                                rotationZ = (animatedOffsetX / 35f).coerceIn(-6f, 6f)
                            }
                            .shadow(
                                elevation = 24.dp,
                                shape = RoundedCornerShape(26.dp),
                                ambientColor = primary,
                                spotColor = primary
                            )
                            .pointerInput(song.id) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        when {
                                            dragOffsetX < -140f -> {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onNextClick()
                                            }
                                            dragOffsetX > 140f -> {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onPreviousClick()
                                            }
                                        }
                                        dragOffsetX = 0f
                                    },
                                    onDragCancel = { dragOffsetX = 0f },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-260f, 260f)
                                    }
                                )
                            },
                        shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(1.dp, HairlineBorder)
                    ) {
                        AsyncImage(
                            model = song.albumArtUri,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }

                    if (isChristmasTheme) {
                        SantaHatOverlay(
                            modifier = Modifier
                                .size(76.dp)
                                .align(Alignment.TopStart)
                                .offset(x = (-14).dp, y = (-22).dp)
                        )
                    }
                }

                // Inline 2D Visualizer when Bars or Wave mode is selected
                if (visualMode == ActiveVisualMode.Bars2D || visualMode == ActiveVisualMode.Wave2D) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        MusicVisualizer(
                            data = visualizerData,
                            isPlaying = isPlaying,
                            style = if (visualMode == ActiveVisualMode.Bars2D) {
                                VisualizerStyle.BARS
                            } else {
                                VisualizerStyle.WAVE
                            },
                            accentColor = primary
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Song Info + Favorite + Hi-Fi Tech Badge
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = song.artist,
                            style = MaterialTheme.typography.titleMedium,
                            color = primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val ext = song.path.substringAfterLast('.', "AUDIO").uppercase()
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = SurfaceLevel2.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.clickable { onOptionClick("Info") }
                        ) {
                            Text(
                                text = "$ext · ${formatTime(totalDuration)}",
                                style = MonoTabularStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFavorite()
                        }
                    ) {
                        Icon(
                            imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorito",
                            tint = if (song.isFavorite) primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Progress Slider with Tabular Mono Timers
                Column(modifier = Modifier.fillMaxWidth()) {
                    Slider(
                        value = displayPosition.toFloat(),
                        onValueChange = {
                            isDragging = true
                            dragPosition = it.toLong()
                        },
                        onValueChangeFinished = {
                            onSeek(dragPosition)
                            isDragging = false
                        },
                        valueRange = 0f..(totalDuration.coerceAtLeast(1L).toFloat()),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatTime(displayPosition),
                            style = MonoTabularStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatTime(totalDuration),
                            style = MonoTabularStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onShuffleClick) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = if (isShuffleEnabled) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPreviousClick()
                        },
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPlayPauseClick()
                        },
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(primary)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(38.dp),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }

                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNextClick()
                        },
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    IconButton(onClick = onRepeatClick) {
                        val icon = if (repeatMode == Player.REPEAT_MODE_ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        }
                        val tint = if (repeatMode != Player.REPEAT_MODE_OFF) {
                            primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Utility Action Row: Queue | Sleep Timer | Lyrics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showQueueSheet = true }) {
                        Icon(
                            Icons.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Cola (${queue.size})",
                            style = MonoTabularStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TextButton(onClick = { showSleepTimerDialog = true }) {
                        Icon(
                            Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = if (sleepTimerRemainingMs != null) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = sleepTimerRemainingMs?.let { formatTime(it) } ?: "Temporizador",
                            style = MonoTabularStyle.copy(fontSize = 12.sp),
                            color = if (sleepTimerRemainingMs != null) primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TextButton(onClick = { showLyricsSheet = true }) {
                        Icon(
                            Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Letra",
                            style = MonoTabularStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showSleepTimerDialog) {
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text("Temporizador de apagado") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Baja el volumen suavemente los últimos 5 segundos y pausa la música.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15, 30, 45, 60).forEach { mins ->
                            FilledTonalButton(
                                onClick = {
                                    onStartSleepTimer(mins)
                                    showSleepTimerDialog = false
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("${mins}m", style = MonoTabularStyle)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (sleepTimerRemainingMs != null) {
                    TextButton(
                        onClick = {
                            onCancelSleepTimer()
                            showSleepTimerDialog = false
                        }
                    ) {
                        Text("Detener", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Cola de reproducción (${queue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                if (queue.isEmpty()) {
                    Text(
                        text = "La cola está vacía.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(queue) { index, qSong ->
                            val isCurrent = qSong.id == song.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isCurrent) primary.copy(alpha = 0.14f) else Color.Transparent
                                    )
                                    .clickable { onPlayQueueIndex(index) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MonoTabularStyle.copy(fontSize = 12.sp),
                                    color = if (isCurrent) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = qSong.title,
                                        color = if (isCurrent) primary else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = qSong.artist,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (index > 0) {
                                    IconButton(onClick = { onMoveQueueItem(index, index - 1) }) {
                                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Subir")
                                    }
                                }
                                if (index < queue.lastIndex) {
                                    IconButton(onClick = { onMoveQueueItem(index, index + 1) }) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Bajar")
                                    }
                                }
                                IconButton(onClick = { onRemoveQueueIndex(index) }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Quitar",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLyricsSheet) {
        var lyrics by remember(song.id) { mutableStateOf<List<LyricLine>?>(null) }
        LaunchedEffect(song.id) {
            lyrics = loadLyricsForSong(song.path)
        }
        val listState = rememberLazyListState()
        val activeLineIdx = remember(lyrics, currentPosition) {
            val lines = lyrics ?: return@remember -1
            lines.indexOfLast { it.timeMs != null && it.timeMs <= currentPosition }
        }
        LaunchedEffect(activeLineIdx) {
            if (activeLineIdx >= 0) {
                listState.animateScrollToItem((activeLineIdx - 2).coerceAtLeast(0))
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showLyricsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Letra · ${song.title}",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                val loaded = lyrics
                when {
                    loaded == null -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = primary)
                        }
                    }
                    loaded.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No se encontró archivo .lrc junto a esta canción.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.heightIn(max = 420.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(loaded) { idx, line ->
                                val isCurrent = idx == activeLineIdx
                                Text(
                                    text = line.text,
                                    fontSize = if (isCurrent) 19.sp else 16.sp,
                                    fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (isCurrent) primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showVisualSheet) {
        var selectedCat by remember { mutableStateOf<VisualCategory?>(null) }
        val filteredPresets = remember(selectedCat) {
            if (selectedCat == null) VisualPresetsCatalog.all
            else VisualPresetsCatalog.all.filter { it.category == selectedCat }
        }

        ModalBottomSheet(
            onDismissRequest = { showVisualSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Efectos Visuales (${VisualPresetsCatalog.all.size} GPU)",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 10.dp)
                )

                // Quick 2D & Off options
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    FilterChip(
                        selected = visualMode == ActiveVisualMode.Bars2D,
                        onClick = { visualMode = ActiveVisualMode.Bars2D; showVisualSheet = false },
                        label = { Text("Barras 2D", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = visualMode == ActiveVisualMode.Wave2D,
                        onClick = { visualMode = ActiveVisualMode.Wave2D; showVisualSheet = false },
                        label = { Text("Ondas 2D", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = visualMode == ActiveVisualMode.Off,
                        onClick = { visualMode = ActiveVisualMode.Off; showVisualSheet = false },
                        label = { Text("Apagado", fontSize = 11.sp) }
                    )
                }

                // Auto-change mode selector (Fixed / On Track / Every Xs)
                Text(
                    text = "Cambio automático",
                    style = MonoTabularStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    items(VisualAutoChangeMode.entries) { mode ->
                        FilterChip(
                            selected = autoChangeMode == mode,
                            onClick = {
                                autoChangeMode = mode
                                VisualPrefs.setAutoChangeMode(context, mode)
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            label = { Text(mode.label, fontSize = 11.sp) }
                        )
                    }
                }

                // Category filter chips
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedCat == null,
                            onClick = { selectedCat = null },
                            label = { Text("Todos (${VisualPresetsCatalog.all.size})", fontSize = 12.sp) }
                        )
                    }
                    items(VisualCategory.entries) { cat ->
                        val cnt = VisualPresetsCatalog.all.count { it.category == cat }
                        FilterChip(
                            selected = selectedCat == cat,
                            onClick = { selectedCat = cat },
                            label = { Text("${cat.label} ($cnt)", fontSize = 12.sp) }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredPresets, key = { it.id }) { preset ->
                        val isSelected = gpuPreset?.id == preset.id
                        val locked = preset.isPro && !isPro
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) primary.copy(alpha = 0.16f) else SurfaceLevel2
                                )
                                .clickable {
                                    showVisualSheet = false
                                    if (locked) {
                                        onRequirePro()
                                    } else {
                                        visualMode = ActiveVisualMode.Gpu(preset)
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                if (preset.useArtworkColor) primary else Color(preset.colorA),
                                                Color(preset.colorB)
                                            )
                                        )
                                    )
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preset.label,
                                    color = if (isSelected) primary else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                                Text(
                                    text = preset.category.label,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            when {
                                isSelected -> Icon(Icons.Rounded.Check, contentDescription = null, tint = primary)
                                locked -> Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = "Pro",
                                    tint = primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}
