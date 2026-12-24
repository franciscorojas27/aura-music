package com.auramusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auramusic.player.data.model.Album
import com.auramusic.player.data.model.Artist
import com.auramusic.player.data.model.AudioArtworkRequest
import com.auramusic.player.data.model.Song
import com.auramusic.player.data.model.SortOption
import com.auramusic.player.data.model.UserPlaylist
import com.auramusic.player.data.model.formatDurationMs
import com.auramusic.player.ui.components.SongArtwork
import com.auramusic.player.ui.components.SongItemRow
import com.auramusic.player.ui.theme.AuraAccent
import com.auramusic.player.ui.theme.GlassBorder
import com.auramusic.player.ui.theme.LocalAuraPalette
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.ObsidianElevated
import com.auramusic.player.ui.theme.ObsidianSurface
import com.auramusic.player.ui.theme.SoftIndigo
import com.auramusic.player.ui.theme.SoftTeal
import com.auramusic.player.ui.theme.SoftWarm
import com.auramusic.player.ui.theme.AuraAccent
import com.auramusic.player.ui.theme.SurfacePill
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary
import com.auramusic.player.ui.viewmodel.LibraryFilter
import com.auramusic.player.ui.viewmodel.LibraryUiState

data class CollectionDetail(
    val title: String,
    val subtitle: String,
    val songs: List<Song>,
    val artwork: AudioArtworkRequest?,
    val seed: Long,
    val showTrackNumbers: Boolean = false,
    val userPlaylistId: String? = null
)

private data class QuickTileItem(
    val title: String,
    val metaLabel: String,
    val artwork: AudioArtworkRequest?,
    val seed: Long,
    val iconFallback: ImageVector? = null,
    val onClick: () -> Unit
)

fun resolvePlaylistArtwork(playlist: UserPlaylist, resolvedSongs: List<Song>): AudioArtworkRequest? {
    val custom = playlist.customCoverPath?.takeIf { it.isNotBlank() }
    if (custom != null) {
        return AudioArtworkRequest(
            songId = 0L,
            contentUri = "",
            albumArtUri = "",
            albumId = 0L,
            customCoverPath = custom
        )
    }
    return resolvedSongs.firstOrNull()?.artworkRequest
}

@Composable
fun SongsTab(
    library: LibraryUiState,
    currentSongId: Long?,
    isPlaying: Boolean,
    eqEnabled: Boolean,
    swipeGesturesEnabled: Boolean,
    bottomPaddingDp: Int,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (LibraryFilter) -> Unit,
    onSortSelect: (SortOption) -> Unit,
    onRescan: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDetail: (CollectionDetail) -> Unit,
    onSearchInYouTubeDownloads: (String) -> Unit,
    onPlaySongs: (List<Song>, Int, Boolean) -> Unit,
    onSwipeQueueNext: (Song) -> Unit,
    onSwipeToggleFavorite: (Song) -> Unit,
    onSongMoreClick: (Song) -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val favoriteSongs = remember(library.allSongs, library.favoriteIds) {
        library.allSongs.filter { it.id in library.favoriteIds }
    }

    val quickTiles = remember(library.albums, favoriteSongs, library.mostPlayedSongs, library.allSongs.size) {
        buildList {
            if (favoriteSongs.isNotEmpty()) {
                add(
                    QuickTileItem(
                        title = "Favoritas",
                        metaLabel = "${favoriteSongs.size} PISTAS",
                        artwork = favoriteSongs.firstOrNull()?.artworkRequest,
                        seed = 101L,
                        iconFallback = Icons.Rounded.Favorite,
                        onClick = {
                            onOpenDetail(
                                CollectionDetail(
                                    title = "Canciones que te gustan",
                                    subtitle = "${favoriteSongs.size} canciones",
                                    songs = favoriteSongs,
                                    artwork = favoriteSongs.firstOrNull()?.artworkRequest,
                                    seed = 101L
                                )
                            )
                        }
                    )
                )
            }
            if (library.mostPlayedSongs.isNotEmpty()) {
                add(
                    QuickTileItem(
                        title = "Más escuchadas",
                        metaLabel = "TOP ${library.mostPlayedSongs.size}",
                        artwork = library.mostPlayedSongs.firstOrNull()?.artworkRequest,
                        seed = 202L,
                        iconFallback = Icons.Rounded.LocalFireDepartment,
                        onClick = {
                            onOpenDetail(
                                CollectionDetail(
                                    title = "Más escuchadas",
                                    subtitle = "${library.mostPlayedSongs.size} canciones",
                                    songs = library.mostPlayedSongs,
                                    artwork = library.mostPlayedSongs.firstOrNull()?.artworkRequest,
                                    seed = 202L
                                )
                            )
                        }
                    )
                )
            }
            add(
                QuickTileItem(
                    title = "Tu Resumen",
                    metaLabel = "ESTADÍSTICAS",
                    artwork = null,
                    seed = 909L,
                    iconFallback = Icons.Rounded.BarChart,
                    onClick = onOpenStats
                )
            )
            library.albums.take(4).forEach { album ->
                add(
                    QuickTileItem(
                        title = album.title,
                        metaLabel = album.artist.uppercase(),
                        artwork = album.representativeArtwork,
                        seed = album.id,
                        onClick = {
                            onOpenDetail(
                                CollectionDetail(
                                    title = album.title,
                                    subtitle = album.artist,
                                    songs = album.songs,
                                    artwork = album.representativeArtwork,
                                    seed = album.id,
                                    showTrackNumbers = true
                                )
                            )
                        }
                    )
                )
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPaddingDp.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Aura",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )

                    // Direct Studio EQ button with live active dot
                    IconButton(onClick = onOpenEqualizer) {
                        Box {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Ecualizador",
                                tint = if (eqEnabled) AuraAccent else TextSecondary
                            )
                        }
                    }

                    IconButton(onClick = onOpenStats) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = "Tu Resumen Musical",
                            tint = TextSecondary
                        )
                    }

                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Ajustes",
                            tint = TextSecondary
                        )
                    }

                    IconButton(onClick = onRescan) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reescanear biblioteca",
                            tint = TextSecondary
                        )
                    }

                    Box {
                        IconButton(onClick = { sortMenuExpanded = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = "Ordenar",
                                tint = TextSecondary
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                            modifier = Modifier.background(ObsidianElevated)
                        ) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            color = if (library.sortOption == option) AuraAccent else TextPrimary
                                        )
                                    },
                                    onClick = {
                                        onSortSelect(option)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Aura Editorial Horizontal Showcase Strip (replaces Spotify's 2x2 tiles)
                if (library.searchQuery.isBlank() && quickTiles.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(quickTiles, key = { "${it.seed}_${it.title}" }) { tile ->
                            val cardShape = RoundedCornerShape(12.dp)
                            Row(
                                modifier = Modifier
                                    .width(172.dp)
                                    .height(58.dp)
                                    .clip(cardShape)
                                    .background(ObsidianSurface)
                                    .border(1.dp, GlassBorder, cardShape)
                                    .clickable(onClick = tile.onClick)
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (tile.artwork != null) {
                                    SongArtwork(
                                        request = tile.artwork,
                                        seed = tile.seed,
                                        modifier = Modifier.size(46.dp),
                                        cornerRadius = 8.dp
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(ObsidianElevated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = tile.iconFallback ?: Icons.Rounded.Favorite,
                                            contentDescription = null,
                                            tint = AuraAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tile.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = tile.metaLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Soft Borderless Search Bar (Global Search)
                TextField(
                    value = library.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Buscar canciones, álbumes, artistas o listas", color = TextSecondary) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary)
                    },
                    trailingIcon = {
                        if (library.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Limpiar", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = ObsidianElevated,
                        unfocusedContainerColor = ObsidianElevated,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = AuraAccent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))

                // Soft Filter Chips + Quick Play/Shuffle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(LibraryFilter.entries) { filter ->
                            val selected = library.activeFilter == filter
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) AuraAccent else SurfacePill)
                                    .clickable { onFilterSelect(filter) }
                                    .padding(horizontal = 15.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color(0xFF0A0A0A) else TextPrimary
                                )
                            }
                        }
                    }

                    if (library.filteredSongs.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = { onPlaySongs(library.filteredSongs, 0, true) }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Aleatorio",
                                tint = TextSecondary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(AuraAccent)
                                .clickable { onPlaySongs(library.filteredSongs, 0, false) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Reproducir todo",
                                tint = ObsidianBase,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Play",
                                style = MaterialTheme.typography.labelLarge,
                                color = ObsidianBase
                            )
                        }
                    }
                }
            }
        }

        // Global Search Grouped Sections (Artists, Albums, Playlists) when query is active
        val trimmedQuery = library.searchQuery.trim()
        if (trimmedQuery.isNotEmpty()) {
            val matchingArtists = library.artists.filter {
                it.name.contains(trimmedQuery, ignoreCase = true)
            }.take(8)
            val matchingAlbums = library.albums.filter {
                it.title.contains(trimmedQuery, ignoreCase = true) ||
                    it.artist.contains(trimmedQuery, ignoreCase = true)
            }.take(8)
            val songById = library.allSongs.associateBy { it.id }
            val matchingPlaylists = library.playlists.filter {
                it.name.contains(trimmedQuery, ignoreCase = true)
            }.take(8)

            if (matchingArtists.isNotEmpty()) {
                item(key = "global_artists") {
                    Column(modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)) {
                        Text(
                            text = "Artistas",
                            style = MaterialTheme.typography.titleSmall,
                            color = AuraAccent,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(matchingArtists, key = { "ga_${it.name}" }) { artist ->
                                Column(
                                    modifier = Modifier
                                        .width(86.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            onOpenDetail(
                                                CollectionDetail(
                                                    title = artist.name,
                                                    subtitle = "${artist.songs.size} canciones • ${artist.albumCount} álbumes",
                                                    songs = artist.songs,
                                                    artwork = artist.representativeArtwork,
                                                    seed = artist.name.hashCode().toLong()
                                                )
                                            )
                                        }
                                        .padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    SongArtwork(
                                        request = artist.representativeArtwork,
                                        seed = artist.name.hashCode().toLong(),
                                        modifier = Modifier.size(68.dp),
                                        cornerRadius = 34.dp
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (matchingAlbums.isNotEmpty()) {
                item(key = "global_albums") {
                    Column(modifier = Modifier.padding(bottom = 10.dp)) {
                        Text(
                            text = "Álbumes",
                            style = MaterialTheme.typography.titleSmall,
                            color = AuraAccent,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(matchingAlbums, key = { "gal_${it.id}_${it.title}" }) { album ->
                                Column(
                                    modifier = Modifier
                                        .width(108.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            onOpenDetail(
                                                CollectionDetail(
                                                    title = album.title,
                                                    subtitle = album.artist,
                                                    songs = album.songs,
                                                    artwork = album.representativeArtwork,
                                                    seed = album.id,
                                                    showTrackNumbers = true
                                                )
                                            )
                                        }
                                        .padding(4.dp)
                                ) {
                                    SongArtwork(
                                        request = album.representativeArtwork,
                                        seed = album.id,
                                        modifier = Modifier.size(100.dp),
                                        cornerRadius = 8.dp
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = album.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = album.artist,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (matchingPlaylists.isNotEmpty()) {
                item(key = "global_playlists") {
                    Column(modifier = Modifier.padding(bottom = 10.dp)) {
                        Text(
                            text = "Tus listas",
                            style = MaterialTheme.typography.titleSmall,
                            color = AuraAccent,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(matchingPlaylists, key = { "gpl_${it.id}" }) { pl ->
                                val plSongs = pl.songIds.mapNotNull { songById[it] }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ObsidianElevated)
                                        .clickable {
                                            onOpenDetail(
                                                CollectionDetail(
                                                    title = pl.name,
                                                    subtitle = "${plSongs.size} canciones",
                                                    songs = plSongs,
                                                    artwork = resolvePlaylistArtwork(pl, plSongs),
                                                    seed = pl.id.hashCode().toLong(),
                                                    userPlaylistId = pl.id
                                                )
                                            )
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SongArtwork(
                                        request = resolvePlaylistArtwork(pl, plSongs),
                                        seed = pl.id.hashCode().toLong(),
                                        modifier = Modifier.size(38.dp),
                                        cornerRadius = 6.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = pl.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "${plSongs.size} pistas",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (library.filteredSongs.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (library.searchQuery.isNotBlank()) {
                            "No hay canciones locales para \"${library.searchQuery}\""
                        } else if (library.activeFilter == LibraryFilter.FAVORITES) {
                            "Aún no tienes canciones favoritas"
                        } else {
                            "No hay canciones en esta vista"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    if (trimmedQuery.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(AuraAccent)
                                .clickable { onSearchInYouTubeDownloads(trimmedQuery) }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = Color(0xFF0A0A0A),
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Buscar \"$trimmedQuery\" para descargar MP3",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF0A0A0A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        } else {
            if (trimmedQuery.isNotEmpty()) {
                item(key = "global_songs_header") {
                    Text(
                        text = "Canciones (${library.filteredSongs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = AuraAccent,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
            itemsIndexed(library.filteredSongs, key = { _, song -> song.id }) { idx, song ->
                SongItemRow(
                    song = song,
                    isCurrent = song.id == currentSongId,
                    isPlaying = isPlaying,
                    isFavorite = song.id in library.favoriteIds,
                    onClick = { onPlaySongs(library.filteredSongs, idx, false) },
                    onMoreClick = { onSongMoreClick(song) },
                    onSwipeQueueNext = if (swipeGesturesEnabled) {
                        { onSwipeQueueNext(song) }
                    } else null,
                    onSwipeToggleFavorite = if (swipeGesturesEnabled) {
                        { onSwipeToggleFavorite(song) }
                    } else null
                )
            }
            if (trimmedQuery.isNotEmpty()) {
                item(key = "global_yt_bridge") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianSurface)
                            .clickable { onSearchInYouTubeDownloads(trimmedQuery) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = AuraAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "¿No está aquí? Buscar \"$trimmedQuery\" en YouTube",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Descargar directo en MP3 con portada y letra .lrc",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AlbumsTab(
    albums: List<Album>,
    bottomPaddingDp: Int,
    onAlbumClick: (Album) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Álbumes",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = bottomPaddingDp.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            items(albums, key = { "${it.id}_${it.title}" }) { album ->
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onAlbumClick(album) }
                ) {
                    SongArtwork(
                        request = album.representativeArtwork,
                        seed = album.id,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        cornerRadius = 8.dp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${album.artist} • ${album.songs.size} pistas",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun ArtistsTab(
    artists: List<Artist>,
    bottomPaddingDp: Int,
    onArtistClick: (Artist) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPaddingDp.dp)
    ) {
        item {
            Text(
                text = "Artistas",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }

        items(artists, key = { it.name }) { artist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onArtistClick(artist) }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SongArtwork(
                    request = artist.representativeArtwork,
                    seed = artist.name.hashCode().toLong(),
                    modifier = Modifier.size(54.dp),
                    cornerRadius = 27.dp
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${artist.songs.size} canciones • ${artist.albumCount} álbumes",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun LibraryCollectionsTab(
    library: LibraryUiState,
    playCounts: Map<Long, Int>,
    bottomPaddingDp: Int,
    onOpenDetail: (CollectionDetail) -> Unit,
    onOpenStats: () -> Unit,
    onOpenPlaylistManager: () -> Unit,
    onCreatePlaylistClick: () -> Unit
) {
    val songById = remember(library.allSongs) { library.allSongs.associateBy { it.id } }
    val favoriteSongs = remember(library.allSongs, library.favoriteIds) {
        library.allSongs.filter { it.id in library.favoriteIds }
    }
    val downloadedInAuraSongs = remember(library.allSongs) {
        library.allSongs.filter {
            it.folderPath.contains("AuraMusic", ignoreCase = true) ||
                it.album.equals("Aura Descargas", ignoreCase = true)
        }
    }
    val unplayedRediscoverSongs = remember(library.allSongs, playCounts) {
        library.allSongs.filter { (playCounts[it.id] ?: 0) == 0 }
    }
    val losslessSongs = remember(library.allSongs) {
        library.allSongs.filter { it.isLosslessOrHiRes }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPaddingDp.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Biblioteca",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ObsidianSurface)
                        .border(1.dp, GlassBorder, RoundedCornerShape(50))
                        .clickable(onClick = onOpenPlaylistManager)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = AuraAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Listas",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onCreatePlaylistClick) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Nueva lista",
                        tint = TextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        item {
            LibraryRowItem(
                icon = Icons.Rounded.BarChart,
                iconBg = ObsidianSurface,
                iconTint = AuraAccent,
                title = "Tu Resumen Musical",
                subtitle = "Estadísticas • Top canciones, artistas y tiempo escuchado",
                onClick = onOpenStats
            )
            LibraryRowItem(
                icon = Icons.Rounded.Favorite,
                iconBg = SoftIndigo,
                iconTint = AuraAccent,
                title = "Canciones que te gustan",
                subtitle = "Lista inteligente • ${favoriteSongs.size} canciones",
                onClick = {
                    onOpenDetail(
                        CollectionDetail(
                            title = "Canciones que te gustan",
                            subtitle = "${favoriteSongs.size} canciones",
                            songs = favoriteSongs,
                            artwork = favoriteSongs.firstOrNull()?.artworkRequest,
                            seed = 101L
                        )
                    )
                }
            )
            LibraryRowItem(
                icon = Icons.Rounded.LocalFireDepartment,
                iconBg = SoftWarm,
                iconTint = TextPrimary,
                title = "Más escuchadas",
                subtitle = "Lista inteligente • ${library.mostPlayedSongs.size} canciones",
                onClick = {
                    onOpenDetail(
                        CollectionDetail(
                            title = "Más escuchadas",
                            subtitle = "${library.mostPlayedSongs.size} canciones",
                            songs = library.mostPlayedSongs,
                            artwork = library.mostPlayedSongs.firstOrNull()?.artworkRequest,
                            seed = 202L
                        )
                    )
                }
            )
            LibraryRowItem(
                icon = Icons.Rounded.History,
                iconBg = SoftTeal,
                iconTint = TextPrimary,
                title = "Escuchadas recientemente",
                subtitle = "Lista inteligente • ${library.recentSongs.size} canciones",
                onClick = {
                    onOpenDetail(
                        CollectionDetail(
                            title = "Escuchadas recientemente",
                            subtitle = "${library.recentSongs.size} canciones",
                            songs = library.recentSongs,
                            artwork = library.recentSongs.firstOrNull()?.artworkRequest,
                            seed = 303L
                        )
                    )
                }
            )
            if (downloadedInAuraSongs.isNotEmpty()) {
                LibraryRowItem(
                    icon = Icons.Rounded.Download,
                    iconBg = ObsidianElevated,
                    iconTint = AuraAccent,
                    title = "Descargadas en Aura",
                    subtitle = "Lista inteligente • ${downloadedInAuraSongs.size} canciones",
                    onClick = {
                        onOpenDetail(
                            CollectionDetail(
                                title = "Descargadas en Aura",
                                subtitle = "${downloadedInAuraSongs.size} canciones",
                                songs = downloadedInAuraSongs,
                                artwork = downloadedInAuraSongs.firstOrNull()?.artworkRequest,
                                seed = 404L
                            )
                        )
                    }
                )
            }
            if (unplayedRediscoverSongs.isNotEmpty()) {
                LibraryRowItem(
                    icon = Icons.Rounded.Explore,
                    iconBg = ObsidianElevated,
                    iconTint = TextPrimary,
                    title = "Joyas por redescubrir",
                    subtitle = "Sin reproducir aún • ${unplayedRediscoverSongs.size} canciones",
                    onClick = {
                        onOpenDetail(
                            CollectionDetail(
                                title = "Joyas por redescubrir",
                                subtitle = "${unplayedRediscoverSongs.size} canciones por escuchar",
                                songs = unplayedRediscoverSongs,
                                artwork = unplayedRediscoverSongs.firstOrNull()?.artworkRequest,
                                seed = 505L
                            )
                        )
                    }
                )
            }
            if (losslessSongs.isNotEmpty()) {
                LibraryRowItem(
                    icon = Icons.Rounded.HighQuality,
                    iconBg = ObsidianElevated,
                    iconTint = AuraAccent,
                    title = "Audio Hi-Res y Sin Pérdida",
                    subtitle = "FLAC / WAV / ALAC • ${losslessSongs.size} canciones",
                    onClick = {
                        onOpenDetail(
                            CollectionDetail(
                                title = "Audio Hi-Res y Sin Pérdida",
                                subtitle = "${losslessSongs.size} pistas sin pérdida",
                                songs = losslessSongs,
                                artwork = losslessSongs.firstOrNull()?.artworkRequest,
                                seed = 606L
                            )
                        )
                    }
                )
            }
        }

        if (library.playlists.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tus listas (${library.playlists.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = "Gestionar",
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenPlaylistManager)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            items(library.playlists, key = { it.id }) { pl ->
                val resolvedSongs = pl.songIds.mapNotNull { songById[it] }
                val plArtwork = resolvePlaylistArtwork(pl, resolvedSongs)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onOpenDetail(
                                CollectionDetail(
                                    title = pl.name,
                                    subtitle = "${resolvedSongs.size} canciones",
                                    songs = resolvedSongs,
                                    artwork = plArtwork,
                                    seed = pl.id.hashCode().toLong(),
                                    userPlaylistId = pl.id
                                )
                            )
                        }
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (plArtwork != null) {
                        SongArtwork(
                            request = plArtwork,
                            seed = pl.id.hashCode().toLong(),
                            modifier = Modifier.size(52.dp),
                            cornerRadius = 6.dp
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(ObsidianElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = TextSecondary)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pl.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("Lista • ${resolvedSongs.size} canciones", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    IconButton(onClick = onOpenPlaylistManager) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Gestionar lista", tint = TextMuted, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }

        item {
            Text(
                text = "Carpetas (${library.folders.size})",
                style = MaterialTheme.typography.titleMedium,
                color = TextSecondary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp)
            )
        }

        items(library.folders, key = { it.path }) { folder ->
            LibraryRowItem(
                icon = Icons.Rounded.Folder,
                iconBg = ObsidianElevated,
                iconTint = TextSecondary,
                title = folder.name,
                subtitle = "${folder.songs.size} canciones • ${folder.path}",
                onClick = {
                    onOpenDetail(
                        CollectionDetail(
                            title = folder.name,
                            subtitle = "${folder.songs.size} canciones",
                            songs = folder.songs,
                            artwork = folder.representativeArtwork,
                            seed = folder.path.hashCode().toLong()
                        )
                    )
                }
            )
        }
    }
}

@Composable
private fun LibraryRowItem(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CollectionDetailScreen(
    detail: CollectionDetail,
    currentSongId: Long?,
    isPlaying: Boolean,
    favoriteIds: Set<Long>,
    swipeGesturesEnabled: Boolean = true,
    bottomPaddingDp: Int,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, Boolean) -> Unit,
    onSongMoreClick: (Song) -> Unit,
    onSwipeQueueNext: ((Song) -> Unit)? = null,
    onSwipeToggleFavorite: ((Song) -> Unit)? = null,
    onRenamePlaylist: ((String, String) -> Unit)? = null,
    onAddSongsToPlaylist: ((String) -> Unit)? = null,
    onPickPlaylistCover: ((String) -> Unit)? = null,
    onMovePlaylistSong: ((String, Int, Int) -> Unit)? = null,
    onRemovePlaylistSong: ((String, Long) -> Unit)? = null
) {
    val palette = LocalAuraPalette.current
    val totalDuration = remember(detail.songs) { detail.songs.sumOf { it.durationMs } }
    val headerTop = lerp(ObsidianBase, palette.deepBackdrop, 0.85f)
    var showRenameDialog by remember { mutableStateOf(false) }
    var reorderMode by remember(detail.userPlaylistId) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase),
        contentPadding = PaddingValues(bottom = bottomPaddingDp.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(headerTop, ObsidianBase)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = TextPrimary)
                        }
                        if (detail.userPlaylistId != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (onAddSongsToPlaylist != null) {
                                    IconButton(onClick = { onAddSongsToPlaylist(detail.userPlaylistId) }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                            contentDescription = "Añadir canciones",
                                            tint = AuraAccent
                                        )
                                    }
                                }
                                if (onPickPlaylistCover != null) {
                                    IconButton(onClick = { onPickPlaylistCover(detail.userPlaylistId) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Image,
                                            contentDescription = "Cambiar portada de lista",
                                            tint = TextSecondary
                                        )
                                    }
                                }
                                if (onMovePlaylistSong != null && detail.songs.size > 1) {
                                    IconButton(onClick = { reorderMode = !reorderMode }) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapVert,
                                            contentDescription = "Reordenar canciones",
                                            tint = if (reorderMode) AuraAccent else TextSecondary
                                        )
                                    }
                                }
                                if (onRenamePlaylist != null) {
                                    IconButton(onClick = { showRenameDialog = true }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Renombrar lista",
                                            tint = TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Box(
                        modifier = Modifier
                            .size(204.dp)
                            .align(Alignment.CenterHorizontally)
                            .shadow(16.dp, RoundedCornerShape(8.dp))
                    ) {
                        SongArtwork(
                            request = detail.artwork,
                            seed = detail.seed,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 8.dp
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${detail.subtitle} • ${formatDurationMs(totalDuration)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(14.dp))

                    if (detail.songs.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { onPlaySongs(detail.songs, 0, true) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = "Aleatorio",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(AuraAccent)
                                    .clickable { onPlaySongs(detail.songs, 0, false) }
                                    .padding(horizontal = 20.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Reproducir",
                                    tint = ObsidianBase,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Reproducir",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ObsidianBase
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        itemsIndexed(detail.songs, key = { idx, s -> "${idx}_${s.id}" }) { idx, song ->
            val plId = detail.userPlaylistId
            SongItemRow(
                song = song,
                isCurrent = song.id == currentSongId,
                isPlaying = isPlaying,
                isFavorite = song.id in favoriteIds,
                onClick = { onPlaySongs(detail.songs, idx, false) },
                onMoreClick = { onSongMoreClick(song) },
                trackNumberLabel = if (detail.showTrackNumbers) {
                    (if (song.trackNumber > 0) song.trackNumber else idx + 1).toString()
                } else null,
                onSwipeQueueNext = if (swipeGesturesEnabled && !reorderMode && onSwipeQueueNext != null) {
                    { onSwipeQueueNext(song) }
                } else null,
                onSwipeToggleFavorite = if (swipeGesturesEnabled && !reorderMode && onSwipeToggleFavorite != null) {
                    { onSwipeToggleFavorite(song) }
                } else null,
                trailingExtras = if (reorderMode && plId != null && onMovePlaylistSong != null) {
                    {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (idx > 0) onMovePlaylistSong(plId, idx, idx - 1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Subir",
                                    tint = if (idx > 0) TextPrimary else TextMuted.copy(alpha = 0.35f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (idx < detail.songs.lastIndex) onMovePlaylistSong(plId, idx, idx + 1)
                                },
                                enabled = idx < detail.songs.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Bajar",
                                    tint = if (idx < detail.songs.lastIndex) TextPrimary else TextMuted.copy(alpha = 0.35f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (onRemovePlaylistSong != null) {
                                IconButton(
                                    onClick = { onRemovePlaylistSong(plId, song.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Quitar",
                                        tint = TextMuted,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                } else null
            )
        }
    }

    if (showRenameDialog && detail.userPlaylistId != null && onRenamePlaylist != null) {
        CreatePlaylistDialog(
            initialName = detail.title,
            dialogTitle = "Renombrar lista",
            confirmLabel = "Guardar",
            onCreate = { newName -> onRenamePlaylist(detail.userPlaylistId, newName) },
            onDismiss = { showRenameDialog = false }
        )
    }
}
