package com.auramusic.player.data.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import com.auramusic.player.data.model.AudioArtworkRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class AudioArtworkKeyer : Keyer<AudioArtworkRequest> {
    override fun key(data: AudioArtworkRequest, options: Options): String {
        val customSuffix = data.customCoverPath?.let { "_c${it.hashCode()}_${File(it).lastModified()}" }.orEmpty()
        return if (data.albumId > 0L) {
            "aura_album_art_${data.albumId}_${data.songId}$customSuffix"
        } else {
            "aura_song_art_${data.contentUri}$customSuffix"
        }
    }
}

class AudioArtworkFetcher(
    private val context: Context,
    private val data: AudioArtworkRequest,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val bitmap = decodeAudioArtwork(context, data, maxDimension = 960)
            ?: throw IllegalStateException("No embedded or MediaStore artwork for ${data.songId}")

        return DrawableResult(
            drawable = BitmapDrawable(options.context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    class Factory(private val appContext: Context) : Fetcher.Factory<AudioArtworkRequest> {
        override fun create(
            data: AudioArtworkRequest,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher {
            return AudioArtworkFetcher(appContext, data, options)
        }
    }
}

suspend fun loadArtworkBitmap(
    context: Context,
    request: AudioArtworkRequest,
    maxDimension: Int = 512
): Bitmap? = withContext(Dispatchers.IO) {
    decodeAudioArtwork(context, request, maxDimension)
}

private fun decodeAudioArtwork(
    context: Context,
    request: AudioArtworkRequest,
    maxDimension: Int
): Bitmap? {
    // 0. User-selected custom cover art override
    request.customCoverPath?.takeIf { it.isNotBlank() }?.let { path ->
        val file = File(path)
        if (file.exists() && file.canRead()) {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                decodeSampledBitmapFromBytes(bytes, maxDimension)?.let { return it }
            }
        }
    }

    // 1. High-resolution embedded ID3 / Vorbis / FLAC / MP4 cover art
    if (request.contentUri.isNotBlank()) {
        val uri = Uri.parse(request.contentUri)
        val embedded = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.embeddedPicture
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()

        if (embedded != null && embedded.isNotEmpty()) {
            decodeSampledBitmapFromBytes(embedded, maxDimension)?.let { return it }
        }

        // 2. Scoped storage ContentResolver thumbnail fallback
        val thumb = runCatching {
            context.contentResolver.loadThumbnail(uri, Size(maxDimension, maxDimension), null)
        }.getOrNull()
        if (thumb != null) return thumb
    }

    // 3. Album art URI fallback
    if (request.albumArtUri.isNotBlank()) {
        val artUri = Uri.parse(request.albumArtUri)
        val thumbFromAlbum = runCatching {
            context.contentResolver.loadThumbnail(artUri, Size(maxDimension, maxDimension), null)
        }.getOrNull()
        if (thumbFromAlbum != null) return thumbFromAlbum

        val streamBytes = runCatching {
            context.contentResolver.openInputStream(artUri)?.use { it.readBytes() }
        }.getOrNull()
        if (streamBytes != null && streamBytes.isNotEmpty()) {
            decodeSampledBitmapFromBytes(streamBytes, maxDimension)?.let { return it }
        }
    }

    return null
}

private fun decodeSampledBitmapFromBytes(bytes: ByteArray, maxDimension: Int): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= maxDimension &&
            bounds.outHeight / (sampleSize * 2) >= maxDimension
        ) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }.getOrNull()
}
