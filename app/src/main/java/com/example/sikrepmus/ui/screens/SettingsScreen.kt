package com.example.sikrepmus.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sikrepmus.billing.ProManager
import com.example.sikrepmus.data.local.entities.FolderEntity
import com.example.sikrepmus.data.repository.AppFontSize
import com.example.sikrepmus.data.repository.CoverSwipeAnimation
import com.example.sikrepmus.data.repository.ProgressBarStyle
import com.example.sikrepmus.ui.theme.AppThemeManager
import com.example.sikrepmus.ui.theme.AppVisualTheme
import com.example.sikrepmus.ui.theme.HairlineBorder
import com.example.sikrepmus.ui.theme.MonoTabularStyle
import com.example.sikrepmus.ui.theme.SurfaceLevel1
import com.example.sikrepmus.ui.theme.SurfaceLevel2
import com.example.sikrepmus.ui.viewmodel.MusicViewModel
import com.example.sikrepmus.util.LyricsPrefs
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MusicViewModel,
    onAddFolderClick: () -> Unit,
    onOpenProUpgrade: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val folders by viewModel.folders.collectAsState()
    val songs by viewModel.songs.collectAsState()
    val minDurationSec by viewModel.minDurationSec.collectAsState()
    val hideLongTracks by viewModel.hideLongTracks.collectAsState()
    val autoResumeHeadset by viewModel.autoResumeHeadset.collectAsState()
    val openPlayerOnSelect by viewModel.openPlayerOnSelect.collectAsState()
    val bassHapticsEnabled by viewModel.bassHapticsEnabled.collectAsState()
    val coverSwipeAnimation by viewModel.coverSwipeAnimation.collectAsState()
    val progressBarStyle by viewModel.progressBarStyle.collectAsState()
    val appFontSize by viewModel.appFontSize.collectAsState()
    val excludedFolders by viewModel.excludedFolders.collectAsState()
    val activeTheme by AppThemeManager.theme.collectAsState()
    val isPro by ProManager.isPro.collectAsState()

    var scannedExpanded by remember { mutableStateOf(false) }
    var safRefreshCounter by remember { mutableIntStateOf(0) }
    val lyricsOffsetMs by LyricsPrefs.offsetMs.collectAsState()
    LaunchedEffect(Unit) {
        LyricsPrefs.init(context)
    }

    val authorizedLrcFolders = remember(safRefreshCounter) {
        context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri }
    }

    val lrcSafLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            safRefreshCounter++
            Toast.makeText(context, "Carpeta autorizada para archivos .lrc", Toast.LENGTH_SHORT).show()
        }
    }

    val scannedFolders = remember(songs) {
        songs
            .groupBy { File(it.path).parent ?: "Almacenamiento" }
            .map { (path, list) -> path to list.size }
            .sortedByDescending { it.second }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Ajustes de Biblioteca",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddFolderClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Añadir Carpeta")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Pro Banner
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProUpgrade() }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isPro) "SikRep Pro Activo ✓" else "Desbloquear SikRep Pro",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = if (isPro) "Todas las funciones audiófilas desbloqueadas"
                                    else "EQ Paramétrico, 52 presets, 62 visuales GPU y Navidad · Pago único",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // 2. Tema Visual
                item {
                    Text(
                        text = "Tema Visual",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Personalizá la apariencia de toda la app.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                    )
                    val availableThemes = remember { AppThemeManager.availableThemes() }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableThemes) { theme ->
                            val selected = activeTheme == theme
                            val locked = theme.isPro && !isPro
                            val dotColor = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                AppThemeManager.resolveAccent(theme, MaterialTheme.colorScheme.primary)
                            }
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (locked) onOpenProUpgrade() else AppThemeManager.setTheme(theme)
                                },
                                label = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = theme.label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                        if (locked) {
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Icon(
                                                Icons.Rounded.Lock,
                                                contentDescription = "Pro",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    containerColor = SurfaceLevel2,
                                    labelColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                }

                // 3. Letras (.lrc) - Autorización SAF dedicada
                item {
                    val isAuthorized = authorizedLrcFolders.isNotEmpty()
                    val statusColor = if (isAuthorized) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSurfaceVariant
                    Surface(
                        color = SurfaceLevel1,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isAuthorized) statusColor.copy(alpha = 0.45f) else HairlineBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        Icons.Rounded.Lyrics,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Letras (.lrc)",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Surface(
                                    color = statusColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(statusColor)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isAuthorized) {
                                                "Autorizado (${authorizedLrcFolders.size})"
                                            } else {
                                                "Sin autorizar"
                                            },
                                            color = statusColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "En Android 11+, autorizá tus carpetas de música para leer archivos .lrc locales automáticamente.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )

                            if (authorizedLrcFolders.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                authorizedLrcFolders.forEach { uri ->
                                    val label = uri.toString().split("%3A").lastOrNull()?.replace("%2F", "/")
                                        ?: uri.toString()
                                    Surface(
                                        color = SurfaceLevel2,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Default.FolderOpen,
                                                contentDescription = null,
                                                tint = statusColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = label,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = {
                                                    runCatching {
                                                        context.contentResolver.releasePersistableUriPermission(
                                                            uri,
                                                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                        )
                                                    }
                                                    safRefreshCounter++
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Quitar permiso",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { lrcSafLauncher.launch(null) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                            ) {
                                Icon(
                                    Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isAuthorized) "Agregar otra carpeta .lrc" else "Autorizar carpeta de .lrc",
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = HairlineBorder)
                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Compensación de letras",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (lyricsOffsetMs > 0L) "+${lyricsOffsetMs} ms" else "${lyricsOffsetMs} ms",
                                    style = MonoTabularStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "Ajustá el adelanto o retraso aplicado a las letras sincronizadas (-5000 a +5000 ms).",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                            Slider(
                                value = lyricsOffsetMs.toFloat(),
                                onValueChange = { LyricsPrefs.setOffsetMs(context, it.toLong()) },
                                valueRange = LyricsPrefs.MIN_OFFSET_MS.toFloat()..LyricsPrefs.MAX_OFFSET_MS.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                )
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { LyricsPrefs.setOffsetMs(context, lyricsOffsetMs - 50L) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("-50 ms", style = MonoTabularStyle)
                                }
                                OutlinedButton(
                                    onClick = { LyricsPrefs.setOffsetMs(context, 0L) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("0 ms", style = MonoTabularStyle)
                                }
                                OutlinedButton(
                                    onClick = { LyricsPrefs.setOffsetMs(context, lyricsOffsetMs + 50L) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("+50 ms", style = MonoTabularStyle)
                                }
                            }
                        }
                    }
                }

                // 4. Duración mínima
                item {
                    Text(
                        text = "Duración mínima de pistas",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Evita que notas de voz de WhatsApp o tonos entren a tu biblioteca.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(0, 15, 30, 60)) { sec ->
                            val selected = minDurationSec == sec
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setMinDurationSec(sec) },
                                label = {
                                    Text(
                                        text = if (sec == 0) "Todos" else "${sec}s+",
                                        style = MonoTabularStyle,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    containerColor = SurfaceLevel2,
                                    labelColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = SurfaceLevel1,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ocultar pistas largas (> 15 min)",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Las quita de la lista general de Canciones, pero siempre quedan en la pestaña Pistas largas.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = hideLongTracks,
                                onCheckedChange = { viewModel.setHideLongTracks(it) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = SurfaceLevel1,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Reanudar al conectar audífonos",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Continúa la música automáticamente al volver a conectar cable o Bluetooth.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = autoResumeHeadset,
                                onCheckedChange = { viewModel.setAutoResumeHeadset(it) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = SurfaceLevel1,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Abrir reproductor al elegir canción",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Abre la pantalla del reproductor automáticamente al tocar una pista.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = openPlayerOnSelect,
                                onCheckedChange = { viewModel.setOpenPlayerOnSelect(it) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = SurfaceLevel1,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Vibración reactiva a los graves",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (!isPro) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = "Pro",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Pulso háptico sutil al ritmo del bajo mientras escuchás música.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = isPro && bassHapticsEnabled,
                                onCheckedChange = { enabled ->
                                    if (!isPro) {
                                        onOpenProUpgrade()
                                    } else {
                                        viewModel.setBassHapticsEnabled(enabled)
                                        if (enabled) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                    }
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = SurfaceLevel1,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = "Barra de progreso",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(ProgressBarStyle.entries) { style ->
                                    val locked = style.isPro && !isPro
                                    FilterChip(
                                        selected = !locked && progressBarStyle == style,
                                        onClick = {
                                            if (locked) onOpenProUpgrade() else viewModel.setProgressBarStyle(style)
                                        },
                                        leadingIcon = if (locked) {
                                            { Icon(Icons.Rounded.Lock, contentDescription = "Pro", modifier = Modifier.size(13.dp)) }
                                        } else null,
                                        label = { Text(style.label, fontSize = 11.sp) },
                                        shape = RoundedCornerShape(50)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = SurfaceLevel1,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = "Animación al deslizar portada",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(CoverSwipeAnimation.entries) { anim ->
                                    val locked = anim.isPro && !isPro
                                    FilterChip(
                                        selected = !locked && coverSwipeAnimation == anim,
                                        onClick = {
                                            if (locked) onOpenProUpgrade() else viewModel.setCoverSwipeAnimation(anim)
                                        },
                                        leadingIcon = if (locked) {
                                            { Icon(Icons.Rounded.Lock, contentDescription = "Pro", modifier = Modifier.size(13.dp)) }
                                        } else null,
                                        label = { Text(anim.label, fontSize = 11.sp) },
                                        shape = RoundedCornerShape(50)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = SurfaceLevel1,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = "Tamaño de letra",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppFontSize.entries.forEach { sz ->
                                    FilterChip(
                                        selected = appFontSize == sz,
                                        onClick = { viewModel.setAppFontSize(sz) },
                                        label = { Text(sz.label, fontSize = 12.sp) },
                                        shape = RoundedCornerShape(50)
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Carpetas escaneadas (Acordeón desplegable cerrado por defecto)
                item {
                    Surface(
                        color = SurfaceLevel1,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { scannedExpanded = !scannedExpanded },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Carpetas escaneadas (${scannedFolders.size})",
                                        color = MaterialTheme.colorScheme.onBackground,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (scannedExpanded) "Tocá para ocultar" else "Tocá para ver las ${scannedFolders.size} ubicaciones",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp
                                    )
                                }
                                Icon(
                                    imageVector = if (scannedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (scannedExpanded) "Contraer" else "Expandir",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            AnimatedVisibility(visible = scannedExpanded) {
                                Column(
                                    modifier = Modifier.padding(top = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (scannedFolders.isEmpty()) {
                                        Text(
                                            text = "Todavía no hay canciones escaneadas.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 13.sp
                                        )
                                    } else {
                                        scannedFolders.forEach { (fullPath, count) ->
                                            val folderName = File(fullPath).name.ifBlank { fullPath }
                                            val cleanPath = fullPath.removePrefix("/storage/emulated/0/")
                                            Surface(
                                                color = SurfaceLevel2,
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, HairlineBorder),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Default.FolderOpen,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = folderName,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 13.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = cleanPath,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            fontSize = 11.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = "$count",
                                                        style = MonoTabularStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            viewModel.excludeFolder(fullPath)
                                                            Toast.makeText(context, "Carpeta ocultada", Toast.LENGTH_SHORT).show()
                                                        },
                                                        modifier = Modifier.size(30.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Delete,
                                                            contentDescription = "Ocultar carpeta",
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (excludedFolders.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Carpetas ocultas (${excludedFolders.size})",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        excludedFolders.sorted().forEach { hiddenPath ->
                                            val hiddenName = File(hiddenPath).name.ifBlank { hiddenPath }
                                            Surface(
                                                color = SurfaceLevel2,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = hiddenName,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    TextButton(
                                                        onClick = {
                                                            viewModel.restoreExcludedFolder(hiddenPath)
                                                            Toast.makeText(context, "Carpeta restaurada", Toast.LENGTH_SHORT).show()
                                                        }
                                                    ) {
                                                        Text("Restaurar", fontSize = 12.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Filtro de carpetas (opcional)
                item {
                    Text(
                        text = "Filtro de carpetas (opcional)",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Si agregás carpetas acá, solo se escaneará música dentro de ellas.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                    )
                }

                if (folders.isEmpty()) {
                    item {
                        Surface(
                            color = SurfaceLevel1,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Escaneando todo el dispositivo. Tocá + si querés limitar la biblioteca a carpetas específicas.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(folders, key = { it.uri }) { folder ->
                        FolderItem(
                            folder = folder,
                            onDelete = { viewModel.removeFolder(folder) }
                        )
                    }
                }
            }

            Button(
                onClick = { viewModel.refreshSongs() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Escanear ahora", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun FolderItem(folder: FolderEntity, onDelete: () -> Unit) {
    val folderName = folder.uri.split("%3A").lastOrNull()?.replace("%2F", "/") ?: folder.uri

    Surface(
        color = SurfaceLevel1,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(
                    folderName,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingContent = {
                Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            },
            trailingContent = {
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Eliminar",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        )
    }
}
