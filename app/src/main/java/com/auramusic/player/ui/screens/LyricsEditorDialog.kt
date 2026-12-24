package com.auramusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auramusic.player.data.model.Song
import com.auramusic.player.data.model.TrackLyrics
import com.auramusic.player.ui.theme.ObsidianElevated
import com.auramusic.player.ui.theme.ObsidianSurface
import com.auramusic.player.ui.theme.SpotifyGreen
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.theme.TextSecondary
import java.util.Locale

fun formatLrcTimestampTag(positionMs: Long): String {
    val safe = positionMs.coerceAtLeast(0L)
    val min = safe / 60_000L
    val sec = (safe % 60_000L) / 1000L
    val centi = (safe % 1000L) / 10L
    return String.format(Locale.US, "[%02d:%02d.%02d]", min, sec, centi)
}

private fun serializeTrackLyricsToEditableText(lyrics: TrackLyrics?, langCode: String): String {
    if (lyrics == null) return ""
    val target = lyrics.languageTracks[langCode]
        ?: if (langCode == "DEFAULT" || lyrics.languageTracks.isEmpty()) lyrics else null
    if (target == null || target.lines.isEmpty()) return ""
    return target.lines.joinToString("\n") { line ->
        if (target.isSynced) "${formatLrcTimestampTag(line.timeMs)}${line.text}" else line.text
    }
}

@Composable
fun LyricsEditorDialog(
    song: Song,
    existingLyrics: TrackLyrics?,
    currentPositionMs: Long,
    onSave: (rawLyrics: String, languageCode: String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val initialLang = remember(existingLyrics) {
        when (existingLyrics?.activeLanguage) {
            "ES" -> "ES"
            "EN" -> "EN"
            else -> "ES"
        }
    }
    var selectedLang by remember(song.id) { mutableStateOf(initialLang) }
    var textValue by remember(song.id, selectedLang) {
        mutableStateOf(
            serializeTrackLyricsToEditableText(existingLyrics, selectedLang).ifEmpty {
                if (selectedLang == initialLang) {
                    serializeTrackLyricsToEditableText(existingLyrics, "DEFAULT")
                } else ""
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        titleContentColor = TextPrimary,
        title = {
            Column {
                Text("Editar letra (.lrc)", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${song.title} • ${song.artist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ES" to "Español", "EN" to "English").forEach { (code, label) ->
                            val active = selectedLang == code
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (active) SpotifyGreen else ObsidianElevated)
                                    .clickable { selectedLang = code }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) Color(0xFF0A0A0A) else TextPrimary
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ObsidianElevated)
                                .clickable {
                                    val stamp = formatLrcTimestampTag(currentPositionMs)
                                    textValue = if (textValue.isBlank()) {
                                        "$stamp "
                                    } else {
                                        "${textValue.trimEnd()}\n$stamp "
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = "Insertar tiempo actual",
                                tint = SpotifyGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = formatLrcTimestampTag(currentPositionMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ObsidianElevated)
                                .clickable {
                                    val clip = clipboard.getText()?.text?.trim().orEmpty()
                                    if (clip.isNotEmpty()) textValue = clip
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "Pegar letra",
                                tint = TextPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it },
                    placeholder = {
                        Text(
                            text = "Pega letra normal o sincronizada:\n[00:12.40] Primera línea...",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    },
                    minLines = 8,
                    maxLines = 12,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SpotifyGreen,
                        unfocusedBorderColor = Color(0xFF333333),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = SpotifyGreen
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                )
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(SpotifyGreen)
                    .clickable {
                        onSave(textValue, selectedLang)
                        onDismiss()
                    }
                    .padding(horizontal = 18.dp, vertical = 9.dp)
            ) {
                Text("Guardar letra", style = MaterialTheme.typography.labelLarge, color = Color(0xFF0A0A0A))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = TextSecondary)
            }
        }
    )
}
