package com.kurtflix.tv.ui.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.kurtflix.tv.KurtflixApp
import com.kurtflix.tv.data.BaseItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Full-screen video player built on Media3 (ExoPlayer).
 *
 * 1. Try to play the original file directly (best quality, no server work).
 * 2. If the box can't decode it (e.g. an audio format it doesn't support),
 *    ask Jellyfin to convert it on the fly (HLS transcoding) and continue.
 * Jellyfin is told where you are every 10 s, so "Continue Watching" stays correct.
 */
class PlayerActivity : ComponentActivity() {

    private val app get() = KurtflixApp.instance
    private lateinit var playerView: PlayerView
    private lateinit var controls: PlayerControls
    private var nextEpisode: BaseItem? = null
    private var player: ExoPlayer? = null

    private var item: BaseItem? = null
    private var mediaSourceId: String? = null
    private var playSessionId = UUID.randomUUID().toString()
    private var transcoding = false
    private var reportJob: Job? = null
    private var stoppedReported = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        playerView = PlayerView(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            keepScreenOn = true
            useController = false // our own Netflix-style controls are drawn on top
            setBackgroundColor(android.graphics.Color.BLACK)
        }
        netflixSubtitles()
        controls = PlayerControls(this, onBack = { finish() }, onNext = { playNext() })
        controls.onShownChanged = { shown -> playerView.subtitleView?.setBottomPaddingFraction(if (shown) 0.27f else 0.09f) }
        controls.onSubtitleLookChanged = { netflixSubtitles() }
        setContentView(android.widget.FrameLayout(this).apply {
            addView(playerView)
            addView(controls, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        })

        val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: return finish()
        val fromStart = intent.getBooleanExtra(EXTRA_FROM_START, false)
        load(itemId, fromStart)
    }

    private fun load(itemId: String, fromStart: Boolean) {
        lifecycleScope.launch {
            try {
                val loaded = app.api.item(itemId)
                item = loaded
                mediaSourceId = loaded.mediaSources.firstOrNull()?.id ?: loaded.id
                playSessionId = UUID.randomUUID().toString()
                transcoding = false
                stoppedReported = false
                val streams = loaded.mediaSources.firstOrNull()?.mediaStreams?.takeIf { it.isNotEmpty() } ?: loaded.mediaStreams
                // Sound inside the video plus sound files next to it (e.g. Film.hr.mka).
                AudioSource.streams = streams.filter { it.type == "Audio" }
                    .sortedBy { if (it.isExternal) 1 else 0 }
                    .map { ServerAudio(it.index, it.language, it.title ?: it.displayTitle, it.channels, it.isDefault && !it.isExternal, it.isExternal) }
                AudioSource.transcodingIndex = null
                AudioSource.pendingSub = null
                AudioSource.onSwitch = { idx -> switchToTranscode(player?.currentPosition ?: 0L, idx) }
                controls.setTitles(
                    loaded.seriesName ?: loaded.name,
                    if (loaded.isEpisode) "${loaded.episodeLabel?.replace(":", ": ") ?: ""} \"${loaded.name}\"" else null,
                    com.kurtflix.tv.data.Images.logo(loaded),
                )
                nextEpisode = null
                controls.setHasNext(false)
                if (loaded.isEpisode && loaded.seriesId != null && loaded.seasonId != null) {
                    launch {
                        val eps = runCatching { app.api.episodes(loaded.seriesId, loaded.seasonId) }.getOrDefault(emptyList())
                        val i = eps.indexOfFirst { it.id == loaded.id }
                        nextEpisode = eps.getOrNull(i + 1)
                        controls.setHasNext(nextEpisode != null)
                    }
                }
                controls.setTrickplay(null, null)
                launch { loadTrickplay(loaded) }
                val startMs = if (fromStart) 0L else loaded.resumeTicks / 10_000
                startPlayback(directUrl(loaded), startMs, loaded)
            } catch (e: Exception) {
                Toast.makeText(this@PlayerActivity, "Can't play: ${e.message}", Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    // ------------------------------------------------------------ URLs

    private val session get() = app.sessions.current.value!!
    private val base get() = session.serverUrl.trimEnd('/')

    private fun directUrl(item: BaseItem): String =
        "$base/Videos/${item.id}/stream?static=true" +
            "&MediaSourceId=$mediaSourceId&DeviceId=${app.sessions.activeDeviceId}" +
            "&PlaySessionId=$playSessionId&api_key=${session.token}"

    private fun transcodeUrl(item: BaseItem, audioIndex: Int?): String =
        "$base/Videos/${item.id}/master.m3u8?MediaSourceId=$mediaSourceId" +
            (if (audioIndex != null) "&AudioStreamIndex=$audioIndex" else "") +
            "&DeviceId=${app.sessions.activeDeviceId}&PlaySessionId=$playSessionId" +
            "&VideoCodec=hevc,h264&AudioCodec=aac,ac3,eac3&TranscodingMaxAudioChannels=6" +
            "&MaxStreamingBitrate=120000000&SegmentContainer=mp4&api_key=${session.token}"

    /**
     * One subtitle look for everything, like Netflix: white, bold, soft drop shadow,
     * no box. Styling that comes inside the subtitle file (fonts, colours, boxes, sizes)
     * is ignored. Picture-based subtitles (PGS/VobSub from Blu-ray/DVD) can't be restyled.
     */
    private fun netflixSubtitles() {
        val sub = playerView.subtitleView ?: return
        SubtitleLook.apply(this, sub)
        if (!::controls.isInitialized || !controls.isShowing) sub.setBottomPaddingFraction(0.09f)
    }

    /**
     * Subtitles stored as separate files next to the video (e.g. movie.en.srt). While the
     * server converts the video, the subtitles inside the file are fetched separately too
     * (text ones; picture subtitles can't be sent this way).
     */
    private fun externalSubtitles(item: BaseItem): List<MediaItem.SubtitleConfiguration> {
        val streams = item.mediaSources.firstOrNull()?.mediaStreams ?: item.mediaStreams
        val pictureCodecs = setOf("pgssub", "pgs", "dvdsub", "dvbsub", "vobsub", "hdmv_pgs_subtitle", "dvd_subtitle")
        return streams.filter { it.type == "Subtitle" && (it.isExternal || (transcoding && it.codec?.lowercase() !in pictureCodecs)) }.map { s ->
            val url = "$base/Videos/${item.id}/$mediaSourceId/Subtitles/${s.index}/0/Stream.vtt?api_key=${session.token}"
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(url))
                .setId(if (s.isExternal) "file-${s.index}" else "emb-${s.index}")   // "file-" = a subtitle file next to the video
                .setMimeType(MimeTypes.TEXT_VTT)
                .setLanguage(s.language)
                .setLabel(s.displayTitle ?: s.title ?: s.language)
                .setSelectionFlags(if (s.isDefault || s.isForced) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        }
    }

    // ------------------------------------------------------------ playback

    private fun startPlayback(url: String, startMs: Long, item: BaseItem) {
        player?.release()
        val renderers = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        val exo = ExoPlayer.Builder(this, renderers)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        player = exo
        playerView.player = exo
        controls.player = exo
        controls.show(focusPlay = true) // visible for a few seconds at the start, like Netflix

        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMediaId(item.id)
            .apply {
                if (url.contains(".m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8)
                setSubtitleConfigurations(externalSubtitles(item))
            }
            .build()

        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (!transcoding) {
                    switchToTranscode(exo.currentPosition)
                } else {
                    Toast.makeText(this@PlayerActivity, "Playback error: ${error.errorCodeName}", Toast.LENGTH_LONG).show()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                // The file has sound, but none of its audio tracks can be decoded here → transcode.
                val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                if (!transcoding && audio.isNotEmpty() && audio.none { it.isSupported }) {
                    switchToTranscode(exo.currentPosition)
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) onEnded()
            }
        })

        exo.setMediaItem(mediaItem, startMs)
        exo.prepare()
        exo.playWhenReady = true

        lifecycleScope.launch {
            app.api.reportStart(item.id, mediaSourceId, playSessionId, startMs, playMethod())
        }
        startReporting()
    }

    private fun playMethod() = if (transcoding) "Transcode" else "DirectPlay"

    /** Play through the server (it converts what this box can't decode), keeping the position. */
    private fun switchToTranscode(positionMs: Long, audioIndex: Int? = null) {
        val it = item ?: return
        transcoding = true
        val idx = audioIndex ?: (AudioSource.streams.firstOrNull { s -> s.isDefault } ?: AudioSource.streams.firstOrNull())?.index
        AudioSource.transcodingIndex = idx ?: -1
        reportStopped()
        stoppedReported = false
        playSessionId = UUID.randomUUID().toString()
        Toast.makeText(this, "Converting on the server for this device…", Toast.LENGTH_SHORT).show()
        startPlayback(transcodeUrl(it, idx), positionMs, it)
    }

    private fun startReporting() {
        reportJob?.cancel()
        reportJob = lifecycleScope.launch {
            while (isActive) {
                delay(10_000)
                val p = player ?: continue
                val it = item ?: continue
                app.api.reportProgress(it.id, mediaSourceId, playSessionId, p.currentPosition, !p.isPlaying, playMethod())
            }
        }
    }

    private fun reportStopped() {
        if (stoppedReported) return
        val it = item ?: return
        val pos = player?.currentPosition ?: 0
        stoppedReported = true
        val sid = playSessionId
        val msid = mediaSourceId
        app.appScope.launch { app.api.reportStopped(it.id, msid, sid, pos) }
    }

    /** When an episode ends, continue with the next one. */
    private fun onEnded() {
        val current = item ?: return finish()
        reportStopped()
        if (!current.isEpisode || current.seriesId == null) return finish()
        lifecycleScope.launch {
            delay(800) // let the server mark the episode as watched
            val next = runCatching { app.api.nextEpisodeFor(current.seriesId) }.getOrNull()
            if (next != null && next.id != current.id) load(next.id, fromStart = true) else finish()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (controls.handleKey(event)) return true
        return super.dispatchKeyEvent(event)
    }

    /** Seek-preview frames (Jellyfin "trickplay"), if the server has generated them for this video. */
    private suspend fun loadTrickplay(item: BaseItem) {
        val all = app.api.trickplay(item.id)
        val bySource = all[mediaSourceId] ?: all.values.firstOrNull() ?: return
        // Smallest sheet that still looks sharp in the preview box.
        val entry = bySource.entries
            .mapNotNull { (w, info) -> w.toIntOrNull()?.let { it to info } }
            .sortedBy { it.first }
            .let { list -> list.firstOrNull { it.first >= 240 } ?: list.lastOrNull() }
            ?: return
        val (width, info) = entry
        val msid = mediaSourceId
        controls.setTrickplay(info) { tile ->
            "$base/Videos/${item.id}/Trickplay/$width/$tile.jpg?MediaSourceId=$msid&api_key=${session.token}"
        }
    }

    private fun playNext() {
        val next = nextEpisode ?: return
        reportStopped()
        load(next.id, fromStart = true)
    }

    override fun onStop() {
        super.onStop()
        reportJob?.cancel()
        reportStopped()
        player?.release()
        player = null
        finish()
    }

    companion object {
        private const val EXTRA_ITEM_ID = "item_id"
        private const val EXTRA_FROM_START = "from_start"

        fun start(context: Context, itemId: String, fromStart: Boolean = false) {
            context.startActivity(
                Intent(context, PlayerActivity::class.java)
                    .putExtra(EXTRA_ITEM_ID, itemId)
                    .putExtra(EXTRA_FROM_START, fromStart)
            )
        }
    }
}
