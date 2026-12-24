package com.auramusic.player.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.auramusic.player.data.artwork.loadArtworkBitmap
import com.auramusic.player.data.model.Song
import com.auramusic.player.ui.components.LyricCardRenderer
import com.auramusic.player.ui.components.LyricCardStyle
import com.auramusic.player.ui.theme.AuraAccent
import com.auramusic.player.ui.theme.AuraPalette
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.ObsidianElevated
import com.auramusic.player.ui.theme.ObsidianSurface
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LyricCardPreviewOverlay(
    song: Song,
    selectedLines: List<String>,
    palette: AuraPalette,
    onClose: () -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var style by remember { mutableStateOf(LyricCardStyle.CHAMELEON) }
    var artworkBitmap by remember(song.id) { mutableStateOf<Bitmap?>(null) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    LaunchedEffect(song.id, song.artworkRequest) {
        artworkBitmap = withContext(Dispatchers.IO) {
            loadArtworkBitmap(context, song.artworkRequest, maxDimension = 320)
        }
    }

    LaunchedEffect(song.id, selectedLines, artworkBitmap, style, palette) {
        renderedBitmap = withContext(Dispatchers.Default) {
            LyricCardRenderer.renderLyricCardBitmap(
                songTitle = song.title,
                artistName = song.artist,
                selectedLines = selectedLines,
                artwork = artworkBitmap,
                palette = palette,
                style = style
            )
        }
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
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Tarjeta de letra",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${selectedLines.size} ${if (selectedLines.size == 1) "verso" else "versos"} • 1080×1350",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar vista previa",
                        tint = TextPrimary
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // High-res Card Preview
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val bmp = renderedBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Vista previa de tarjeta de letra",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .aspectRatio(0.8f)
                            .clip(RoundedCornerShape(20.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                    )
                } else {
                    CircularProgressIndicator(color = AuraAccent)
                }
            }

            Spacer(Modifier.height(16.dp))

            // Style Selector Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                LyricCardStyle.entries.forEach { preset ->
                    val active = preset == style
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) AuraAccent else ObsidianSurface)
                            .clickable { style = preset }
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) Color(0xFF0A0A0A) else TextPrimary
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Save & Share Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianElevated)
                        .clickable(enabled = !isBusy && renderedBitmap != null) {
                            val bmp = renderedBitmap ?: return@clickable
                            isBusy = true
                            scope.launch {
                                val ok = LyricCardRenderer.saveLyricCardToGallery(context, bmp, song.title)
                                isBusy = false
                                onStatusMessage(
                                    if (ok) "Tarjeta guardada en Galería (Pictures/Aura Music)"
                                    else "No se pudo guardar la tarjeta"
                                )
                            }
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Guardar", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(AuraAccent)
                        .clickable(enabled = !isBusy && renderedBitmap != null) {
                            val bmp = renderedBitmap ?: return@clickable
                            isBusy = true
                            scope.launch {
                                val ok = LyricCardRenderer.shareLyricCard(context, bmp, song.title)
                                isBusy = false
                                if (!ok) onStatusMessage("No se pudo compartir la tarjeta")
                            }
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            tint = Color(0xFF0A0A0A),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Compartir", style = MaterialTheme.typography.labelLarge, color = Color(0xFF0A0A0A))
                    }
                }
            }
        }
    }
}
