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

    /** What the browsing screens read from. Normally Jellyfin; tests swap in sample data. */
    lateinit var library: com.kurtflix.tv.data.Library

    /** Work that must finish even when a screen closes (e.g. "stopped at 41:12"). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this
        sessions = SessionStore(this)
        api = JellyfinApi(sessions)
        library = api
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .crossfade(200)
            .eventListener(com.kurtflix.tv.screens.Perf.imageListener)
            // OkHttp allows only 5 parallel requests per server by default; posters queue up behind each other.
            .okHttpClient {
                okhttp3.OkHttpClient.Builder()
                    .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 48; maxRequestsPerHost = 16 })
                    .build()
            }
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
