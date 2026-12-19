package com.example.sikrepmus.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.example.sikrepmus.data.model.Song
import com.example.sikrepmus.data.repository.CoverSwipeAnimation
import com.example.sikrepmus.data.repository.ProgressBarStyle
import com.example.sikrepmus.playback.AudioVisualizerBus
import com.example.sikrepmus.playback.VisualizerData
import com.example.sikrepmus.ui.components.MusicVisualizer
import com.example.sikrepmus.ui.components.VisualizerStyle
import com.example.sikrepmus.ui.theme.ArtworkColors
import com.example.sikrepmus.ui.theme.HairlineBorder
import com.example.sikrepmus.ui.theme.MonoTabularStyle
import com.example.sikrepmus.ui.theme.ObsidianBg
import com.example.sikrepmus.ui.theme.SantaHatOverlay
import com.example.sikrepmus.ui.theme.SurfaceLevel2
import com.example.sikrepmus.ui.visualizer.AnilloEspectro
import com.example.sikrepmus.ui.visualizer.EstiloAnillo
import com.example.sikrepmus.ui.visualizer.GpuVisualPreset
import com.example.sikrepmus.ui.visualizer.OpenGLMusicVisualizer
import com.example.sikrepmus.ui.visualizer.VisualAutoChangeMode
import com.example.sikrepmus.ui.visualizer.VisualCategory
import com.example.sikrepmus.ui.visualizer.VisualPrefs
import com.example.sikrepmus.ui.visualizer.VisualPresetsCatalog
import com.example.sikrepmus.util.CoverArtManager
import com.example.sikrepmus.util.LyricsPrefs
import com.example.sikrepmus.util.LyricsResult
import com.example.sikrepmus.util.OnlineCoverCandidate
import com.example.sikrepmus.util.buildExportLrcFileName
import com.example.sikrepmus.util.buildGoogleLyricsSearchUrl
import com.example.sikrepmus.util.formatLrcTimestamp
import com.example.sikrepmus.util.loadLocalLyrics
import com.example.sikrepmus.util.readRawUserLyrics
import com.example.sikrepmus.util.rememberSongCoverModel
import com.example.sikrepmus.util.saveUserLyrics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class LyricsSheetMode {
    VIEW,
    EDIT,
    SYNC
}

sealed interface ActiveVisualMode {
    data class Gpu(val preset: GpuVisualPreset) : ActiveVisualMode
    data class SpectrumRing(val estilo: EstiloAnillo) : ActiveVisualMode
    data object Bars2D : ActiveVisualMode
    data object Wave2D : ActiveVisualMode
    data object Off : ActiveVisualMode

    val label: String
        get() = when (this) {
            is Gpu -> preset.label
            is SpectrumRing -> "Anillo (${estilo.etiqueta})"
            Bars2D -> "Barras 2D"
            Wave2D -> "Ondas 2D"
            Off -> "Apagado"
        }
}

private fun ActiveVisualMode.toPrefKey(): String = when (this) {
    is ActiveVisualMode.Gpu -> "gpu:${preset.id}"
    is ActiveVisualMode.SpectrumRing -> "ring:${estilo.id}"
    ActiveVisualMode.Bars2D -> "bars2d"
    ActiveVisualMode.Wave2D -> "wave2d"
    ActiveVisualMode.Off -> "off"
}

private fun parseVisualModeKey(key: String, isPro: Boolean): ActiveVisualMode {
    return when {
        key == "off" -> ActiveVisualMode.Off
        key == "bars2d" -> ActiveVisualMode.Bars2D
        key == "wave2d" -> ActiveVisualMode.Wave2D
        key.startsWith("ring:") -> {
            if (isPro) {
                val id = key.removePrefix("ring:")
                val estilo = EstiloAnillo.entries.find { it.id == id } ?: EstiloAnillo.BARRAS
                ActiveVisualMode.SpectrumRing(estilo)
            } else {
                val fallback = VisualPresetsCatalog.all.firstOrNull { !it.isPro } ?: VisualPresetsCatalog.all.first()
                ActiveVisualMode.Gpu(fallback)
            }
        }
        key.startsWith("gpu:") -> {
            val id = key.removePrefix("gpu:")
            val found = VisualPresetsCatalog.all.find { it.id == id && (!it.isPro || isPro) }
                ?: VisualPresetsCatalog.all.firstOrNull { !it.isPro || isPro }
                ?: VisualPresetsCatalog.all.first()
            ActiveVisualMode.Gpu(found)
        }
        else -> ActiveVisualMode.Gpu(VisualPresetsCatalog.all.first())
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
    onOpenEqualizer: () -> Unit = {},
    coverSwipeAnimation: CoverSwipeAnimation = CoverSwipeAnimation.DESCENSO,
    progressBarStyle: ProgressBarStyle = ProgressBarStyle.CLASSIC,
    bassHapticsEnabled: Boolean = false,
    onOptionClick: (String) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val effectiveSwipeAnim = if (coverSwipeAnimation.isPro && !isPro) CoverSwipeAnimation.DESCENSO else coverSwipeAnimation
    val effectiveProgressStyle = if (progressBarStyle.isPro && !isPro) ProgressBarStyle.CLASSIC else progressBarStyle
    val effectiveBassHaptics = bassHapticsEnabled && isPro

    LaunchedEffect(effectiveBassHaptics, isPlaying) {
        if (!effectiveBassHaptics || !isPlaying) return@LaunchedEffect
        val vibrator = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull() ?: return@LaunchedEffect
        if (!vibrator.hasVibrator()) return@LaunchedEffect

        var avgBass = 0f
        var lastVibMs = 0L
        AudioVisualizerBus.data.collect { data ->
            avgBass = avgBass * 0.93f + data.bass * 0.07f
            val now = android.os.SystemClock.elapsedRealtime()
            if (data.bass - avgBass > 0.08f && data.bass > 0.32f && now - lastVibMs >= 160L) {
                lastVibMs = now
                runCatching {
                    val durMs = (32L + (data.bass * 24f).toLong()).coerceIn(32L, 58L)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val amp = if (vibrator.hasAmplitudeControl()) {
                            (140 + (data.bass * 115f).toInt()).coerceIn(140, 255)
                        } else {
                            VibrationEffect.DEFAULT_AMPLITUDE
                        }
                        val effect = VibrationEffect.createOneShot(durMs, amp)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val attrs = VibrationAttributes.Builder()
                                .setUsage(VibrationAttributes.USAGE_MEDIA)
                                .build()
                            vibrator.vibrate(effect, attrs)
                        } else {
                            vibrator.vibrate(effect)
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(durMs)
                    }
                }
            }
        }
    }
    var isDragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableLongStateOf(0L) }
    val displayPosition = if (isDragging) dragPosition else currentPosition

    var showMenu by remember { mutableStateOf(false) }
    var showVisualSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showCoverSheet by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    val coverVersion by CoverArtManager.coverVersion.collectAsState()
    val coverModel = rememberSongCoverModel(song)
    var visualMode by remember {
        mutableStateOf(parseVisualModeKey(VisualPrefs.getVisualModeKey(context), isPro))
    }
    LaunchedEffect(visualMode) {
        VisualPrefs.setVisualModeKey(context, visualMode.toPrefKey())
    }
    var autoChangeMode by remember {
        mutableStateOf(VisualPrefs.getAutoChangeMode(context))
    }
    var showPcmWave by remember {
        mutableStateOf(VisualPrefs.getShowPcmWave(context))
    }
    var favoritePresetIds by remember {
        mutableStateOf(VisualPrefs.getFavoritePresetIds(context))
    }
    var fadeControlsMode by remember {
        mutableStateOf(VisualPrefs.getFadeControls(context))
    }
    var combineGpuWithRing by remember {
        mutableStateOf(VisualPrefs.getCombineGpuWithRing(context))
    }
    var lastGpuPresetId by remember {
        mutableStateOf(VisualPrefs.getLastGpuPresetId(context))
    }
    var isImmersiveVisuals by remember { mutableStateOf(false) }
    var showImmersiveLyrics by remember { mutableStateOf(true) }

    var lyricsResult by remember(song.id) { mutableStateOf<LyricsResult?>(null) }
    var lyricsRefreshCounter by remember(song.id) { mutableIntStateOf(0) }
    val globalLyricsOffsetMs by LyricsPrefs.offsetMs.collectAsState()
    var songLyricsOffsetMs by remember(song.id) {
        mutableLongStateOf(LyricsPrefs.getSongOffsetMs(context, song.id))
    }
    LaunchedEffect(Unit) {
        LyricsPrefs.init(context)
    }
    LaunchedEffect(song.id, lyricsRefreshCounter) {
        lyricsResult = null
        lyricsResult = loadLocalLyrics(
            context = context,
            songPath = song.path,
            contentUri = song.contentUri,
            title = song.title,
            artist = song.artist,
            songId = song.id
        )
    }
    val totalLyricsOffsetMs = globalLyricsOffsetMs + songLyricsOffsetMs
    val effectiveLyricsPosition = (currentPosition + totalLyricsOffsetMs).coerceAtLeast(0L)
    val activeLyricIdx = remember(lyricsResult, effectiveLyricsPosition) {
        val lines = lyricsResult?.lines ?: return@remember -1
        lines.indexOfLast { it.timeMs != null && it.timeMs <= effectiveLyricsPosition }
    }

    val gpuPreset = (visualMode as? ActiveVisualMode.Gpu)?.preset
    LaunchedEffect(gpuPreset?.id) {
        val id = gpuPreset?.id ?: return@LaunchedEffect
        if (id != lastGpuPresetId) {
            lastGpuPresetId = id
            VisualPrefs.setLastGpuPresetId(context, id)
        }
    }
    val activeGpuPreset: GpuVisualPreset? = when {
        gpuPreset != null -> gpuPreset
        visualMode is ActiveVisualMode.SpectrumRing && combineGpuWithRing && isPro -> {
            VisualPresetsCatalog.all.find { it.id == lastGpuPresetId && (!it.isPro || isPro) }
                ?: VisualPresetsCatalog.all.firstOrNull { !it.isPro || isPro }
        }
        else -> null
    }

    fun stepVisualPreset(delta: Int) {
        val unlocked = VisualPresetsCatalog.all
            .filter { !it.isPro || isPro }
            .sortedByDescending { it.id in favoritePresetIds }
        if (unlocked.isNotEmpty()) {
            val curIdx = unlocked.indexOfFirst { it.id == gpuPreset?.id }.coerceAtLeast(0)
            val nextIdx = ((curIdx + delta) % unlocked.size + unlocked.size) % unlocked.size
            visualMode = ActiveVisualMode.Gpu(unlocked[nextIdx])
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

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
            .background(if (activeGpuPreset != null) Color.Transparent else ObsidianBg)
            .clickable(
                enabled = isImmersiveVisuals || activeGpuPreset != null,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                if (isImmersiveVisuals) {
                    isImmersiveVisuals = false
                } else {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    isImmersiveVisuals = true
                }
            }
    ) {
        // Background Layer: OpenGL ES GPU Shaders OR Dynamic Artwork Ambient Gradient
        if (activeGpuPreset != null) {
            OpenGLMusicVisualizer(
                preset = activeGpuPreset,
                accentColor = artworkColors.accent,
                isPlaying = isPlaying,
                showPcmWave = showPcmWave,
                modifier = Modifier.fillMaxSize()
            )
            if (!isImmersiveVisuals) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = if (fadeControlsMode) {
                                    listOf(
                                        ObsidianBg.copy(alpha = 0.18f),
                                        ObsidianBg.copy(alpha = 0.06f),
                                        ObsidianBg.copy(alpha = 0.35f)
                                    )
                                } else {
                                    listOf(
                                        ObsidianBg.copy(alpha = 0.72f),
                                        ObsidianBg.copy(alpha = 0.48f),
                                        ObsidianBg.copy(alpha = 0.90f)
                                    )
                                }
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
            var verticalDragOffset by remember { mutableFloatStateOf(0f) }
            val animatedDragOffset by animateFloatAsState(
                targetValue = verticalDragOffset,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "playerSwipeDown"
            )

            val controlsAlpha by animateFloatAsState(
                targetValue = if (activeGpuPreset != null && fadeControlsMode) 0.42f else 1f,
                animationSpec = tween(300),
                label = "fadeControlsAlpha"
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = animatedDragOffset.coerceAtLeast(0f)
                        alpha = ((1f - (animatedDragOffset / 900f)).coerceIn(0.45f, 1f)) * controlsAlpha
                    }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                when {
                                    verticalDragOffset > 160f -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onClose()
                                    }
                                    verticalDragOffset < -130f -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showQueueSheet = true
                                    }
                                }
                                verticalDragOffset = 0f
                            },
                            onDragCancel = {
                                verticalDragOffset = 0f
                            },
                            onVerticalDrag = { _, dragAmount ->
                                verticalDragOffset = (verticalDragOffset + dragAmount).coerceIn(-240f, 360f)
                            }
                        )
                    }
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
                        var pillDragX by remember { mutableFloatStateOf(0f) }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = SurfaceLevel2.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier
                                .pointerInput(gpuPreset?.id, isPro, favoritePresetIds) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { pillDragX = 0f },
                                        onDragEnd = {
                                            when {
                                                pillDragX < -45f -> stepVisualPreset(1)
                                                pillDragX > 45f -> stepVisualPreset(-1)
                                            }
                                            pillDragX = 0f
                                        },
                                        onDragCancel = { pillDragX = 0f },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            pillDragX += dragAmount
                                        }
                                    )
                                }
                                .clickable { showVisualSheet = true }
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
                            onClick = { stepVisualPreset(1) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = "Siguiente efecto",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }

                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = "Más opciones",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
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

                Spacer(modifier = Modifier.weight(0.08f))

                // Album Art with Swipe-to-Skip Gesture & Bass-Reactive Scale
                var dragOffsetX by remember(song.id) { mutableFloatStateOf(0f) }
                val animatedOffsetX by animateFloatAsState(
                    targetValue = dragOffsetX,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "artDragX"
                )
                val liveBassData by AudioVisualizerBus.data.collectAsState()
                val bassPulse = if (isPlaying && visualMode != ActiveVisualMode.Off) {
                    liveBassData.bass * 0.04f
                } else 0f
                val albumScale by animateFloatAsState(
                    targetValue = if (isPlaying) (0.98f + bassPulse) else 0.88f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "albumScale"
                )

                val ringMode = visualMode as? ActiveVisualMode.SpectrumRing
                val coverShape = if (ringMode != null) CircleShape else RoundedCornerShape(26.dp)
                var ringVinylAngle by remember { mutableFloatStateOf(0f) }
                LaunchedEffect(ringMode != null, isPlaying) {
                    if (ringMode == null || !isPlaying) return@LaunchedEffect
                    var lastNs = System.nanoTime()
                    while (true) {
                        withFrameNanos { now ->
                            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                            lastNs = now
                            ringVinylAngle = (ringVinylAngle + dt * 28f) % 360f
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .aspectRatio(1f)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (ringMode != null) {
                        AnilloEspectro(
                            estilo = ringMode.estilo,
                            reproduciendo = isPlaying,
                            colorAcento = primary,
                            mostrarOndaPcm = showPcmWave,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxSize(if (ringMode != null) 0.66f else 1f)
                            .pointerInput(song.id) {
                                val swipeThresholdPx = 56.dp.toPx()
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        when {
                                            dragOffsetX < -swipeThresholdPx -> {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onNextClick()
                                            }
                                            dragOffsetX > swipeThresholdPx -> {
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
                            }
                            .graphicsLayer {
                                val absX = kotlin.math.abs(animatedOffsetX)
                                when (effectiveSwipeAnim) {
                                    CoverSwipeAnimation.DESLIZAR -> {
                                        scaleX = albumScale
                                        scaleY = albumScale
                                        translationX = animatedOffsetX
                                    }
                                    CoverSwipeAnimation.SOBRE_DESLIZAR -> {
                                        scaleX = albumScale
                                        scaleY = albumScale
                                        translationX = animatedOffsetX * 1.18f
                                        alpha = (1f - absX / 520f).coerceIn(0.45f, 1f)
                                    }
                                    CoverSwipeAnimation.CASCADA -> {
                                        val s = albumScale * (1f - absX / 900f).coerceIn(0.76f, 1f)
                                        scaleX = s
                                        scaleY = s
                                        translationX = animatedOffsetX
                                        translationY = absX * 0.22f
                                    }
                                    CoverSwipeAnimation.CUBO -> {
                                        scaleX = albumScale
                                        scaleY = albumScale
                                        translationX = animatedOffsetX * 0.72f
                                        rotationY = (animatedOffsetX / 7f).coerceIn(-38f, 38f)
                                        cameraDistance = 14f * density
                                    }
                                    CoverSwipeAnimation.ROTAR -> {
                                        scaleX = albumScale
                                        scaleY = albumScale
                                        translationX = animatedOffsetX
                                        rotationZ = (animatedOffsetX / 12f).coerceIn(-22f, 22f)
                                    }
                                    CoverSwipeAnimation.DESCENSO -> {
                                        scaleX = albumScale
                                        scaleY = albumScale
                                        translationX = animatedOffsetX
                                        translationY = absX * 0.14f
                                        rotationZ = (animatedOffsetX / 35f).coerceIn(-6f, 6f)
                                    }
                                }
                                if (ringMode != null) {
                                    rotationZ += ringVinylAngle
                                }
                            }
                            .shadow(
                                elevation = 24.dp,
                                shape = coverShape,
                                ambientColor = primary,
                                spotColor = primary
                            ),
                        shape = coverShape,
                        border = BorderStroke(1.dp, HairlineBorder)
                    ) {
                        AsyncImage(
                            model = coverModel,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = ObsidianBg.copy(alpha = 0.74f),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .size(38.dp)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showCoverSheet = true
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = "Cambiar o buscar portada",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (isChristmasTheme) {
                        SantaHatOverlay(
                            modifier = if (ringMode != null) {
                                Modifier
                                    .size(54.dp)
                                    .align(Alignment.TopCenter)
                                    .offset(x = (-22).dp, y = 26.dp)
                            } else {
                                Modifier
                                    .size(76.dp)
                                    .align(Alignment.TopStart)
                                    .offset(x = (-14).dp, y = (-22).dp)
                            }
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
                        val liveVis2d by AudioVisualizerBus.data.collectAsState()
                        MusicVisualizer(
                            data = liveVis2d,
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

                // Audiophile Progress Bar with Tabular Mono Timers
                Column(modifier = Modifier.fillMaxWidth()) {
                    AudiophileProgressBar(
                        songId = song.id,
                        style = effectiveProgressStyle,
                        isPlaying = isPlaying,
                        currentPosition = displayPosition,
                        totalDuration = totalDuration,
                        isDragging = isDragging,
                        accentColor = primary,
                        onDragStartOrChange = { pos ->
                            isDragging = true
                            dragPosition = pos
                        },
                        onDragEnd = { pos ->
                            onSeek(pos)
                            isDragging = false
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatTime(displayPosition),
                            style = MonoTabularStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (isDragging) primary else MaterialTheme.colorScheme.onSurfaceVariant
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

                // Utility Action Row: Equalizer | Queue | Sleep Timer | Lyrics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onOpenEqualizer,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Equalizer,
                            contentDescription = "Ecualizador",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Ecu",
                            style = MonoTabularStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TextButton(
                        onClick = { showQueueSheet = true },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Cola (${queue.size})",
                            style = MonoTabularStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TextButton(
                        onClick = { showSleepTimerDialog = true },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = if (sleepTimerRemainingMs != null) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = sleepTimerRemainingMs?.let { formatTime(it) } ?: "Timer",
                            style = MonoTabularStyle.copy(fontSize = 11.sp),
                            color = if (sleepTimerRemainingMs != null) primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TextButton(
                        onClick = { showLyricsSheet = true },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Letra",
                            style = MonoTabularStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Translucent Next-Track Pill (adapts to title width, scrolls long names, updates live)
                val currentQueueIndex = remember(queue, song.id) {
                    queue.indexOfFirst { it.id == song.id }
                }
                val (nextIcon, nextLabel) = when {
                    repeatMode == Player.REPEAT_MODE_ONE -> {
                        Icons.Rounded.RepeatOne to "Repetir · ${song.title}"
                    }
                    currentQueueIndex >= 0 && currentQueueIndex + 1 < queue.size -> {
                        val icon = if (isShuffleEnabled) Icons.Rounded.Shuffle else Icons.Rounded.SkipNext
                        icon to "Siguiente · ${queue[currentQueueIndex + 1].title}"
                    }
                    repeatMode == Player.REPEAT_MODE_ALL && queue.isNotEmpty() -> {
                        Icons.Rounded.Repeat to "Siguiente · ${queue.first().title}"
                    }
                    else -> {
                        Icons.Rounded.QueueMusic to "Fin de la cola"
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.38f),
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 6.dp)
                        .widthIn(max = 310.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { showQueueSheet = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = nextIcon,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        AnimatedContent(
                            targetState = nextLabel,
                            label = "next_track_pill"
                        ) { labelText ->
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                maxLines = 1,
                                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                            )
                        }
                    }
                }
            }
        }

        // Fullscreen Visuals + Beat-Reactive Synced Lyrics Overlay
        AnimatedVisibility(
            visible = isImmersiveVisuals,
            enter = fadeIn(tween(300)),
            exit = fadeOut(tween(200))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(24.dp)
            ) {
                if (lyricsResult?.isSynced == true) {
                    IconButton(
                        onClick = { showImmersiveLyrics = !showImmersiveLyrics },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .background(ObsidianBg.copy(alpha = 0.45f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = "Mostrar u ocultar letra",
                            tint = if (showImmersiveLyrics) primary else Color.White.copy(alpha = 0.7f)
                        )
                    }
                }

                val syncedLines = lyricsResult?.lines
                if (showImmersiveLyrics && lyricsResult?.isSynced == true && syncedLines != null && activeLyricIdx >= 0) {
                    val liveLyricVis by AudioVisualizerBus.data.collectAsState()
                    val bassPulseScale by animateFloatAsState(
                        targetValue = if (isPlaying) 1f + (liveLyricVis.bass * 0.08f).coerceIn(0f, 0.10f) else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "immersiveLyricPulse"
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .background(
                                ObsidianBg.copy(alpha = 0.34f),
                                RoundedCornerShape(22.dp)
                            )
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        syncedLines.getOrNull(activeLyricIdx - 1)?.let { prev ->
                            Text(
                                text = prev.text,
                                color = Color.White.copy(alpha = 0.48f),
                                fontSize = 15.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        syncedLines.getOrNull(activeLyricIdx)?.let { active ->
                            Text(
                                text = active.text,
                                color = Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = bassPulseScale
                                    scaleY = bassPulseScale
                                }
                            )
                        }
                        syncedLines.getOrNull(activeLyricIdx + 1)?.let { next ->
                            Text(
                                text = next.text,
                                color = Color.White.copy(alpha = 0.56f),
                                fontSize = 16.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Text(
                    text = "Tocá para salir",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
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
        val currentIdx = remember(queue, song.id) {
            queue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        }
        val queueListState = rememberLazyListState(initialFirstVisibleItemIndex = currentIdx)

        val queueSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val queueConsumeScroll = rememberConsumeSheetNestedScroll()
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = queueSheetState,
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
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                if (isShuffleEnabled && queue.size > 1) {
                    Surface(
                        color = primary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Modo aleatorio activo · Reproduciendo en orden aleatorio",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                if (queue.isEmpty()) {
                    Text(
                        text = "La cola está vacía.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        state = queueListState,
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .nestedScroll(queueConsumeScroll),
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
        val lyricsScope = rememberCoroutineScope()
        var sheetMode by remember(song.id) { mutableStateOf(LyricsSheetMode.VIEW) }
        var editText by remember(song.id) { mutableStateOf("") }
        var syncLines by remember(song.id) { mutableStateOf<List<String>>(emptyList()) }
        var syncTimestamps by remember(song.id) { mutableStateOf<List<Long?>>(emptyList()) }
        var syncIndex by remember(song.id) { mutableIntStateOf(0) }
        var pendingExportText by remember(song.id) { mutableStateOf("") }

        val exportLrcLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/octet-stream")
        ) { uri ->
            if (uri != null && pendingExportText.isNotBlank()) {
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(pendingExportText.toByteArray(Charsets.UTF_8))
                    }
                    true
                }.getOrDefault(false)
                Toast.makeText(
                    context,
                    if (ok) "Archivo .lrc exportado" else "No se pudo exportar el .lrc",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        val openGoogleLyrics: () -> Unit = {
            val url = buildGoogleLyricsSearchUrl(song.title, song.artist)
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(intent)
            }.onFailure {
                Toast.makeText(context, "No se encontró un navegador para abrir la búsqueda", Toast.LENGTH_SHORT).show()
            }
        }

        val startEditMode: () -> Unit = {
            lyricsScope.launch {
                val savedRaw = readRawUserLyrics(context, song.id)
                editText = savedRaw ?: lyricsResult?.lines?.joinToString("\n") { it.text }.orEmpty()
                sheetMode = LyricsSheetMode.EDIT
            }
        }

        val startSyncMode: () -> Unit = {
            val plainLines = lyricsResult?.lines
                ?.map { it.text.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList()
            if (plainLines.isNotEmpty()) {
                syncLines = plainLines
                syncTimestamps = List(plainLines.size) { null }
                syncIndex = 0
                sheetMode = LyricsSheetMode.SYNC
            }
        }

        val listState = rememberLazyListState()
        LaunchedEffect(activeLyricIdx, sheetMode) {
            if (sheetMode == LyricsSheetMode.VIEW && activeLyricIdx >= 0) {
                listState.animateScrollToItem((activeLyricIdx - 2).coerceAtLeast(0))
            }
        }

        val lyricsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val lyricsConsumeScroll = rememberConsumeSheetNestedScroll()
        ModalBottomSheet(
            onDismissRequest = { showLyricsSheet = false },
            sheetState = lyricsSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (sheetMode) {
                                LyricsSheetMode.VIEW -> "Letra · ${song.title}"
                                LyricsSheetMode.EDIT -> "Pegar / Editar letra"
                                LyricsSheetMode.SYNC -> "Sincronizar .lrc (opcional)"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when (sheetMode) {
                                LyricsSheetMode.VIEW -> {
                                    val base = lyricsResult?.source?.label ?: "Cargando..."
                                    if (lyricsResult?.isSynced == true && totalLyricsOffsetMs != 0L) {
                                        val sign = if (totalLyricsOffsetMs > 0L) "+" else ""
                                        "$base · ${sign}${totalLyricsOffsetMs} ms"
                                    } else {
                                        base
                                    }
                                }
                                LyricsSheetMode.EDIT -> "Pegá la letra y guardala offline para esta canción"
                                LyricsSheetMode.SYNC -> "Tocá el botón al ritmo de la canción (${syncIndex}/${syncLines.size})"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = primary
                        )
                    }
                    if (sheetMode == LyricsSheetMode.VIEW) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    startEditMode()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Pegar o editar letra",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!lyricsResult?.lines.isNullOrEmpty()) {
                                IconButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        startSyncMode()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Timer,
                                        contentDescription = "Sincronizar tiempos .lrc",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val exportContent = lyricsResult?.lines?.joinToString("\n") { line ->
                                            if (line.timeMs != null) {
                                                "${formatLrcTimestamp(line.timeMs)}${line.text}"
                                            } else {
                                                line.text
                                            }
                                        }.orEmpty()
                                        if (exportContent.isNotBlank()) {
                                            pendingExportText = exportContent
                                            exportLrcLauncher.launch(buildExportLrcFileName(song.path, song.title))
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SaveAlt,
                                        contentDescription = "Exportar archivo .lrc",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    openGoogleLyrics()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Buscar letra en Google",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        TextButton(onClick = { sheetMode = LyricsSheetMode.VIEW }) {
                            Text("Volver")
                        }
                    }
                }

                when (sheetMode) {
                    LyricsSheetMode.EDIT -> {
                        OutlinedTextField(
                            value = editText,
                            onValueChange = { editText = it },
                            placeholder = { Text("Pegá acá la letra de la canción...") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 320.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { openGoogleLyrics() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Buscar")
                            }
                            Button(
                                onClick = {
                                    lyricsScope.launch {
                                        val ok = saveUserLyrics(context, song.id, editText)
                                        if (ok) {
                                            Toast.makeText(context, "Letra guardada offline", Toast.LENGTH_SHORT).show()
                                            lyricsRefreshCounter++
                                            sheetMode = LyricsSheetMode.VIEW
                                        } else {
                                            Toast.makeText(context, "Pegá algún texto antes de guardar", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = primary)
                            ) {
                                Text("Guardar letra")
                            }
                        }
                    }

                    LyricsSheetMode.SYNC -> {
                        val currentSyncLine = syncLines.getOrNull(syncIndex)
                        Surface(
                            color = SurfaceLevel2,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = currentSyncLine ?: "¡Todas las líneas marcadas!",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (currentSyncLine != null) primary else MaterialTheme.colorScheme.onSurface
                                )
                                syncLines.getOrNull(syncIndex + 1)?.let { nextLine ->
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Siguiente: $nextLine",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                if (syncIndex < syncLines.size) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val updated = syncTimestamps.toMutableList()
                                    updated[syncIndex] = (currentPosition - 180L).coerceAtLeast(0L)
                                    syncTimestamps = updated
                                    syncIndex++
                                }
                            },
                            enabled = syncIndex < syncLines.size,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = primary)
                        ) {
                            Icon(Icons.Rounded.Timer, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (syncIndex < syncLines.size) "Marcar línea actual (-180 ms)" else "Sincronización completa",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (syncIndex > 0) {
                            val lastIdx = syncIndex - 1
                            val lastTs = syncTimestamps.getOrNull(lastIdx) ?: 0L
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Última: ${formatLrcTimestamp(lastTs)}",
                                    style = MonoTabularStyle.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        val updated = syncTimestamps.toMutableList()
                                        updated[lastIdx] = (lastTs - 100L).coerceAtLeast(0L)
                                        syncTimestamps = updated
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("-0.1s", style = MonoTabularStyle.copy(fontSize = 11.sp))
                                }
                                OutlinedButton(
                                    onClick = {
                                        val updated = syncTimestamps.toMutableList()
                                        updated[lastIdx] = lastTs + 100L
                                        syncTimestamps = updated
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("+0.1s", style = MonoTabularStyle.copy(fontSize = 11.sp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (syncIndex > 0) {
                                        val prev = syncIndex - 1
                                        val updated = syncTimestamps.toMutableList()
                                        updated[prev] = null
                                        syncTimestamps = updated
                                        syncIndex = prev
                                    }
                                },
                                enabled = syncIndex > 0,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Deshacer")
                            }
                            Button(
                                onClick = {
                                    val lrcText = syncLines.mapIndexed { idx, text ->
                                        val ts = syncTimestamps.getOrNull(idx)
                                        if (ts != null) "${formatLrcTimestamp(ts)}$text" else text
                                    }.joinToString("\n")
                                    lyricsScope.launch {
                                        if (saveUserLyrics(context, song.id, lrcText)) {
                                            Toast.makeText(context, ".lrc sincronizado guardado", Toast.LENGTH_SHORT).show()
                                            lyricsRefreshCounter++
                                            sheetMode = LyricsSheetMode.VIEW
                                        }
                                    }
                                },
                                enabled = syncTimestamps.any { it != null },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = primary)
                            ) {
                                Text("Guardar .lrc")
                            }
                        }
                    }

                    LyricsSheetMode.VIEW -> {
                        val loaded = lyricsResult
                        when {
                            loaded == null -> {
                                Box(
                                    modifier = Modifier.fillMaxWidth().height(180.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = primary)
                                }
                            }
                            loaded.lines.isEmpty() -> {
                                Box(
                                    modifier = Modifier.fillMaxWidth().height(230.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "No se encontró letra para esta canción.\nPodés pegarla manualmente o buscarla en Google.\n(Si tenés archivos .lrc, autorizá tu carpeta en Ajustes → Letras .lrc)",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Button(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                startEditMode()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = primary)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Pegar / Agregar letra")
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                openGoogleLyrics()
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Search,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Buscar letra en Google")
                                        }
                                    }
                                }
                            }
                            else -> {
                                if (loaded.isSynced) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Tocá un verso para saltar",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (songLyricsOffsetMs > 0L) "+${songLyricsOffsetMs}ms" else "${songLyricsOffsetMs}ms",
                                                style = MonoTabularStyle.copy(fontSize = 11.sp),
                                                color = primary
                                            )
                                            OutlinedButton(
                                                onClick = {
                                                    val next = (songLyricsOffsetMs - 100L).coerceIn(LyricsPrefs.MIN_OFFSET_MS, LyricsPrefs.MAX_OFFSET_MS)
                                                    songLyricsOffsetMs = next
                                                    LyricsPrefs.setSongOffsetMs(context, song.id, next)
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.height(28.dp)
                                            ) {
                                                Text("-0.1s", style = MonoTabularStyle.copy(fontSize = 10.sp))
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    songLyricsOffsetMs = 0L
                                                    LyricsPrefs.setSongOffsetMs(context, song.id, 0L)
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.height(28.dp)
                                            ) {
                                                Text("0", style = MonoTabularStyle.copy(fontSize = 10.sp))
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val next = (songLyricsOffsetMs + 100L).coerceIn(LyricsPrefs.MIN_OFFSET_MS, LyricsPrefs.MAX_OFFSET_MS)
                                                    songLyricsOffsetMs = next
                                                    LyricsPrefs.setSongOffsetMs(context, song.id, next)
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.height(28.dp)
                                            ) {
                                                Text("+0.1s", style = MonoTabularStyle.copy(fontSize = 10.sp))
                                            }
                                        }
                                    }
                                }
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .heightIn(max = 420.dp)
                                        .nestedScroll(lyricsConsumeScroll),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    itemsIndexed(loaded.lines) { idx, line ->
                                        val isCurrent = loaded.isSynced && idx == activeLyricIdx
                                        val lineTimeMs = line.timeMs
                                        Text(
                                            text = line.text,
                                            fontSize = if (isCurrent) 19.sp else 16.sp,
                                            fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
                                            color = if (isCurrent) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .then(
                                                    if (lineTimeMs != null) {
                                                        Modifier.clickable {
                                                            val targetMs = (lineTimeMs - totalLyricsOffsetMs).coerceAtLeast(0L)
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            onSeek(targetMs)
                                                        }
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .padding(vertical = 5.dp, horizontal = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCoverSheet) {
        val coverScope = rememberCoroutineScope()
        val defaultQuery = remember(song.id) {
            CoverArtManager.buildDefaultQuery(song.title, song.artist)
        }
        var searchQuery by remember(song.id) {
            mutableStateOf(defaultQuery)
        }
        var isSearching by remember(song.id) { mutableStateOf(false) }
        var candidates by remember(song.id) { mutableStateOf<List<OnlineCoverCandidate>>(emptyList()) }
        var hasSearched by remember(song.id) { mutableStateOf(false) }
        var applyingCoverUrl by remember(song.id) { mutableStateOf<String?>(null) }
        val hasCustom = remember(song.id, coverVersion) {
            CoverArtManager.hasCustomCover(context, song.id)
        }
        val runCoverSearch: () -> Unit = {
            val trimmed = searchQuery.trim()
            if (trimmed.isNotEmpty() && !isSearching) {
                val isDefault = trimmed.equals(defaultQuery.trim(), ignoreCase = true)
                coverScope.launch {
                    isSearching = true
                    hasSearched = true
                    candidates = CoverArtManager.searchOnlineCovers(
                        query = trimmed,
                        title = if (isDefault) song.title else "",
                        artist = if (isDefault) song.artist else ""
                    )
                    isSearching = false
                }
            }
        }

        val galleryLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) {
                coverScope.launch {
                    applyingCoverUrl = "gallery"
                    val ok = CoverArtManager.saveCoverFromUri(context, song.id, uri)
                    applyingCoverUrl = null
                    Toast.makeText(
                        context,
                        if (ok) "Portada aplicada ✓" else "No se pudo cargar la imagen",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (ok) showCoverSheet = false
                }
            }
        }

        val coverSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val coverConsumeScroll = rememberConsumeSheetNestedScroll()
        ModalBottomSheet(
            onDismissRequest = { showCoverSheet = false },
            sheetState = coverSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Portada · ${song.title}",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (applyingCoverUrl != null) {
                    Surface(
                        color = primary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Descargando y aplicando portada...",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = primary)
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Galería", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            val q = Uri.encode("${searchQuery.ifBlank { song.title }} album cover")
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?tbm=isch&q=$q"))
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Navegador", maxLines = 1)
                    }
                    if (hasCustom) {
                        OutlinedButton(
                            onClick = {
                                CoverArtManager.removeCustomCover(context, song.id)
                                Toast.makeText(context, "Portada original restablecida", Toast.LENGTH_SHORT).show()
                                showCoverSheet = false
                            },
                            modifier = Modifier.weight(0.9f)
                        ) {
                            Text("Original", maxLines = 1)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Buscar portada en internet") },
                        singleLine = true,
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Limpiar")
                                }
                            }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runCoverSearch() }),
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = { runCoverSearch() },
                        enabled = !isSearching && searchQuery.isNotBlank()
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Buscar")
                    }
                }

                val hasValidAlbum = song.album.isNotBlank() &&
                    !song.album.equals("Álbum Desconocido", ignoreCase = true) &&
                    !song.album.equals("<unknown>", ignoreCase = true)
                if (hasValidAlbum) {
                    AssistChip(
                        onClick = {
                            val albumQuery = CoverArtManager.buildDefaultQuery(song.album, song.artist)
                            searchQuery = albumQuery
                            coverScope.launch {
                                isSearching = true
                                hasSearched = true
                                candidates = CoverArtManager.searchOnlineCovers(albumQuery)
                                isSearching = false
                            }
                        },
                        label = {
                            Text(
                                text = "Buscar por álbum: ${song.album}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }

                when {
                    isSearching -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = primary)
                        }
                    }
                    candidates.isNotEmpty() -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier
                                .heightIn(max = 300.dp)
                                .nestedScroll(coverConsumeScroll),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(candidates) { candidate ->
                                val isApplyingThis = applyingCoverUrl == candidate.highResUrl
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = if (isApplyingThis) 2.dp else 1.dp,
                                        color = if (isApplyingThis) primary else HairlineBorder
                                    ),
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clickable(enabled = applyingCoverUrl == null) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            applyingCoverUrl = candidate.highResUrl
                                            Toast.makeText(
                                                context,
                                                "Descargando portada...",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            coverScope.launch {
                                                val ok = CoverArtManager.saveCoverFromUrl(
                                                    context,
                                                    song.id,
                                                    candidate.highResUrl
                                                )
                                                applyingCoverUrl = null
                                                Toast.makeText(
                                                    context,
                                                    if (ok) "Portada aplicada ✓" else "Error al descargar portada",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                if (ok) showCoverSheet = false
                                            }
                                        }
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        AsyncImage(
                                            model = candidate.previewUrl,
                                            contentDescription = candidate.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (isApplyingThis) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(ObsidianBg.copy(alpha = 0.65f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                CircularProgressIndicator(
                                                    color = primary,
                                                    strokeWidth = 2.5.dp,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    hasSearched -> {
                        Text(
                            text = "No se encontraron portadas para esa búsqueda. Probá editando el título o artista.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    if (showVisualSheet) {
        var selectedCat by remember { mutableStateOf<VisualCategory?>(null) }
        var showFavoritesOnly by remember { mutableStateOf(false) }
        val filteredPresets = remember(selectedCat, showFavoritesOnly, favoritePresetIds) {
            val base = when {
                showFavoritesOnly -> VisualPresetsCatalog.all.filter { it.id in favoritePresetIds }
                selectedCat != null -> VisualPresetsCatalog.all.filter { it.category == selectedCat }
                else -> VisualPresetsCatalog.all
            }
            base.sortedByDescending { it.id in favoritePresetIds }
        }

        val visualSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val visualConsumeScroll = rememberConsumeSheetNestedScroll()
        ModalBottomSheet(
            onDismissRequest = { showVisualSheet = false },
            sheetState = visualSheetState,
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

                // Modo (exclusive modes: Spectrum Ring / 2D Bars / 2D Wave / Off)
                Text(
                    text = "Modo",
                    style = MonoTabularStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    item {
                        val ringActive = visualMode is ActiveVisualMode.SpectrumRing
                        FilterChip(
                            selected = ringActive,
                            onClick = {
                                if (!isPro) {
                                    showVisualSheet = false
                                    onRequirePro()
                                } else if (ringActive) {
                                    val fallbackPreset = VisualPresetsCatalog.all
                                        .find { it.id == lastGpuPresetId && (!it.isPro || isPro) }
                                        ?: VisualPresetsCatalog.all.firstOrNull { !it.isPro || isPro }
                                    visualMode = fallbackPreset?.let { ActiveVisualMode.Gpu(it) } ?: ActiveVisualMode.Off
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else {
                                    visualMode = ActiveVisualMode.SpectrumRing(VisualPrefs.getRingStyle(context))
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            leadingIcon = if (!isPro) {
                                { Icon(Icons.Rounded.Lock, contentDescription = "Pro", modifier = Modifier.size(13.dp)) }
                            } else null,
                            label = { Text("Anillo de espectro", fontSize = 11.sp) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = visualMode == ActiveVisualMode.Bars2D,
                            onClick = { visualMode = ActiveVisualMode.Bars2D; showVisualSheet = false },
                            label = { Text("Barras 2D", fontSize = 11.sp) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = visualMode == ActiveVisualMode.Wave2D,
                            onClick = { visualMode = ActiveVisualMode.Wave2D; showVisualSheet = false },
                            label = { Text("Ondas 2D", fontSize = 11.sp) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = visualMode == ActiveVisualMode.Off,
                            onClick = { visualMode = ActiveVisualMode.Off; showVisualSheet = false },
                            label = { Text("Apagado", fontSize = 11.sp) }
                        )
                    }
                }

                val currentRing = visualMode as? ActiveVisualMode.SpectrumRing
                if (currentRing != null) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        items(EstiloAnillo.entries) { estilo ->
                            FilterChip(
                                selected = currentRing.estilo == estilo,
                                onClick = {
                                    VisualPrefs.setRingStyle(context, estilo)
                                    visualMode = ActiveVisualMode.SpectrumRing(estilo)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                label = { Text(estilo.etiqueta, fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Combinar con fondo GPU",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Efecto OpenGL detrás del anillo · Mayor consumo de batería",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = combineGpuWithRing,
                            onCheckedChange = {
                                combineGpuWithRing = it
                                VisualPrefs.setCombineGpuWithRing(context, it)
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        )
                    }
                }

                // Opciones (overlay toggles: PCM Wave / Fade)
                Text(
                    text = "Opciones",
                    style = MonoTabularStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    item {
                        FilterChip(
                            selected = showPcmWave,
                            onClick = {
                                showPcmWave = !showPcmWave
                                VisualPrefs.setShowPcmWave(context, showPcmWave)
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            label = { Text("Onda PCM", fontSize = 11.sp) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = fadeControlsMode,
                            onClick = {
                                fadeControlsMode = !fadeControlsMode
                                VisualPrefs.setFadeControls(context, fadeControlsMode)
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            label = { Text("Fundido", fontSize = 11.sp) }
                        )
                    }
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
                            selected = selectedCat == null && !showFavoritesOnly,
                            onClick = {
                                selectedCat = null
                                showFavoritesOnly = false
                            },
                            label = { Text("Todos (${VisualPresetsCatalog.all.size})", fontSize = 12.sp) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = showFavoritesOnly,
                            onClick = {
                                showFavoritesOnly = !showFavoritesOnly
                                if (showFavoritesOnly) selectedCat = null
                            },
                            label = { Text("♥ Favoritos (${favoritePresetIds.size})", fontSize = 12.sp) }
                        )
                    }
                    items(VisualCategory.entries) { cat ->
                        val cnt = VisualPresetsCatalog.all.count { it.category == cat }
                        FilterChip(
                            selected = selectedCat == cat && !showFavoritesOnly,
                            onClick = {
                                showFavoritesOnly = false
                                selectedCat = cat
                            },
                            label = { Text("${cat.label} ($cnt)", fontSize = 12.sp) }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .heightIn(max = 380.dp)
                        .nestedScroll(visualConsumeScroll),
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
                            val isFav = preset.id in favoritePresetIds
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    favoritePresetIds = VisualPrefs.toggleFavoritePreset(context, preset.id)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isFav) "Quitar de favoritos" else "Marcar favorito",
                                    tint = if (isFav) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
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

@Composable
private fun AudiophileProgressBar(
    songId: Long,
    style: ProgressBarStyle,
    isPlaying: Boolean,
    currentPosition: Long,
    totalDuration: Long,
    isDragging: Boolean,
    accentColor: Color,
    onDragStartOrChange: (Long) -> Unit,
    onDragEnd: (Long) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val barsCount = 56
    val barHeights = remember(songId) {
        val rnd = java.util.Random(songId * 31L + 17L)
        FloatArray(barsCount) { idx ->
            val env = 0.45f + 0.55f * kotlin.math.sin((idx.toFloat() / barsCount) * kotlin.math.PI).toFloat()
            (0.24f + rnd.nextFloat() * 0.76f) * env
        }
    }
    val squigglePath = remember { Path() }
    var wavePhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(style, isPlaying) {
        if (style != ProgressBarStyle.SQUIGGLY || !isPlaying) return@LaunchedEffect
        var lastNs = System.nanoTime()
        while (true) {
            withFrameNanos { now ->
                val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNs = now
                wavePhase = (wavePhase + dt * 5.5f) % 628.3f
            }
        }
    }

    val safeDuration = totalDuration.coerceAtLeast(1L)
    val fraction = (currentPosition.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        if (isDragging) {
            Surface(
                color = accentColor,
                shape = RoundedCornerShape(50),
                shadowElevation = 6.dp,
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Text(
                    text = formatTime(currentPosition),
                    style = MonoTabularStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Black),
                    color = Color.Black,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .align(Alignment.BottomCenter)
                .pointerInput(songId, safeDuration) {
                    detectTapGestures { offset ->
                        val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val target = (ratio * safeDuration).toLong()
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDragEnd(target)
                    }
                }
                .pointerInput(songId, safeDuration) {
                    var latestPos = currentPosition
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            latestPos = (ratio * safeDuration).toLong()
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDragStartOrChange(latestPos)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val ratio = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            latestPos = (ratio * safeDuration).toLong()
                            onDragStartOrChange(latestPos)
                        },
                        onDragEnd = { onDragEnd(latestPos) },
                        onDragCancel = { onDragEnd(latestPos) }
                    )
                }
        ) {
            val centerY = size.height * 0.5f
            val playheadX = fraction * size.width

            when (style) {
                ProgressBarStyle.CLASSIC -> {
                    val trackH = 4.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.18f),
                        topLeft = Offset(0f, centerY - trackH / 2f),
                        size = Size(size.width, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                    if (playheadX > 0f) {
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset(0f, centerY - trackH / 2f),
                            size = Size(playheadX, trackH),
                            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                        )
                    }
                    drawCircle(
                        color = Color.White,
                        radius = (if (isDragging) 9.dp else 6.5.dp).toPx(),
                        center = Offset(playheadX, centerY)
                    )
                }

                ProgressBarStyle.HIFI_BARS -> {
                    val slotW = size.width / barsCount
                    val barW = (slotW * 0.56f).coerceIn(3f, 8f)
                    val corner = CornerRadius(barW / 2f, barW / 2f)
                    val maxH = size.height * 0.86f

                    for (i in 0 until barsCount) {
                        val barCenterX = (i + 0.5f) * slotW
                        val h = (barHeights[i] * maxH).coerceAtLeast(4f)
                        val isPlayed = barCenterX <= playheadX
                        drawRoundRect(
                            color = if (isPlayed) accentColor else Color.White.copy(alpha = 0.22f),
                            topLeft = Offset(barCenterX - barW / 2f, centerY - h / 2f),
                            size = Size(barW, h),
                            cornerRadius = corner
                        )
                    }

                    val needleW = 3.5.dp.toPx()
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.35f),
                        topLeft = Offset(playheadX - needleW, 0f),
                        size = Size(needleW * 2f, size.height),
                        cornerRadius = CornerRadius(needleW, needleW)
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(playheadX - needleW / 2f, 2f),
                        size = Size(needleW, size.height - 4f),
                        cornerRadius = CornerRadius(needleW / 2f, needleW / 2f)
                    )
                }

                ProgressBarStyle.SQUIGGLY -> {
                    val trackH = 3.dp.toPx()
                    drawLine(
                        color = Color.White.copy(alpha = 0.20f),
                        start = Offset(playheadX, centerY),
                        end = Offset(size.width, centerY),
                        strokeWidth = trackH,
                        cap = StrokeCap.Round
                    )
                    if (playheadX > 2f) {
                        val amp = if (isPlaying) 5.dp.toPx() else 0.8.dp.toPx()
                        val freq = 0.14f
                        squigglePath.reset()
                        squigglePath.moveTo(0f, centerY)
                        var x = 0f
                        val step = 6f
                        while (x <= playheadX) {
                            val y = centerY + kotlin.math.sin(x * freq - wavePhase) * amp
                            squigglePath.lineTo(x, y)
                            x += step
                        }
                        drawPath(
                            path = squigglePath,
                            color = accentColor,
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    val thumbW = 4.dp.toPx()
                    val thumbH = 18.dp.toPx()
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(playheadX - thumbW / 2f, centerY - thumbH / 2f),
                        size = Size(thumbW, thumbH),
                        cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f)
                    )
                }

                ProgressBarStyle.NEON_GLOW -> {
                    val trackH = 5.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f),
                        topLeft = Offset(0f, centerY - trackH / 2f),
                        size = Size(size.width, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                    if (playheadX > 0f) {
                        drawRoundRect(
                            color = accentColor.copy(alpha = 0.30f),
                            topLeft = Offset(0f, centerY - trackH * 1.6f),
                            size = Size(playheadX, trackH * 3.2f),
                            cornerRadius = CornerRadius(trackH * 1.6f, trackH * 1.6f)
                        )
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(accentColor.copy(alpha = 0.7f), Color.White)
                            ),
                            topLeft = Offset(0f, centerY - trackH / 2f),
                            size = Size(playheadX, trackH),
                            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                        )
                    }
                    drawCircle(
                        color = accentColor.copy(alpha = 0.4f),
                        radius = (if (isDragging) 14.dp else 11.dp).toPx(),
                        center = Offset(playheadX, centerY)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = (if (isDragging) 8.dp else 6.dp).toPx(),
                        center = Offset(playheadX, centerY)
                    )
                }

                ProgressBarStyle.LED_HIFI -> {
                    val segs = 28
                    val slotW = size.width / segs
                    val segW = slotW * 0.68f
                    val segH = 12.dp.toPx()
                    val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    for (i in 0 until segs) {
                        val cx = (i + 0.5f) * slotW
                        val active = cx <= playheadX
                        if (active) {
                            drawRoundRect(
                                color = accentColor.copy(alpha = 0.28f),
                                topLeft = Offset(cx - segW * 0.6f, centerY - segH * 0.65f),
                                size = Size(segW * 1.2f, segH * 1.3f),
                                cornerRadius = corner
                            )
                        }
                        drawRoundRect(
                            color = if (active) accentColor else Color.White.copy(alpha = 0.16f),
                            topLeft = Offset(cx - segW / 2f, centerY - segH / 2f),
                            size = Size(segW, segH),
                            cornerRadius = corner
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberConsumeSheetNestedScroll(): NestedScrollConnection = remember {
    object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset = available

        override suspend fun onPostFling(
            consumed: Velocity,
            available: Velocity
        ): Velocity = available
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}
