package com.auramusic.player.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import com.auramusic.player.data.model.Song
import com.auramusic.player.ui.theme.DividerSubtle
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.ObsidianElevated
import com.auramusic.player.ui.theme.ObsidianSurface
import com.auramusic.player.ui.theme.SpotifyGreen
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary

@Composable
fun SongItemRow(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    trackNumberLabel: String? = null,
    onSwipeQueueNext: (() -> Unit)? = null,
    onSwipeToggleFavorite: (() -> Unit)? = null,
    trailingExtras: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val swipeOffsetX = remember { Animatable(0f) }
    var thresholdHapticFired by remember { mutableStateOf(false) }
    val swipeEnabled = (onSwipeQueueNext != null || onSwipeToggleFavorite != null) && trailingExtras == null
    val triggerPx = 112f

    Box(
        modifier = modifier.fillMaxWidth()
    ) {
        if (swipeEnabled && abs(swipeOffsetX.value) > 6f) {
            val swipingRight = swipeOffsetX.value > 0f
            val armed = abs(swipeOffsetX.value) >= triggerPx
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(if (armed) SpotifyGreen.copy(alpha = 0.22f) else ObsidianElevated)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = if (swipingRight) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (swipingRight) {
                        Icons.Rounded.QueuePlayNext
                    } else {
                        if (isFavorite) Icons.Rounded.FavoriteBorder else Icons.Rounded.Favorite
                    },
                    contentDescription = null,
                    tint = if (armed) SpotifyGreen else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (swipingRight) {
                        "A continuación"
                    } else {
                        if (isFavorite) "Quitar favorita" else "Favorita"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (armed) SpotifyGreen else TextSecondary
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffsetX.value.roundToInt(), 0) }
                .background(ObsidianBase)
                .then(
                    if (swipeEnabled) {
                        Modifier.pointerInput(song.id, isFavorite) {
                            detectHorizontalDragGestures(
                                onDragStart = { thresholdHapticFired = false },
                                onHorizontalDrag = { change, dragAmount ->
                                    val rawNext = swipeOffsetX.value + dragAmount * 0.85f
                                    val minBound = if (onSwipeToggleFavorite != null) -168f else 0f
                                    val maxBound = if (onSwipeQueueNext != null) 168f else 0f
                                    val clamped = rawNext.coerceIn(minBound, maxBound)
                                    if (abs(clamped) > 4f) change.consume()
                                    if (!thresholdHapticFired && abs(clamped) >= triggerPx) {
                                        thresholdHapticFired = true
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (thresholdHapticFired && abs(clamped) < triggerPx - 14f) {
                                        thresholdHapticFired = false
                                    }
                                    scope.launch { swipeOffsetX.snapTo(clamped) }
                                },
                                onDragEnd = {
                                    when {
                                        swipeOffsetX.value >= triggerPx && onSwipeQueueNext != null -> {
                                            onSwipeQueueNext()
                                        }
                                        swipeOffsetX.value <= -triggerPx && onSwipeToggleFavorite != null -> {
                                            onSwipeToggleFavorite()
                                        }
                                    }
                                    scope.launch {
                                        swipeOffsetX.animateTo(
                                            0f,
                                            spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                },
                                onDragCancel = {
                                    scope.launch { swipeOffsetX.animateTo(0f) }
                                }
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trackNumberLabel != null) {
                Box(
                    modifier = Modifier.width(26.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCurrent) {
                        MiniEqualizerBars(isPlaying = isPlaying, accentColor = SpotifyGreen)
                    } else {
                        Text(
                            text = trackNumberLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
            } else {
                SongArtwork(
                    request = song.artworkRequest,
                    seed = song.id,
                    modifier = Modifier.size(48.dp),
                    cornerRadius = 6.dp
                )
                Spacer(Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isCurrent && trackNumberLabel == null) {
                        MiniEqualizerBars(isPlaying = isPlaying, accentColor = SpotifyGreen)
                        Spacer(Modifier.width(7.dp))
                    }
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isCurrent) SpotifyGreen else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(2.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = SpotifyGreen,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = "${song.artist} • ${song.formattedDuration}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (trailingExtras != null) {
                trailingExtras()
            } else {
                IconButton(onClick = onMoreClick) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Opciones",
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongOptionsBottomSheet(
    song: Song,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onEditTags: () -> Unit,
    onEditLyrics: (() -> Unit)? = null,
    onGoToArtist: (() -> Unit)? = null,
    onGoToAlbum: (() -> Unit)? = null,
    onDeleteSong: (() -> Unit)? = null,
    onShare: () -> Unit,
    onRemoveFromCurrentPlaylist: (() -> Unit)? = null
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
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SongArtwork(
                    request = song.artworkRequest,
                    seed = song.id,
                    modifier = Modifier.size(52.dp),
                    cornerRadius = 6.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${song.artist} • ${song.album}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${song.audioBadge} • ${song.formattedDuration}" +
                            if (song.formattedSize.isNotEmpty()) " • ${song.formattedSize}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = DividerSubtle)
            Spacer(Modifier.height(6.dp))

            SheetActionItem(
                icon = Icons.Rounded.QueuePlayNext,
                title = "Reproducir a continuación",
                onClick = {
                    onPlayNext()
                    onDismiss()
                }
            )
            SheetActionItem(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                title = "Añadir a la cola",
                onClick = {
                    onAddToQueue()
                    onDismiss()
                }
            )
            SheetActionItem(
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                title = if (isFavorite) "Quitar de favoritas" else "Añadir a favoritas",
                iconTint = if (isFavorite) SpotifyGreen else TextSecondary,
                onClick = {
                    onToggleFavorite()
                    onDismiss()
                }
            )
            SheetActionItem(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                title = "Añadir a una lista de reproducción",
                onClick = {
                    onDismiss()
                    onAddToPlaylist()
                }
            )
            if (onRemoveFromCurrentPlaylist != null) {
                SheetActionItem(
                    icon = Icons.Rounded.DeleteOutline,
                    title = "Quitar de esta lista",
                    onClick = {
                        onRemoveFromCurrentPlaylist()
                        onDismiss()
                    }
                )
            }
            SheetActionItem(
                icon = Icons.Rounded.Edit,
                title = "Editar información y portada",
                onClick = {
                    onDismiss()
                    onEditTags()
                }
            )
            if (onEditLyrics != null) {
                SheetActionItem(
                    icon = Icons.Rounded.Lyrics,
                    title = "Editar o pegar letra (.lrc)",
                    onClick = {
                        onDismiss()
                        onEditLyrics()
                    }
                )
            }
            if (onGoToArtist != null) {
                SheetActionItem(
                    icon = Icons.Rounded.Person,
                    title = "Ir al artista (${song.artist})",
                    onClick = {
                        onDismiss()
                        onGoToArtist()
                    }
                )
            }
            if (onGoToAlbum != null) {
                SheetActionItem(
                    icon = Icons.Rounded.Album,
                    title = "Ir al álbum (${song.album})",
                    onClick = {
                        onDismiss()
                        onGoToAlbum()
                    }
                )
            }
            SheetActionItem(
                icon = Icons.Rounded.Share,
                title = "Compartir archivo",
                onClick = {
                    onShare()
                    onDismiss()
                }
            )
            if (onDeleteSong != null) {
                SheetActionItem(
                    icon = Icons.Rounded.DeleteForever,
                    title = "Eliminar canción del dispositivo",
                    iconTint = Color(0xFFFF8A80),
                    titleColor = Color(0xFFFF8A80),
                    onClick = {
                        onDismiss()
                        onDeleteSong()
                    }
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianElevated)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = song.filePath.ifEmpty { song.folderPath },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    title: String,
    iconTint: Color = TextSecondary,
    titleColor: Color = TextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = titleColor
        )
    }
}
