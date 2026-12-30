package com.example

import android.app.Application
import com.example.network.Id3ArtworkEmbedder
import com.example.network.ItunesCoverRepository
import com.example.network.SiteScraperRepository
import com.example.network.TrackDownloadManager
import com.example.player.AudioPlayerController
import com.example.player.ListeningStatsRepository
import com.example.player.LocalAudioRepository
import com.example.player.PlaylistRepository
import com.example.theme.ThemeManager
import com.example.theme.ThemePreferences
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Простой ручной контейнер зависимостей (AppContainer).
 * Без лишней магии Dagger/Hilt — легко понять новичку.
 */
class AppContainer(application: Application) {

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val themePreferences = ThemePreferences(application)
    val themeManager = ThemeManager(application, themePreferences)
    val localAudioRepository = LocalAudioRepository(application)
    val playlistRepository = PlaylistRepository(application)
    val statsRepository = ListeningStatsRepository(application)
    val audioPlayerController = AudioPlayerController(application)
    val itunesCoverRepository = ItunesCoverRepository(okHttpClient)
    val id3ArtworkEmbedder = Id3ArtworkEmbedder(application)
    val siteScraperRepository = SiteScraperRepository(okHttpClient)

    var onLibraryRefreshRequested: (() -> Unit)? = null

    val downloadManager = TrackDownloadManager(
        context = application,
        okHttpClient = okHttpClient,
        onDownloadCompleted = { onLibraryRefreshRequested?.invoke() }
    )
}

class DotDeckApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
