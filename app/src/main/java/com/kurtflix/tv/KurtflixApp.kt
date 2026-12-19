package com.kurtflix.tv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.kurtflix.tv.data.JellyfinApi
import com.kurtflix.tv.data.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers

/**
 * The application object: one place that holds the shared pieces
 * (saved profiles, the Jellyfin client and the image cache).
 */
class KurtflixApp : Application(), ImageLoaderFactory {

    lateinit var sessions: SessionStore
        private set
    lateinit var api: JellyfinApi
        private set

    /** Work that must finish even when a screen closes (e.g. "stopped at 41:12"). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this
        sessions = SessionStore(this)
        api = JellyfinApi(sessions)
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .crossfade(250)
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.25).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("images"))
                    .maxSizeBytes(300L * 1024 * 1024)
                    .build()
            }
            .build()

    companion object {
        lateinit var instance: KurtflixApp
            private set
    }
}
