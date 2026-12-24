package com.auramusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auramusic.player.data.model.Song
import com.auramusic.player.data.model.UserPlaylist
import com.auramusic.player.data.model.formatDurationMs
import com.auramusic.player.ui.components.SongArtwork
import com.auramusic.player.ui.theme.AuraAccent
import com.auramusic.player.ui.theme.DividerSubtle
import com.auramusic.player.ui.theme.GlassBorder
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.ObsidianElevated
import com.auramusic.player.ui.theme.ObsidianSurface
import com.auramusic.player.ui.theme.SurfacePill
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary

enum class PlaylistSortMode(val label: String) {
    TITLE("Título A–Z"),
    ARTIST("Artista A–Z"),
    RECENT("Más recientes"),
    REVERSE("Invertir orden")
}

/**
 * Clean, editorial Playlist Studio overlay that fits Aura's monochrome chameleon design
 * without adding extra tabs or visual clutter to the main screen.
 */
@Composable
fun PlaylistManagerScreen(
    playlists: List<UserPlaylist>,
    allSongs: List<Song>,
    favoriteIds: Set<Long>,
    onClose: () -> Unit,
    onOpenPlaylistDetail: (CollectionDetail) -> Unit,
    onPlayPlaylist: (List<Song>) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onPickCover: (String) -> Unit,
    onAddBatchSongs: (String, List<Long>) -> Unit,
    onSortPlaylist: (String, PlaylistSortMode) -> Unit,
    onDuplicatePlaylist: (String) -> Unit,
    onMergePlaylists: (targetId: String, sourceId: String) -> Unit,
    onDeletePlaylist: (String) -> Unit
) {
    val songById = remember(allSongs) { allSongs.associateBy { it.id } }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renamingPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var deletingPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var mergingTargetPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var batchAddTargetPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }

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
        // Minimal Editorial Top Bar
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
                text = "Gestor de listas",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Row(
                modifier = Modifier
                    .padding(end = 10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(AuraAccent)
                    .clickable { showCreateDialog = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = ObsidianBase,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Nueva",
                    style = MaterialTheme.typography.labelLarge,
                    color = ObsidianBase
                )
            }
        }

        if (playlists.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Aún no tienes listas propias",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Crea una lista y añade varias canciones a la vez.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(playlists, key = { it.id }) { pl ->
                    val resolvedSongs = remember(pl.songIds, songById) {
                        pl.songIds.mapNotNull { songById[it] }
                    }
                    val totalMs = remember(resolvedSongs) { resolvedSongs.sumOf { it.durationMs } }
                    val artwork = remember(pl, resolvedSongs) { resolvePlaylistArtwork(pl, resolvedSongs) }
                    var sortExpanded by remember { mutableStateOf(false) }
                    var moreExpanded by remember { mutableStateOf(false) }

                    val cardShape = RoundedCornerShape(14.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(ObsidianSurface)
                            .border(1.dp, GlassBorder, cardShape)
                            .clickable {
                                onOpenPlaylistDetail(
                                    CollectionDetail(
                                        title = pl.name,
                                        subtitle = "${resolvedSongs.size} canciones",
                                        songs = resolvedSongs,
                                        artwork = artwork,
                                        seed = pl.id.hashCode().toLong(),
                                        userPlaylistId = pl.id
                                    )
                                )
                                onClose()
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (artwork != null) {
                                SongArtwork(
                                    request = artwork,
                                    seed = pl.id.hashCode().toLong(),
                                    modifier = Modifier.size(56.dp),
                                    cornerRadius = 10.dp
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ObsidianElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                        contentDescription = null,
                                        tint = TextSecondary
                                    )
                                }
                            }

                            Spacer(Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${resolvedSongs.size} canciones • ${formatDurationMs(totalMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }

                            if (resolvedSongs.isNotEmpty()) {
                                IconButton(onClick = { onPlayPlaylist(resolvedSongs) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Reproducir lista",
                                        tint = AuraAccent
                                    )
                                }
                            }

                            Box {
                                IconButton(onClick = { moreExpanded = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Más acciones",
                                        tint = TextSecondary
                                    )
                                }
                                DropdownMenu(
                                    expanded = moreExpanded,
                                    onDismissRequest = { moreExpanded = false },
                                    modifier = Modifier.background(ObsidianElevated)
                                ) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = TextSecondary) },
                                        text = { Text("Renombrar", color = TextPrimary) },
                                        onClick = {
                                            moreExpanded = false
                                            renamingPlaylist = pl
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = TextSecondary) },
                                        text = { Text("Duplicar lista", color = TextPrimary) },
                                        onClick = {
                                            moreExpanded = false
                                            onDuplicatePlaylist(pl.id)
                                        }
                                    )
                                    if (playlists.size >= 2) {
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.CallMerge, null, tint = TextSecondary) },
                                            text = { Text("Combinar con otra lista...", color = TextPrimary) },
                                            onClick = {
                                                moreExpanded = false
                                                mergingTargetPlaylist = pl
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = Color(0xFFFF8A80)) },
                                        text = { Text("Eliminar lista", color = Color(0xFFFF8A80)) },
                                        onClick = {
                                            moreExpanded = false
                                            deletingPlaylist = pl
                                        }
                                    )
                                }
                            }
                        }

                        // Subtle Action Pills Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ObsidianElevated)
                                    .clickable { batchAddTargetPlaylist = pl }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = null,
                                    tint = AuraAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Añadir canciones",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ObsidianElevated)
                                    .clickable { onPickCover(pl.id) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Portada",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary
                                )
                            }

                            if (resolvedSongs.size >= 2) {
                                Box {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(ObsidianElevated)
                                            .clickable { sortExpanded = true }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                                            contentDescription = null,
                                            tint = TextSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "Ordenar",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextPrimary
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = sortExpanded,
                                        onDismissRequest = { sortExpanded = false },
                                        modifier = Modifier.background(ObsidianElevated)
                                    ) {
                                        PlaylistSortMode.entries.forEach { mode ->
                                            DropdownMenuItem(
                                                text = { Text(mode.label, color = TextPrimary) },
                                                onClick = {
                                                    sortExpanded = false
                                                    onSortPlaylist(pl.id, mode)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onCreate = { name -> onCreatePlaylist(name) },
            onDismiss = { showCreateDialog = false }
        )
    }

    renamingPlaylist?.let { pl ->
        CreatePlaylistDialog(
            initialName = pl.name,
            dialogTitle = "Renombrar lista",
            confirmLabel = "Guardar",
            onCreate = { newName -> onRenamePlaylist(pl.id, newName) },
            onDismiss = { renamingPlaylist = null }
        )
    }

    deletingPlaylist?.let { pl ->
        AlertDialog(
            onDismissRequest = { deletingPlaylist = null },
            containerColor = ObsidianElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Eliminar \"${pl.name}\"") },
            text = { Text("Se quitará la lista, pero tus archivos MP3/FLAC seguirán intactos en tu teléfono.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePlaylist(pl.id)
                        deletingPlaylist = null
                    }
                ) {
                    Text("Eliminar", color = Color(0xFFFF8A80))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlaylist = null }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }

    mergingTargetPlaylist?.let { target ->
        val others = playlists.filter { it.id != target.id }
        AlertDialog(
            onDismissRequest = { mergingTargetPlaylist = null },
            containerColor = ObsidianElevated,
            titleContentColor = TextPrimary,
            title = { Text("Añadir canciones desde otra lista") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    items(others, key = { it.id }) { source ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onMergePlaylists(target.id, source.id)
                                    mergingTargetPlaylist = null
                                }
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = AuraAccent)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = source.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${source.songIds.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextMuted
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { mergingTargetPlaylist = null }) {
                    Text("Cerrar", color = TextSecondary)
                }
            }
        )
    }

    batchAddTargetPlaylist?.let { target ->
        MultiSongPickerBottomSheet(
            playlistName = target.name,
            allSongs = allSongs,
            existingSongIds = target.songIds.toSet(),
            favoriteIds = favoriteIds,
            onConfirmAdd = { selectedIds ->
                onAddBatchSongs(target.id, selectedIds)
                batchAddTargetPlaylist = null
            },
            onDismiss = { batchAddTargetPlaylist = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiSongPickerBottomSheet(
    playlistName: String,
    allSongs: List<Song>,
    existingSongIds: Set<Long>,
    favoriteIds: Set<Long>,
    onConfirmAdd: (List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var onlyFavorites by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }

    val candidates = remember(allSongs, existingSongIds, favoriteIds, query, onlyFavorites) {
        val q = query.trim()
        allSongs.filter { song ->
            song.id !in existingSongIds &&
                (!onlyFavorites || song.id in favoriteIds) &&
                (q.isEmpty() ||
                    song.title.contains(q, ignoreCase = true) ||
                    song.artist.contains(q, ignoreCase = true) ||
                    song.album.contains(q, ignoreCase = true))
        }
    }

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
                .padding(horizontal = 18.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Añadir a \"$playlistName\"", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${selectedIds.size} seleccionadas • ${candidates.size} disponibles",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selectedIds.isNotEmpty()) AuraAccent else SurfacePill)
                        .clickable(enabled = selectedIds.isNotEmpty()) {
                            onConfirmAdd(selectedIds.toList())
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = "Añadir (${selectedIds.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selectedIds.isNotEmpty()) ObsidianBase else TextMuted
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filtrar canciones o artistas...", color = TextSecondary) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = TextSecondary) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, null, tint = TextSecondary)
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

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (onlyFavorites) AuraAccent else ObsidianElevated)
                        .clickable { onlyFavorites = !onlyFavorites }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Solo favoritas",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (onlyFavorites) ObsidianBase else TextPrimary
                    )
                }

                if (candidates.isNotEmpty()) {
                    val allVisibleSelected = candidates.all { it.id in selectedIds }
                    Text(
                        text = if (allVisibleSelected) "Deseleccionar todas" else "Seleccionar visibles",
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                selectedIds = if (allVisibleSelected) {
                                    selectedIds - candidates.map { it.id }.toSet()
                                } else {
                                    selectedIds + candidates.map { it.id }
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = DividerSubtle)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(candidates, key = { it.id }) { song ->
                    val checked = song.id in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                selectedIds = if (checked) selectedIds - song.id else selectedIds + song.id
                            }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                selectedIds = if (checked) selectedIds - song.id else selectedIds + song.id
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = AuraAccent,
                                checkmarkColor = ObsidianBase,
                                uncheckedColor = TextMuted
                            )
                        )
                        SongArtwork(
                            request = song.artworkRequest,
                            seed = song.id,
                            modifier = Modifier.size(42.dp),
                            cornerRadius = 6.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${song.artist} • ${song.formattedDuration}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
