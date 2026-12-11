package com.flow115.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.flow115.app.data.download.VideoDownloadManager
import com.flow115.app.data.network.Auth115Manager
import com.flow115.app.data.network.NetworkClient
import com.flow115.app.data.network.SessionStore
import com.flow115.app.data.repository.Flow115Repository
import com.flow115.app.data.update.UpdateCheckWorker
import com.flow115.app.data.update.UpdateManager
import com.flow115.app.data.update.UpdateNotifier
import com.flow115.app.player.PlayQueueHolder
import com.flow115.app.player.VideoCacheHolder

class AppContainer(application: Application) {
    val sessionStore = SessionStore(application)
    val networkClient = NetworkClient(sessionStore)
    val authManager = Auth115Manager()
    val repository = Flow115Repository(networkClient, sessionStore)
    val videoCacheHolder = VideoCacheHolder(application, networkClient)
    val playQueueHolder = PlayQueueHolder()
    val updateManager = UpdateManager(application, sessionStore)
    val videoDownloadManager = VideoDownloadManager(application, repository, networkClient)
}

class Flow115App : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        UpdateNotifier.ensureChannel(this)
        UpdateCheckWorker.enqueuePeriodic(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(container.networkClient.imageOkHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_thumb_cache"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .crossfade(200)
            .build()
    }
}
