package com.auramusic.player.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auramusic.player.data.model.Album
import com.auramusic.player.data.model.Artist
import com.auramusic.player.data.model.AudioArtworkRequest
import com.auramusic.player.data.model.Song
import com.auramusic.player.data.model.SortOption
import com.auramusic.player.data.model.formatDurationMs
import com.auramusic.player.ui.components.SongArtwork
import com.auramusic.player.ui.components.SongItemRow
import com.auramusic.player.ui.theme.LocalAuraPalette
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.ObsidianElevated
import com.auramusic.player.ui.theme.SoftIndigo
import com.auramusic.player.ui.theme.SoftTeal
import com.auramusic.player.ui.theme.SoftWarm
import com.auramusic.player.ui.theme.SpotifyGreen
import com.auramusic.player.ui.theme.SurfacePill
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary
import com.auramusic.player.ui.viewmodel.LibraryFilter
import com.auramusic.player.ui.viewmodel.LibraryUiState
import java.util.Calendar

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
    val artwork: AudioArtworkRequest?,
    val seed: Long,
    val iconFallback: ImageVector? = null,
    val iconTint: Color = SpotifyGreen,
    val onClick: () -> Unit
)

@Composable
fun SongsTab(
    library: LibraryUiState,
    currentSongId: Long?,
    isPlaying: Boolean,
    eqEnabled: Boolean,
    bottomPaddingDp: Int,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (LibraryFilter) -> Unit,
    onSortSelect: (SortOption) -> Unit,
    onRescan: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDetail: (CollectionDetail) -> Unit,
    onPlaySongs: (List<Song>, Int, Boolean) -> Unit,
    onSongMoreClick: (Song) -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Buenos días"
            in 12..19 -> "Buenas tardes"
            else -> "Buenas noches"
        }
    }

    val favoriteSongs = remember(library.allSongs, library.favoriteIds) {
        library.allSongs.filter { it.id in library.favoriteIds }
    }

    val quickTiles = remember(library.albums, favoriteSongs, library.mostPlayedSongs, library.folders) {
        buildList {
            if (favoriteSongs.isNotEmpty()) {
                add(
                    QuickTileItem(
                        title = "Tus favoritas",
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
            library.albums.take(6 - size).forEach { album ->
                add(
                    QuickTileItem(
                        title = album.title,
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
        }.take(4)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPaddingDp.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "${library.allSongs.size} canciones en tu colección",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    // Direct Studio EQ button with live active dot
                    IconButton(onClick = onOpenEqualizer) {
                        Box {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Ecualizador",
                                tint = if (eqEnabled) SpotifyGreen else TextSecondary
                            )
                        }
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
                                            color = if (library.sortOption == option) SpotifyGreen else TextPrimary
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

                // Spotify-style compact 2x2 Quick Access Grid (only when not searching)
                if (library.searchQuery.isBlank() && quickTiles.size >= 2) {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        quickTiles.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { tile ->
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ObsidianElevated)
                                            .clickable(onClick = tile.onClick),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (tile.artwork != null) {
                                            SongArtwork(
                                                request = tile.artwork,
                                                seed = tile.seed,
                                                modifier = Modifier.size(52.dp),
                                                cornerRadius = 0.dp
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(52.dp)
                                                    .background(SoftIndigo),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = tile.iconFallback ?: Icons.Rounded.Favorite,
                                                    contentDescription = null,
                                                    tint = tile.iconTint,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = tile.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                    }
                                }
                                if (rowItems.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Soft Borderless Search Bar
                TextField(
                    value = library.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Buscar canciones, artistas, carpetas", color = TextSecondary) },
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
                        cursorColor = SpotifyGreen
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
                                    .background(if (selected) SpotifyGreen else SurfacePill)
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
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(SpotifyGreen)
                                .clickable { onPlaySongs(library.filteredSongs, 0, false) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Reproducir todo",
                                tint = Color(0xFF0A0A0A),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }
        }

        if (library.filteredSongs.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (library.searchQuery.isNotBlank()) {
                            "No hay resultados para \"${library.searchQuery}\""
                        } else if (library.activeFilter == LibraryFilter.FAVORITES) {
                            "Aún no tienes canciones favoritas"
                        } else {
                            "No hay canciones en esta vista"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        } else {
            itemsIndexed(library.filteredSongs, key = { _, song -> song.id }) { idx, song ->
                SongItemRow(
                    song = song,
                    isCurrent = song.id == currentSongId,
                    isPlaying = isPlaying,
                    isFavorite = song.id in library.favoriteIds,
                    onClick = { onPlaySongs(library.filteredSongs, idx, false) },
                    onMoreClick = { onSongMoreClick(song) }
                )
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
    bottomPaddingDp: Int,
    onOpenDetail: (CollectionDetail) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onDeletePlaylist: (String) -> Unit
) {
    val songById = remember(library.allSongs) { library.allSongs.associateBy { it.id } }
    val favoriteSongs = remember(library.allSongs, library.favoriteIds) {
        library.allSongs.filter { it.id in library.favoriteIds }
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
                icon = Icons.Rounded.Favorite,
                iconBg = SoftIndigo,
                iconTint = SpotifyGreen,
                title = "Canciones que te gustan",
                subtitle = "Lista • ${favoriteSongs.size} canciones",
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
                subtitle = "Lista • ${library.mostPlayedSongs.size} canciones",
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
                subtitle = "Lista • ${library.recentSongs.size} canciones",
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
        }

        if (library.playlists.isNotEmpty()) {
            item {
                Text(
                    text = "Tus listas",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp)
                )
            }
            items(library.playlists, key = { it.id }) { pl ->
                val resolvedSongs = pl.songIds.mapNotNull { songById[it] }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onOpenDetail(
                                CollectionDetail(
                                    title = pl.name,
                                    subtitle = "${resolvedSongs.size} canciones",
                                    songs = resolvedSongs,
                                    artwork = resolvedSongs.firstOrNull()?.artworkRequest,
                                    seed = pl.id.hashCode().toLong(),
                                    userPlaylistId = pl.id
                                )
                            )
                        }
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (resolvedSongs.isNotEmpty()) {
                        SongArtwork(
                            request = resolvedSongs.first().artworkRequest,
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
                    IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = TextMuted)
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
    bottomPaddingDp: Int,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, Boolean) -> Unit,
    onSongMoreClick: (Song) -> Unit,
    onRenamePlaylist: ((String, String) -> Unit)? = null
) {
    val palette = LocalAuraPalette.current
    val totalDuration = remember(detail.songs) { detail.songs.sumOf { it.durationMs } }
    val headerTop = lerp(ObsidianBase, palette.deepBackdrop, 0.85f)
    var showRenameDialog by remember { mutableStateOf(false) }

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
                        if (detail.userPlaylistId != null && onRenamePlaylist != null) {
                            IconButton(onClick = { showRenameDialog = true }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Renombrar lista", tint = TextSecondary)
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
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(SpotifyGreen)
                                    .clickable { onPlaySongs(detail.songs, 0, false) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Reproducir",
                                    tint = Color(0xFF0A0A0A),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        itemsIndexed(detail.songs, key = { idx, s -> "${idx}_${s.id}" }) { idx, song ->
            SongItemRow(
                song = song,
                isCurrent = song.id == currentSongId,
                isPlaying = isPlaying,
                isFavorite = song.id in favoriteIds,
                onClick = { onPlaySongs(detail.songs, idx, false) },
                onMoreClick = { onSongMoreClick(song) },
                trackNumberLabel = if (detail.showTrackNumbers) {
                    (if (song.trackNumber > 0) song.trackNumber else idx + 1).toString()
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
