package com.auramusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.auramusic.player.data.model.SyncedYouTubePlaylist
import com.auramusic.player.download.CatalogAlbumItem
import com.auramusic.player.download.CatalogArtistItem
import com.auramusic.player.download.DownloadSearchMode
import com.auramusic.player.download.DownloadStatus
import com.auramusic.player.download.DownloadTask
import com.auramusic.player.download.DownloadsUiState
import com.auramusic.player.download.EngineStatus
import com.auramusic.player.download.Mp3Quality
import com.auramusic.player.download.YouTubeTrackCandidate
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.ObsidianCard
import com.auramusic.player.ui.theme.ObsidianElevated
import com.auramusic.player.ui.theme.ObsidianSurface
import com.auramusic.player.ui.theme.SpotifyGreen
import com.auramusic.player.ui.theme.SurfacePill
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary

private val ErrorBg = Color(0xFF2B1818)
private val ErrorTint = Color(0xFFFF8A80)

@Composable
fun DownloadsTab(
    state: DownloadsUiState,
    urlInput: String,
    syncedPlaylists: List<SyncedYouTubePlaylist>,
    bottomPaddingDp: Int,
    onUrlChange: (String) -> Unit,
    onSelectSearchMode: (DownloadSearchMode) -> Unit,
    onAnalyze: (String, Boolean?) -> Unit,
    onOpenCatalogAlbum: (CatalogAlbumItem) -> Unit,
    onOpenCatalogArtist: (CatalogArtistItem) -> Unit,
    onCloseArtistProfile: () -> Unit,
    onDownloadBatchTracks: (List<YouTubeTrackCandidate>, String?) -> Unit,
    onSelectQuality: (Mp3Quality) -> Unit,
    onToggleCreatePlaylist: (Boolean) -> Unit,
    onToggleCandidate: (String) -> Unit,
    onSelectAllCandidates: (Boolean) -> Unit,
    onClearPreview: () -> Unit,
    onStartDownloadPreview: () -> Unit,
    onSavePreviewForSync: () -> Unit,
    onSyncSavedPlaylist: (SyncedYouTubePlaylist) -> Unit,
    onRemoveSyncedPlaylist: (String) -> Unit,
    onDownloadSearchTrack: (YouTubeTrackCandidate) -> Unit,
    onOpenYouTubeAccount: () -> Unit,
    onCancelTask: (String) -> Unit,
    onCancelAll: () -> Unit,
    onRetryTask: (String) -> Unit,
    onClearFinished: () -> Unit,
    onPlayDownloadedSong: (Long) -> Unit,
    onUpdateEngine: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 14.dp,
            bottom = bottomPaddingDp.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Descargas MP3",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Canciones de estudio, álbumes completos, artistas o links",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Spacer(Modifier.width(8.dp))

                // YouTube account session icon (for sign-in / age-restricted tracks)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ObsidianElevated)
                        .clickable(onClick = onOpenYouTubeAccount)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = if (state.hasYouTubeSession) "Cuenta conectada" else "Conectar cuenta",
                        tint = if (state.hasYouTubeSession) SpotifyGreen else TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Spacer(Modifier.width(6.dp))

                val engineBusy = state.engineStatus == EngineStatus.INITIALIZING ||
                    state.engineStatus == EngineStatus.UPDATING

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ObsidianElevated)
                        .clickable(enabled = !engineBusy, onClick = onUpdateEngine)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (engineBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = SpotifyGreen
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Actualizar descargas",
                            tint = SpotifyGreen,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when (state.engineStatus) {
                            EngineStatus.UPDATING -> "Actualizando"
                            EngineStatus.INITIALIZING -> "Preparando"
                            else -> "Actualizar"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }
            }
        }

        // URL Input + Bitrate Selector Card
        item(key = "input_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianSurface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (urlInput.isEmpty()) {
                            Text(
                                text = when (state.searchMode) {
                                    DownloadSearchMode.SONGS -> "Canción, artista o pega enlace..."
                                    DownloadSearchMode.ALBUMS -> "Nombre del álbum o artista..."
                                    DownloadSearchMode.ARTISTS -> "Nombre del artista..."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = urlInput,
                            onValueChange = onUrlChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                            cursorBrush = SolidColor(SpotifyGreen),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    if (urlInput.isNotBlank()) onAnalyze(urlInput, null)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    if (urlInput.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Limpiar enlace",
                            tint = TextSecondary,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .clickable { onUrlChange("") }
                                .padding(2.dp)
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(SurfacePill)
                                .clickable {
                                    val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                    if (pasted.isNotEmpty()) {
                                        onUrlChange(pasted)
                                        onAnalyze(pasted, null)
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "Pegar",
                                tint = TextPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Pegar",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }

                // Search Mode Selector (Canciones de estudio / Álbumes completos / Artistas)
                val looksLikeUrlForMode = urlInput.contains("youtu", ignoreCase = true) ||
                    urlInput.contains("http", ignoreCase = true)
                if (!looksLikeUrlForMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DownloadSearchMode.entries.forEach { mode ->
                            val selected = state.searchMode == mode
                            val modeIcon = when (mode) {
                                DownloadSearchMode.SONGS -> Icons.Rounded.MusicNote
                                DownloadSearchMode.ALBUMS -> Icons.Rounded.Album
                                DownloadSearchMode.ARTISTS -> Icons.Rounded.Person
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) Color.White else ObsidianElevated)
                                    .clickable { onSelectSearchMode(mode) }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = null,
                                    tint = if (selected) Color(0xFF121212) else TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color(0xFF121212) else TextPrimary
                                )
                            }
                        }
                    }
                }

                // Bitrate quality chips
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Calidad de audio MP3",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Mp3Quality.entries.forEach { quality ->
                            val selected = state.selectedQuality == quality
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) SpotifyGreen else ObsidianElevated)
                                    .clickable { onSelectQuality(quality) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = quality.shortLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color(0xFF0A0A0A) else TextPrimary
                                )
                            }
                        }
                    }
                }

                // Search / Analyze CTA button
                val busy = state.isAnalyzing || state.isSearching
                val canAnalyze = urlInput.isNotBlank() && !busy
                val looksLikeLink = urlInput.contains("youtu", ignoreCase = true) ||
                    urlInput.contains("http", ignoreCase = true)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(if (canAnalyze) SpotifyGreen else ObsidianElevated)
                        .clickable(enabled = canAnalyze) {
                            focusManager.clearFocus()
                            onAnalyze(urlInput, null)
                        }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (busy) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = SpotifyGreen
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (state.isSearching) "Buscando canciones..." else "Analizando enlace...",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (looksLikeLink) Icons.Rounded.Download else Icons.Rounded.Search,
                                contentDescription = null,
                                tint = if (canAnalyze) Color(0xFF0A0A0A) else TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    looksLikeLink -> "Analizar enlace"
                                    state.searchMode == DownloadSearchMode.ALBUMS -> "Buscar álbumes"
                                    state.searchMode == DownloadSearchMode.ARTISTS -> "Buscar artistas"
                                    else -> "Buscar canciones (audio limpio)"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (canAnalyze) Color(0xFF0A0A0A) else TextMuted
                            )
                        }
                    }
                }

                // Engine info or Analyze error
                state.engineMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                state.analyzeError?.let { errorMsg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ErrorBg)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = ErrorTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = errorMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorTint
                        )
                    }
                }
            }
        }

        // Artist Discography & Top Songs View
        val artistProfile = state.selectedArtistProfile
        if (artistProfile != null && state.preview == null) {
            item(key = "artist_profile_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianSurface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onCloseArtistProfile,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Volver a artistas",
                                tint = TextPrimary
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        YouTubeThumbnail(
                            url = artistProfile.artist.artworkUrl,
                            sizeDp = 52,
                            modifier = Modifier.clip(CircleShape)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = artistProfile.artist.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${artistProfile.artist.genre} • ${artistProfile.albums.size} álbumes • ${artistProfile.topSongs.size} top pistas",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (artistProfile.albums.isNotEmpty()) {
                        Text(
                            text = "Álbumes oficiales (toca para descargar completo)",
                            style = MaterialTheme.typography.labelLarge,
                            color = SpotifyGreen
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(artistProfile.albums, key = { "art_alb_${it.collectionId}" }) { alb ->
                                Column(
                                    modifier = Modifier
                                        .width(116.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ObsidianElevated)
                                        .clickable { onOpenCatalogAlbum(alb) }
                                        .padding(8.dp)
                                ) {
                                    YouTubeThumbnail(
                                        url = alb.artworkUrl,
                                        sizeDp = 100,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = alb.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            if (alb.year > 0) append("${alb.year} • ")
                                            append("${alb.trackCount} pistas")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (artistProfile.topSongs.isNotEmpty()) {
                        val notDownloadedTop = artistProfile.topSongs.filter { !it.alreadyDownloaded }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Canciones populares",
                                style = MaterialTheme.typography.labelLarge,
                                color = SpotifyGreen
                            )
                            if (notDownloadedTop.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(SpotifyGreen)
                                        .clickable {
                                            onDownloadBatchTracks(
                                                notDownloadedTop.take(15),
                                                artistProfile.artist.name
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "Descargar Top (${minOf(15, notDownloadedTop.size)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF0A0A0A)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(
                items = artistProfile.topSongs,
                key = { "artist_top_${it.id}" }
            ) { track ->
                SearchResultRow(
                    candidate = track,
                    onDownload = { onDownloadSearchTrack(track) }
                )
            }
        }

        // Official Album Search Results
        if (state.albumResults.isNotEmpty() && state.preview == null && artistProfile == null) {
            item(key = "album_results_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Álbumes (${state.albumResults.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Cerrar",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClearPreview)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }

            items(
                items = state.albumResults,
                key = { "alb_${it.collectionId}" }
            ) { album ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianSurface)
                        .clickable { onOpenCatalogAlbum(album) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YouTubeThumbnail(
                        url = album.artworkUrl,
                        sizeDp = 58,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = album.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = buildString {
                                append(album.artist)
                                if (album.year > 0) append(" • ${album.year}")
                                append(" • ${album.trackCount} canciones")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(SpotifyGreen)
                            .clickable { onOpenCatalogAlbum(album) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Ver álbum",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF0A0A0A)
                        )
                    }
                }
            }
        }

        // Official Artist Search Results
        if (state.artistResults.isNotEmpty() && state.preview == null && artistProfile == null) {
            item(key = "artist_results_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Artistas (${state.artistResults.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Cerrar",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClearPreview)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }

            items(
                items = state.artistResults,
                key = { "art_${it.artistId}" }
            ) { artist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianSurface)
                        .clickable { onOpenCatalogArtist(artist) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YouTubeThumbnail(
                        url = artist.artworkUrl,
                        sizeDp = 52,
                        modifier = Modifier.clip(CircleShape)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${artist.genre} • Ver top canciones y álbumes",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Search Results Section (Songs)
        if (state.searchResults.isNotEmpty() && state.preview == null && artistProfile == null) {
            item(key = "search_results_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Resultados (${state.searchResults.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Cerrar",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClearPreview)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }

            items(
                items = state.searchResults,
                key = { "search_${it.id}" }
            ) { result ->
                SearchResultRow(
                    candidate = result,
                    onDownload = { onDownloadSearchTrack(result) }
                )
            }
        }

        // Preview Section (Single Track or Playlist)
        state.preview?.let { preview ->
            if (!preview.isPlaylist && preview.tracks.isNotEmpty()) {
                val track = preview.tracks.first()
                item(key = "single_preview") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ObsidianCard)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            YouTubeThumbnail(
                                url = track.thumbnailUrl,
                                sizeDp = 62,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = buildString {
                                        append(track.artist)
                                        if (track.formattedDuration.isNotEmpty()) {
                                            append(" • ")
                                            append(track.formattedDuration)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = onClearPreview) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cerrar vista previa",
                                    tint = TextSecondary
                                )
                            }
                        }

                        if (preview.canSwitchToPlaylist) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ObsidianElevated)
                                    .clickable { onAnalyze(preview.sourceUrl, true) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                    contentDescription = null,
                                    tint = SpotifyGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Este enlace es parte de una playlist • Cargar toda la lista",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(50))
                                .background(Color.White)
                                .clickable(onClick = onStartDownloadPreview)
                                .padding(vertical = 13.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Descargar MP3 (${state.selectedQuality.label})",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF121212)
                            )
                        }
                    }
                }
            } else if (preview.isPlaylist) {
                val selectedCount = preview.tracks.count { it.selected }
                val allSelected = selectedCount == preview.tracks.size && preview.tracks.isNotEmpty()

                item(key = "playlist_preview_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ObsidianCard)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (preview.isOfficialAlbum && !preview.albumArtworkUrl.isNullOrBlank()) {
                                YouTubeThumbnail(
                                    url = preview.albumArtworkUrl,
                                    sizeDp = 56,
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ObsidianElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (preview.isOfficialAlbum) {
                                            Icons.Rounded.Album
                                        } else {
                                            Icons.AutoMirrored.Rounded.PlaylistPlay
                                        },
                                        contentDescription = null,
                                        tint = SpotifyGreen,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preview.playlistTitle ?: "Playlist de YouTube",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        if (!preview.albumArtist.isNullOrBlank()) {
                                            append(preview.albumArtist)
                                            if (preview.albumYear > 0) append(" (${preview.albumYear})")
                                            append(" • ")
                                        }
                                        append("$selectedCount de ${preview.tracks.size} seleccionadas")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            IconButton(onClick = onClearPreview) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cerrar playlist",
                                    tint = TextSecondary
                                )
                            }
                        }

                        if (preview.canSwitchToSingle) {
                            Text(
                                text = "Cargar solo la canción individual",
                                style = MaterialTheme.typography.labelMedium,
                                color = SpotifyGreen,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onAnalyze(preview.sourceUrl, false) }
                                    .padding(vertical = 4.dp)
                            )
                        }

                        // Auto-create Aura playlist switch
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianElevated)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Crear playlist en Aura Music",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Agrupa las canciones descargadas automáticamente",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = state.createPlaylistForBatch,
                                onCheckedChange = onToggleCreatePlaylist,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF0A0A0A),
                                    checkedTrackColor = SpotifyGreen,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = SurfacePill
                                )
                            )
                        }

                        // Save YouTube playlist for future 1-tap new-songs sync (only for actual YouTube playlists)
                        if (!preview.isOfficialAlbum) {
                            val alreadySavedForSync = syncedPlaylists.any {
                                it.sourceUrl.equals(preview.sourceUrl, ignoreCase = true)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ObsidianElevated)
                                    .clickable(enabled = !alreadySavedForSync, onClick = onSavePreviewForSync)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (alreadySavedForSync) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                    contentDescription = null,
                                    tint = SpotifyGreen,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (alreadySavedForSync) {
                                            "Playlist guardada para sincronización"
                                        } else {
                                            "Guardar playlist para sincronizar nuevas"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (alreadySavedForSync) SpotifyGreen else TextPrimary
                                    )
                                    Text(
                                        text = "Permite bajar con 1 toque solo las canciones que agregues después",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (allSelected) "Deseleccionar todas" else "Seleccionar todas",
                                style = MaterialTheme.typography.labelMedium,
                                color = SpotifyGreen,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectAllCandidates(!allSelected) }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            )

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selectedCount > 0) Color.White else ObsidianElevated)
                                    .clickable(enabled = selectedCount > 0, onClick = onStartDownloadPreview)
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = if (preview.isOfficialAlbum) {
                                        "Descargar álbum ($selectedCount)"
                                    } else {
                                        "Descargar ($selectedCount) MP3"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selectedCount > 0) Color(0xFF121212) else TextMuted
                                )
                            }
                        }
                    }
                }

                items(
                    items = preview.tracks,
                    key = { "cand_${it.id}_${it.videoUrl.hashCode()}" }
                ) { candidate ->
                    PlaylistCandidateRow(
                        candidate = candidate,
                        onToggle = { onToggleCandidate(candidate.id) }
                    )
                }
            }
        }

        // Saved Synced YouTube Playlists Section
        if (syncedPlaylists.isNotEmpty() &&
            state.preview == null &&
            state.searchResults.isEmpty() &&
            state.albumResults.isEmpty() &&
            state.artistResults.isEmpty() &&
            state.selectedArtistProfile == null
        ) {
            item(key = "synced_playlists_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianSurface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            tint = SpotifyGreen,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Playlists sincronizadas",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "Descarga automáticamente solo las canciones nuevas",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    syncedPlaylists.forEach { savedPl ->
                        val isSyncingThis = state.syncingPlaylistId == savedPl.id
                        val anySyncing = state.syncingPlaylistId != null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianElevated)
                                .clickable { onAnalyze(savedPl.sourceUrl, true) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = savedPl.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (savedPl.lastKnownTrackCount > 0) {
                                        "${savedPl.lastKnownTrackCount} pistas conocidas • Toca para abrir"
                                    } else {
                                        "Toca Buscar nuevas para sincronizar"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (!anySyncing) SpotifyGreen else SurfacePill)
                                    .clickable(enabled = !anySyncing) { onSyncSavedPlaylist(savedPl) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSyncingThis) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(13.dp),
                                            strokeWidth = 2.dp,
                                            color = SpotifyGreen
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Revisando",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextPrimary
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Buscar nuevas",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!anySyncing) Color(0xFF0A0A0A) else TextMuted
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRemoveSyncedPlaylist(savedPl.id) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Quitar sincronización",
                                    tint = TextMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Download Queue Section
        if (state.tasks.isNotEmpty()) {
            item(key = "queue_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Cola de descargas",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        if (state.activeCount > 0) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(SpotifyGreen)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${state.activeCount} activas",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF0A0A0A)
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.activeCount > 0) {
                            Text(
                                text = "Cancelar todo",
                                style = MaterialTheme.typography.labelMedium,
                                color = ErrorTint,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onCancelAll)
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            )
                        }
                        if (state.tasks.any { !it.isActive }) {
                            Text(
                                text = "Limpiar",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onClearFinished)
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            items(
                items = state.tasks,
                key = { it.taskId }
            ) { task ->
                DownloadTaskCard(
                    task = task,
                    onCancel = { onCancelTask(task.taskId) },
                    onRetry = { onRetryTask(task.taskId) },
                    onPlay = { task.savedSongId?.let(onPlayDownloadedSong) }
                )
            }
        } else if (state.preview == null &&
            state.searchResults.isEmpty() &&
            state.albumResults.isEmpty() &&
            state.artistResults.isEmpty() &&
            state.selectedArtistProfile == null &&
            !state.isAnalyzing && !state.isSearching
        ) {
            item(key = "tips_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianSurface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            tint = SpotifyGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Cómo descargar rápido",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "• Escribe el nombre de una canción o pega cualquier link de YouTube / YT Music (canción o playlist).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "• Las descargas continúan en segundo plano con notificación incluso con la pantalla apagada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "• Los MP3 incluyen portada cuadrada, metadatos y letras sincronizadas (.lrc en español e inglés).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    candidate: YouTubeTrackCandidate,
    onDownload: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianSurface)
            .clickable(onClick = onDownload)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        YouTubeThumbnail(
            url = candidate.thumbnailUrl,
            sizeDp = 50,
            modifier = Modifier.clip(RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = candidate.title,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = buildString {
                        append(candidate.artist)
                        if (!candidate.albumName.isNullOrBlank() &&
                            !candidate.albumName.equals(candidate.title, ignoreCase = true)
                        ) {
                            append(" • ")
                            append(candidate.albumName)
                        }
                        if (candidate.formattedDuration.isNotEmpty()) {
                            append(" • ")
                            append(candidate.formattedDuration)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (candidate.alreadyDownloaded) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(SpotifyGreen.copy(alpha = 0.16f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "Ya descargada",
                            style = MaterialTheme.typography.labelSmall,
                            color = SpotifyGreen
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (candidate.alreadyDownloaded) ObsidianElevated else SpotifyGreen)
                .clickable(onClick = onDownload),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (candidate.alreadyDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                contentDescription = "Descargar MP3",
                tint = if (candidate.alreadyDownloaded) SpotifyGreen else Color(0xFF0A0A0A),
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun PlaylistCandidateRow(
    candidate: YouTubeTrackCandidate,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianSurface)
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = candidate.selected,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = SpotifyGreen,
                checkmarkColor = Color(0xFF0A0A0A),
                uncheckedColor = TextMuted
            )
        )
        YouTubeThumbnail(
            url = candidate.thumbnailUrl,
            sizeDp = 44,
            modifier = Modifier.clip(RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = candidate.title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (candidate.selected) TextPrimary else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = buildString {
                        append(candidate.artist)
                        if (!candidate.albumName.isNullOrBlank() &&
                            !candidate.albumName.equals(candidate.title, ignoreCase = true)
                        ) {
                            append(" • ")
                            append(candidate.albumName)
                        }
                        if (candidate.formattedDuration.isNotEmpty()) {
                            append(" • ")
                            append(candidate.formattedDuration)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (candidate.alreadyDownloaded) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(SpotifyGreen.copy(alpha = 0.16f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "Ya descargada",
                            style = MaterialTheme.typography.labelSmall,
                            color = SpotifyGreen
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onPlay: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianSurface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            YouTubeThumbnail(
                url = task.thumbnailUrl,
                sizeDp = 50,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = task.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(ObsidianElevated)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "MP3 ${task.quality.shortLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    task.lyricsBadge?.let { badge ->
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(SpotifyGreen.copy(alpha = 0.16f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = SpotifyGreen
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (task.status == DownloadStatus.COMPLETED) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = SpotifyGreen,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = task.statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (task.status) {
                            DownloadStatus.COMPLETED -> SpotifyGreen
                            DownloadStatus.FAILED -> ErrorTint
                            else -> TextSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            when {
                task.isActive -> {
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancelar",
                            tint = TextSecondary
                        )
                    }
                }
                task.status == DownloadStatus.COMPLETED && task.savedSongId != null -> {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(SpotifyGreen)
                            .clickable(onClick = onPlay),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Reproducir",
                            tint = Color(0xFF0A0A0A),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                task.status == DownloadStatus.FAILED || task.status == DownloadStatus.CANCELLED -> {
                    IconButton(onClick = onRetry) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reintentar",
                            tint = TextPrimary
                        )
                    }
                }
            }
        }

        if (task.isActive) {
            if (task.status == DownloadStatus.QUEUED) {
                LinearProgressIndicator(
                    progress = { 0f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(50)),
                    color = SpotifyGreen,
                    trackColor = ObsidianElevated,
                    strokeCap = StrokeCap.Round
                )
            } else {
                LinearProgressIndicator(
                    progress = { task.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(50)),
                    color = SpotifyGreen,
                    trackColor = ObsidianElevated,
                    strokeCap = StrokeCap.Round
                )
            }
        }

        if (task.status == DownloadStatus.FAILED && !task.errorMessage.isNullOrBlank()) {
            Text(
                text = task.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = ErrorTint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun YouTubeThumbnail(
    url: String,
    sizeDp: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .background(ObsidianElevated),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size((sizeDp * 0.44f).dp)
        )
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
