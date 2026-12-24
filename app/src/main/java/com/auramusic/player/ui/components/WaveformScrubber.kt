package com.auramusic.player.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import com.auramusic.player.ui.theme.AuraIvory
import com.auramusic.player.ui.theme.LocalAuraPalette
import kotlin.math.abs

/**
 * Aura Signature Scrubber:
 * - When [waveformBars] is provided (Now Playing), renders a sculpted interactive 52-bar
 *   audio waveform tinted with the live Chameleon album accent.
 * - When [waveformBars] is null (compact overlays), renders a precision editorial hairline bar.
 */
@Composable
fun SoftTrackScrubber(
    progress: Float,
    onSeekPreview: (Float) -> Unit,
    onSeekFinished: (Float) -> Unit,
    modifier: Modifier = Modifier,
    waveformBars: List<Float>? = null,
    loopStartFraction: Float? = null,
    loopEndFraction: Float? = null
) {
    val accent = LocalAuraPalette.current.primaryAccent
    val latestOnPreview by rememberUpdatedState(onSeekPreview)
    val latestOnFinished by rememberUpdatedState(onSeekFinished)

    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }

    val displayProgress = if (isDragging) dragProgress else progress.coerceIn(0f, 1f)
    val dragScale by animateFloatAsState(
        targetValue = if (isDragging) 1.0f else 0.88f,
        label = "waveform_drag_scale"
    )
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 5.dp else 3.dp,
        label = "scrubber_track_h"
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 7.dp else 5.dp,
        label = "scrubber_thumb_r"
    )

    val canvasHeight = if (!waveformBars.isNullOrEmpty()) 38.dp else 26.dp

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(canvasHeight)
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

        if (!waveformBars.isNullOrEmpty()) {
            val count = waveformBars.size
            val slotW = totalWidth / count.toFloat()
            val barW = (slotW * 0.56f).coerceIn(2.dp.toPx(), 4.5.dp.toPx())
            val maxBarH = (size.height - 6.dp.toPx()) * dragScale
            val minBarH = 4.dp.toPx()

            waveformBars.forEachIndexed { idx, amp ->
                val barCenterFrac = (idx + 0.5f) / count.toFloat()
                val played = barCenterFrac <= displayProgress
                val inLoop = loopStartFraction != null &&
                    loopEndFraction != null &&
                    loopEndFraction > loopStartFraction &&
                    barCenterFrac in loopStartFraction..loopEndFraction

                val nearCursor = isDragging && abs(barCenterFrac - displayProgress) < 0.035f
                val boost = if (nearCursor) 1.14f else 1.0f
                val barH = (amp.coerceIn(0.18f, 1.0f) * maxBarH * boost).coerceIn(minBarH, size.height)
                val x = idx * slotW + (slotW - barW) / 2f
                val top = centerY - barH / 2f

                val barColor = when {
                    nearCursor -> AuraIvory
                    inLoop -> AuraIvory
                    played -> accent
                    else -> Color.White.copy(alpha = 0.17f)
                }

                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, top),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }

            // Playhead vertical needle when actively scrubbing
            if (isDragging) {
                val needleX = (displayProgress * totalWidth).coerceIn(1f, totalWidth - 1f)
                drawLine(
                    color = AuraIvory,
                    start = Offset(needleX, 1.dp.toPx()),
                    end = Offset(needleX, size.height - 1.dp.toPx()),
                    strokeWidth = 1.8.dp.toPx()
                )
            }
        } else {
            val barH = trackHeight.toPx()
            val top = centerY - barH / 2f
            val corner = CornerRadius(barH / 2f, barH / 2f)

            drawRoundRect(
                color = Color.White.copy(alpha = 0.18f),
                topLeft = Offset(0f, top),
                size = Size(totalWidth, barH),
                cornerRadius = corner
            )

            val activeW = (displayProgress * totalWidth).coerceIn(0f, totalWidth)
            if (activeW > 0f) {
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(0f, top),
                    size = Size(activeW, barH),
                    cornerRadius = corner
                )
            }

            val thumbR = thumbRadius.toPx()
            val thumbX = activeW.coerceIn(thumbR, (totalWidth - thumbR).coerceAtLeast(thumbR))
            drawCircle(
                color = AuraIvory,
                radius = thumbR,
                center = Offset(thumbX, centerY)
            )
        }

        // Pro A-B Loop boundary markers
        if (loopStartFraction != null) {
            val ax = (loopStartFraction.coerceIn(0f, 1f) * totalWidth)
            val tickHalfH = (size.height * 0.42f)
            if (loopEndFraction != null && loopEndFraction > loopStartFraction) {
                val bx = (loopEndFraction.coerceIn(0f, 1f) * totalWidth)
                drawLine(
                    color = AuraIvory,
                    start = Offset(bx, centerY - tickHalfH),
                    end = Offset(bx, centerY + tickHalfH),
                    strokeWidth = 2.dp.toPx()
                )
            }
            drawLine(
                color = AuraIvory,
                start = Offset(ax, centerY - tickHalfH),
                end = Offset(ax, centerY + tickHalfH),
                strokeWidth = 2.dp.toPx()
            )
        }
    }
}
