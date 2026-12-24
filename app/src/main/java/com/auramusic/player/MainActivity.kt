package com.auramusic.player

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.auramusic.player.ui.AuraApp
import com.auramusic.player.ui.viewmodel.PlayerViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        handleExternalAudioIntent(intent)

        setContent {
            AuraApp(viewModel = viewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleExternalAudioIntent(intent)
    }

    private fun handleExternalAudioIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_VIEW -> {
                intent.data?.let { uri ->
                    viewModel.playExternalUri(uri)
                }
            }
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") == true) {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!sharedText.isNullOrBlank()) {
                        viewModel.handleSharedYouTubeText(sharedText)
                    }
                }
            }
            ACTION_SHORTCUT_PLAY_FAVORITES -> {
                viewModel.handleShortcutPlayFavorites()
            }
            ACTION_SHORTCUT_OPEN_DOWNLOADS -> {
                viewModel.handleShortcutOpenDownloads()
            }
            ACTION_SHORTCUT_DRIVING_MODE -> {
                viewModel.handleShortcutDrivingMode()
            }
            ACTION_SHORTCUT_PLAY_RESUME -> {
                viewModel.handleShortcutPlayResume()
            }
        }
    }

    companion object {
        const val ACTION_SHORTCUT_PLAY_FAVORITES = "com.auramusic.player.SHORTCUT_PLAY_FAVORITES"
        const val ACTION_SHORTCUT_OPEN_DOWNLOADS = "com.auramusic.player.SHORTCUT_OPEN_DOWNLOADS"
        const val ACTION_SHORTCUT_DRIVING_MODE = "com.auramusic.player.SHORTCUT_DRIVING_MODE"
        const val ACTION_SHORTCUT_PLAY_RESUME = "com.auramusic.player.SHORTCUT_PLAY_RESUME"
    }
}
