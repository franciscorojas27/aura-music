package com.auramusic.player.data.metadata

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class EmbeddedTagUpdate(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val lyricsText: String? = null,
    val coverJpegBytes: ByteArray? = null
)

data class ParsedEmbeddedTags(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val lyrics: String? = null,
    val hasCoverArt: Boolean = false
)

/**
 * Pure Kotlin ID3v2.3/v2.4 & FLAC Vorbis Comment reader and ID3v2.3 writer.
 * Zero external dependencies, R8-safe, and compatible with Android 15 Scoped Storage.
 */
object AudioFileTagTools {

    fun extractEmbeddedLyrics(context: Context, contentUri: String, filePath: String = ""): String? {
        if (filePath.isNotBlank()) {
            val file = File(filePath)
            if (file.exists() && file.canRead()) {
                runCatching { FileInputStream(file).use { return extractEmbeddedLyricsFromStream(it) } }
            }
        }
        if (contentUri.isNotBlank()) {
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(contentUri))?.use { input ->
                    return extractEmbeddedLyricsFromStream(input)
                }
            }
        }
        return null
    }

    fun extractEmbeddedLyricsFromStream(input: InputStream): String? {
        val header = ByteArray(10)
        val read = readFullyOrLess(input, header, 10)
        if (read < 4) return null

        // 1) ID3v2 (MP3 / AAC / WAV with ID3)
        if (header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()) {
            if (read < 10) return null
            val versionMajor = header[3].toInt() and 0xFF
            val flags = header[5].toInt() and 0xFF
            val tagSize = decodeSynchsafeInt(header, 6)
            if (tagSize <= 0 || tagSize > 24 * 1024 * 1024) return null
            val tagBody = ByteArray(tagSize)
            val bodyRead = readFullyOrLess(input, tagBody, tagSize)
            if (bodyRead <= 0) return null
            return parseId3TagBody(tagBody.copyOf(bodyRead), versionMajor, flags).lyrics
        }

        // 2) Native FLAC ("fLaC") Vorbis Comment block
        if (header[0] == 'f'.code.toByte() &&
            header[1] == 'L'.code.toByte() &&
            header[2] == 'a'.code.toByte() &&
            header[3] == 'C'.code.toByte()
        ) {
            val leftover = header.copyOfRange(4, read)
            val combined = SequenceInputStreamLite(leftover, input)
            return extractFlacVorbisLyrics(combined)
        }

        return null
    }

    fun readId3TagsFromFile(file: File): ParsedEmbeddedTags? {
        if (!file.exists() || !file.canRead()) return null
        return FileInputStream(file).use { input ->
            val header = ByteArray(10)
            if (readFullyOrLess(input, header, 10) < 10) return null
            if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
                return ParsedEmbeddedTags()
            }
            val versionMajor = header[3].toInt() and 0xFF
            val flags = header[5].toInt() and 0xFF
            val tagSize = decodeSynchsafeInt(header, 6)
            if (tagSize <= 0 || tagSize > 24 * 1024 * 1024) return ParsedEmbeddedTags()
            val body = ByteArray(tagSize)
            val actual = readFullyOrLess(input, body, tagSize)
            parseId3TagBody(body.copyOf(actual), versionMajor, flags)
        }
    }

    /**
     * Writes real ID3v2.3 tags (TIT2, TPE1, TALB, TYER, USLT, APIC) directly into an MP3 Uri.
     * Preserves existing APIC/USLT frames when not replaced.
     * Throws SecurityException / RecoverableSecurityException if Android Scoped Storage requires user confirmation.
     */
    fun writeMp3TagsToUri(
        context: Context,
        uri: Uri,
        update: EmbeddedTagUpdate
    ): Boolean {
        val tempIn = File.createTempFile("aura_id3_in_", ".mp3", context.cacheDir)
        val tempOut = File.createTempFile("aura_id3_out_", ".mp3", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempIn).use { out -> input.copyTo(out) }
            } ?: return false

            if (!writeMp3TagsToFile(tempIn, tempOut, update)) return false

            context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                FileOutputStream(pfd.fileDescriptor).use { out ->
                    out.channel.position(0L)
                    FileInputStream(tempOut).use { rewritten -> rewritten.copyTo(out) }
                    out.flush()
                    out.channel.truncate(tempOut.length())
                }
            } ?: return false

            return true
        } finally {
            runCatching { tempIn.delete() }
            runCatching { tempOut.delete() }
        }
    }

    fun writeMp3TagsToFile(
        sourceMp3: File,
        destMp3: File,
        update: EmbeddedTagUpdate
    ): Boolean {
        if (!sourceMp3.exists() || sourceMp3.length() < 4L) return false

        var audioOffset = 0L
        val preservedFrames = linkedMapOf<String, ByteArray>()

        FileInputStream(sourceMp3).use { input ->
            val header = ByteArray(10)
            val read = readFullyOrLess(input, header, 10)
            if (read == 10 &&
                header[0] == 'I'.code.toByte() &&
                header[1] == 'D'.code.toByte() &&
                header[2] == '3'.code.toByte()
            ) {
                val versionMajor = header[3].toInt() and 0xFF
                val tagSize = decodeSynchsafeInt(header, 6)
                if (tagSize in 1..(24 * 1024 * 1024)) {
                    audioOffset = 10L + tagSize.toLong()
                    if (versionMajor == 3) {
                        val body = ByteArray(tagSize)
                        val bodyRead = readFullyOrLess(input, body, tagSize)
                        extractRawId3v23Frames(body.copyOf(bodyRead), preservedFrames)
                    }
                }
            }
        }

        val framesOut = ByteArrayOutputStream()

        fun writeFrame(frameId: String, payload: ByteArray) {
            val idBytes = frameId.toByteArray(Charsets.US_ASCII)
            require(idBytes.size == 4)
            framesOut.write(idBytes)
            framesOut.write(
                byteArrayOf(
                    ((payload.size ushr 24) and 0xFF).toByte(),
                    ((payload.size ushr 16) and 0xFF).toByte(),
                    ((payload.size ushr 8) and 0xFF).toByte(),
                    (payload.size and 0xFF).toByte()
                )
            )
            framesOut.write(byteArrayOf(0, 0)) // Flags
            framesOut.write(payload)
        }

        val title = update.title?.trim()?.takeIf { it.isNotEmpty() }
        if (title != null) {
            writeFrame("TIT2", encodeUtf16TextFramePayload(title))
            preservedFrames.remove("TIT2")
        }

        val artist = update.artist?.trim()?.takeIf { it.isNotEmpty() }
        if (artist != null) {
            writeFrame("TPE1", encodeUtf16TextFramePayload(artist))
            preservedFrames.remove("TPE1")
        }

        val album = update.album?.trim()?.takeIf { it.isNotEmpty() }
        if (album != null) {
            writeFrame("TALB", encodeUtf16TextFramePayload(album))
            preservedFrames.remove("TALB")
        }

        if (update.year != null && update.year > 0) {
            writeFrame("TYER", encodeAsciiTextFramePayload(update.year.toString()))
            preservedFrames.remove("TYER")
        }

        if (update.trackNumber != null && update.trackNumber > 0) {
            writeFrame("TRCK", encodeAsciiTextFramePayload(update.trackNumber.toString()))
            preservedFrames.remove("TRCK")
        }

        if (update.lyricsText != null) {
            if (update.lyricsText.isNotBlank()) {
                writeFrame("USLT", encodeUsltFramePayload(update.lyricsText))
            }
            preservedFrames.remove("USLT")
        }

        if (update.coverJpegBytes != null && update.coverJpegBytes.isNotEmpty()) {
            writeFrame("APIC", encodeApicJpegPayload(update.coverJpegBytes))
            preservedFrames.remove("APIC")
        }

        // Preserve untouched standard ID3v2.3 frames (e.g. existing cover or existing USLT/TRCK)
        for ((frameId, rawPayload) in preservedFrames) {
            if (frameId.length == 4 && frameId.all { it in 'A'..'Z' || it in '0'..'9' }) {
                writeFrame(frameId, rawPayload)
            }
        }

        // Add small 256-byte padding for future fast tag edits
        framesOut.write(ByteArray(256))
        val tagPayload = framesOut.toByteArray()

        val id3Header = ByteArray(10)
        id3Header[0] = 'I'.code.toByte()
        id3Header[1] = 'D'.code.toByte()
        id3Header[2] = '3'.code.toByte()
        id3Header[3] = 3 // ID3v2.3.0
        id3Header[4] = 0
        id3Header[5] = 0
        encodeSynchsafeInt(tagPayload.size, id3Header, 6)

        FileOutputStream(destMp3).use { out ->
            out.write(id3Header)
            out.write(tagPayload)
            FileInputStream(sourceMp3).use { input ->
                var remainingSkip = audioOffset
                while (remainingSkip > 0L) {
                    val skipped = input.skip(remainingSkip)
                    if (skipped <= 0L) break
                    remainingSkip -= skipped
                }
                input.copyTo(out)
            }
        }

        return destMp3.exists() && destMp3.length() > id3Header.size
    }

    private fun parseId3TagBody(body: ByteArray, versionMajor: Int, headerFlags: Int): ParsedEmbeddedTags {
        var pos = 0
        if ((headerFlags and 0x40) != 0 && body.size >= 4) {
            val extSize = if (versionMajor == 4) decodeSynchsafeInt(body, 0) else readBigEndianInt(body, 0)
            pos += if (versionMajor == 4) extSize else (extSize + 4)
        }

        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var year: Int? = null
        var trackNumber: Int? = null
        var lyrics: String? = null
        var hasCover = false

        val headerLen = if (versionMajor == 2) 6 else 10
        while (pos + headerLen <= body.size) {
            if (body[pos].toInt() == 0) break
            val frameId: String
            val frameSize: Int
            if (versionMajor == 2) {
                frameId = String(body, pos, 3, Charsets.US_ASCII)
                frameSize = ((body[pos + 3].toInt() and 0xFF) shl 16) or
                    ((body[pos + 4].toInt() and 0xFF) shl 8) or
                    (body[pos + 5].toInt() and 0xFF)
            } else {
                frameId = String(body, pos, 4, Charsets.US_ASCII)
                frameSize = if (versionMajor == 4) {
                    decodeSynchsafeInt(body, pos + 4)
                } else {
                    readBigEndianInt(body, pos + 4)
                }
            }
            pos += headerLen
            if (frameSize <= 0 || pos + frameSize > body.size) break

            val payload = body.copyOfRange(pos, pos + frameSize)
            when (frameId) {
                "TIT2", "TT2" -> title = decodeTextPayload(payload)
                "TPE1", "TP1" -> artist = decodeTextPayload(payload)
                "TALB", "TAL" -> album = decodeTextPayload(payload)
                "TYER", "TDRC", "TYE" -> year = decodeTextPayload(payload)?.take(4)?.toIntOrNull()
                "TRCK", "TRK" -> trackNumber = decodeTextPayload(payload)?.substringBefore('/')?.trim()?.toIntOrNull()
                "USLT", "ULT" -> {
                    val parsed = decodeUsltPayload(payload)
                    if (!parsed.isNullOrBlank()) lyrics = parsed
                }
                "APIC", "PIC" -> hasCover = true
            }
            pos += frameSize
        }

        return ParsedEmbeddedTags(
            title = title,
            artist = artist,
            album = album,
            year = year,
            trackNumber = trackNumber,
            lyrics = lyrics,
            hasCoverArt = hasCover
        )
    }

    private fun extractRawId3v23Frames(body: ByteArray, out: MutableMap<String, ByteArray>) {
        var pos = 0
        while (pos + 10 <= body.size) {
            if (body[pos].toInt() == 0) break
            val frameId = String(body, pos, 4, Charsets.US_ASCII)
            val frameSize = readBigEndianInt(body, pos + 4)
            pos += 10
            if (frameSize <= 0 || pos + frameSize > body.size) break
            if (!out.containsKey(frameId)) {
                out[frameId] = body.copyOfRange(pos, pos + frameSize)
            }
            pos += frameSize
        }
    }

    private fun extractFlacVorbisLyrics(input: InputStream): String? {
        val blockHeader = ByteArray(4)
        while (true) {
            if (readFullyOrLess(input, blockHeader, 4) < 4) return null
            val isLast = (blockHeader[0].toInt() and 0x80) != 0
            val blockType = blockHeader[0].toInt() and 0x7F
            val length = ((blockHeader[1].toInt() and 0xFF) shl 16) or
                ((blockHeader[2].toInt() and 0xFF) shl 8) or
                (blockHeader[3].toInt() and 0xFF)
            if (length < 0 || length > 16 * 1024 * 1024) return null

            if (blockType == 4) {
                val block = ByteArray(length)
                if (readFullyOrLess(input, block, length) < length) return null
                return parseVorbisCommentLyrics(block)
            } else {
                var toSkip = length.toLong()
                while (toSkip > 0L) {
                    val skipped = input.skip(toSkip)
                    if (skipped <= 0L) return null
                    toSkip -= skipped
                }
            }
            if (isLast) return null
        }
    }

    internal fun parseVorbisCommentLyrics(block: ByteArray): String? {
        if (block.size < 8) return null
        val buf = ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN)
        val vendorLen = buf.int
        if (vendorLen < 0 || buf.remaining() < vendorLen + 4) return null
        buf.position(buf.position() + vendorLen)
        val count = buf.int
        if (count <= 0 || count > 10_000) return null

        var fallbackUnsynced: String? = null
        for (i in 0 until count) {
            if (buf.remaining() < 4) break
            val commentLen = buf.int
            if (commentLen <= 0 || buf.remaining() < commentLen) break
            val bytes = ByteArray(commentLen)
            buf.get(bytes)
            val entry = String(bytes, Charsets.UTF_8)
            val eqIdx = entry.indexOf('=')
            if (eqIdx > 0) {
                val key = entry.substring(0, eqIdx).trim()
                val value = entry.substring(eqIdx + 1).trim()
                if (value.isNotEmpty()) {
                    if (key.equals("LYRICS", ignoreCase = true)) return value
                    if (key.equals("UNSYNCEDLYRICS", ignoreCase = true)) fallbackUnsynced = value
                }
            }
        }
        return fallbackUnsynced
    }

    private fun encodeUtf16TextFramePayload(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(1) // UTF-16 with BOM
        out.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte()))
        out.write(text.toByteArray(Charsets.UTF_16LE))
        return out.toByteArray()
    }

    private fun encodeAsciiTextFramePayload(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0) // ISO-8859-1
        out.write(text.toByteArray(Charsets.ISO_8859_1))
        return out.toByteArray()
    }

    private fun encodeUsltFramePayload(lyrics: String, lang: String = "spa"): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(1) // UTF-16 with BOM
        val cleanLang = lang.take(3).padEnd(3, 'x').lowercase()
        out.write(cleanLang.toByteArray(Charsets.US_ASCII))
        // Empty content descriptor: BOM + UTF-16 null terminator (0x00, 0x00)
        out.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0x00))
        // Lyrics text with BOM
        out.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte()))
        out.write(lyrics.toByteArray(Charsets.UTF_16LE))
        return out.toByteArray()
    }

    private fun encodeApicJpegPayload(jpegBytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(jpegBytes.size + 32)
        out.write(0) // ISO-8859-1 descriptor encoding
        out.write("image/jpeg".toByteArray(Charsets.US_ASCII))
        out.write(0) // MIME null terminator
        out.write(3) // Picture type: 3 = Cover (front)
        out.write(0) // Empty description null terminator
        out.write(jpegBytes)
        return out.toByteArray()
    }

    private fun decodeTextPayload(payload: ByteArray): String? {
        if (payload.isEmpty()) return null
        val encoding = payload[0].toInt() and 0xFF
        val raw = payload.copyOfRange(1, payload.size)
        return decodeEncodedBytes(raw, encoding)?.trim('\u0000', ' ', '\r', '\n')
            ?.takeIf { it.isNotEmpty() }
    }

    private fun decodeUsltPayload(payload: ByteArray): String? {
        if (payload.size < 5) return null
        val encoding = payload[0].toInt() and 0xFF
        // Skip 1 byte encoding + 3 bytes language
        var idx = 4
        idx = skipNullTerminatedDescriptor(payload, idx, encoding)
        if (idx >= payload.size) return null
        val textBytes = payload.copyOfRange(idx, payload.size)
        return decodeEncodedBytes(textBytes, encoding)?.trim('\u0000', ' ')
            ?.takeIf { it.isNotBlank() }
    }

    private fun skipNullTerminatedDescriptor(bytes: ByteArray, start: Int, encoding: Int): Int {
        var i = start
        if (encoding == 1 || encoding == 2) {
            while (i + 1 < bytes.size) {
                if (bytes[i].toInt() == 0 && bytes[i + 1].toInt() == 0) {
                    return i + 2
                }
                i += 2
            }
            return bytes.size
        } else {
            while (i < bytes.size) {
                if (bytes[i].toInt() == 0) return i + 1
                i++
            }
            return bytes.size
        }
    }

    private fun decodeEncodedBytes(bytes: ByteArray, encoding: Int): String? {
        if (bytes.isEmpty()) return null
        return runCatching {
            when (encoding) {
                0 -> String(bytes, Charsets.ISO_8859_1)
                1 -> String(bytes, Charsets.UTF_16)
                2 -> String(bytes, Charsets.UTF_16BE)
                3 -> String(bytes, Charsets.UTF_8)
                else -> String(bytes, Charsets.UTF_8)
            }
        }.getOrNull()
    }

    private fun decodeSynchsafeInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)
    }

    private fun encodeSynchsafeInt(value: Int, dest: ByteArray, offset: Int) {
        dest[offset] = ((value ushr 21) and 0x7F).toByte()
        dest[offset + 1] = ((value ushr 14) and 0x7F).toByte()
        dest[offset + 2] = ((value ushr 7) and 0x7F).toByte()
        dest[offset + 3] = (value and 0x7F).toByte()
    }

    private fun readBigEndianInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun readFullyOrLess(input: InputStream, buffer: ByteArray, length: Int): Int {
        var total = 0
        while (total < length) {
            val r = input.read(buffer, total, length - total)
            if (r <= 0) break
            total += r
        }
        return total
    }

    private class SequenceInputStreamLite(
        private val prefix: ByteArray,
        private val tail: InputStream
    ) : InputStream() {
        private var idx = 0

        override fun read(): Int {
            return if (idx < prefix.size) {
                prefix[idx++].toInt() and 0xFF
            } else {
                tail.read()
            }
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (idx < prefix.size) {
                val copyCount = minOf(len, prefix.size - idx)
                System.arraycopy(prefix, idx, b, off, copyCount)
                idx += copyCount
                return copyCount
            }
            return tail.read(b, off, len)
        }

        override fun skip(n: Long): Long {
            if (n <= 0L) return 0L
            if (idx < prefix.size) {
                val fromPrefix = minOf(n, (prefix.size - idx).toLong()).toInt()
                idx += fromPrefix
                return fromPrefix.toLong()
            }
            return tail.skip(n)
        }
    }
}
