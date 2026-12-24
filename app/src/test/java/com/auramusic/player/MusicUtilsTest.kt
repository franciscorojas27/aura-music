package com.auramusic.player

import com.auramusic.player.data.model.AppSettings
import com.auramusic.player.data.model.AudioTechInfo
import com.auramusic.player.data.model.PersistedDownloadRecord
import com.auramusic.player.data.model.PersistedUserData
import com.auramusic.player.data.model.Song
import com.auramusic.player.data.model.formatDurationMs
import com.auramusic.player.data.model.generateWaveformSilhouette
import com.auramusic.player.data.model.shouldKeepScreenOn
import com.auramusic.player.data.repository.MusicRepository
import com.auramusic.player.download.LyricsFetcher
import com.auramusic.player.download.YouTubeSearchFetcher
import com.auramusic.player.download.YouTubeUrlParser
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.auramusic.player.playback.CompressorMode
import com.auramusic.player.playback.STUDIO_10_BANDS
import com.auramusic.player.playback.StudioEqPreset
import com.auramusic.player.playback.computeEffectiveBandGains
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicUtilsTest {

    @Test
    fun formatDurationMs_formatsMinutesAndHoursCorrectly() {
        assertEquals("0:00", formatDurationMs(0L))
        assertEquals("3:05", formatDurationMs(185_000L))
        assertEquals("1:02:09", formatDurationMs(3_729_000L))
    }

    @Test
    fun parseLrcContent_parsesSyncedAndMultiTimestampLyrics() {
        val raw = """
            [ti:Test Song]
            [00:10.50]Primera línea
            [00:20.00][01:05.25]Estribillo repetido
            [00:15.100]Segunda línea
        """.trimIndent()

        val lyrics = MusicRepository.parseLrcContent(raw)
        assertNotNull(lyrics)
        assertTrue(lyrics!!.isSynced)
        assertEquals(4, lyrics.lines.size)
        assertEquals(10_500L, lyrics.lines[0].timeMs)
        assertEquals("Primera línea", lyrics.lines[0].text)
        assertEquals(15_100L, lyrics.lines[1].timeMs)
        assertEquals(20_000L, lyrics.lines[2].timeMs)
        assertEquals(65_250L, lyrics.lines[3].timeMs)
    }

    @Test
    fun waveformSilhouette_isDeterministicAndBounded() {
        val a = generateWaveformSilhouette(seed = 42L, count = 48)
        val b = generateWaveformSilhouette(seed = 42L, count = 48)
        assertEquals(48, a.size)
        assertEquals(a, b)
        assertTrue(a.all { it in 0.18f..1.0f })
    }

    @Test
    fun audioBadge_detectsHiResFlac() {
        val song = Song(
            id = 1L,
            title = "Track",
            artist = "Artist",
            album = "Album",
            albumId = 1L,
            artistId = 1L,
            durationMs = 200_000L,
            contentUri = "",
            albumArtUri = "",
            folderName = "Music",
            folderPath = "/storage/emulated/0/Music",
            filePath = "/storage/emulated/0/Music/track.flac",
            mimeType = "audio/flac",
            sizeBytes = 35_000_000L,
            dateAddedSec = 1000L,
            year = 2025,
            trackNumber = 1
        )
        assertEquals("FLAC • HI-RES", song.audioBadge)
    }

    @Test
    fun studio10BandPresets_allHave10ValidBandsAndAscendingCutoffs() {
        assertEquals(10, STUDIO_10_BANDS.size)
        for (i in 1 until STUDIO_10_BANDS.size) {
            assertTrue(STUDIO_10_BANDS[i].cutoffFreqHz > STUDIO_10_BANDS[i - 1].cutoffFreqHz)
        }
        StudioEqPreset.entries.forEach { preset ->
            assertEquals(10, preset.gainsDb.size)
            assertTrue(preset.gainsDb.all { it in -12f..12f })
        }
    }

    @Test
    fun computeEffectiveBandGains_appliesBassAndTrebleShelvesSafely() {
        val flat = List(10) { 0f }
        val sculpted = computeEffectiveBandGains(flat, bassShelfDb = 6f, trebleShelfDb = 4f)
        assertEquals(6f, sculpted[0], 0.01f)
        assertEquals(0f, sculpted[5], 0.01f)
        assertEquals(4f, sculpted[9], 0.01f)

        val extreme = computeEffectiveBandGains(List(10) { 12f }, bassShelfDb = 9f, trebleShelfDb = 9f)
        assertTrue(extreme.all { it <= 15f })
    }

    @Test
    fun audioTechInfo_formatsHiResBadgeCleanly() {
        val info = AudioTechInfo(
            formatLabel = "FLAC",
            sampleRateHz = 96_000,
            bitrateKbps = 2840,
            channelCount = 2,
            bitDepth = 24
        )
        assertEquals("FLAC • 24-bit • 96 kHz • 2840 kbps", info.summaryBadge)

        val mp3 = AudioTechInfo(
            formatLabel = "MP3",
            sampleRateHz = 44_100,
            bitrateKbps = 320
        )
        assertEquals("MP3 • 44.1 kHz • 320 kbps", mp3.summaryBadge)
    }

    @Test
    fun proCompressorModes_andAutoEqPresets_areValid() {
        assertTrue(StudioEqPreset.entries.any { it.id == "GALAXY_BUDS" })
        assertTrue(StudioEqPreset.entries.any { it.id == "S25_SPEAKER" })
        assertTrue(CompressorMode.PUNCH.ratio > CompressorMode.STUDIO.ratio)
        assertTrue(CompressorMode.STUDIO.ratio > CompressorMode.SUBTLE.ratio)
    }

    @Test
    fun youtubeUrlParser_detectsSinglePlaylistAndSharedText() {
        val shared = "Escucha esta joya https://youtu.be/dQw4w9WgXcQ?si=abc123"
        val single = YouTubeUrlParser.parseYouTubeLink(shared)
        assertNotNull(single)
        assertEquals("https://youtu.be/dQw4w9WgXcQ?si=abc123", single!!.normalizedUrl)
        assertFalse(single.isPurePlaylist)
        assertTrue(single.hasVideoParam)

        val playlist = YouTubeUrlParser.parseYouTubeLink("https://music.youtube.com/playlist?list=PL123456")
        assertNotNull(playlist)
        assertTrue(playlist!!.isPurePlaylist)
        assertTrue(playlist.hasPlaylistParam)

        val mixed = YouTubeUrlParser.parseYouTubeLink("https://www.youtube.com/watch?v=abc12345678&list=PL999")
        assertNotNull(mixed)
        assertFalse(mixed!!.isPurePlaylist)
        assertTrue(mixed.hasVideoParam)
        assertTrue(mixed.hasPlaylistParam)

        assertNull(YouTubeUrlParser.parseYouTubeLink("https://example.com/not-youtube"))
    }

    @Test
    fun youtubeUrlParser_parsesFlatPlaylistJsonAndSkipsDeletedEntries() {
        val json = """
            {
              "_type": "playlist",
              "title": "Gym Hits 2026",
              "entries": [
                {"id": "vid11111111", "title": "Track One", "uploader": "Artist A", "duration": 215},
                {"id": "vid22222222", "title": "[Deleted video]", "uploader": null},
                {"id": "vid33333333", "title": "[Private video]"},
                {"id": "vid44444444", "title": "Track Two", "channel": "Artist B", "duration": 180, "url": "vid44444444"}
              ]
            }
        """.trimIndent()

        val parsedLink = YouTubeUrlParser.parseYouTubeLink("https://www.youtube.com/playlist?list=PL123")!!
        val preview = YouTubeUrlParser.parseFlatJsonPreview(
            rawJson = json,
            sourceUrl = parsedLink.normalizedUrl,
            parsedLink = parsedLink,
            requestedPlaylistMode = true
        )

        assertTrue(preview.isPlaylist)
        assertEquals("Gym Hits 2026", preview.playlistTitle)
        assertEquals(2, preview.tracks.size)
        assertEquals("Track One", preview.tracks[0].title)
        assertEquals("Artist A", preview.tracks[0].artist)
        assertEquals("3:35", preview.tracks[0].formattedDuration)
        assertEquals("https://www.youtube.com/watch?v=vid44444444", preview.tracks[1].videoUrl)
    }

    @Test
    fun youtubeUrlParser_sanitizesFileNamesSafely() {
        assertEquals("Artist Song Official Video", YouTubeUrlParser.sanitizeFileName("Artist: Song / Official * Video?"))
        assertEquals("AuraTrack", YouTubeUrlParser.sanitizeFileName("   ///...   "))
    }

    @Test
    fun youtubeUrlParser_parsesFastOEmbedAndPlaylistHtml() {
        val parsedSingle = YouTubeUrlParser.parseYouTubeLink("https://youtu.be/dQw4w9WgXcQ?list=PL888")!!
        assertEquals("dQw4w9WgXcQ", parsedSingle.videoId)
        assertEquals("PL888", parsedSingle.playlistId)

        val oembed = """
            {"title":"Never Gonna Give You Up","author_name":"Rick Astley","thumbnail_url":"https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"}
        """.trimIndent()
        val singlePreview = YouTubeUrlParser.parseOEmbedPreview(
            rawJson = oembed,
            videoId = "dQw4w9WgXcQ",
            sourceUrl = parsedSingle.normalizedUrl,
            parsedLink = parsedSingle
        )
        assertNotNull(singlePreview)
        assertEquals("Never Gonna Give You Up", singlePreview!!.tracks.first().title)
        assertEquals("Rick Astley", singlePreview.tracks.first().artist)
        assertTrue(singlePreview.canSwitchToPlaylist)

        val fakeHtml = """
            <html><script>var ytInitialData = {
              "metadata":{"playlistMetadataRenderer":{"title":"Night Drive"}},
              "contents":{"items":[
                {"playlistVideoRenderer":{
                  "videoId":"abc12345678",
                  "title":{"runs":[{"text":"Midnight City"}]},
                  "shortBylineText":{"runs":[{"text":"M83"}]},
                  "lengthSeconds":"243"
                }}
              ]}
            };</script></html>
        """.trimIndent()
        val parsedList = YouTubeUrlParser.parseYouTubeLink("https://www.youtube.com/playlist?list=PL999")!!
        val playlistPreview = YouTubeUrlParser.parsePlaylistHtmlPreview(
            html = fakeHtml,
            sourceUrl = parsedList.normalizedUrl,
            parsedLink = parsedList
        )
        assertNotNull(playlistPreview)
        assertTrue(playlistPreview!!.isPlaylist)
        assertEquals("Night Drive", playlistPreview.playlistTitle)
        assertEquals(1, playlistPreview.tracks.size)
        assertEquals("Midnight City", playlistPreview.tracks[0].title)
        assertEquals("M83", playlistPreview.tracks[0].artist)
        assertEquals("4:03", playlistPreview.tracks[0].formattedDuration)
    }

    @Test
    fun lyricsFetcher_cleansYoutubeMetadataAndConvertsVttToLrc() {
        val cleaned = LyricsFetcher.cleanTrackMetadata(
            rawTitle = "Bad Bunny - MONACO (Video Oficial) | Nadie Sabe",
            rawArtist = "Bad Bunny - Topic"
        )
        assertEquals("Bad Bunny", cleaned.artist)
        assertEquals("MONACO", cleaned.title)

        val vtt = """
            WEBVTT

            00:00:12.500 --> 00:00:15.000
            <i>Primera línea</i> de prueba

            00:01:05.250 --> 00:01:08.000
            Segunda línea
            en dos renglones
        """.trimIndent()
        val lrc = LyricsFetcher.convertVttOrSrtToLrc(vtt)
        assertNotNull(lrc)
        assertTrue(lrc!!.contains("[00:12.50]Primera línea de prueba"))
        assertTrue(lrc.contains("[01:05.25]Segunda línea en dos renglones"))

        assertEquals("ES", LyricsFetcher.detectLanguage("[00:10.00]Cuando te quiero todo cambia en mi corazón pero sin ti"))
        assertEquals("EN", LyricsFetcher.detectLanguage("[00:10.00]When the night is dark and you know that love is never gone"))
    }

    @Test
    fun lyricsFetcher_picksBestSyncedLrcLibCandidate() {
        val searchJson = """
            [
              {"trackName":"Blinding Lights","artistName":"The Weeknd","duration":200,"syncedLyrics":null,"plainLyrics":"Yeah I been tryna call"},
              {"trackName":"Blinding Lights","artistName":"The Weeknd","duration":201,"syncedLyrics":"[00:13.40]Yeah I've been tryna call","plainLyrics":"Yeah"}
            ]
        """.trimIndent()
        val best = LyricsFetcher.pickBestSearchCandidate(
            rawJson = searchJson,
            targetTitle = "Blinding Lights",
            targetArtist = "The Weeknd",
            durationSec = 200L
        )
        assertNotNull(best)
        assertTrue(best!!.second)
        assertEquals("[00:13.40]Yeah I've been tryna call", best.first)
    }

    @Test
    fun youtubeSearchFetcher_parsesVideoRenderersAndSkipsLives() {
        val html = """
            <html><script>var ytInitialData = {
              "contents":{"items":[
                {"videoRenderer":{
                  "videoId":"vidAAA11111",
                  "title":{"runs":[{"text":"Monaco"}]},
                  "ownerText":{"runs":[{"text":"Bad Bunny"}]},
                  "lengthText":{"simpleText":"4:27"}
                }},
                {"videoRenderer":{
                  "videoId":"vidLIVE2222",
                  "title":{"runs":[{"text":"24/7 Lo-fi Radio Live"}]},
                  "ownerText":{"runs":[{"text":"Lofi Girl"}]}
                }}
              ]}
            };</script></html>
        """.trimIndent()
        val results = YouTubeSearchFetcher.parseSearchHtml(html, limit = 10)
        assertEquals(1, results.size)
        assertEquals("vidAAA11111", results[0].id)
        assertEquals("Monaco", results[0].title)
        assertEquals("Bad Bunny", results[0].artist)
        assertEquals(267L, results[0].durationSec)
    }

    @Test
    fun persistedUserData_backupJsonRoundTripsCleanly() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val original = PersistedUserData(
            favoriteSongIds = setOf(10L, 20L),
            appSettings = AppSettings(
                defaultMp3QualityName = "VERY_GOOD_256",
                autoDownloadLyrics = true,
                preferredLyricsLanguage = "EN",
                volumeNormalizationEnabled = true,
                keepScreenOnWhilePlaying = true,
                excludedFolderPaths = setOf("/storage/emulated/0/WhatsApp")
            ),
            downloadHistory = listOf(
                PersistedDownloadRecord(
                    videoId = "abc12345678",
                    title = "Song A",
                    artist = "Artist A",
                    lyricsBadge = "LRC ES/EN"
                )
            ),
            lyricsOffsetsMs = mapOf(10L to -500L)
        )
        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<PersistedUserData>(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun shouldKeepScreenOn_respectsLyricsAndPlaybackSetting() {
        // Lyrics open always keeps screen awake
        assertTrue(shouldKeepScreenOn(isViewingLyrics = true, keepScreenOnWhilePlaying = false, isPlaying = true))
        assertTrue(shouldKeepScreenOn(isViewingLyrics = true, keepScreenOnWhilePlaying = false, isPlaying = false))

        // Setting enabled keeps screen awake while playing anywhere in the app
        assertTrue(shouldKeepScreenOn(isViewingLyrics = false, keepScreenOnWhilePlaying = true, isPlaying = true))
        assertFalse(shouldKeepScreenOn(isViewingLyrics = false, keepScreenOnWhilePlaying = true, isPlaying = false))

        // Setting disabled and not viewing lyrics allows normal screen timeout
        assertFalse(shouldKeepScreenOn(isViewingLyrics = false, keepScreenOnWhilePlaying = false, isPlaying = true))
        assertFalse(shouldKeepScreenOn(isViewingLyrics = false, keepScreenOnWhilePlaying = false, isPlaying = false))
    }
}
