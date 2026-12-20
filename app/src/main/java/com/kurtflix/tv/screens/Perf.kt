package com.kurtflix.tv.screens

import android.app.Activity
import android.graphics.Typeface
import android.os.SystemClock
import android.view.Choreographer
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import coil.EventListener
import coil.decode.DataSource
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import java.util.concurrent.ConcurrentHashMap

/**
 * Diagnostics: measures what actually makes the app feel slow on the TV box.
 *  - frames:  how smooth drawing is (fps, slowest frame)
 *  - remote:  time from a button press until the next frame (main thread busy?)
 *  - images:  how many come from the network vs memory, and how long the network takes
 *  - server:  how long the last Jellyfin API call took
 */
object Perf {
    /** Set to true to show the diagnostics box in the top-right corner again. */
    const val SHOW_HUD = false

    // images
    private val starts = ConcurrentHashMap<ImageRequest, Long>()
    @Volatile var imagesInFlight = 0
    @Volatile var imagesFromMemory = 0
    @Volatile var imagesFromDisk = 0
    @Volatile var imagesFromNetwork = 0
    @Volatile var imageErrors = 0
    private val networkTimes = ArrayDeque<Long>()
    @Volatile var slowestImageMs = 0L

    // server
    @Volatile var lastApiMs = 0L
    @Volatile var slowestApiMs = 0L

    // frames / input
    @Volatile var fps = 0
    @Volatile var worstFrameMs = 0L
    @Volatile var lastKeyToFrameMs = 0L
    @Volatile var worstKeyToFrameMs = 0L
    private var pendingKeyAt = 0L

    val imageListener = object : EventListener {
        override fun onStart(request: ImageRequest) {
            starts[request] = SystemClock.elapsedRealtime()
            imagesInFlight++
        }
        override fun onSuccess(request: ImageRequest, result: SuccessResult) = finish(request, result.dataSource)
        override fun onError(request: ImageRequest, result: ErrorResult) { imageErrors++; finish(request, null) }
        override fun onCancel(request: ImageRequest) = finish(request, null)
    }

    private fun finish(request: ImageRequest, source: DataSource?) {
        imagesInFlight = (imagesInFlight - 1).coerceAtLeast(0)
        val start = starts.remove(request) ?: return
        val ms = SystemClock.elapsedRealtime() - start
        when (source) {
            DataSource.MEMORY_CACHE, DataSource.MEMORY -> imagesFromMemory++
            DataSource.DISK -> imagesFromDisk++
            DataSource.NETWORK -> {
                imagesFromNetwork++
                synchronized(networkTimes) {
                    networkTimes.addLast(ms)
                    while (networkTimes.size > 30) networkTimes.removeFirst()
                }
                if (ms > slowestImageMs) slowestImageMs = ms
            }
            null -> {}
        }
    }

    fun avgNetworkImageMs(): Long = synchronized(networkTimes) { if (networkTimes.isEmpty()) 0 else networkTimes.sum() / networkTimes.size }

    fun api(ms: Long) {
        lastApiMs = ms
        if (ms > slowestApiMs) slowestApiMs = ms
    }

    fun keyPressed() { pendingKeyAt = SystemClock.uptimeMillis() }

    private var frames = 0
    private var windowStart = 0L
    private var lastFrameNanos = 0L
    private var worstInWindow = 0L

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val now = SystemClock.uptimeMillis()
            if (lastFrameNanos != 0L) {
                val dt = (frameTimeNanos - lastFrameNanos) / 1_000_000
                if (dt > worstInWindow) worstInWindow = dt
            }
            lastFrameNanos = frameTimeNanos
            if (pendingKeyAt != 0L) {
                lastKeyToFrameMs = now - pendingKeyAt
                if (lastKeyToFrameMs > worstKeyToFrameMs) worstKeyToFrameMs = lastKeyToFrameMs
                pendingKeyAt = 0L
            }
            frames++
            if (windowStart == 0L) windowStart = now
            if (now - windowStart >= 1000) {
                fps = frames
                worstFrameMs = worstInWindow
                frames = 0
                worstInWindow = 0
                windowStart = now
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
    private var running = false

    /** Small text box in the top-right corner of [activity], refreshed twice a second. */
    fun attachHud(activity: Activity) {
        if (android.os.Build.FINGERPRINT == "robolectric") return // not in screenshot tests
        if (!running) {
            running = true
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val hud = TextView(activity).apply {
            setTextColor(0xFFB6FFB6.toInt())
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setBackgroundColor(0xCC000000.toInt())
            setPadding(12, 8, 12, 8)
            isFocusable = false
        }
        root.addView(hud, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END))
        val tick = object : Runnable {
            override fun run() {
                hud.text = buildString {
                    append("frames  ").append(fps).append(" fps, slowest ").append(worstFrameMs).append(" ms\n")
                    append("remote  ").append(lastKeyToFrameMs).append(" ms (worst ").append(worstKeyToFrameMs).append(")\n")
                    append("images  mem ").append(imagesFromMemory).append(" disk ").append(imagesFromDisk)
                        .append(" net ").append(imagesFromNetwork).append(" err ").append(imageErrors).append("\n")
                    append("        waiting ").append(imagesInFlight).append(", net avg ").append(avgNetworkImageMs())
                        .append(" ms, max ").append(slowestImageMs).append(" ms\n")
                    append("server  last ").append(lastApiMs).append(" ms, max ").append(slowestApiMs).append(" ms")
                }
                hud.postDelayed(this, 500)
            }
        }
        hud.post(tick)
    }
}
