package com.auramusic.player.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.auramusic.player.ui.theme.SpotifyGreen

/**
 * Clean, Spotify-style tactile scrub bar with optional Pro A-B loop range markers.
 */
@Composable
fun SoftTrackScrubber(
    progress: Float,
    onSeekPreview: (Float) -> Unit,
    onSeekFinished: (Float) -> Unit,
    modifier: Modifier = Modifier,
    loopStartFraction: Float? = null,
    loopEndFraction: Float? = null
) {
    val latestOnPreview by rememberUpdatedState(onSeekPreview)
    val latestOnFinished by rememberUpdatedState(onSeekFinished)

    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }

    val displayProgress = if (isDragging) dragProgress else progress.coerceIn(0f, 1f)
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 5.dp else 3.5.dp,
        label = "scrubber_track_h"
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 7.5.dp else 5.5.dp,
        label = "scrubber_thumb_r"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    latestOnPreview(frac)
                    latestOnFinished(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        dragProgress = frac
                        latestOnPreview(frac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        dragProgress = frac
                        latestOnPreview(frac)
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnFinished(dragProgress)
                    },
                    onDragCancel = {
                        isDragging = false
                    }
                )
            }
    ) {
        val totalWidth = size.width
        val centerY = size.height / 2f
        val barH = trackHeight.toPx()
        val top = centerY - barH / 2f
        val corner = CornerRadius(barH / 2f, barH / 2f)

        // Inactive track
        drawRoundRect(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(0f, top),
            size = Size(totalWidth, barH),
            cornerRadius = corner
        )

        // Played track
        val activeW = (displayProgress * totalWidth).coerceIn(0f, totalWidth)
        if (activeW > 0f) {
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(0f, top),
                size = Size(activeW, barH),
                cornerRadius = corner
            )
        }

        // Pro A-B Loop highlight & tick markers
        if (loopStartFraction != null) {
            val ax = (loopStartFraction.coerceIn(0f, 1f) * totalWidth)
            val tickHalfH = 7.dp.toPx()
            if (loopEndFraction != null && loopEndFraction > loopStartFraction) {
                val bx = (loopEndFraction.coerceIn(0f, 1f) * totalWidth)
                drawRoundRect(
                    color = SpotifyGreen,
                    topLeft = Offset(ax, top),
                    size = Size((bx - ax).coerceAtLeast(2f), barH),
                    cornerRadius = corner
                )
                drawLine(
                    color = SpotifyGreen,
                    start = Offset(bx, centerY - tickHalfH),
                    end = Offset(bx, centerY + tickHalfH),
                    strokeWidth = 2.dp.toPx()
                )
            }
            drawLine(
                color = SpotifyGreen,
                start = Offset(ax, centerY - tickHalfH),
                end = Offset(ax, centerY + tickHalfH),
                strokeWidth = 2.dp.toPx()
            )
        }

        // Crisp white thumb
        val thumbR = thumbRadius.toPx()
        val thumbX = activeW.coerceIn(thumbR, (totalWidth - thumbR).coerceAtLeast(thumbR))
        drawCircle(
            color = Color.White,
            radius = thumbR,
            center = Offset(thumbX, centerY)
        )
    }
}
