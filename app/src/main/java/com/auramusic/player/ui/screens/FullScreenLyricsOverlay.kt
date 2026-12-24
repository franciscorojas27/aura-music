package com.auramusic.player.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auramusic.player.data.model.formatDurationMs
import com.auramusic.player.ui.components.SoftTrackScrubber
import com.auramusic.player.ui.theme.LocalAuraPalette
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.AuraAccent
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary
import com.auramusic.player.ui.viewmodel.PlaybackUiState
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FullScreenLyricsOverlay(
    playback: PlaybackUiState,
    lyricsFontScale: Float = 1.0f,
    highContrastText: Boolean = false,
    onCycleFontScale: () -> Unit = {},
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onFetchLyrics: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onAdjustOffsetMs: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val song = playback.currentSong ?: return
    val lyrics = playback.lyrics
    val palette = LocalAuraPalette.current
    val listState = rememberLazyListState()

    var cardSelectionMode by remember(song.id) { mutableStateOf(false) }
    var selectedLineIndices by remember(song.id) { mutableStateOf<Set<Int>>(emptySet()) }
    var showCardPreview by remember(song.id) { mutableStateOf(false) }

    val topBlend = lerp(palette.deepBackdrop, ObsidianBase, 0.35f)
    val bottomBlend = ObsidianBase
    val effectiveLyricsTimeMs = (playback.positionMs + playback.lyricsOffsetMs).coerceAtLeast(0L)

    val activeIndex = remember(lyrics, effectiveLyricsTimeMs) {
        if (lyrics == null || !lyrics.isSynced) -1
        else lyrics.lines.indexOfLast { it.timeMs <= effectiveLyricsTimeMs }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase)
            .background(Brush.verticalGradient(listOf(topBlend, bottomBlend)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (cardSelectionMode) "Toca 1 a 4 versos para tu tarjeta" else song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (cardSelectionMode) AuraAccent else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (lyrics != null && lyrics.lines.isNotEmpty() && !cardSelectionMode) {
                    IconButton(
                        onClick = {
                            cardSelectionMode = true
                            val initialIdx = if (activeIndex in lyrics.lines.indices) activeIndex else 0
                            selectedLineIndices = setOf(initialIdx)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Crear tarjeta de letra",
                            tint = TextPrimary
                        )
                    }
                }

                val sizeLabel = when {
                    lyricsFontScale >= 1.4f -> "Aa XL"
                    lyricsFontScale >= 1.15f -> "Aa+"
                    else -> "Aa"
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(onClick = onCycleFontScale)
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = sizeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (lyricsFontScale > 1.05f) AuraAccent else TextPrimary
                    )
                }

                Spacer(Modifier.width(4.dp))

                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar letras",
                        tint = TextPrimary
                    )
                }
            }

            // Language & Sync Offset Controls
            if (lyrics != null && lyrics.lines.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (lyrics.isSynced) {
                        val offsetSec = playback.lyricsOffsetMs / 1000.0
                        val offsetLabel = String.format(Locale.US, "%+.1fs", offsetSec)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.10f))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Atrasar letra 0.5s",
                                tint = TextPrimary,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable { onAdjustOffsetMs(-500L) }
                                    .padding(4.dp)
                            )
                            Text(
                                text = "Sync $offsetLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (playback.lyricsOffsetMs != 0L) AuraAccent else TextPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onResetOffset)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Adelantar letra 0.5s",
                                tint = TextPrimary,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable { onAdjustOffsetMs(500L) }
                                    .padding(4.dp)
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    if (lyrics.languageTracks.size >= 2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            lyrics.languageTracks.keys.forEach { lang ->
                                val selected = lyrics.activeLanguage == lang
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) AuraAccent else Color.White.copy(alpha = 0.12f))
                                        .clickable { onSelectLanguage(lang) }
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = when (lang) {
                                            "ES" -> "Español"
                                            "EN" -> "English"
                                            else -> lang
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) Color(0xFF0A0A0A) else TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Main Lyrics Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (lyrics == null || lyrics.lines.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("Sin letras guardadas", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Busca automáticamente la letra sincronizada (.lrc) en español o inglés.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (playback.isFetchingLyrics) Color.White.copy(alpha = 0.16f) else Color.White)
                                .clickable(enabled = !playback.isFetchingLyrics, onClick = onFetchLyrics)
                                .padding(horizontal = 22.dp, vertical = 11.dp)
                        ) {
                            if (playback.isFetchingLyrics) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = AuraAccent
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Buscando .lrc...", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                }
                            } else {
                                Text("Buscar letra (.lrc)", style = MaterialTheme.typography.labelLarge, color = Color(0xFF121212))
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        itemsIndexed(lyrics.lines) { idx, line ->
                            val isCurrent = idx == activeIndex
                            val isSelected = idx in selectedLineIndices
                            val activeSize = (27f * lyricsFontScale).sp
                            val inactiveSize = (21f * lyricsFontScale).sp
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = if (isCurrent && !cardSelectionMode) activeSize else inactiveSize,
                                    lineHeight = if (isCurrent && !cardSelectionMode) (35f * lyricsFontScale).sp else (29f * lyricsFontScale).sp,
                                    fontWeight = if (isCurrent || isSelected) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = when {
                                    cardSelectionMode && isSelected -> Color.White
                                    cardSelectionMode -> Color.White.copy(alpha = 0.52f)
                                    !lyrics.isSynced -> TextPrimary
                                    isCurrent -> Color.White
                                    highContrastText -> Color.White.copy(alpha = 0.84f)
                                    idx < activeIndex -> Color.White.copy(alpha = 0.36f)
                                    else -> Color.White.copy(alpha = 0.56f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        if (cardSelectionMode && isSelected) {
                                            Modifier
                                                .background(Color.White.copy(alpha = 0.14f))
                                                .border(1.dp, AuraAccent.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .combinedClickable(
                                        onClick = {
                                            if (cardSelectionMode) {
                                                selectedLineIndices = if (idx in selectedLineIndices) {
                                                    selectedLineIndices - idx
                                                } else if (selectedLineIndices.size < 4) {
                                                    selectedLineIndices + idx
                                                } else {
                                                    onShowMessage("Máximo 4 versos por tarjeta")
                                                    selectedLineIndices
                                                }
                                            } else if (lyrics.isSynced) {
                                                val seekTarget = (line.timeMs - playback.lyricsOffsetMs).coerceAtLeast(0L)
                                                onSeekTo(seekTarget)
                                            }
                                        },
                                        onLongClick = {
                                            if (!cardSelectionMode) {
                                                cardSelectionMode = true
                                                selectedLineIndices = setOf(idx)
                                            }
                                        }
                                    )
                                    .padding(horizontal = if (cardSelectionMode) 12.dp else 0.dp, vertical = if (cardSelectionMode) 8.dp else 3.dp)
                            )
                        }
                    }
                }
            }

            // Compact Bottom Playback Bar OR Lyric Card Selection Bar
            if (cardSelectionMode && lyrics != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable {
                                cardSelectionMode = false
                                selectedLineIndices = emptySet()
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text("Cancelar", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }

                    Text(
                        text = "${selectedLineIndices.size}/4 versos",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selectedLineIndices.isNotEmpty()) AuraAccent else Color.White.copy(alpha = 0.12f))
                            .clickable(enabled = selectedLineIndices.isNotEmpty()) {
                                showCardPreview = true
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Crear tarjeta",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selectedLineIndices.isNotEmpty()) Color(0xFF0A0A0A) else TextMuted
                        )
                    }
                }
            } else {
                val dur = playback.durationMs.coerceAtLeast(1L)
                val progress = (playback.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 6.dp)
                ) {
                    SoftTrackScrubber(
                        progress = progress,
                        onSeekPreview = {},
                        onSeekFinished = { frac -> onSeekTo((frac * dur).toLong()) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDurationMs(playback.positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable(onClick = onTogglePlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playback.isPlaying) "Pausar" else "Reproducir",
                                tint = Color(0xFF121212),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = formatDurationMs(playback.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        if (showCardPreview && lyrics != null && selectedLineIndices.isNotEmpty()) {
            val chosenLines = selectedLineIndices.sorted().mapNotNull { idx ->
                lyrics.lines.getOrNull(idx)?.text
            }
            LyricCardPreviewOverlay(
                song = song,
                selectedLines = chosenLines,
                palette = palette,
                onClose = {
                    showCardPreview = false
                    cardSelectionMode = false
                    selectedLineIndices = emptySet()
                },
                onStatusMessage = onShowMessage
            )
        }
    }
}
