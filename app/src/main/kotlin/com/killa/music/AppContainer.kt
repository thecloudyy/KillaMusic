package com.killa.music

import android.app.Application
import com.killa.music.data.DownloadService
import com.killa.music.data.ImageCacheService
import com.killa.music.data.LibraryService
import com.killa.music.data.SettingsService
import com.killa.music.data.SleepTimerService
import com.killa.music.data.TrackActionsService
import com.killa.music.playback.PlaybackManager
import com.killa.music.ui.DialogService
import com.killa.music.util.AppPaths
import com.killa.music.util.ConnectivityMonitor
import com.killa.music.youtube.InnerTubeXYouTubeService
import com.killa.music.youtube.YouTubeService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Hand-wired dependency graph; one instance lives as long as the process. */
class AppContainer(private val application: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val paths = AppPaths(application)
    val settings = SettingsService(application)
    val connectivity = ConnectivityMonitor(application)

    /** Shared by cover images, offline downloads and Media3 streaming. */
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val youTube: YouTubeService = InnerTubeXYouTubeService(httpClient)
    val images = ImageCacheService(paths, httpClient, connectivity, appScope)
    val library = LibraryService(paths)
    val sleepTimer = SleepTimerService(appScope)
    val downloads = DownloadService(appScope, youTube, settings, paths, connectivity)
    val dialogs = DialogService(application)

    val playback: PlaybackManager by lazy {
        PlaybackManager(
            context = application,
            youTube = youTube,
            settings = settings,
            downloads = downloads,
            library = library,
            images = images,
            sleepTimer = sleepTimer,
            connectivity = connectivity,
            httpClient = httpClient,
        )
    }

    val trackActions: TrackActionsService by lazy {
        TrackActionsService(playback, library, downloads, dialogs)
    }
}
