package com.kurtflix.tv.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import coil.imageLoader
import coil.load
import coil.request.ImageRequest
import coil.size.Size
import com.kurtflix.tv.R
import com.kurtflix.tv.data.TrickplayInfo
import com.kurtflix.tv.screens.MATCH
import com.kurtflix.tv.screens.Palette
import com.kurtflix.tv.screens.TextKind
import com.kurtflix.tv.screens.WRAP
import com.kurtflix.tv.screens.dp
import com.kurtflix.tv.screens.focusedColors
import com.kurtflix.tv.screens.focusedStates
import com.kurtflix.tv.screens.frameLp
import com.kurtflix.tv.screens.gradient
import com.kurtflix.tv.screens.icon
import com.kurtflix.tv.screens.linearLp
import com.kurtflix.tv.screens.margins
import com.kurtflix.tv.screens.rounded
import com.kurtflix.tv.screens.text
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Netflix-style player controls drawn over the video:
 *  - top left: Back, Restart, Next episode (caption under the focused one)
 *  - top right: title and episode
 *  - bottom: big round Play/Pause, time, progress bar, total time,
 *    and a row of audio / subtitle chips.
 *  - while seeking: frames from the video (Jellyfin trickplay), like Netflix.
 *
 * Remote: with the controls hidden, OK pauses, Left/Right jump 10 s,
 * any other key shows the controls. Back hides them, a second Back leaves.
 */
/** Distance of the controls from the screen edges (Netflix keeps them well inside). */
private const val EDGE_L = 96
private const val EDGE_R = 104

class PlayerControls(
    context: Context,
    private val onBack: () -> Unit,
    private val onNext: () -> Unit,
) : FrameLayout(context) {

    var player: Player? = null
        set(value) {
            field?.removeListener(listener)
            field = value
            value?.addListener(listener)
            refreshPlayButton()
            rebuildChips()
        }

    private val title = context.text(TextKind.RowTitle).apply { gravity = Gravity.END }
    private val subtitle = context.text(TextKind.Meta).apply { gravity = Gravity.END; setTextColor(Palette.TEXT_DIM) }
    private val titles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
    private val topLeft = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val topButtons = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val topLabel = context.text(TextKind.Small).apply { letterSpacing = 0.12f; setTextColor(Palette.TEXT_DIM) }
    private val playButton = ImageView(context)
    private val position = context.text(TextKind.Meta)
    private val duration = context.text(TextKind.Meta)
    private val bar = SeekBarView(context)
    private val chips = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val chipsScroll = HorizontalScrollView(context)
    private val preview = PreviewStrip(context)

    // Shown while paused, like Netflix: the film's title artwork on the left.
    private val pauseInfo = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; alpha = 0f }
    private val pauseLogo = ImageView(context).apply {
        adjustViewBounds = true
        scaleType = ImageView.ScaleType.FIT_START
        maxWidth = dp(360)
        maxHeight = dp(130)
    }
    private val pauseTitle = context.text(TextKind.Display, maxLines = 2).apply { textSize = 34f }
    private val pauseSub = context.text(TextKind.RowTitle).apply { setShadowLayer(8f, 0f, 2f, 0xCC000000.toInt()) }
    private val panel = FrameLayout(context)

    private var nextButton: View? = null
    private val scope = MainScope()

    private val hideRunnable = Runnable { hide() }
    private val tickRunnable = object : Runnable {
        override fun run() {
            updateTime()
            postDelayed(this, 500)
        }
    }

    // Scrubbing: Left/Right moves a preview position; the actual seek happens when you stop pressing.
    private var scrubTarget: Long = -1
    private val commitScrub = Runnable {
        if (scrubTarget >= 0) player?.seekTo(scrubTarget)
        scrubTarget = -1
        endScrubLook()
        updateTime()
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            refreshPlayButton()
            if (isPlaying) scheduleHide() else { removeCallbacks(hideRunnable); show() }
        }
        override fun onTracksChanged(tracks: Tracks) {
            player?.let { TrackLanguages.applyPendingSub(it) }
            rebuildChips()
        }
    }

    init {
        isFocusable = false
        clipChildren = false
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
        panel.clipChildren = false
        addView(panel, frameLp(MATCH, MATCH))

        // Shading so white text stays readable on bright video.
        panel.addView(View(context).apply {
            background = gradient(GradientDrawable.Orientation.TOP_BOTTOM, 0xB3000000.toInt(), 0x00000000, 0x00000000)
        }, frameLp(MATCH, dp(200), Gravity.TOP))
        panel.addView(View(context).apply {
            background = gradient(GradientDrawable.Orientation.BOTTOM_TOP, 0xD9000000.toInt(), 0x80000000.toInt(), 0x00000000)
        }, frameLp(MATCH, dp(300), Gravity.BOTTOM))

        // ---- top left buttons
        topButtons.addView(topButton(R.drawable.ic_arrow_back, "BACK") { onBack() })
        topButtons.addView(topButton(R.drawable.ic_replay, "RESTART") { player?.seekTo(0); player?.play() })
        nextButton = topButton(R.drawable.ic_skip_next, "NEXT EPISODE") { onNext() }.also {
            it.visibility = GONE
            topButtons.addView(it)
        }
        topLeft.addView(topButtons, linearLp(WRAP, WRAP))
        topLeft.addView(topLabel, linearLp(WRAP, WRAP).margins(l = dp(10), t = dp(4)))
        panel.addView(topLeft, frameLp(WRAP, WRAP, Gravity.TOP or Gravity.START).margins(l = dp(EDGE_L - 10), t = dp(40)))

        // ---- top right title
        titles.addView(title)
        titles.addView(subtitle, linearLp(WRAP, WRAP).margins(t = dp(2)))
        panel.addView(titles, frameLp(dp(420), WRAP, Gravity.TOP or Gravity.END).margins(r = dp(EDGE_R), t = dp(44)))

        // ---- title artwork while paused
        pauseInfo.addView(pauseLogo, linearLp(WRAP, WRAP))
        pauseInfo.addView(pauseTitle, linearLp(dp(520), WRAP))
        pauseInfo.addView(pauseSub, linearLp(dp(520), WRAP).margins(t = dp(10)))
        panel.addView(pauseInfo, frameLp(WRAP, WRAP, Gravity.START or Gravity.CENTER_VERTICAL).margins(l = dp(EDGE_L), t = dp(20)))

        // ---- seek preview frames (only while seeking)
        preview.visibility = GONE
        panel.addView(preview, frameLp(MATCH, dp(200), Gravity.BOTTOM).margins(b = dp(110)))

        // ---- bottom: play, time, bar, chips
        // The play circle sits level with the time bar (like Netflix); the chips go underneath.
        val bottom = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            clipChildren = false
        }
        playButton.apply {
            isFocusable = true
            isClickable = true
            setPadding(dp(11), dp(11), dp(9), dp(11))    // big triangle, nudged right to look centred
            // A real circle, the same size focused or not: nothing can be cut off.
            background = focusedStates(
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) },
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x8CFFFFFF.toInt()) },
            )
            imageTintList = android.content.res.ColorStateList.valueOf(Palette.DARK_TEXT)
            setOnClickListener { togglePlay() }
        }
        bottom.addView(playButton, linearLp(dp(48), dp(48)))

        val right = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        val barRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; clipChildren = false }
        barRow.addView(position, linearLp(WRAP, WRAP).margins(r = dp(8)))
        bar.isFocusable = true
        bar.setOnKeyListener { _, keyCode, event -> onBarKey(keyCode, event) }
        barRow.addView(bar, linearLp(0, dp(28), 1f))
        barRow.addView(duration, linearLp(WRAP, WRAP).margins(l = dp(8)))
        right.addView(barRow, linearLp(MATCH, dp(48)))
        chipsScroll.apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(chips)
        }
        right.addView(chipsScroll, linearLp(MATCH, WRAP).margins(t = dp(4)))
        bottom.addView(right, linearLp(0, WRAP, 1f).margins(l = dp(18)))
        panel.addView(bottom, frameLp(MATCH, WRAP, Gravity.BOTTOM).margins(l = dp(EDGE_L), r = dp(EDGE_R), b = dp(30)))

        refreshPlayButton()
        hide()
    }

    // The small caption ("BACK", "RESTART"...) follows whichever top button has focus.
    private val focusWatcher = ViewTreeObserver.OnGlobalFocusChangeListener { _, now ->
        topLabel.text = if (now != null && now.parent === topButtons) now.tag as? String ?: "" else ""
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalFocusChangeListener(focusWatcher)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalFocusChangeListener(focusWatcher)
        scope.cancel()
        super.onDetachedFromWindow()
    }

    fun setHasNext(hasNext: Boolean) {
        nextButton?.visibility = if (hasNext) VISIBLE else GONE
    }

    fun setTitles(main: String, secondary: String?, logoUrl: String? = null) {
        title.text = main
        subtitle.text = secondary ?: ""
        subtitle.visibility = if (secondary.isNullOrBlank()) GONE else VISIBLE
        pauseTitle.text = main
        pauseSub.text = secondary ?: ""
        pauseSub.visibility = if (secondary.isNullOrBlank()) GONE else VISIBLE
        if (logoUrl != null) {
            pauseTitle.visibility = GONE
            pauseLogo.visibility = VISIBLE
            pauseLogo.load(logoUrl) {
                listener(onError = { _, _ -> pauseLogo.visibility = GONE; pauseTitle.visibility = VISIBLE })
            }
        } else {
            pauseLogo.visibility = GONE
            pauseTitle.visibility = VISIBLE
        }
    }

    /** The title artwork fades in while paused and out while playing or seeking. */
    private fun refreshPauseInfo() {
        val show = player?.isPlaying != true && scrubTarget < 0
        pauseInfo.animate().cancel()
        pauseInfo.animate().alpha(if (show) 1f else 0f).setDuration(if (show) 400 else 150).start()
    }

    // ---------------------------------------------------------------- trickplay

    private var trick: TrickplayInfo? = null
    private var tileUrl: ((Int) -> String)? = null
    private val tiles = LinkedHashMap<Int, Bitmap>()
    private val loadingTiles = HashSet<Int>()

    /** Seek previews from the server; null if this video has none. */
    fun setTrickplay(info: TrickplayInfo?, urlForTile: ((Int) -> String)?) {
        trick = info?.takeIf { it.thumbnailCount > 0 && it.width > 0 }
        tileUrl = urlForTile
        tiles.clear()
        loadingTiles.clear()
        preview.frameProvider = ::frameAt
        preview.aspect = trick?.let { it.width.toFloat() / it.height } ?: (16f / 9f)
    }

    /** The bitmap and the part of it that shows frame [n], loading its sheet if needed. */
    private fun frameAt(n: Int): Pair<Bitmap, Rect>? {
        val t = trick ?: return null
        if (n < 0 || n >= t.thumbnailCount) return null
        val perTile = t.tileWidth * t.tileHeight
        val tileIndex = n / perTile
        val local = n % perTile
        val bmp = tiles[tileIndex] ?: run { loadTile(tileIndex); return null }
        val scale = bmp.width.toFloat() / (t.width * t.tileWidth)
        val fw = (t.width * scale).toInt()
        val fh = (t.height * scale).toInt()
        val col = local % t.tileWidth
        val row = local / t.tileWidth
        return bmp to Rect(col * fw, row * fh, (col + 1) * fw, (row + 1) * fh)
    }

    private fun loadTile(index: Int) {
        val url = tileUrl?.invoke(index) ?: return
        if (!loadingTiles.add(index)) return
        scope.launch {
            val result = context.imageLoader.execute(
                ImageRequest.Builder(context).data(url).size(Size.ORIGINAL)
                    .allowHardware(false).bitmapConfig(Bitmap.Config.RGB_565).build()
            )
            val bmp = (result.drawable as? BitmapDrawable)?.bitmap
            loadingTiles.remove(index)
            if (bmp != null) {
                tiles[index] = bmp
                while (tiles.size > 3) tiles.remove(tiles.keys.first()) // keep memory small
                preview.invalidate()
            }
        }
    }

    private fun startScrubLook() {
        if (trick == null) return
        topLeft.visibility = INVISIBLE
        titles.visibility = INVISIBLE
        playButton.visibility = INVISIBLE
        chipsScroll.visibility = INVISIBLE
        preview.visibility = VISIBLE
        refreshPauseInfo()
    }

    private fun endScrubLook() {
        topLeft.visibility = VISIBLE
        titles.visibility = VISIBLE
        playButton.visibility = VISIBLE
        chipsScroll.visibility = VISIBLE
        preview.visibility = GONE
        refreshPauseInfo()
    }

    // ---------------------------------------------------------------- show / hide

    val isShowing: Boolean get() = panel.visibility == VISIBLE

    /** Told when the controls appear/disappear (the player lifts the subtitles above them). */
    var onShownChanged: ((Boolean) -> Unit)? = null

    fun show(focusPlay: Boolean = false) {
        val wasHidden = !isShowing
        panel.visibility = VISIBLE
        if (wasHidden) onShownChanged?.invoke(true)
        removeCallbacks(tickRunnable)
        post(tickRunnable)
        if (wasHidden || focusPlay || !hasFocus()) playButton.requestFocus()
        scheduleHide()
    }

    fun hide() {
        if (isShowing) onShownChanged?.invoke(false)
        panel.visibility = INVISIBLE
        removeCallbacks(tickRunnable)
        removeCallbacks(hideRunnable)
        topLabel.text = ""
    }

    private fun scheduleHide() {
        removeCallbacks(hideRunnable)
        if (player?.isPlaying == true) postDelayed(hideRunnable, 5000)
    }

    /** Called by the activity for every remote key. Returns true if handled here. */
    fun handleKey(event: KeyEvent): Boolean {
        handleOverlayKey(event)?.let { return it }
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_BACK) {
            if (scrubTarget >= 0) { scrubTarget = -1; removeCallbacks(commitScrub); endScrubLook(); updateTime(); return true }
            if (isShowing) { hide(); return true }
            return false
        }
        when (code) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                togglePlay(); show(); return true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { show(); bar.requestFocus(); seekBy(10_000); return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { show(); bar.requestFocus(); seekBy(-10_000); return true }
        }
        if (!isShowing) {
            when (code) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { togglePlay(); show() }
                KeyEvent.KEYCODE_DPAD_LEFT -> { show(); bar.requestFocus(); seekBy(-10_000) }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { show(); bar.requestFocus(); seekBy(10_000) }
                else -> show()
            }
            return true
        }
        scheduleHide()
        return false
    }

    // ---------------------------------------------------------------- buttons

    private fun topButton(iconRes: Int, label: String, onClick: () -> Unit): View =
        ImageView(context).apply {
            setImageDrawable(context.icon(iconRes))
            isFocusable = true
            isClickable = true
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = focusedStates(
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x40FFFFFF) },
                ColorDrawable(Color.TRANSPARENT),
            )
            imageTintList = focusedColors(Color.WHITE, 0xCCFFFFFF.toInt())
            setOnClickListener { onClick() }
            tag = label
            layoutParams = linearLp(dp(48), dp(48)).margins(r = dp(18))
        }

    private fun togglePlay() {
        val p = player ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    private fun refreshPlayButton() {
        refreshPauseInfo()
        playButton.setImageDrawable(context.icon(if (player?.isPlaying == true) R.drawable.ic_pause else R.drawable.ic_play))
    }

    private fun seekBy(ms: Long) {
        val p = player ?: return
        val base = if (scrubTarget >= 0) scrubTarget else p.currentPosition
        val dur = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        scrubTarget = (base + ms).coerceIn(0, dur)
        startScrubLook()
        updateTime()
        removeCallbacks(commitScrub)
        // With previews you look at the frames first, so wait a little longer before jumping.
        postDelayed(commitScrub, if (trick != null) 1200 else 500)
    }

    private fun onBarKey(keyCode: Int, event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { seekBy(if (event.repeatCount > 5) -30_000 else -10_000); scheduleHide(); true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { seekBy(if (event.repeatCount > 5) 30_000 else 10_000); scheduleHide(); true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (scrubTarget >= 0) { removeCallbacks(commitScrub); commitScrub.run() } else togglePlay()
                true
            }
            else -> false
        }
    }

    private fun updateTime() {
        val p = player ?: return
        val dur = p.duration.takeIf { it > 0 } ?: 0
        val pos = if (scrubTarget >= 0) scrubTarget else p.currentPosition
        position.text = format(pos)
        duration.text = format(dur)
        bar.progress = if (dur > 0) pos.toFloat() / dur else 0f
        bar.buffered = if (dur > 0) p.bufferedPosition.toFloat() / dur else 0f
        trick?.let { preview.currentFrame = (pos / it.interval).toInt() }
    }

    private fun format(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%02d:%02d", m, sec)
    }

    // ---------------------------------------------------------------- audio / subtitle chips
    //
    // Like Netflix: the bar offers a few shortcuts (original sound, with Croatian or
    // English subtitles, English/Croatian dubs), then "Other…" with every track,
    // then ⚙ for the subtitle size and look.

    /** The player re-applies SubtitleLook when the user changes it under ⚙. */
    var onSubtitleLookChanged: (() -> Unit)? = null

    private var overlay: View? = null
    private var overlayOpener: View? = null
    private var trackList: LinearLayout? = null

    private fun rebuildChips() {
        val p = player ?: return
        val focusedIndex = (0 until chips.childCount).firstOrNull { chips.getChildAt(it).isFocused }
        chips.removeAllViews()
        val presets = TrackLanguages.presets(p)
        var anyActive = false
        presets.forEach { preset ->
            val active = TrackLanguages.isActive(p, preset)
            anyActive = anyActive || active
            addChip(preset.label, active) { TrackLanguages.apply(p, preset) }
        }
        val hasChoice = TrackLanguages.audioOptions(p).size > 1 || TrackLanguages.subtitleOptions(p).isNotEmpty()
        if (hasChoice || presets.isEmpty()) {
            addChip("Other…", !anyActive && presets.isNotEmpty()) { openTrackPanel(it) }
        }
        val gear = ImageView(context).apply {
            setImageDrawable(context.icon(R.drawable.ic_settings))
            isFocusable = true
            isClickable = true
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = focusedStates(
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) },
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x40FFFFFF) },
            )
            imageTintList = focusedColors(Palette.DARK_TEXT, Color.WHITE)
            setOnClickListener { openSubtitleSettings(this) }
        }
        chips.addView(gear, linearLp(dp(36), dp(36)))
        focusedIndex?.let { chips.getChildAt(it.coerceAtMost(chips.childCount - 1))?.requestFocus() }
        if (trackList != null) fillTrackList()
    }

    private fun addChip(label: String, selected: Boolean, onClick: (View) -> Unit) {
        val chip = context.text(TextKind.Button, (if (selected) "✓  " else "") + label).apply {
            isFocusable = true
            isClickable = true
            textSize = 13f
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = focusedStates(rounded(Color.WHITE, dp(20).toFloat()), rounded(if (selected) 0x66FFFFFF else 0x40FFFFFF, dp(20).toFloat()))
            setTextColor(focusedColors(Palette.DARK_TEXT, Color.WHITE))
            setOnClickListener { onClick(it) }
        }
        chips.addView(chip, linearLp(WRAP, WRAP).margins(r = dp(10)))
    }

    // ---------------------------------------------------------------- overlays

    private fun openOverlay(view: View, opener: View) {
        closeOverlay(restore = false)
        overlayOpener = opener
        overlay = view
        hide()
        addView(view, frameLp(MATCH, MATCH))
    }

    private fun closeOverlay(restore: Boolean = true) {
        val v = overlay ?: return
        removeView(v)
        overlay = null
        trackList = null
        if (restore) {
            show()
            // The chip row may have been rebuilt meanwhile: "Other…" is second to last, ⚙ is last.
            val n = chips.childCount
            val target = if (overlayOpener is ImageView) chips.getChildAt(n - 1) else chips.getChildAt(n - 2)
            target?.requestFocus()
        }
    }

    /** Keys while a panel is open: Back closes it, everything else moves focus normally. */
    private fun handleOverlayKey(event: KeyEvent): Boolean? {
        if (overlay == null) return null
        return when (event.keyCode) {
            KeyEvent.KEYCODE_BACK -> { if (event.action == KeyEvent.ACTION_DOWN) closeOverlay(); true }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (event.action == KeyEvent.ACTION_DOWN) togglePlay(); true
            }
            else -> false
        }
    }

    /** "Other…": every subtitle and audio track, in a panel on the right. */
    private fun openTrackPanel(opener: View) {
        val root = FrameLayout(context)
        val side = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = gradient(GradientDrawable.Orientation.LEFT_RIGHT, 0xE60C0E16.toInt(), 0xF5141826.toInt())
        }
        val scroll = android.widget.ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
        }
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(56), dp(40), dp(48), dp(40)) }
        scroll.addView(list)
        side.addView(scroll, linearLp(MATCH, MATCH))
        root.addView(side, frameLp((resources.displayMetrics.widthPixels * 0.42f).toInt(), MATCH, Gravity.END))
        trackList = list
        openOverlay(root, opener)
        fillTrackList(focusSelected = true)
    }

    private fun fillTrackList(focusSelected: Boolean = false) {
        val list = trackList ?: return
        val p = player ?: return
        val focusedTag = (0 until list.childCount).map { list.getChildAt(it) }.firstOrNull { it.isFocused }?.tag
        list.removeAllViews()
        val selSub = TrackLanguages.selectedSub(p)
        var toFocus: View? = null

        list.addView(header("Subtitles"))
        val off = listRow("Off", selSub == null, "sub-off") { TrackLanguages.selectSub(p, null) }
        list.addView(off)
        if (selSub == null) toFocus = off
        TrackLanguages.subtitleOptions(p).forEachIndexed { i, s ->
            val row = listRow(s.label, s.ref.same(selSub), "sub-$i") { TrackLanguages.selectSub(p, s) }
            list.addView(row)
            if (s.ref.same(selSub)) toFocus = row
        }
        list.addView(header("Audio").apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(28) })
        TrackLanguages.audioOptions(p).forEachIndexed { i, a ->
            list.addView(listRow(a.label, TrackLanguages.isCurrent(p, a), "audio-$i") { TrackLanguages.selectAudio(p, a) })
        }
        val keep = focusedTag?.let { t -> (0 until list.childCount).map { list.getChildAt(it) }.firstOrNull { it.tag == t } }
        (keep ?: if (focusSelected) toFocus else null)?.requestFocus()
    }

    private fun header(label: String) = context.text(TextKind.Title, label).apply {
        textSize = 20f
        layoutParams = linearLp(WRAP, WRAP).margins(b = dp(10), l = dp(8))
    }

    private fun listRow(label: String, checked: Boolean, key: String, onClick: () -> Unit) =
        context.text(TextKind.Button, (if (checked) "✓   " else "      ") + label).apply {
            tag = key
            isFocusable = true
            isClickable = true
            textSize = 15f
            setPadding(dp(18), dp(9), dp(18), dp(9))
            background = focusedStates(rounded(Color.WHITE, dp(22).toFloat()), ColorDrawable(Color.TRANSPARENT))
            setTextColor(focusedColors(Palette.DARK_TEXT, Color.WHITE))
            setOnClickListener { onClick() }
            layoutParams = linearLp(MATCH, WRAP).margins(b = dp(2))
        }

    /** ⚙: subtitle size and style, with a live preview. */
    private fun openSubtitleSettings(opener: View) {
        val root = FrameLayout(context)
        root.addView(View(context).apply {
            background = gradient(GradientDrawable.Orientation.BOTTOM_TOP, 0xE6000000.toInt(), 0x99000000.toInt(), 0x00000000)
        }, frameLp(MATCH, dp(260), Gravity.BOTTOM))
        val previewText = android.widget.TextView(context).apply { text = "Your subtitles will look like this"; gravity = Gravity.CENTER }
        root.addView(previewText, frameLp(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).margins(b = dp(130)))

        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        val sizeCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val styleCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val sizeLabel = context.text(TextKind.Meta)
        val styleLabel = context.text(TextKind.Meta)
        val sizeChips = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val styleChips = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        sizeCol.addView(sizeLabel, linearLp(WRAP, WRAP).margins(b = dp(8), l = dp(4)))
        sizeCol.addView(sizeChips)
        styleCol.addView(styleLabel, linearLp(WRAP, WRAP).margins(b = dp(8), l = dp(4)))
        styleCol.addView(styleChips)
        row.addView(sizeCol)
        row.addView(styleCol, linearLp(WRAP, WRAP).margins(l = dp(40)))
        root.addView(row, frameLp(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).margins(b = dp(40)))

        val sizeSp = listOf(16f, 20f, 25f)
        fun refresh(focusSize: Int? = null, focusStyle: Int? = null) {
            val size = SubtitleLook.size(context); val style = SubtitleLook.style(context)
            sizeLabel.text = "Size: " + SubtitleLook.SIZES[size].first
            styleLabel.text = "Style: " + SubtitleLook.STYLES[style]
            SubtitleLook.preview(previewText, style, sizeSp[size])
            sizeChips.removeAllViews(); styleChips.removeAllViews()
            SubtitleLook.SIZES.forEachIndexed { i, _ ->
                val chip = lookChip(if (i == size) "✓ Aa" else "Aa", listOf(12f, 14f, 17f)[i], null) {
                    SubtitleLook.setSize(context, i); onSubtitleLookChanged?.invoke(); refresh(focusSize = i)
                }
                sizeChips.addView(chip, linearLp(WRAP, dp(38)).margins(r = dp(10)))
                if (focusSize == i) chip.requestFocus()
            }
            SubtitleLook.STYLES.forEachIndexed { i, _ ->
                val chip = lookChip(if (i == style) "✓ Aa" else "Aa", 14f, i) {
                    SubtitleLook.setStyle(context, i); onSubtitleLookChanged?.invoke(); refresh(focusStyle = i)
                }
                styleChips.addView(chip, linearLp(WRAP, dp(38)).margins(r = dp(10)))
                if (focusStyle == i) chip.requestFocus()
            }
        }
        openOverlay(root, opener)
        refresh(focusSize = SubtitleLook.size(context))
    }

    /** A pill with "Aa"; for style chips the inner text shows that style. */
    private fun lookChip(label: String, sp: Float, style: Int?, onClick: () -> Unit): View {
        val box = FrameLayout(context).apply {
            isFocusable = true
            isClickable = true
            setPadding(dp(16), 0, dp(16), 0)
            background = focusedStates(rounded(Color.WHITE, dp(19).toFloat()), rounded(0x40FFFFFF, dp(19).toFloat()))
            setOnClickListener { onClick() }
        }
        val t = android.widget.TextView(context).apply { text = label; gravity = Gravity.CENTER }
        if (style != null) {
            SubtitleLook.preview(t, style, sp)
            if (style == 0) t.setTextColor(focusedColors(Palette.DARK_TEXT, Color.WHITE))
            t.isDuplicateParentStateEnabled = true
        } else {
            t.typeface = SubtitleLook.typeface
            t.textSize = sp
            t.setTextColor(focusedColors(Palette.DARK_TEXT, Color.WHITE))
            t.isDuplicateParentStateEnabled = true
        }
        box.addView(t, frameLp(WRAP, WRAP, Gravity.CENTER))
        return box
    }
}

/**
 * Progress line. Thicker with a round knob when focused. The knob's radius is
 * kept free on both ends, so the knob is never cut off at 0:00 or at the end.
 */
class SeekBarView(context: Context) : View(context) {
    var progress = 0f
        set(value) { field = value.coerceIn(0f, 1f); invalidate() }
    var buffered = 0f
        set(value) { field = value.coerceIn(0f, 1f); invalidate() }

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF }
    private val buffer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FFFFFF.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.ACCENT }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val rect = RectF()

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val r = dp(10).toFloat()          // knob radius, also the free space at both ends
        val h = if (isFocused) dp(6).toFloat() else dp(4).toFloat()
        val cy = height / 2f
        val left = r
        val w = width - 2 * r
        rect.set(left, cy - h / 2, left + w, cy + h / 2)
        canvas.drawRoundRect(rect, h, h, track)
        rect.right = left + w * buffered
        canvas.drawRoundRect(rect, h, h, buffer)
        rect.right = left + w * progress
        canvas.drawRoundRect(rect, h, h, fill)
        if (isFocused) canvas.drawCircle(left + w * progress, cy, r, knob)
    }
}

/**
 * Seek preview like Netflix: the frame you would land on, large with a white
 * border, and the neighbouring frames dimmed beside it.
 */
class PreviewStrip(context: Context) : View(context) {
    var frameProvider: ((Int) -> Pair<Bitmap, Rect>?)? = null
    var aspect = 16f / 9f
    var currentFrame = 0
        set(value) { field = value; invalidate() }

    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint().apply { color = 0x80000000.toInt() }
    private val emptyPaint = Paint().apply { color = 0xFF1A1D24.toInt() }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = dp(3).toFloat()
    }
    private val dst = RectF()
    private val clip = Path()

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val w = h * aspect
        val gap = dp(16).toFloat()
        val radius = dp(10).toFloat()
        val centerLeft = (width - w) / 2f
        for (offset in -2..2) {
            val left = centerLeft + offset * (w + gap)
            if (left + w < 0 || left > width) continue
            dst.set(left, 0f, left + w, h)
            canvas.save()
            clip.reset()
            clip.addRoundRect(dst, radius, radius, Path.Direction.CW)
            canvas.clipPath(clip)
            val frame = frameProvider?.invoke(currentFrame + offset)
            if (frame != null) canvas.drawBitmap(frame.first, frame.second, dst, imagePaint)
            else canvas.drawRect(dst, emptyPaint)
            if (offset != 0) canvas.drawRect(dst, dimPaint)
            canvas.restore()
            if (offset == 0) {
                val inset = borderPaint.strokeWidth / 2
                dst.inset(inset, inset)
                canvas.drawRoundRect(dst, radius, radius, borderPaint)
            }
        }
    }
}
