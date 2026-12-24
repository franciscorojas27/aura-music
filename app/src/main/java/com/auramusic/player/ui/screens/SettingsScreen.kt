package com.auramusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import com.auramusic.player.BuildConfig
import com.auramusic.player.data.model.AppSettings
import com.auramusic.player.data.model.MusicFolder
import com.auramusic.player.download.Mp3Quality
import com.auramusic.player.ui.theme.DividerSubtle
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.ObsidianElevated
import com.auramusic.player.ui.theme.ObsidianSurface
import com.auramusic.player.ui.theme.AuraAccent
import com.auramusic.player.ui.theme.SurfacePill
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    allFolders: List<MusicFolder>,
    hasYouTubeSession: Boolean,
    downloadHistoryCount: Int,
    deviceProfilesCount: Int,
    monoEnabled: Boolean,
    vocalClarityEnabled: Boolean,
    balanceLr: Float,
    hasActiveSong: Boolean,
    onClose: () -> Unit,
    onToggleVolumeNormalization: (Boolean) -> Unit,
    onToggleKeepScreenOnWhilePlaying: (Boolean) -> Unit,
    onToggleAutoSwitchDeviceEq: (Boolean) -> Unit,
    onToggleResumeOnHeadsetConnect: (Boolean) -> Unit,
    onToggleSmoothSleepFadeOut: (Boolean) -> Unit,
    onToggleSwipeRowGestures: (Boolean) -> Unit,
    onSelectLyricsFontScale: (Float) -> Unit,
    onToggleHighContrastText: (Boolean) -> Unit,
    onToggleNightUltraDim: (Boolean) -> Unit,
    onChangeNightUltraDimLevel: (Float) -> Unit,
    onToggleReduceVisualEffects: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleMonoAudio: (Boolean) -> Unit,
    onToggleVocalClarity: (Boolean) -> Unit,
    onChangeBalanceLr: (Float) -> Unit,
    onOpenDrivingMode: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onSelectDefaultQuality: (Mp3Quality) -> Unit,
    onToggleAutoLyrics: (Boolean) -> Unit,
    onSelectPreferredLyricsLang: (String) -> Unit,
    onOpenYouTubeLogin: () -> Unit,
    onDisconnectYouTube: () -> Unit,
    onClearDownloadHistory: () -> Unit,
    onToggleExcludedFolder: (String) -> Unit,
    onOpenWifiTransfer: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    var showFoldersExpanded by remember { mutableStateOf(false) }

    Column(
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
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Volver",
                    tint = TextPrimary
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = "Ajustes",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Audio Section
            item(key = "sec_audio") {
                SettingsCard(title = "Audio y Reproducción") {
                    SettingsToggleRow(
                        title = "Normalización de volumen",
                        subtitle = "Iguala automáticamente canciones suaves y fuertes sin recortar picos",
                        checked = settings.volumeNormalizationEnabled,
                        onCheckedChange = onToggleVolumeNormalization
                    )
                    HorizontalDivider(color = DividerSubtle)
                    SettingsToggleRow(
                        title = "Mantener pantalla encendida",
                        subtitle = "Evita que la pantalla se apague mientras escuchas música en la app (siempre activa en letras)",
                        checked = settings.keepScreenOnWhilePlaying,
                        onCheckedChange = onToggleKeepScreenOnWhilePlaying
                    )
                    HorizontalDivider(color = DividerSubtle)
                    SettingsToggleRow(
                        title = "EQ automático por dispositivo",
                        subtitle = if (deviceProfilesCount > 0) {
                            "Aplica la curva vinculada al conectar audífonos o Bluetooth ($deviceProfilesCount perfiles)"
                        } else {
                            "Cambia automáticamente de perfil EQ según el dispositivo de salida conectado"
                        },
                        checked = settings.autoSwitchDeviceEq,
                        onCheckedChange = onToggleAutoSwitchDeviceEq
                    )
                    HorizontalDivider(color = DividerSubtle)
                    SettingsToggleRow(
                        title = "Reanudar al conectar audífonos",
                        subtitle = "Continúa tu música automáticamente al conectar auriculares o Bluetooth",
                        checked = settings.resumeOnHeadsetConnect,
                        onCheckedChange = onToggleResumeOnHeadsetConnect
                    )
                    HorizontalDivider(color = DividerSubtle)
                    SettingsToggleRow(
                        title = "Fundido suave en temporizador",
                        subtitle = "Baja el volumen progresivamente antes de pausar al terminar el timer",
                        checked = settings.smoothSleepFadeOut,
                        onCheckedChange = onToggleSmoothSleepFadeOut
                    )
                    HorizontalDivider(color = DividerSubtle)
                    SettingsToggleRow(
                        title = "Gestos rápidos en listas",
                        subtitle = "Desliza una canción a la derecha para poner a continuación o a la izquierda para favorita",
                        checked = settings.swipeRowGesturesEnabled,
                        onCheckedChange = onToggleSwipeRowGestures
                    )
                    HorizontalDivider(color = DividerSubtle)
                    SettingsActionRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Ecualizador Studio Pro",
                        subtitle = "10 bandas, compresor multibanda, AutoEQ y analizador RTA",
                        onClick = onOpenEqualizer
                    )
                }
            }

            // Accessibility & Ergonomics Section
            item(key = "sec_accessibility") {
                SettingsCard(title = "Accesibilidad y Comodidad") {
                    if (hasActiveSong) {
                        SettingsActionRow(
                            icon = Icons.Rounded.DirectionsCar,
                            title = "Abrir Modo Controles Grandes",
                            subtitle = "Vista con botones enormes y título gigante para coche o entrenamiento",
                            onClick = {
                                onClose()
                                onOpenDrivingMode()
                            }
                        )
                        HorizontalDivider(color = DividerSubtle)
                    }

                    // Lyrics Font Scale Selector
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Tamaño de texto en letras",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        val scaleOptions = listOf(
                            1.0f to "Normal",
                            1.22f to "Grande",
                            1.45f to "Extra grande"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            scaleOptions.forEach { (scaleVal, label) ->
                                val selected = abs(settings.lyricsFontScale - scaleVal) < 0.08f
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) AuraAccent else ObsidianElevated)
                                        .clickable { onSelectLyricsFontScale(scaleVal) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) ObsidianBase else TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = DividerSubtle)

                    SettingsToggleRow(
                        title = "Texto de alto contraste",
                        subtitle = "Aumenta la legibilidad de textos secundarios y líneas de letras",
                        checked = settings.highContrastText,
                        onCheckedChange = onToggleHighContrastText
                    )

                    HorizontalDivider(color = DividerSubtle)

                    SettingsToggleRow(
                        title = "Atenuador nocturno (Ultra Dim)",
                        subtitle = "Reduce el brillo de la pantalla para escuchar a oscuras sin deslumbrar",
                        checked = settings.nightUltraDimEnabled,
                        onCheckedChange = onToggleNightUltraDim
                    )

                    if (settings.nightUltraDimEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Intensidad de atenuación",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "${(settings.nightUltraDimLevel * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraAccent
                            )
                        }
                        Slider(
                            value = settings.nightUltraDimLevel,
                            onValueChange = onChangeNightUltraDimLevel,
                            valueRange = 0.20f..0.72f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = AuraAccent,
                                inactiveTrackColor = SurfacePill
                            )
                        )
                    }

                    HorizontalDivider(color = DividerSubtle)

                    SettingsToggleRow(
                        title = "Reducir efectos visuales",
                        subtitle = "Desactiva el halo ambiental difuminado para máxima sobriedad y batería",
                        checked = settings.reduceVisualEffects,
                        onCheckedChange = onToggleReduceVisualEffects
                    )

                    HorizontalDivider(color = DividerSubtle)

                    SettingsToggleRow(
                        title = "Vibración háptica",
                        subtitle = "Respuesta táctil al usar gestos y controles de reproducción",
                        checked = settings.hapticsEnabled,
                        onCheckedChange = onToggleHaptics
                    )

                    HorizontalDivider(color = DividerSubtle)

                    // Quick Hearing Accessibility
                    SettingsToggleRow(
                        title = "Audio Mono (un solo audífono)",
                        subtitle = "Une los canales izquierdo y derecho para no perder instrumentos",
                        checked = monoEnabled,
                        onCheckedChange = onToggleMonoAudio
                    )

                    HorizontalDivider(color = DividerSubtle)

                    SettingsToggleRow(
                        title = "Claridad de voz",
                        subtitle = "Resalta frecuencias vocales para entender mejor letras o podcasts",
                        checked = vocalClarityEnabled,
                        onCheckedChange = onToggleVocalClarity
                    )

                    HorizontalDivider(color = DividerSubtle)

                    Column(modifier = Modifier.padding(top = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Balance auditivo I / D",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            val balLabel = when {
                                abs(balanceLr) < 0.04f -> "Centro"
                                balanceLr < 0f -> "Izq ${(-balanceLr * 100).roundToInt()}%"
                                else -> "Der ${(balanceLr * 100).roundToInt()}%"
                            }
                            Text(
                                text = balLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (abs(balanceLr) < 0.04f) TextSecondary else AuraAccent
                            )
                            if (abs(balanceLr) >= 0.04f) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Centrar",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ObsidianBase,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(AuraAccent)
                                        .clickable { onChangeBalanceLr(0f) }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Slider(
                            value = balanceLr,
                            onValueChange = onChangeBalanceLr,
                            valueRange = -1f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = AuraAccent,
                                inactiveTrackColor = SurfacePill
                            )
                        )
                    }
                }
            }

            // Downloads & Lyrics Section
            item(key = "sec_downloads") {
                val activeQuality = runCatching { Mp3Quality.valueOf(settings.defaultMp3QualityName) }
                    .getOrDefault(Mp3Quality.HIGH_320)

                SettingsCard(title = "Descargas y Letras") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Calidad MP3 por defecto",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Mp3Quality.entries.forEach { q ->
                                val selected = q == activeQuality
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) AuraAccent else ObsidianElevated)
                                        .clickable { onSelectDefaultQuality(q) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = q.shortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) Color(0xFF0A0A0A) else TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = DividerSubtle)

                    SettingsToggleRow(
                        title = "Descargar letras .lrc automáticamente",
                        subtitle = "Busca letras sincronizadas en español e inglés al bajar cada canción",
                        checked = settings.autoDownloadLyrics,
                        onCheckedChange = onToggleAutoLyrics
                    )

                    HorizontalDivider(color = DividerSubtle)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Idioma preferido de letras",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = "Cuando una canción tiene versión ES y EN",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ES" to "Español", "EN" to "English").forEach { (code, label) ->
                                val selected = settings.preferredLyricsLanguage.equals(code, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) AuraAccent else ObsidianElevated)
                                        .clickable { onSelectPreferredLyricsLang(code) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) Color(0xFF0A0A0A) else TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = DividerSubtle)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = if (hasYouTubeSession) AuraAccent else TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Cuenta de YouTube",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (hasYouTubeSession) {
                                        "Sesión conectada (activa para canciones restringidas)"
                                    } else {
                                        "Opcional: conéctala si alguna canción pide inicio de sesión"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (hasYouTubeSession) ObsidianElevated else AuraAccent)
                                .clickable {
                                    if (hasYouTubeSession) onDisconnectYouTube() else onOpenYouTubeLogin()
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (hasYouTubeSession) "Salir" else "Conectar",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hasYouTubeSession) TextPrimary else Color(0xFF0A0A0A)
                            )
                        }
                    }

                    if (downloadHistoryCount > 0) {
                        HorizontalDivider(color = DividerSubtle)
                        SettingsActionRow(
                            icon = Icons.Rounded.DeleteSweep,
                            title = "Limpiar historial de descargas",
                            subtitle = "$downloadHistoryCount registros guardados (no borra tus archivos MP3)",
                            onClick = onClearDownloadHistory
                        )
                    }
                }
            }

            // Library Excluded Folders & Wi-Fi PC Transfer
            item(key = "sec_folders") {
                SettingsCard(title = "Biblioteca") {
                    SettingsActionRow(
                        icon = Icons.Rounded.Wifi,
                        title = "Transferencia Wi-Fi desde PC",
                        subtitle = "Pasa archivos MP3, FLAC o .lrc sin cable desde tu navegador",
                        onClick = onOpenWifiTransfer
                    )
                    HorizontalDivider(color = DividerSubtle)
                    SettingsActionRow(
                        icon = Icons.Rounded.FolderOff,
                        title = "Carpetas ocultas",
                        subtitle = if (settings.excludedFolderPaths.isEmpty()) {
                            "Mostrando todas las carpetas de audio (${allFolders.size})"
                        } else {
                            "${settings.excludedFolderPaths.size} carpetas ocultas de tu biblioteca"
                        },
                        onClick = { showFoldersExpanded = !showFoldersExpanded }
                    )

                    if (showFoldersExpanded && allFolders.isNotEmpty()) {
                        HorizontalDivider(color = DividerSubtle)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            allFolders.forEach { folder ->
                                val isHidden = folder.path in settings.excludedFolderPaths
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onToggleExcludedFolder(folder.path) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = !isHidden,
                                        onCheckedChange = { onToggleExcludedFolder(folder.path) },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = AuraAccent,
                                            checkmarkColor = Color(0xFF0A0A0A),
                                            uncheckedColor = TextMuted
                                        )
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folder.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isHidden) TextMuted else TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${folder.songs.size} pistas • ${folder.path}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Backup & Restore Section
            item(key = "sec_backup") {
                SettingsCard(title = "Respaldo de Datos") {
                    SettingsActionRow(
                        icon = Icons.Rounded.CloudUpload,
                        title = "Exportar respaldo (.json)",
                        subtitle = "Guarda tus playlists, favoritas, presets del EQ y ajustes",
                        onClick = onExportBackup
                    )
                    HorizontalDivider(color = DividerSubtle)
                    SettingsActionRow(
                        icon = Icons.Rounded.CloudDownload,
                        title = "Importar respaldo (.json)",
                        subtitle = "Restaura tu configuración desde un archivo guardado",
                        onClick = onImportBackup
                    )
                }
            }

            // Footer
            item(key = "sec_footer") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Aura Music v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Android Auto • Widget • DSP Studio 10 bandas",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianSurface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = AuraAccent
        )
        content()
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0A0A0A),
                checkedTrackColor = AuraAccent,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = SurfacePill
            )
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}
