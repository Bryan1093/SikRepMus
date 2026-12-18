package com.example.sikrepmus.ui.screens

import android.content.Context
import android.content.Intent
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.sikrepmus.data.model.Song
import com.example.sikrepmus.ui.theme.HairlineBorder
import com.example.sikrepmus.ui.theme.SurfaceGrey
import com.example.sikrepmus.util.CoverArtManager
import com.example.sikrepmus.util.rememberSongCoverModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

data class AudioTechInfo(
    val codec: String,
    val sampleRateKhz: String?,
    val bitrateKbps: Int?,
    val channelsLabel: String?
)

suspend fun extractAudioTechInfo(
    context: Context,
    uri: Uri,
    fallbackMime: String,
    fallbackPath: String
): AudioTechInfo = withContext(Dispatchers.IO) {
    var sampleRateKhz: String? = null
    var bitrateKbps: Int? = null
    var channelsLabel: String? = null
    var mime = fallbackMime

    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, uri, null)
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val trackMime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (trackMime.startsWith("audio/")) {
                mime = trackMime
                if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    val hz = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    sampleRateKhz = String.format(Locale.US, "%.1f kHz", hz / 1000f)
                }
                if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    channelsLabel = when (val ch = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)) {
                        1 -> "Mono"
                        2 -> "Estéreo"
                        else -> "$ch ch"
                    }
                }
                if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                    val bps = format.getInteger(MediaFormat.KEY_BIT_RATE)
                    if (bps > 0) bitrateKbps = bps / 1000
                }
                break
            }
        }
    } catch (_: Exception) {
        // Fallback to MediaMetadataRetriever below
    } finally {
        try {
            extractor.release()
        } catch (_: Exception) {
        }
    }

    if (bitrateKbps == null) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val bps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()
            if (bps != null && bps > 0) bitrateKbps = bps / 1000
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    val ext = fallbackPath.substringAfterLast('.', "").uppercase()
    val codec = when {
        ext.isNotBlank() -> ext
        mime.contains("flac", ignoreCase = true) -> "FLAC"
        mime.contains("mpeg", ignoreCase = true) -> "MP3"
        mime.contains("mp4", ignoreCase = true) || mime.contains("aac", ignoreCase = true) -> "AAC/M4A"
        mime.contains("ogg", ignoreCase = true) || mime.contains("vorbis", ignoreCase = true) -> "OGG"
        mime.contains("opus", ignoreCase = true) -> "OPUS"
        mime.contains("wav", ignoreCase = true) -> "WAV"
        else -> "AUDIO"
    }

    AudioTechInfo(
        codec = codec,
        sampleRateKhz = sampleRateKhz,
        bitrateKbps = bitrateKbps,
        channelsLabel = channelsLabel
    )
}

@Composable
fun SongInfoDialog(
    song: Song,
    onDismiss: () -> Unit,
    onSaveMetadata: ((title: String, artist: String, album: String, genre: String, year: Int, trackNumber: Int) -> Unit)? = null
) {
    val context = LocalContext.current
    var techInfo by remember(song.id) { mutableStateOf<AudioTechInfo?>(null) }
    val coverModel = rememberSongCoverModel(song)
    var showFullCover by remember { mutableStateOf(false) }
    var isEditing by remember(song.id) { mutableStateOf(false) }
    var editTitle by remember(song.id) { mutableStateOf(song.title) }
    var editArtist by remember(song.id) { mutableStateOf(song.artist) }
    var editAlbum by remember(song.id) { mutableStateOf(song.album) }
    var editGenre by remember(song.id) { mutableStateOf(song.genre ?: "") }
    var editYear by remember(song.id) { mutableStateOf(if (song.year > 0) song.year.toString() else "") }
    var editTrack by remember(song.id) { mutableStateOf(if (song.trackNumber > 0) song.trackNumber.toString() else "") }

    if (showFullCover) {
        Dialog(
            onDismissRequest = { showFullCover = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .clip(RoundedCornerShape(24.dp)),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, HairlineBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Vista previa de portada",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { showFullCover = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    AsyncImage(
                        model = coverModel,
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceGrey)
                    )
                }
            }
        }
    }

    LaunchedEffect(song.id) {
        techInfo = extractAudioTechInfo(
            context = context,
            uri = song.contentUri,
            fallbackMime = song.mimeType,
            fallbackPath = song.path
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight()
                .padding(vertical = 24.dp)
                .clip(RoundedCornerShape(32.dp)),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Info, 
                            contentDescription = null, 
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            "Detalles de la pista",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onSaveMetadata != null) {
                            IconButton(onClick = { isEditing = !isEditing }) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Editar información",
                                    tint = if (isEditing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Cover Preview Row
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.24f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = coverModel,
                            contentDescription = song.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceGrey)
                                .clickable { showFullCover = true }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Portada",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            val sourceLabel = remember(song.id, coverModel) {
                                CoverArtManager.getCoverSourceLabel(context, song)
                            }
                            Text(
                                text = sourceLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(onClick = { showFullCover = true }) {
                            Icon(
                                Icons.Rounded.Image,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ver portada")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // File Path Card
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "UBICACIÓN DEL ARCHIVO",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            song.path, 
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(24.dp))

                // Technical Info
                TechnicalInfoRow(song, techInfo)

                Spacer(modifier = Modifier.height(24.dp))

                // Stats Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    StatItem("Reproducciones", song.playCount.toString(), Modifier.weight(1f))
                    StatItem("Última vez", formatDate(song.lastPlayed), Modifier.weight(1f))
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Metadata Fields
                if (isEditing) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Título") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                    OutlinedTextField(
                        value = editArtist,
                        onValueChange = { editArtist = it },
                        label = { Text("Artista") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                    OutlinedTextField(
                        value = editAlbum,
                        onValueChange = { editAlbum = it },
                        label = { Text("Álbum") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                    OutlinedTextField(
                        value = editGenre,
                        onValueChange = { editGenre = it },
                        label = { Text("Género") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = editTrack,
                            onValueChange = { editTrack = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Pista") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editYear,
                            onValueChange = { editYear = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Año") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { isEditing = false },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Cancelar")
                        }
                        Button(
                            onClick = {
                                onSaveMetadata?.invoke(
                                    editTitle.trim(),
                                    editArtist.trim(),
                                    editAlbum.trim(),
                                    editGenre.trim(),
                                    editYear.toIntOrNull() ?: 0,
                                    editTrack.toIntOrNull() ?: 0
                                )
                                isEditing = false
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Guardar")
                        }
                    }
                } else {
                    InfoField("Título", song.title)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        InfoField("Pista", song.trackNumber.toString(), Modifier.weight(1f))
                        InfoField("Disco", song.discNumber.toString(), Modifier.weight(1f))
                        InfoField("Año", song.year.toString(), Modifier.weight(1f))
                    }
                    InfoField("Género", song.genre ?: "Desconocido")
                    InfoField("Artista", song.artist)
                    InfoField("Álbum", song.album)
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "audio/*"
                                    putExtra(Intent.EXTRA_STREAM, song.contentUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Compartir ${song.title}"))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Compartir")
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cerrar")
                    }
                }
            }
        }
    }
}

@Composable
fun TechnicalInfoRow(song: Song, techInfo: AudioTechInfo?) {
    val badge = techInfo?.codec ?: song.path.substringAfterLast(".", "AUDIO").uppercase()
    val specs = listOfNotNull(
        techInfo?.sampleRateKhz,
        techInfo?.bitrateKbps?.let { "$it kbps" },
        techInfo?.channelsLabel
    ).joinToString(" • ").ifBlank { "Leyendo metadatos..." }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = badge,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = specs,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun StatItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun InfoField(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(bottom = 16.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

private fun formatDate(timestamp: Long): String {
    if (timestamp == 0L) return "Nunca"
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("es", "ES"))
    return sdf.format(Date(timestamp))
}
