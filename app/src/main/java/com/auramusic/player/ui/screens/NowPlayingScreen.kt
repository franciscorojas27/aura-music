package com.auramusic.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.auramusic.player.data.model.SongBookmark
import com.auramusic.player.data.model.TrackLyrics
import com.auramusic.player.data.model.formatDurationMs
import com.auramusic.player.playback.AudioOutputDevice
import com.auramusic.player.ui.components.SoftTrackScrubber
import com.auramusic.player.ui.components.SongArtwork
import com.auramusic.player.ui.theme.AuraAccent
import com.auramusic.player.ui.theme.AuraIvory
import com.auramusic.player.ui.theme.GlassBorder
import com.auramusic.player.ui.theme.LocalAuraPalette
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.AuraAccent
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary
import com.auramusic.player.ui.viewmodel.PlaybackUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
    playback: PlaybackUiState,
    outputDevice: AudioOutputDevice,
    isFavorite: Boolean,
    eqEnabled: Boolean,
    eqPresetLabel: String,
    showLyrics: Boolean,
    lyricsFontScale: Float = 1.0f,
    highContrastText: Boolean = false,
    reduceVisualEffects: Boolean = false,
    onToggleShowLyrics: () -> Unit,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekByDeltaMs: (Long) -> Unit,
    onOpenDrivingMode: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleAbLoop: () -> Unit,
    onOpenSpeedPitch: () -> Unit,
    onOpenSignalPath: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenMoreOptions: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onJumpToBookmarkMs: (Long) -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
    onFetchLyrics: () -> Unit,
    onSelectLyricsLanguage: (String) -> Unit,
    onOpenFullScreenLyrics: () -> Unit
) {
    val song = playback.currentSong ?: return
    val palette = LocalAuraPalette.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var scrubbingPositionMs by remember(song.id) { mutableLongStateOf(-1L) }
    var doubleTapSeekFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(doubleTapSeekFeedback) {
        if (doubleTapSeekFeedback != null) {
            delay(650L)
            doubleTapSeekFeedback = null
        }
    }

    val dragOffsetY = remember { Animatable(0f) }
    val artworkSwipeX = remember { Animatable(0f) }

    val durationMs = playback.durationMs.coerceAtLeast(1L)
    val effectivePosMs = if (scrubbingPositionMs >= 0L) scrubbingPositionMs else playback.positionMs
    val progress = (effectivePosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    val loopStartFrac = playback.abLoopStartMs?.let { (it.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) }
    val loopEndFrac = playback.abLoopEndMs?.let { (it.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) }

    val artworkScale by animateFloatAsState(
        targetValue = if (playback.isPlaying) 1.0f else 0.94f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "artwork_scale"
    )

    val outputIcon = when {
        outputDevice.isUsbDac -> Icons.Rounded.Usb
        outputDevice.isWireless -> Icons.Rounded.BluetoothAudio
        outputDevice.isWiredHeadset -> Icons.Rounded.Headphones
        else -> Icons.Rounded.Speaker
    }

    // 100% opaque base + YouTube-style Ambient Mode color halo behind the song
    val ambientPrimary = palette.ambientGlow
    val ambientSecondary = palette.secondaryAmbientGlow

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffsetY.value.roundToInt().coerceAtLeast(0)) }
            .background(ObsidianBase)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                        scope.launch { dragOffsetY.snapTo(next) }
                    },
                    onDragEnd = {
                        if (dragOffsetY.value > 220f) {
                            onCollapse()
                            scope.launch { dragOffsetY.snapTo(0f) }
                        } else {
                            scope.launch {
                                dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch { dragOffsetY.animateTo(0f) }
                    }
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Atmospheric YouTube-style Ambient Mode color wash (disabled when reduceVisualEffects is active)
        if (!reduceVisualEffects) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ambientPrimary.copy(alpha = 0.44f),
                            ambientPrimary.copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.42f, h * 0.34f),
                        radius = w * 0.92f
                    ),
                    radius = w * 0.92f,
                    center = Offset(w * 0.42f, h * 0.34f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ambientSecondary.copy(alpha = 0.34f),
                            ambientSecondary.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.65f, h * 0.46f),
                        radius = w * 0.85f
                    ),
                    radius = w * 0.85f,
                    center = Offset(w * 0.65f, h * 0.46f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp, bottom = 4.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f))
            )

            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimizar",
                        tint = TextPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "REPRODUCIENDO DESDE",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                        color = TextSecondary.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = song.album,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenAlbum)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                IconButton(onClick = onOpenDrivingMode) {
                    Icon(
                        imageVector = Icons.Rounded.DirectionsCar,
                        contentDescription = "Modo controles grandes",
                        tint = TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(onClick = onOpenMoreOptions) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Más opciones",
                        tint = TextPrimary
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Centerpiece: Swipeable Artwork or Synced Lyrics
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = showLyrics,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "artwork_or_lyrics"
                ) { lyricsVisible ->
                    if (!lyricsVisible) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            // YouTube Ambient Mode direct cover-art light bleed behind the album frame
                            if (!reduceVisualEffects) {
                                SongArtwork(
                                    request = song.artworkRequest,
                                    seed = song.id,
                                    modifier = Modifier
                                        .fillMaxWidth(0.96f)
                                        .aspectRatio(1f)
                                        .offset { IntOffset((artworkSwipeX.value * 0.5f).roundToInt(), 0) }
                                        .scale(artworkScale * 1.12f)
                                        .blur(radius = 68.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                                        .alpha(0.62f),
                                    cornerRadius = 24.dp
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.95f)
                                    .aspectRatio(1f)
                                    .offset { IntOffset(artworkSwipeX.value.roundToInt(), 0) }
                                    .scale(artworkScale)
                                    .shadow(
                                        elevation = 24.dp,
                                        shape = RoundedCornerShape(12.dp),
                                        ambientColor = Color.Black,
                                        spotColor = Color.Black
                                    )
                                    .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                                    .pointerInput(song.id) {
                                        detectTapGestures(
                                            onDoubleTap = { tapOffset ->
                                                val w = size.width.coerceAtLeast(1)
                                                when {
                                                    tapOffset.x < w * 0.36f -> {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onSeekByDeltaMs(-10_000L)
                                                        doubleTapSeekFeedback = "−10 s"
                                                    }
                                                    tapOffset.x > w * 0.64f -> {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onSeekByDeltaMs(10_000L)
                                                        doubleTapSeekFeedback = "+10 s"
                                                    }
                                                    else -> {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onToggleFavorite()
                                                    }
                                                }
                                            }
                                        )
                                    }
                                    .pointerInput(song.id) {
                                        detectHorizontalDragGestures(
                                            onHorizontalDrag = { _, dragAmount ->
                                                val next = (artworkSwipeX.value + dragAmount).coerceIn(-220f, 220f)
                                                scope.launch { artworkSwipeX.snapTo(next) }
                                            },
                                            onDragEnd = {
                                                when {
                                                    artworkSwipeX.value < -110f -> {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onSkipNext()
                                                    }
                                                    artworkSwipeX.value > 110f -> {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onSkipPrevious()
                                                    }
                                                }
                                                scope.launch {
                                                    artworkSwipeX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                                }
                                            },
                                            onDragCancel = {
                                                scope.launch { artworkSwipeX.animateTo(0f) }
                                            }
                                        )
                                    }
                            ) {
                                SongArtwork(
                                    request = song.artworkRequest,
                                    seed = song.id,
                                    modifier = Modifier.fillMaxSize(),
                                    cornerRadius = 12.dp
                                )

                                this@Column.AnimatedVisibility(
                                    visible = doubleTapSeekFeedback != null,
                                    enter = fadeIn(),
                                    exit = fadeOut(),
                                    modifier = Modifier.align(
                                        if (doubleTapSeekFeedback?.startsWith("+") == true) {
                                            Alignment.CenterEnd
                                        } else {
                                            Alignment.CenterStart
                                        }
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 18.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(ObsidianBase.copy(alpha = 0.85f))
                                            .border(1.dp, GlassBorder, RoundedCornerShape(50))
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = doubleTapSeekFeedback.orEmpty(),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = AuraAccent
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        LyricsPanel(
                            lyrics = playback.lyrics,
                            isFetching = playback.isFetchingLyrics,
                            positionMs = (playback.positionMs + playback.lyricsOffsetMs).coerceAtLeast(0L),
                            lyricsOffsetMs = playback.lyricsOffsetMs,
                            fontScale = lyricsFontScale,
                            highContrast = highContrastText,
                            onSeekTo = onSeekTo,
                            onFetchLyrics = onFetchLyrics,
                            onSelectLanguage = onSelectLyricsLanguage,
                            onExpandFullScreen = onOpenFullScreenLyrics
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Track Metadata + Clickable Signal Path Quality Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 23.sp),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (playback.isPlaying && !reduceVisualEffects) {
                            Modifier.basicMarquee()
                        } else {
                            Modifier
                        }
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenArtist)
                    )
                    Spacer(Modifier.height(6.dp))

                    // Tappable Signal Path Badge (Roon style)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable(onClick = onOpenSignalPath)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = outputIcon,
                            contentDescription = null,
                            tint = AuraAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        val techSummary = playback.techInfo?.summaryBadge.orEmpty().ifBlank { song.audioBadge }
                        Text(
                            text = "$techSummary • ${outputDevice.name}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                IconButton(onClick = onOpenBookmarks) {
                    Icon(
                        imageVector = if (playback.bookmarks.isNotEmpty()) {
                            Icons.Rounded.Bookmark
                        } else {
                            Icons.Rounded.BookmarkBorder
                        },
                        contentDescription = "Momentos guardados",
                        tint = if (playback.bookmarks.isNotEmpty()) AuraAccent else TextSecondary,
                        modifier = Modifier.size(23.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleFavorite()
                    }
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorito",
                        tint = if (isFavorite) AuraAccent else TextSecondary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Aura Signature Interactive Waveform Scrubber with A-B Loop markers
            SoftTrackScrubber(
                progress = progress,
                waveformBars = song.waveformBars,
                loopStartFraction = loopStartFrac,
                loopEndFraction = loopEndFrac,
                onSeekPreview = { frac ->
                    scrubbingPositionMs = (frac * durationMs).toLong()
                },
                onSeekFinished = { frac ->
                    val targetMs = (frac * durationMs).toLong()
                    scrubbingPositionMs = -1L
                    onSeekTo(targetMs)
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDurationMs(effectivePosMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = TextSecondary
                )
                Text(
                    text = "-${formatDurationMs((durationMs - effectivePosMs).coerceAtLeast(0L))}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = TextSecondary
                )
            }

            if (playback.bookmarks.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(playback.bookmarks, key = { it.id }) { bm: SongBookmark ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable { onJumpToBookmarkMs(bm.positionMs) }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${formatDurationMs(bm.positionMs)} • ${bm.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AuraAccent,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Main Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleShuffle()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Aleatorio",
                        tint = if (playback.shuffleEnabled) AuraAccent else TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipPrevious()
                    },
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Anterior",
                        tint = TextPrimary,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(AuraAccent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTogglePlayPause()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pausar" else "Reproducir",
                        tint = ObsidianBase,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipNext()
                    },
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Siguiente",
                        tint = TextPrimary,
                        modifier = Modifier.size(38.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCycleRepeat()
                    }
                ) {
                    val repeatIcon = if (playback.repeatMode == Player.REPEAT_MODE_ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    }
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = "Repetir",
                        tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) AuraAccent else TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Pro Minimal Utility Row
            val abLabel = when {
                playback.abLoopStartMs == null -> "A–B"
                playback.abLoopEndMs == null -> "A…"
                else -> "A–B"
            }
            val speedPitchModified = abs(playback.playbackSpeed - 1f) > 0.01f || abs(playback.playbackPitch - 1f) > 0.01f

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MinimalUtilityAction(
                    icon = Icons.Rounded.GraphicEq,
                    label = if (eqEnabled) eqPresetLabel.take(6) else "EQ",
                    active = eqEnabled,
                    onClick = onOpenEqualizer
                )
                MinimalUtilityAction(
                    icon = Icons.Rounded.Loop,
                    label = abLabel,
                    active = playback.abLoopStartMs != null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleAbLoop()
                    }
                )
                MinimalUtilityAction(
                    icon = Icons.Rounded.Speed,
                    label = if (speedPitchModified) "${playback.playbackSpeed}x" else "Vel",
                    active = speedPitchModified,
                    onClick = onOpenSpeedPitch
                )
                MinimalUtilityAction(
                    icon = Icons.Rounded.NightlightRound,
                    label = if (playback.sleepTimer.active) {
                        if (playback.sleepTimer.endOfTrack) "Fin" else formatDurationMs(playback.sleepTimer.remainingMs)
                    } else "Timer",
                    active = playback.sleepTimer.active,
                    onClick = onOpenSleepTimer
                )
                MinimalUtilityAction(
                    icon = Icons.Rounded.Lyrics,
                    label = "Letras",
                    active = showLyrics,
                    onClick = onToggleShowLyrics
                )
                MinimalUtilityAction(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "Cola",
                    active = false,
                    onClick = onOpenQueue
                )
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MinimalUtilityAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) AuraAccent else TextSecondary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) AuraAccent else TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun LyricsPanel(
    lyrics: TrackLyrics?,
    isFetching: Boolean,
    positionMs: Long,
    lyricsOffsetMs: Long,
    fontScale: Float,
    highContrast: Boolean,
    onSeekTo: (Long) -> Unit,
    onFetchLyrics: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onExpandFullScreen: () -> Unit
) {
    val listState = rememberLazyListState()

    if (lyrics == null || lyrics.lines.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black.copy(alpha = 0.25f))
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Sin letras guardadas",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Descarga automáticamente la letra sincronizada (.lrc) en español o inglés.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (isFetching) Color.White.copy(alpha = 0.16f) else Color.White)
                        .clickable(enabled = !isFetching, onClick = onFetchLyrics)
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isFetching) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = AuraAccent
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Buscando .lrc...",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                    } else {
                        Text(
                            text = "Buscar letra (.lrc)",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFF121212)
                        )
                    }
                }
            }
        }
        return
    }

    val activeIndex = remember(lyrics, positionMs) {
        if (!lyrics.isSynced) -1
        else lyrics.lines.indexOfLast { it.timeMs <= positionMs }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (lyrics.languageTracks.size >= 2) {
                    lyrics.languageTracks.keys.forEach { lang ->
                        val selected = lyrics.activeLanguage == lang
                        val label = when (lang) {
                            "ES" -> "Español"
                            "EN" -> "English"
                            else -> lang
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) AuraAccent else Color.White.copy(alpha = 0.12f))
                                .clickable { onSelectLanguage(lang) }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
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

            IconButton(
                onClick = onExpandFullScreen,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = "Letras a pantalla completa",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            itemsIndexed(lyrics.lines) { idx, line ->
                val isCurrent = idx == activeIndex
                val currentSp = (22f * fontScale).sp
                val otherSp = (18f * fontScale).sp
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = if (isCurrent) currentSp else otherSp,
                        lineHeight = if (isCurrent) (28f * fontScale).sp else (24f * fontScale).sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = when {
                        !lyrics.isSynced -> TextPrimary
                        isCurrent -> Color.White
                        highContrast -> Color.White.copy(alpha = 0.82f)
                        idx < activeIndex -> Color.White.copy(alpha = 0.45f)
                        else -> Color.White.copy(alpha = 0.58f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = lyrics.isSynced) {
                            onSeekTo((line.timeMs - lyricsOffsetMs).coerceAtLeast(0L))
                        }
                        .padding(vertical = 2.dp)
                )
            }
        }
    }
}
