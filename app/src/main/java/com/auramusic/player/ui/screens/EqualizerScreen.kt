package com.auramusic.player.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.auramusic.player.data.model.CustomEqPreset
import com.auramusic.player.playback.AudioOutputDevice
import com.auramusic.player.playback.CompressorMode
import com.auramusic.player.playback.EqualizerUiState
import com.auramusic.player.playback.StudioEqPreset
import com.auramusic.player.ui.theme.DividerSubtle
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.ObsidianElevated
import com.auramusic.player.ui.theme.ObsidianSurface
import com.auramusic.player.ui.theme.SpotifyGreen
import com.auramusic.player.ui.theme.SurfacePill
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun StudioEqualizerScreen(
    eqState: EqualizerUiState,
    outputDevice: AudioOutputDevice,
    hasLinkedDeviceProfile: Boolean,
    autoSwitchDeviceEq: Boolean,
    spectrumBars: List<Float>,
    rtaRunning: Boolean,
    onClose: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSaveDeviceProfile: () -> Unit,
    onRemoveDeviceProfile: () -> Unit,
    onSwitchAbSlot: (Char) -> Unit,
    onCopyAbSlot: () -> Unit,
    onBandChanged: (Int, Float) -> Unit,
    onPreampChanged: (Float) -> Unit,
    onLimiterChanged: (Boolean) -> Unit,
    onCompressorChanged: (CompressorMode) -> Unit,
    onBassShelfChanged: (Float) -> Unit,
    onTrebleShelfChanged: (Float) -> Unit,
    onStereoWidthChanged: (Float) -> Unit,
    onBalanceChanged: (Float) -> Unit,
    onMonoChanged: (Boolean) -> Unit,
    onCrossfadeChanged: (Int) -> Unit,
    onSkipSilenceChanged: (Boolean) -> Unit,
    onSelectStudioPreset: (StudioEqPreset) -> Unit,
    onSelectCustomPreset: (CustomEqPreset) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onResetFlat: () -> Unit,
    onStartRta: () -> Unit,
    onStopRta: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showSavePresetDialog by remember { mutableStateOf(false) }

    val rtaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartRta()
    }

    // Automatically stop FFT capture when leaving EQ screen to save battery
    DisposableEffect(Unit) {
        onDispose { onStopRta() }
    }

    val effectiveGains = remember(eqState.bands, eqState.bassShelfDb, eqState.trebleShelfDb) {
        eqState.effectiveBandGains()
    }

    val outputIcon = when {
        outputDevice.isUsbDac -> Icons.Rounded.Usb
        outputDevice.isWireless -> Icons.Rounded.BluetoothAudio
        outputDevice.isWiredHeadset -> Icons.Rounded.Headphones
        else -> Icons.Rounded.Speaker
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Cerrar",
                        tint = TextPrimary
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Consola de Audio",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = outputIcon,
                            contentDescription = null,
                            tint = if (eqState.enabled) SpotifyGreen else TextMuted,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "${outputDevice.name} • ${eqState.activePresetDisplayName()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (eqState.enabled) SpotifyGreen else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onResetFlat()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = "Reiniciar a plano",
                        tint = TextSecondary
                    )
                }

                Switch(
                    checked = eqState.enabled,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleEnabled(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = SpotifyGreen,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SurfacePill
                    ),
                    modifier = Modifier.padding(end = 8.dp)
                )
            }

            HorizontalDivider(color = DividerSubtle)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp)
            ) {
                Spacer(Modifier.height(12.dp))

                // 0. Per-Device Auto-EQ Profile Link Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianSurface)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = outputIcon,
                        contentDescription = null,
                        tint = if (hasLinkedDeviceProfile) SpotifyGreen else TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasLinkedDeviceProfile) {
                                "Perfil guardado para ${outputDevice.name}"
                            } else {
                                "Perfil automático por dispositivo"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                !autoSwitchDeviceEq -> "Cambio automático desactivado en Ajustes"
                                hasLinkedDeviceProfile -> "Se aplica solo al conectar ${outputDevice.name}"
                                else -> "Vincula esta curva para ${outputDevice.name}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(SpotifyGreen)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSaveDeviceProfile()
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (hasLinkedDeviceProfile) "Actualizar" else "Vincular",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF0A0A0A)
                            )
                        }
                        if (hasLinkedDeviceProfile) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ObsidianElevated)
                                    .clickable { onRemoveDeviceProfile() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Quitar",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 1. FabFilter-style Interactive Frequency Response + Live FFT RTA Spectrum
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianSurface)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = eqState.engineType.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                                color = TextMuted,
                                modifier = Modifier.weight(1f)
                            )

                            // A / B Mastering Comparator + Copy
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ObsidianElevated)
                                    .padding(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf('A', 'B').forEach { slot ->
                                    val active = eqState.activeSlot == slot
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (active) Color.White else Color.Transparent)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSwitchAbSlot(slot)
                                            }
                                            .padding(horizontal = 9.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = slot.toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (active) Color(0xFF121212) else TextSecondary
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.width(6.dp))

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ObsidianElevated)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onCopyAbSlot()
                                    }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copiar al otro banco",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }

                            Spacer(Modifier.width(6.dp))

                            // Live FFT RTA Toggle
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (rtaRunning) SpotifyGreen else ObsidianElevated)
                                    .clickable {
                                        if (rtaRunning) {
                                            onStopRta()
                                        } else {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) {
                                                onStartRta()
                                            } else {
                                                rtaPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "RTA",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (rtaRunning) Color(0xFF0A0A0A) else TextSecondary
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        FrequencyCurveGraph(
                            effectiveGainsDb = effectiveGains,
                            spectrumBars = if (rtaRunning) spectrumBars else emptyList(),
                            enabled = eqState.enabled,
                            onTouchBand = { bandIdx, gainDb ->
                                onBandChanged(bandIdx, gainDb)
                            }
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 2. Presets Strip (Save Custom + User Presets + AutoEQ + Studio Genre Presets)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ObsidianElevated)
                                .clickable { showSavePresetDialog = true }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = SpotifyGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Guardar",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                    }

                    items(eqState.customPresets, key = { it.id }) { custom ->
                        val selected = eqState.activePresetId == custom.id
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) SpotifyGreen else ObsidianElevated)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectCustomPreset(custom)
                                }
                                .padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = custom.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color(0xFF0A0A0A) else TextPrimary
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Eliminar preset",
                                tint = if (selected) Color(0xFF0A0A0A) else TextMuted,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onDeleteCustomPreset(custom.id) }
                            )
                        }
                    }

                    items(StudioEqPreset.entries, key = { it.id }) { preset ->
                        val selected = eqState.activePresetId == preset.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) SpotifyGreen else SurfacePill)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectStudioPreset(preset)
                                }
                                .padding(horizontal = 15.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color(0xFF0A0A0A) else TextPrimary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // 3. 10-Band Vertical Mixing Console + Preamp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianSurface)
                        .padding(vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ECUALIZADOR 10 BANDAS (BANCO ${eqState.activeSlot})",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp),
                            color = TextMuted
                        )
                        Text(
                            text = "Doble toque = 0 dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item(key = "preamp") {
                            VerticalStudioFader(
                                label = "PRE",
                                valueDb = eqState.preampDb,
                                minDb = -12f,
                                maxDb = 12f,
                                accentColor = Color.White,
                                enabled = eqState.enabled,
                                onValueChange = onPreampChanged,
                                onDoubleTapReset = { onPreampChanged(0f) }
                            )
                        }

                        item(key = "divider") {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 6.dp)
                                    .width(1.dp)
                                    .height(150.dp)
                                    .background(DividerSubtle)
                            )
                        }

                        items(eqState.bands, key = { it.index }) { band ->
                            VerticalStudioFader(
                                label = band.label,
                                valueDb = band.gainDb,
                                minDb = -12f,
                                maxDb = 12f,
                                accentColor = SpotifyGreen,
                                enabled = eqState.enabled,
                                onValueChange = { onBandChanged(band.index, it) },
                                onDoubleTapReset = { onBandChanged(band.index, 0f) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 4. Multiband Dynamics Compressor (MBC 3-Band) + Crossfade
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianSurface)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Compresor Multibanda (MBC)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = eqState.compressorMode.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (eqState.compressorMode != CompressorMode.OFF) SpotifyGreen else TextMuted
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompressorMode.entries.forEach { mode ->
                                val selected = eqState.compressorMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) SpotifyGreen else SurfacePill)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onCompressorChanged(mode)
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) Color(0xFF0A0A0A) else TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = DividerSubtle)

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Crossfade entre canciones", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = if (eqState.crossfadeSeconds == 0) "Desactivado" else "${eqState.crossfadeSeconds} s",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (eqState.crossfadeSeconds > 0) SpotifyGreen else TextMuted
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0, 2, 4, 6, 8).forEach { sec ->
                                val selected = eqState.crossfadeSeconds == sec
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) Color.White else SurfacePill)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onCrossfadeChanged(sec)
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (sec == 0) "Off" else "${sec}s",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) Color(0xFF121212) else TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 5. Tone Sculpting & Spatial Audio
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianSurface)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "TONO Y ESPACIO",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = TextMuted
                    )

                    ToneSliderRow(
                        title = "Graves (Bass Shelf)",
                        valueText = formatDb(eqState.bassShelfDb),
                        value = eqState.bassShelfDb,
                        range = -6f..9f,
                        accent = SpotifyGreen,
                        onValueChange = onBassShelfChanged
                    )

                    ToneSliderRow(
                        title = "Agudos (Treble Shelf)",
                        valueText = formatDb(eqState.trebleShelfDb),
                        value = eqState.trebleShelfDb,
                        range = -6f..9f,
                        accent = SpotifyGreen,
                        onValueChange = onTrebleShelfChanged
                    )

                    ToneSliderRow(
                        title = "Amplitud estéreo",
                        valueText = "${(eqState.stereoWidth * 100).roundToInt()}%",
                        value = eqState.stereoWidth,
                        range = 0f..1f,
                        accent = Color.White,
                        onValueChange = onStereoWidthChanged
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Balance I / D",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            val balText = when {
                                abs(eqState.balanceLr) < 0.04f -> "Centro"
                                eqState.balanceLr < 0f -> "Izq ${(-eqState.balanceLr * 100).roundToInt()}%"
                                else -> "Der ${(eqState.balanceLr * 100).roundToInt()}%"
                            }
                            Text(
                                text = balText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (abs(eqState.balanceLr) < 0.04f) TextSecondary else SpotifyGreen
                            )
                            if (abs(eqState.balanceLr) >= 0.04f) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Centrar",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(SurfacePill)
                                        .clickable { onBalanceChanged(0f) }
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Slider(
                            value = eqState.balanceLr,
                            onValueChange = onBalanceChanged,
                            valueRange = -1f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White.copy(alpha = 0.65f),
                                inactiveTrackColor = SurfacePill
                            )
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 6. Protection & Playback Switches
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianSurface)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    ProcessingToggleRow(
                        title = "Limitador anti-distorsión (-0.5 dB)",
                        subtitle = "Evita recortes digitales al subir graves o preamp",
                        checked = eqState.limiterEnabled,
                        onCheckedChange = onLimiterChanged
                    )
                    HorizontalDivider(color = DividerSubtle)
                    ProcessingToggleRow(
                        title = "Audio Mono",
                        subtitle = "Combina L + R (ideal para usar un solo auricular)",
                        checked = eqState.monoEnabled,
                        onCheckedChange = onMonoChanged
                    )
                    HorizontalDivider(color = DividerSubtle)
                    ProcessingToggleRow(
                        title = "Saltar silencios",
                        subtitle = "Acorta automáticamente pausas largas en reproducción",
                        checked = eqState.skipSilence,
                        onCheckedChange = onSkipSilenceChanged
                    )
                }
            }
        }
    }

    if (showSavePresetDialog) {
        SaveEqPresetDialog(
            onSave = { name ->
                onSaveCustomPreset(name)
                showSavePresetDialog = false
            },
            onDismiss = { showSavePresetDialog = false }
        )
    }
}

@Composable
private fun FrequencyCurveGraph(
    effectiveGainsDb: List<Float>,
    spectrumBars: List<Float>,
    enabled: Boolean,
    onTouchBand: (Int, Float) -> Unit
) {
    val latestOnTouch by rememberUpdatedState(onTouchBand)
    val curveColor = if (enabled) SpotifyGreen else TextMuted

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(144.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val count = 10
                    val idx = ((offset.x / size.width.coerceAtLeast(1)) * count).toInt().coerceIn(0, count - 1)
                    val normY = 1f - (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val db = (normY * 24f - 12f).coerceIn(-12f, 12f)
                    latestOnTouch(idx, db)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val count = 10
                    val idx = ((change.position.x / size.width.coerceAtLeast(1)) * count).toInt().coerceIn(0, count - 1)
                    val normY = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val db = (normY * 24f - 12f).coerceIn(-12f, 12f)
                    latestOnTouch(idx, db)
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val padV = 12.dp.toPx()
        val usableH = (h - padV * 2f).coerceAtLeast(1f)
        val centerY = padV + usableH / 2f

        // Live FFT RTA Spectrum bars drawn softly underneath (FabFilter Pro-Q style)
        if (spectrumBars.isNotEmpty()) {
            val slotW = w / spectrumBars.size
            val barW = (slotW * 0.62f).coerceAtLeast(2f)
            spectrumBars.forEachIndexed { idx, level ->
                val barH = (level * (h - 6.dp.toPx())).coerceAtLeast(2f)
                val x = idx * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.10f),
                    topLeft = Offset(x, h - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }

        // Horizontal dB guide lines (+12, +6, 0, -6, -12)
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        listOf(-12f, -6f, 0f, 6f, 12f).forEach { db ->
            val y = padV + ((12f - db) / 24f) * usableH
            drawLine(
                color = if (db == 0f) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (db == 0f) 1.5f else 1f,
                pathEffect = if (db == 0f) null else dash
            )
        }

        if (effectiveGainsDb.isEmpty()) return@Canvas

        val padH = 10.dp.toPx()
        val usableW = (w - padH * 2f).coerceAtLeast(1f)
        val stepX = usableW / (effectiveGainsDb.size - 1).coerceAtLeast(1)

        val points = effectiveGainsDb.mapIndexed { idx, gain ->
            val clamped = gain.coerceIn(-12f, 12f)
            val x = padH + idx * stepX
            val y = padV + ((12f - clamped) / 24f) * usableH
            Offset(x, y)
        }

        val strokePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(strokePath)
            lineTo(points.last().x, centerY)
            lineTo(points.first().x, centerY)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    curveColor.copy(alpha = if (enabled) 0.22f else 0.08f),
                    curveColor.copy(alpha = 0.03f)
                )
            )
        )

        drawPath(
            path = strokePath,
            color = curveColor,
            style = Stroke(
                width = 2.6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        points.forEach { pt ->
            drawCircle(
                color = ObsidianSurface,
                radius = 4.2.dp.toPx(),
                center = pt
            )
            drawCircle(
                color = if (enabled) Color.White else TextMuted,
                radius = 2.8.dp.toPx(),
                center = pt
            )
        }
    }
}

@Composable
private fun VerticalStudioFader(
    label: String,
    valueDb: Float,
    minDb: Float,
    maxDb: Float,
    accentColor: Color,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onDoubleTapReset: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnReset by rememberUpdatedState(onDoubleTapReset)

    var lastSnappedZero by remember { mutableStateOf(abs(valueDb) < 0.01f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragDb by remember { mutableFloatStateOf(valueDb) }

    val displayDb = if (isDragging) dragDb else valueDb
    val activeColor = if (enabled) accentColor else TextMuted

    Column(
        modifier = Modifier.width(44.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = String.format(Locale.US, "%+.1f", displayDb).replace("+0.0", "0.0").replace("-0.0", "0.0"),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Medium
            ),
            color = when {
                !enabled -> TextMuted
                isDragging -> Color.White
                abs(displayDb) > 0.05f -> accentColor
                else -> TextSecondary
            }
        )

        Spacer(Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .width(40.dp)
                .height(166.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnReset()
                        },
                        onTap = { offset ->
                            val pad = 10.dp.toPx()
                            val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                            val frac = (1f - ((offset.y - pad) / usable)).coerceIn(0f, 1f)
                            val next = minDb + frac * (maxDb - minDb)
                            latestOnChange(next)
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val pad = 10.dp.toPx()
                            val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                            val frac = (1f - ((offset.y - pad) / usable)).coerceIn(0f, 1f)
                            val next = minDb + frac * (maxDb - minDb)
                            dragDb = next
                            latestOnChange(next)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val pad = 10.dp.toPx()
                            val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                            val frac = (1f - ((change.position.y - pad) / usable)).coerceIn(0f, 1f)
                            val next = minDb + frac * (maxDb - minDb)
                            val isNowZero = abs(next) < 0.25f
                            if (isNowZero && !lastSnappedZero) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            lastSnappedZero = isNowZero
                            dragDb = if (isNowZero) 0f else next
                            latestOnChange(dragDb)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false }
                    )
                }
        ) {
            val pad = 10.dp.toPx()
            val usableH = (size.height - pad * 2f).coerceAtLeast(1f)
            val centerX = size.width / 2f
            val trackW = 4.dp.toPx()
            val zeroFrac = (0f - minDb) / (maxDb - minDb)
            val zeroY = pad + (1f - zeroFrac) * usableH

            drawRoundRect(
                color = SurfacePill,
                topLeft = Offset(centerX - trackW / 2f, pad),
                size = Size(trackW, usableH),
                cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
            )

            drawLine(
                color = Color.White.copy(alpha = 0.28f),
                start = Offset(centerX - 8.dp.toPx(), zeroY),
                end = Offset(centerX + 8.dp.toPx(), zeroY),
                strokeWidth = 1.5f
            )

            val valueFrac = ((displayDb - minDb) / (maxDb - minDb)).coerceIn(0f, 1f)
            val thumbY = pad + (1f - valueFrac) * usableH

            val fillTop = minOf(zeroY, thumbY)
            val fillH = abs(thumbY - zeroY)
            if (fillH > 1f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(centerX - trackW / 2f, fillTop),
                    size = Size(trackW, fillH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )
            }

            val thumbR = if (isDragging) 9.dp.toPx() else 7.dp.toPx()
            drawCircle(
                color = if (enabled) Color.White else TextMuted,
                radius = thumbR,
                center = Offset(centerX, thumbY)
            )
            if (isDragging) {
                drawCircle(
                    color = activeColor,
                    radius = 3.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun ToneSliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accent,
                inactiveTrackColor = SurfacePill
            )
        )
    }
}

@Composable
private fun ProcessingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SpotifyGreen,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = SurfacePill
            )
        )
    }
}

@Composable
private fun SaveEqPresetDialog(
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Guardar preset de EQ") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Ej: Galaxy Buds, Auto, Casa...") },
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
                    if (name.trim().isNotEmpty()) onSave(name.trim())
                }
            ) {
                Text("Guardar", color = SpotifyGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = TextSecondary)
            }
        }
    )
}

private fun formatDb(db: Float): String {
    return if (abs(db) < 0.05f) "0.0 dB" else String.format(Locale.US, "%+.1f dB", db)
}
