package com.auramusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auramusic.player.data.model.Artist
import com.auramusic.player.data.model.Song
import com.auramusic.player.ui.components.SongArtwork
import com.auramusic.player.ui.theme.DividerSubtle
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.ObsidianElevated
import com.auramusic.player.ui.theme.ObsidianSurface
import com.auramusic.player.ui.theme.SpotifyGreen
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class DailyListeningPoint(
    val dayLabel: String,
    val minutes: Int,
    val isToday: Boolean
)

data class ListeningStatsSummary(
    val totalListeningMs: Long = 0L,
    val totalPlaysCount: Int = 0,
    val activeDaysStreak: Int = 0,
    val last7Days: List<DailyListeningPoint> = emptyList(),
    val topSongs: List<Pair<Song, Int>> = emptyList(),
    val topArtists: List<Triple<String, Int, Long>> = emptyList(),
    val losslessCount: Int = 0,
    val totalLibrarySongs: Int = 0
)

fun buildListeningStatsSummary(
    allSongs: List<Song>,
    playCounts: Map<Long, Int>,
    totalListeningMs: Long,
    dailyListeningMs: Map<String, Long>,
    artistListeningMs: Map<String, Long>
): ListeningStatsSummary {
    val songById = allSongs.associateBy { it.id }
    val topSongs = playCounts.entries
        .filter { it.value > 0 }
        .sortedByDescending { it.value }
        .mapNotNull { entry -> songById[entry.key]?.let { it to entry.value } }
        .take(10)

    val artistPlayCounts = mutableMapOf<String, Int>()
    playCounts.forEach { (songId, count) ->
        val artist = songById[songId]?.artist
        if (!artist.isNullOrBlank() && !artist.equals("Artista desconocido", ignoreCase = true)) {
            artistPlayCounts[artist] = (artistPlayCounts[artist] ?: 0) + count
        }
    }

    val allArtistNames = (artistPlayCounts.keys + artistListeningMs.keys).distinct()
    val topArtists = allArtistNames
        .map { name ->
            val plays = artistPlayCounts[name] ?: 0
            val ms = artistListeningMs[name] ?: 0L
            Triple(name, plays, ms)
        }
        .filter { it.second > 0 || it.third >= 15_000L }
        .sortedWith(compareByDescending<Triple<String, Int, Long>> { it.second }.thenByDescending { it.third })
        .take(5)

    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dayShortLabels = arrayOf("Dom", "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb")

    // Build last 7 days bar chart points
    val points = (6 downTo 0).map { daysAgo ->
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
        val key = keyFmt.format(cal.time)
        val ms = dailyListeningMs[key] ?: 0L
        val mins = (ms / 60_000L).toInt()
        val dow = cal.get(Calendar.DAY_OF_WEEK) - 1
        DailyListeningPoint(
            dayLabel = if (daysAgo == 0) "Hoy" else dayShortLabels.getOrElse(dow) { "" },
            minutes = mins,
            isToday = daysAgo == 0
        )
    }

    // Compute consecutive active days streak (including today or starting yesterday)
    var streak = 0
    for (daysAgo in 0..89) {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
        val key = keyFmt.format(cal.time)
        val listened = (dailyListeningMs[key] ?: 0L) >= 30_000L
        if (listened) {
            streak++
        } else if (daysAgo > 0) {
            break
        }
    }

    val estimatedMs = if (totalListeningMs > 0L) {
        totalListeningMs
    } else {
        topSongs.sumOf { (song, count) -> song.durationMs * count.toLong() }
    }

    return ListeningStatsSummary(
        totalListeningMs = estimatedMs,
        totalPlaysCount = playCounts.values.sum(),
        activeDaysStreak = streak,
        last7Days = points,
        topSongs = topSongs,
        topArtists = topArtists,
        losslessCount = allSongs.count { it.isLosslessOrHiRes },
        totalLibrarySongs = allSongs.size
    )
}

@Composable
fun ListeningStatsScreen(
    summary: ListeningStatsSummary,
    artists: List<Artist>,
    onClose: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onOpenArtistName: (String) -> Unit
) {
    val artistByName = remember(artists) { artists.associateBy { it.name } }
    val totalMinutes = (summary.totalListeningMs / 60_000L).coerceAtLeast(0L)
    val timeLabel = remember(totalMinutes) {
        when {
            totalMinutes >= 120L -> String.format(Locale.US, "%.1f h", totalMinutes / 60.0)
            else -> "$totalMinutes min"
        }
    }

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
            Column {
                Text(
                    text = "Tu Resumen Musical",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Estadísticas locales en tu dispositivo",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Metric Cards
            item(key = "hero_metrics") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMetricTile(
                        icon = Icons.Rounded.Schedule,
                        value = timeLabel,
                        label = "Tiempo escuchado",
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricTile(
                        icon = Icons.Rounded.MusicNote,
                        value = "${summary.totalPlaysCount}",
                        label = "Reproducciones",
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricTile(
                        icon = Icons.Rounded.LocalFireDepartment,
                        value = "${summary.activeDaysStreak} d",
                        label = "Racha activa",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 7-day Bar Chart
            item(key = "weekly_chart") {
                val maxMin = (summary.last7Days.maxOfOrNull { it.minutes } ?: 1).coerceAtLeast(1)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianSurface)
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Actividad últimos 7 días",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        val weekTotal = summary.last7Days.sumOf { it.minutes }
                        Text(
                            text = "$weekTotal min esta semana",
                            style = MaterialTheme.typography.labelSmall,
                            color = SpotifyGreen
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        summary.last7Days.forEach { pt ->
                            val frac = (pt.minutes.toFloat() / maxMin.toFloat()).coerceIn(0.06f, 1f)
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (pt.minutes > 0) {
                                    Text(
                                        text = "${pt.minutes}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (pt.isToday) SpotifyGreen else TextMuted
                                    )
                                    Spacer(Modifier.height(4.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .width(18.dp)
                                        .weight(1f, fill = false)
                                        .height(64.dp),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(if (pt.minutes == 0) 0.06f else frac)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                when {
                                                    pt.isToday && pt.minutes > 0 -> SpotifyGreen
                                                    pt.minutes > 0 -> Color.White.copy(alpha = 0.75f)
                                                    else -> ObsidianElevated
                                                }
                                            )
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = pt.dayLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (pt.isToday) TextPrimary else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Top Songs
            item(key = "top_songs") {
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tus canciones más escuchadas",
                            style = MaterialTheme.typography.titleSmall,
                            color = SpotifyGreen
                        )
                        if (summary.topSongs.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(SpotifyGreen)
                                    .clickable {
                                        onPlaySongs(summary.topSongs.map { it.first }, 0)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Reproducir top",
                                    tint = Color(0xFF0A0A0A),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    if (summary.topSongs.isEmpty()) {
                        Text(
                            text = "Escucha tus canciones favoritas para empezar a ver tu ranking aquí.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        val maxCount = summary.topSongs.first().second.coerceAtLeast(1)
                        val rankedSongs = summary.topSongs.map { it.first }
                        summary.topSongs.forEachIndexed { idx, (song, count) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPlaySongs(rankedSongs, idx) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (idx < 3) SpotifyGreen else TextMuted,
                                    modifier = Modifier.width(24.dp)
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
                                        text = song.artist,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(ObsidianElevated)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth((count.toFloat() / maxCount.toFloat()).coerceIn(0.08f, 1f))
                                                .height(3.dp)
                                                .background(if (idx == 0) SpotifyGreen else Color.White.copy(alpha = 0.65f))
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "${count}×",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Top Artists
            if (summary.topArtists.isNotEmpty()) {
                item(key = "top_artists") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ObsidianSurface)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Tus artistas favoritos",
                            style = MaterialTheme.typography.titleSmall,
                            color = SpotifyGreen
                        )
                        summary.topArtists.forEachIndexed { idx, (name, plays, ms) ->
                            val artistObj = artistByName[name]
                            val mins = (ms / 60_000L).toInt()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = artistObj != null) { onOpenArtistName(name) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (idx < 3) SpotifyGreen else TextMuted,
                                    modifier = Modifier.width(24.dp)
                                )
                                SongArtwork(
                                    request = artistObj?.representativeArtwork,
                                    seed = name.hashCode().toLong(),
                                    modifier = Modifier.size(40.dp),
                                    cornerRadius = 20.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("$plays reproducciones")
                                            if (mins > 0) append(" • $mins min")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Library Quality Summary
            item(key = "library_quality") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianSurface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.HighQuality,
                            contentDescription = null,
                            tint = SpotifyGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Calidad de tu colección",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                    }
                    HorizontalDivider(color = DividerSubtle)
                    val compressedCount = (summary.totalLibrarySongs - summary.losslessCount).coerceAtLeast(0)
                    Text(
                        text = "${summary.totalLibrarySongs} pistas totales • ${summary.losslessCount} Lossless/Hi-Res • $compressedCount MP3/AAC/OGG",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun StatMetricTile(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianSurface)
            .padding(horizontal = 12.dp, vertical = 14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = SpotifyGreen,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
            maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
