package com.example.sikrepmus.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sikrepmus.billing.ProManager
import com.example.sikrepmus.playback.*
import com.example.sikrepmus.ui.theme.HairlineBorder
import com.example.sikrepmus.ui.theme.MonoTabularStyle
import com.example.sikrepmus.ui.theme.SurfaceLevel1
import com.example.sikrepmus.ui.theme.SurfaceLevel2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun EqualizerScreen(
    onRequirePro: () -> Unit = {}
) {
    val state by AudioEffectsHolder.state.collectAsState()
    val isPro by ProManager.isPro.collectAsState()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    var selectedCategory by remember { mutableStateOf<PresetCategory?>(null) }
    var showPresetsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        AudioEffectsHolder.refreshActiveDevice(context)
    }

    if (showPresetsSheet) {
        val visiblePresets = remember(selectedCategory) {
            if (selectedCategory == null) AudioEffectsHolder.presets
            else AudioEffectsHolder.presets.filter { it.category == selectedCategory }
        }
        AlertDialog(
            onDismissRequest = { showPresetsSheet = false },
            title = { Text("Perfiles de Ecualizador (${AudioEffectsHolder.presets.size})") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("Todos", fontSize = 11.sp) },
                                shape = RoundedCornerShape(50)
                            )
                        }
                        items(PresetCategory.entries) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.label, fontSize = 11.sp) },
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(visiblePresets, key = { it.name }) { preset ->
                            val selected = state.selectedPreset == preset.name
                            val locked = preset.isPro && !isPro
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (locked) {
                                            showPresetsSheet = false
                                            onRequirePro()
                                        } else {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            AudioEffectsHolder.applyPreset(preset)
                                            showPresetsSheet = false
                                        }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = preset.name,
                                    color = if (selected) primary else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (locked) {
                                    Icon(Icons.Rounded.Lock, contentDescription = "Pro", tint = primary, modifier = Modifier.size(16.dp))
                                } else if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                                }
                            }
                            HorizontalDivider(color = HairlineBorder)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresetsSheet = false }) { Text("Cerrar") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ecualizador",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = state.engineLabel,
                    style = MonoTabularStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        AudioEffectsHolder.resetCurrentMode()
                        val modeName = when (state.mode) {
                            EqMode.GRAPHIC -> "Ecualizador Gráfico 15B"
                            EqMode.PARAMETRIC -> "Ecualizador Paramétrico"
                            EqMode.TONE_HIFI -> "Tono Hi-Fi"
                        }
                        Toast.makeText(context, "$modeName restablecido", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reiniciar modo actual",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AudioEffectsHolder.setEnabled(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = primary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Per-device EQ profile bar (Parlante / Cable / Bluetooth)
        Surface(
            color = SurfaceLevel1,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Perfil por dispositivo (${state.activeDevice.label})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!isPro) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Rounded.Lock, contentDescription = "Pro", tint = primary, modifier = Modifier.size(13.dp))
                        }
                    }
                    Switch(
                        checked = isPro && state.perDeviceProfilesEnabled,
                        onCheckedChange = {
                            if (!isPro) onRequirePro() else AudioEffectsHolder.setPerDeviceProfilesEnabled(it)
                        }
                    )
                }
                if (isPro && state.perDeviceProfilesEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AudioOutputDevice.entries.forEach { dev ->
                            val active = state.activeDevice == dev
                            val devIcon = when (dev) {
                                AudioOutputDevice.SPEAKER -> Icons.Rounded.Speaker
                                AudioOutputDevice.WIRED -> Icons.Rounded.Headphones
                                AudioOutputDevice.BLUETOOTH -> Icons.Rounded.Bluetooth
                            }
                            FilterChip(
                                selected = active,
                                onClick = { AudioEffectsHolder.setActiveDevice(dev) },
                                leadingIcon = {
                                    Icon(devIcon, contentDescription = null, modifier = Modifier.size(14.dp))
                                },
                                label = { Text(dev.label, fontSize = 11.sp) },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 3-Mode Selector: Gráfico | Paramétrico PRO | Tono Hi-Fi PRO
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EqMode.entries.forEach { mode ->
                val selected = state.mode == mode
                val locked = mode.isPro && !isPro
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) primary else SurfaceLevel2,
                    border = BorderStroke(1.dp, if (selected) primary else HairlineBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            if (locked) {
                                onRequirePro()
                            } else {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                AudioEffectsHolder.setMode(mode)
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                        if (locked) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = "Pro",
                                tint = primary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (state.mode) {
            EqMode.GRAPHIC -> {
                // Presets Dropdown Selector
                Surface(
                    color = SurfaceLevel1,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPresetsSheet = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Perfil / Preset",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = state.selectedPreset,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(Icons.Rounded.ExpandMore, contentDescription = "Elegir preset", tint = primary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 15-band vertical faders (scrollable horizontally)
                Surface(
                    color = SurfaceLevel1,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (state.enabled) 1f else 0.45f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .height(220.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AudioEffectsHolder.bandLabels.forEachIndexed { idx, freqLabel ->
                                val gainDb = state.bandsDb.getOrElse(idx) { 0f }
                                VerticalBandFader(
                                    label = freqLabel,
                                    gainDb = gainDb,
                                    enabled = state.enabled,
                                    accentColor = primary,
                                    secondaryColor = secondary,
                                    onGainChange = { newGain ->
                                        if ((gainDb < 0f && newGain >= 0f) || (gainDb > 0f && newGain <= 0f)) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        AudioEffectsHolder.setBandGain(idx, newGain)
                                    },
                                    modifier = Modifier.width(36.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Preamp & Bass Boost card
                PreampBassCard(state = state, primary = primary, secondary = secondary)
            }

            EqMode.PARAMETRIC -> {
                ParametricEqSection(
                    state = state,
                    primary = primary,
                    secondary = secondary
                )
            }

            EqMode.TONE_HIFI -> {
                ToneHiFiSection(
                    state = state,
                    primary = primary,
                    secondary = secondary
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PreampBassCard(
    state: EqualizerState,
    primary: Color,
    secondary: Color
) {
    Surface(
        color = SurfaceLevel1,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (state.enabled) 1f else 0.45f)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Preamp (Ganancia)",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Text(
                    text = formatDb(state.preampDb),
                    style = MonoTabularStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = primary
                )
            }
            Slider(
                value = state.preampDb,
                onValueChange = { AudioEffectsHolder.setPreamp(it) },
                valueRange = -12f..12f,
                enabled = state.enabled,
                colors = SliderDefaults.colors(
                    thumbColor = primary,
                    activeTrackColor = primary,
                    inactiveTrackColor = SurfaceLevel2
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Refuerzo de Graves",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Text(
                    text = "${(state.bassBoostPercent * 100).roundToInt()}%",
                    style = MonoTabularStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = secondary
                )
            }
            Slider(
                value = state.bassBoostPercent,
                onValueChange = { AudioEffectsHolder.setBassBoost(it) },
                valueRange = 0f..1f,
                enabled = state.enabled,
                colors = SliderDefaults.colors(
                    thumbColor = secondary,
                    activeTrackColor = secondary,
                    inactiveTrackColor = SurfaceLevel2
                )
            )
        }
    }
}

@Composable
private fun ParametricEqSection(
    state: EqualizerState,
    primary: Color,
    secondary: Color
) {
    var selectedBandIdx by remember { mutableIntStateOf(0) }
    val band = state.parametricBands.getOrElse(selectedBandIdx) { state.parametricBands.first() }

    // Live Frequency Response Curve
    Surface(
        color = SurfaceLevel1,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .alpha(if (state.enabled) 1f else 0.45f)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            val midY = size.height / 2f
            val dbSpan = 15f

            // Horizontal grid lines (-12, 0, +12 dB)
            drawLine(
                color = Color.White.copy(alpha = 0.14f),
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 1.dp.toPx()
            )
            listOf(-12f, 12f).forEach { db ->
                val y = midY - (db / dbSpan) * (size.height / 2f)
                drawLine(
                    color = Color.White.copy(alpha = 0.06f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Response curve across 20 Hz .. 20000 Hz log scale
            val path = Path()
            val fillPath = Path()
            val steps = 80
            val minLog = ln(20f)
            val maxLog = ln(20000f)

            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val freq = exp(minLog + t * (maxLog - minLog))
                val db = DspAudioProcessor.computeFrequencyResponseDb(state, freq)
                val x = t * size.width
                val y = (midY - (db / dbSpan) * (size.height / 2f)).coerceIn(0f, size.height)
                if (i == 0) {
                    path.moveTo(x, y)
                    fillPath.moveTo(x, midY)
                    fillPath.lineTo(x, y)
                } else {
                    path.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(size.width, midY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(primary.copy(alpha = 0.28f), Color.Transparent)
                )
            )
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(listOf(primary, secondary)),
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // Band selector pills
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(state.parametricBands) { idx, b ->
            val selected = idx == selectedBandIdx
            FilterChip(
                selected = selected,
                onClick = { selectedBandIdx = idx },
                label = {
                    Text(
                        text = "B${idx + 1} · ${b.freqHz.roundToInt()}Hz",
                        style = MonoTabularStyle.copy(fontSize = 11.sp),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = SurfaceLevel2,
                    labelColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // Band controls
    Surface(
        color = SurfaceLevel1,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (state.enabled) 1f else 0.45f)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Banda ${selectedBandIdx + 1}",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = band.enabled,
                    onCheckedChange = {
                        AudioEffectsHolder.updateParametricBand(selectedBandIdx, band.copy(enabled = it))
                    }
                )
            }

            // Filter Type Chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BiquadFilterType.entries.forEach { fType ->
                    FilterChip(
                        selected = band.type == fType,
                        onClick = {
                            AudioEffectsHolder.updateParametricBand(selectedBandIdx, band.copy(type = fType))
                        },
                        label = { Text(fType.label, fontSize = 11.sp) },
                        shape = RoundedCornerShape(50)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Frequency (log slider 0..1 -> 20..20000 Hz)
            val freqNorm = ((ln(band.freqHz) - ln(20f)) / (ln(20000f) - ln(20f))).coerceIn(0f, 1f)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Frecuencia", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${band.freqHz.roundToInt()} Hz", style = MonoTabularStyle, color = primary)
            }
            Slider(
                value = freqNorm,
                onValueChange = { t ->
                    val hz = exp(ln(20f) + t * (ln(20000f) - ln(20f)))
                    AudioEffectsHolder.updateParametricBand(selectedBandIdx, band.copy(freqHz = hz))
                },
                enabled = state.enabled && band.enabled
            )

            // Gain
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Ganancia", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatDb(band.gainDb), style = MonoTabularStyle, color = primary)
            }
            Slider(
                value = band.gainDb,
                onValueChange = {
                    AudioEffectsHolder.updateParametricBand(selectedBandIdx, band.copy(gainDb = it))
                },
                valueRange = -12f..12f,
                enabled = state.enabled && band.enabled
            )

            // Q Factor
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Factor Q (Ancho)", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(String.format(java.util.Locale.US, "%.2f", band.q), style = MonoTabularStyle, color = secondary)
            }
            Slider(
                value = band.q,
                onValueChange = {
                    AudioEffectsHolder.updateParametricBand(selectedBandIdx, band.copy(q = it))
                },
                valueRange = 0.3f..10f,
                enabled = state.enabled && band.enabled
            )
        }
    }
}

@Composable
private fun ToneHiFiSection(
    state: EqualizerState,
    primary: Color,
    secondary: Color
) {
    val haptics = LocalHapticFeedback.current

    Surface(
        color = SurfaceLevel1,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (state.enabled) 1f else 0.45f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 22.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            RotaryToneKnob(
                label = "GRAVES",
                valueDb = state.toneBassDb,
                enabled = state.enabled,
                accentColor = primary,
                onValueChange = { newVal ->
                    if ((state.toneBassDb < 0f && newVal >= 0f) || (state.toneBassDb > 0f && newVal <= 0f)) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    AudioEffectsHolder.setToneBass(newVal)
                }
            )
            RotaryToneKnob(
                label = "AGUDOS",
                valueDb = state.toneTrebleDb,
                enabled = state.enabled,
                accentColor = secondary,
                onValueChange = { newVal ->
                    if ((state.toneTrebleDb < 0f && newVal >= 0f) || (state.toneTrebleDb > 0f && newVal <= 0f)) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    AudioEffectsHolder.setToneTreble(newVal)
                }
            )
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    // Balance L/R & Mono
    Surface(
        color = SurfaceLevel1,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Balance L / R", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                val balLabel = when {
                    abs(state.balance) < 0.03f -> "Centro"
                    state.balance < 0f -> "Izq ${(-state.balance * 100).roundToInt()}%"
                    else -> "Der ${(state.balance * 100).roundToInt()}%"
                }
                Text(balLabel, style = MonoTabularStyle, color = primary)
            }
            Slider(
                value = state.balance,
                onValueChange = { AudioEffectsHolder.setBalance(it) },
                valueRange = -1f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = primary,
                    activeTrackColor = primary
                )
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = HairlineBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Audio Mono", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Text("Combina canales izquierdo y derecho", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = state.monoEnabled,
                    onCheckedChange = { AudioEffectsHolder.setMono(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = primary)
                )
            }
        }
    }
}

@Composable
private fun RotaryToneKnob(
    label: String,
    valueDb: Float,
    enabled: Boolean,
    accentColor: Color,
    onValueChange: (Float) -> Unit
) {
    val currentVal by rememberUpdatedState(valueDb)
    val latestOnChange by rememberUpdatedState(onValueChange)

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(126.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = { latestOnChange(0f) }
                    )
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaDb = (-dragAmount.y + dragAmount.x) * 0.06f
                        latestOnChange((currentVal + deltaDb).coerceIn(-12f, 12f))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 8.dp.toPx()
                val pad = stroke + 6.dp.toPx()
                val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                val topLeft = Offset(pad, pad)

                // Background 270° arc
                drawArc(
                    color = Color(0xFF282830),
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )

                // Active arc from center (270° = 12 o'clock)
                val norm = (valueDb / 12f).coerceIn(-1f, 1f)
                drawArc(
                    color = accentColor,
                    startAngle = 270f,
                    sweepAngle = norm * 135f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )

                // Inner knob body
                val radius = (size.minDimension / 2f) - pad - 10.dp.toPx()
                drawCircle(
                    color = Color(0xFF1A1A20),
                    radius = radius,
                    center = center
                )

                // Pointer dot
                val angleRad = (270f + norm * 135f) * (PI / 180.0)
                val px = center.x + cos(angleRad).toFloat() * (radius * 0.68f)
                val py = center.y + sin(angleRad).toFloat() * (radius * 0.68f)
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = Offset(px, py)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MonoTabularStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = formatDb(valueDb),
            style = MonoTabularStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold),
            color = accentColor
        )
    }
}

@Composable
private fun VerticalBandFader(
    label: String,
    gainDb: Float,
    enabled: Boolean,
    accentColor: Color,
    secondaryColor: Color,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = if (gainDb >= 0f) "+${gainDb.roundToInt()}" else "${gainDb.roundToInt()}",
            style = MonoTabularStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = if (gainDb != 0f) accentColor else Color.Gray
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val fraction = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                        val db = -12f + fraction * 24f
                        onGainChange(db)
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures { change, _ ->
                        change.consume()
                        val fraction = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                        val db = -12f + fraction * 24f
                        onGainChange(db)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackWidth = 5.dp.toPx()
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val normalized = ((gainDb + 12f) / 24f).coerceIn(0f, 1f)
                val thumbY = size.height * (1f - normalized)

                drawRoundRect(
                    color = Color(0xFF282830),
                    topLeft = Offset(centerX - trackWidth / 2f, 0f),
                    size = Size(trackWidth, size.height),
                    cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
                )

                drawLine(
                    color = Color(0xFF4A4A58),
                    start = Offset(centerX - 8.dp.toPx(), centerY),
                    end = Offset(centerX + 8.dp.toPx(), centerY),
                    strokeWidth = 1.dp.toPx()
                )

                val topY = minOf(centerY, thumbY)
                val fillH = abs(centerY - thumbY)
                if (fillH > 0.5f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(secondaryColor, accentColor)),
                        topLeft = Offset(centerX - trackWidth / 2f, topY),
                        size = Size(trackWidth, fillH),
                        cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
                    )
                }

                drawCircle(
                    color = Color.White,
                    radius = 7.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
                drawCircle(
                    color = accentColor,
                    radius = 4.5.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Text(
            text = label,
            style = MonoTabularStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatDb(db: Float): String {
    val rounded = (db * 10f).roundToInt() / 10f
    return if (rounded >= 0f) "+$rounded dB" else "$rounded dB"
}
