package com.auramusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auramusic.player.data.model.AudioTechInfo
import com.auramusic.player.data.model.Song
import com.auramusic.player.data.model.UserPlaylist
import com.auramusic.player.data.model.formatDurationMs
import com.auramusic.player.playback.AudioOutputDevice
import com.auramusic.player.playback.CompressorMode
import com.auramusic.player.playback.EqualizerUiState
import com.auramusic.player.ui.components.MiniEqualizerBars
import com.auramusic.player.ui.components.SongArtwork
import com.auramusic.player.ui.theme.DividerSubtle
import com.auramusic.player.ui.theme.ObsidianElevated
import com.auramusic.player.ui.theme.ObsidianSurface
import com.auramusic.player.ui.theme.SpotifyGreen
import com.auramusic.player.ui.theme.SurfacePill
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary
import com.auramusic.player.ui.viewmodel.SleepTimerState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

const val PITCH_432_HZ_RATIO = 432f / 440f

fun semitonesToPitchRatio(semitones: Int): Float {
    return 2.0.pow(semitones / 12.0).toFloat().coerceIn(0.5f, 2.0f)
}

fun pitchRatioToNearestSemitones(pitch: Float): Int {
    if (pitch <= 0f) return 0
    return (12.0 * ln(pitch.toDouble()) / ln(2.0)).roundToInt()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignalPathBottomSheet(
    song: Song,
    techInfo: AudioTechInfo?,
    eqState: EqualizerUiState,
    outputDevice: AudioOutputDevice,
    playbackSpeed: Float,
    playbackPitch: Float,
    onOpenEqualizer: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Ruta de señal de audio", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (eqState.enabled) "Procesamiento DSP de estudio activo" else "Ruta directa (Bit-transparente)",
                        style = MaterialTheme.typography.bodySmall,
                        color = SpotifyGreen
                    )
                }
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenEqualizer()
                    }
                ) {
                    Text("Abrir EQ", color = SpotifyGreen)
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = DividerSubtle)
            Spacer(Modifier.height(14.dp))

            val sourceDetails = buildString {
                append(techInfo?.summaryBadge ?: song.audioBadge)
                val ch = if ((techInfo?.channelCount ?: 2) == 1) "Mono" else "Estéreo"
                append(" • $ch")
                if (song.formattedSize.isNotEmpty()) append(" • ${song.formattedSize}")
            }

            SignalStageRow(
                icon = Icons.Rounded.MusicNote,
                title = "Fuente local",
                detail = sourceDetails,
                isActive = true,
                showConnectorBelow = true
            )

            val engineDetails = buildList {
                add("ExoPlayer Media3 • 32-bit Float")
                if (abs(playbackSpeed - 1f) > 0.01f) add("Vel ${String.format(Locale.US, "%.2fx", playbackSpeed)}")
                if (abs(playbackPitch - 1f) > 0.01f) add("Tono ${String.format(Locale.US, "%.2fx", playbackPitch)}")
                if (eqState.monoEnabled) add("Downmix Mono")
                if (eqState.skipSilence) add("Saltar silencios")
                if (eqState.crossfadeSeconds > 0) add("Crossfade ${eqState.crossfadeSeconds}s")
            }.joinToString(" • ")

            SignalStageRow(
                icon = Icons.Rounded.Memory,
                title = "Motor de decodificación",
                detail = engineDetails,
                isActive = true,
                showConnectorBelow = true
            )

            val dspDetails = if (!eqState.enabled) {
                "Bypass (sin alteración de frecuencia)"
            } else {
                buildList {
                    add("10-Band EQ (${eqState.activePresetDisplayName()})")
                    if (abs(eqState.preampDb) > 0.05f) add("Preamp ${String.format(Locale.US, "%+.1fdB", eqState.preampDb)}")
                    if (eqState.compressorMode != CompressorMode.OFF) add("MBC ${eqState.compressorMode.label}")
                    if (eqState.limiterEnabled) add("Limiter -0.5dB")
                    if (eqState.stereoWidth > 0.02f) add("Estéreo ${(eqState.stereoWidth * 100).roundToInt()}%")
                }.joinToString(" • ")
            }

            SignalStageRow(
                icon = Icons.Rounded.GraphicEq,
                title = "Procesamiento DSP",
                detail = dspDetails,
                isActive = eqState.enabled,
                showConnectorBelow = true
            )

            SignalStageRow(
                icon = Icons.Rounded.Speaker,
                title = "Salida de audio",
                detail = "${outputDevice.name} (${outputDevice.category})",
                isActive = true,
                showConnectorBelow = false
            )

            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SignalStageRow(
    icon: ImageVector,
    title: String,
    detail: String,
    isActive: Boolean,
    showConnectorBelow: Boolean
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (isActive) SpotifyGreen.copy(alpha = 0.18f) else ObsidianElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isActive) SpotifyGreen else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (showConnectorBelow) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(26.dp)
                        .background(DividerSubtle)
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.padding(top = 1.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedAndPitchBottomSheet(
    speed: Float,
    pitch: Float,
    onApply: (Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = SpotifyGreen,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Velocidad y tono",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                if (abs(speed - 1f) > 0.01f || abs(pitch - 1f) > 0.01f) {
                    TextButton(onClick = { onApply(1.0f, 1.0f) }) {
                        Text("Restaurar", color = SpotifyGreen)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Creative & Audiophile Tuning Presets (432 Hz, Slowed, Nightcore, Voz)
            Text(
                text = "Modos de afinación y estilo",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val creativeModes = listOf(
                    Triple("440 Hz", 1.0f, 1.0f),
                    Triple("432 Hz", 1.0f, PITCH_432_HZ_RATIO),
                    Triple("Slowed", 0.85f, 0.90f),
                    Triple("Nightcore", 1.18f, 1.12f),
                    Triple("Voz", 1.25f, 1.0f)
                )
                creativeModes.forEach { (label, sp, pt) ->
                    val active = abs(speed - sp) < 0.015f && abs(pitch - pt) < 0.008f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) SpotifyGreen else ObsidianElevated)
                            .clickable { onApply(sp, pt) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) Color(0xFF0A0A0A) else TextPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Quick Speed Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { presetSpeed ->
                    val selected = abs(speed - presetSpeed) < 0.02f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) SpotifyGreen else SurfacePill)
                            .clickable { onApply(presetSpeed, pitch) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${presetSpeed}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color(0xFF0A0A0A) else TextPrimary
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Velocidad precisa", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Text(
                    text = String.format(Locale.US, "%.2fx", speed),
                    style = MaterialTheme.typography.labelLarge,
                    color = SpotifyGreen
                )
            }
            Slider(
                value = speed,
                onValueChange = { raw ->
                    val stepped = (raw * 20f).roundToInt() / 20f
                    onApply(stepped, pitch)
                },
                valueRange = 0.5f..2.0f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = SpotifyGreen,
                    inactiveTrackColor = SurfacePill
                )
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val approxSt = pitchRatioToNearestSemitones(pitch)
                val pitchLabel = when {
                    abs(pitch - PITCH_432_HZ_RATIO) < 0.005f -> "432 Hz (${String.format(Locale.US, "%.3fx", pitch)})"
                    approxSt != 0 -> String.format(Locale.US, "%+d st (%.2fx)", approxSt, pitch)
                    else -> String.format(Locale.US, "%.2fx", pitch)
                }
                Text("Tono (Pitch / Semitonos)", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfacePill)
                            .clickable {
                                val nextSt = (approxSt - 1).coerceIn(-5, 4)
                                onApply(speed, semitonesToPitchRatio(nextSt))
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("-1 st", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                    }
                    Text(
                        text = pitchLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfacePill)
                            .clickable {
                                val nextSt = (approxSt + 1).coerceIn(-5, 4)
                                onApply(speed, semitonesToPitchRatio(nextSt))
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("+1 st", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                    }
                }
            }
            Slider(
                value = pitch,
                onValueChange = { raw ->
                    val stepped = (raw * 20f).roundToInt() / 20f
                    onApply(speed, stepped)
                },
                valueRange = 0.75f..1.25f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = SurfacePill
                )
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    queue: List<Song>,
    currentIndex: Int,
    isPlaying: Boolean,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onSaveQueueAsPlaylist: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val totalQueueMs = remember(queue) { queue.sumOf { it.durationMs } }
    var showSaveDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cola de reproducción",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "${queue.size} canciones • ${formatDurationMs(totalQueueMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                if (queue.isNotEmpty() && onSaveQueueAsPlaylist != null) {
                    TextButton(onClick = { showSaveDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text("Guardar", color = TextPrimary)
                    }
                }
                if (queue.size > 1) {
                    TextButton(onClick = onClearQueue) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = SpotifyGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Limpiar", color = SpotifyGreen)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = DividerSubtle)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                itemsIndexed(queue, key = { idx, s -> "${idx}_${s.id}" }) { index, song ->
                    val isCurrent = index == currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onJumpToIndex(index) }
                            .padding(horizontal = 6.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SongArtwork(
                            request = song.artworkRequest,
                            seed = song.id,
                            modifier = Modifier.size(44.dp),
                            cornerRadius = 5.dp
                        )

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isCurrent) {
                                    MiniEqualizerBars(isPlaying = isPlaying, accentColor = SpotifyGreen)
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isCurrent) SpotifyGreen else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${song.artist} • ${song.formattedDuration}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!isCurrent) {
                            if (index > 0) {
                                IconButton(
                                    onClick = { onMoveItem(index, index - 1) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Subir",
                                        tint = TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (index < queue.lastIndex) {
                                IconButton(
                                    onClick = { onMoveItem(index, index + 1) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Bajar",
                                        tint = TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRemoveIndex(index) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Quitar",
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showSaveDialog && onSaveQueueAsPlaylist != null) {
        CreatePlaylistDialog(
            dialogTitle = "Guardar cola como lista",
            confirmLabel = "Guardar",
            onCreate = { name -> onSaveQueueAsPlaylist(name) },
            onDismiss = { showSaveDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerBottomSheet(
    timerState: SleepTimerState,
    smoothFadeEnabled: Boolean = true,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customMinutes by remember { mutableStateOf(25f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.NightlightRound,
                    contentDescription = null,
                    tint = SpotifyGreen,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Temporizador", style = MaterialTheme.typography.titleLarge)
                    if (smoothFadeEnabled) {
                        Text(
                            text = "Con fundido suave de volumen al terminar",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            if (timerState.active) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianElevated)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (timerState.endOfTrack) {
                            "Activo: al terminar la canción"
                        } else {
                            "Restante: ${formatDurationMs(timerState.remainingMs)}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = SpotifyGreen,
                        modifier = Modifier.weight(1f)
                    )
                    if (!timerState.endOfTrack) {
                        TextButton(onClick = {
                            val extraMins = ((timerState.remainingMs / 60_000L).toInt() + 10).coerceAtMost(240)
                            onSelectMinutes(extraMins)
                        }) {
                            Text("+10m", color = SpotifyGreen)
                        }
                    }
                    TextButton(onClick = {
                        onCancel()
                        onDismiss()
                    }) {
                        Text("Cancelar", color = Color.White)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            listOf(15, 30, 45, 60).forEach { mins ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onSelectMinutes(mins)
                            onDismiss()
                        }
                        .padding(horizontal = 10.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$mins minutos", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        onSelectEndOfTrack()
                        onDismiss()
                    }
                    .padding(horizontal = 10.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Al terminar esta canción", style = MaterialTheme.typography.bodyLarge, color = SpotifyGreen)
            }

            HorizontalDivider(color = DividerSubtle)
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Duración personalizada: ${customMinutes.roundToInt()} min",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(SpotifyGreen)
                        .clickable {
                            onSelectMinutes(customMinutes.roundToInt())
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text("Iniciar", style = MaterialTheme.typography.labelMedium, color = Color(0xFF0A0A0A))
                }
            }
            Slider(
                value = customMinutes,
                onValueChange = { customMinutes = (it / 5f).roundToInt() * 5f },
                valueRange = 5f..180f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = SpotifyGreen,
                    inactiveTrackColor = SurfacePill
                )
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
    initialName: String = "",
    dialogTitle: String = "Nueva lista",
    confirmLabel: String = "Crear"
) {
    var name by remember { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text(dialogTitle) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Nombre de la lista") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SpotifyGreen,
                    unfocusedBorderColor = DividerSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = SpotifyGreen
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.trim().isNotEmpty()) {
                        onCreate(name.trim())
                        onDismiss()
                    }
                }
            ) {
                Text(confirmLabel, color = SpotifyGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = TextSecondary)
            }
        }
    )
}

@Composable
fun PlaylistPickerDialog(
    song: Song,
    playlists: List<UserPlaylist>,
    onSelectPlaylist: (String) -> Unit,
    onCreateNewWithSong: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }

    if (showCreate) {
        CreatePlaylistDialog(
            onCreate = { newName ->
                onCreateNewWithSong(newName)
                onDismiss()
            },
            onDismiss = { showCreate = false }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianElevated,
        titleContentColor = TextPrimary,
        title = { Text("Añadir a lista") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfacePill)
                        .clickable { showCreate = true }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = SpotifyGreen)
                    Spacer(Modifier.width(10.dp))
                    Text("Crear nueva lista", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectPlaylist(pl.id)
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = TextSecondary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${pl.songIds.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = TextSecondary)
            }
        }
    )
}
