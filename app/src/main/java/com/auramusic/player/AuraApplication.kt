package com.auramusic.player

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.auramusic.player.data.artwork.AudioArtworkFetcher
import com.auramusic.player.data.artwork.AudioArtworkKeyer
import com.auramusic.player.data.preferences.UserLibraryStore
import com.auramusic.player.data.repository.MusicRepository
import com.auramusic.player.download.YouTubeDownloadManager
import com.auramusic.player.playback.AudioFxController
import com.auramusic.player.playback.AudioOutputMonitor
import com.auramusic.player.playback.MonoMixAudioProcessor
import com.auramusic.player.playback.RealtimeSpectrumAnalyzer
import com.auramusic.player.playback.VolumeNormalizerAudioProcessor

class AuraApplication : Application(), ImageLoaderFactory {

    val musicRepository: MusicRepository by lazy { MusicRepository(applicationContext) }
    val userLibraryStore: UserLibraryStore by lazy { UserLibraryStore(applicationContext) }
    val audioFxController: AudioFxController by lazy { AudioFxController() }
    val audioOutputMonitor: AudioOutputMonitor by lazy { AudioOutputMonitor(applicationContext) }
    val spectrumAnalyzer: RealtimeSpectrumAnalyzer by lazy { RealtimeSpectrumAnalyzer(bandCount = 32) }
    val monoMixProcessor: MonoMixAudioProcessor by lazy { MonoMixAudioProcessor() }
    val volumeNormalizerProcessor: VolumeNormalizerAudioProcessor by lazy { VolumeNormalizerAudioProcessor() }
    val downloadManager: YouTubeDownloadManager by lazy { YouTubeDownloadManager(applicationContext) }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(AudioArtworkKeyer())
                add(AudioArtworkFetcher.Factory(applicationContext))
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("aura_artwork_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .crossfade(250)
            .build()
    }
}
