package com.kurtflix.tv.ui.player

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import com.kurtflix.tv.R
import com.kurtflix.tv.screens.Palette
import com.kurtflix.tv.screens.TextKind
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
import com.kurtflix.tv.screens.MATCH
import com.kurtflix.tv.screens.WRAP
import java.util.Locale

/**
 * Netflix-style player controls drawn over the video:
 *  - top left: Back, Restart, Next episode (label appears under the focused one)
 *  - top right: title and episode
 *  - bottom: big round Play/Pause, time, progress bar, total time,
 *    and a row of audio / subtitle chips.
 *
 * Remote: with the controls hidden, OK pauses, Left/Right jump 10 s,
 * any other key shows the controls. Back hides them, a second Back leaves.
 */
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
    private val topButtons = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val topLabel = context.text(TextKind.Small).apply { letterSpacing = 0.12f; setTextColor(Palette.TEXT_DIM) }
    private val playButton = ImageView(context)
    private val position = context.text(TextKind.Meta)
    private val duration = context.text(TextKind.Meta)
    private val bar = SeekBarView(context)
    private val chips = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val panel = FrameLayout(context)

    private var nextButton: View? = null
    private val hideRunnable = Runnable { hide() }
    private val tickRunnable = object : Runnable {
        override fun run() {
            updateTime()
            postDelayed(this, 500)
        }
    }

    // Scrubbing: Left/Right on the bar moves a preview position, the actual seek happens when you stop.
    private var scrubTarget: Long = -1
    private val commitScrub = Runnable {
        if (scrubTarget >= 0) player?.seekTo(scrubTarget)
        scrubTarget = -1
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            refreshPlayButton()
            if (isPlaying) scheduleHide() else { removeCallbacks(hideRunnable); show() }
        }
        override fun onTracksChanged(tracks: Tracks) = rebuildChips()
    }

    init {
        isFocusable = false
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
        addView(panel, frameLp(MATCH, MATCH))

        // Shading so white text stays readable on bright video.
        panel.addView(View(context).apply {
            background = gradient(GradientDrawable.Orientation.TOP_BOTTOM, 0xB3000000.toInt(), 0x00000000, 0x00000000)
        }, frameLp(MATCH, dp(200), Gravity.TOP))
        panel.addView(View(context).apply {
            background = gradient(GradientDrawable.Orientation.BOTTOM_TOP, 0xD9000000.toInt(), 0x80000000.toInt(), 0x00000000)
        }, frameLp(MATCH, dp(260), Gravity.BOTTOM))

        // ---- top left buttons
        topButtons.addView(topButton(R.drawable.ic_arrow_back, "BACK") { onBack() })
        topButtons.addView(topButton(R.drawable.ic_replay, "RESTART") { player?.seekTo(0); player?.play() })
        nextButton = topButton(R.drawable.ic_skip_next, "NEXT EPISODE") { onNext() }.also {
            it.visibility = GONE
            topButtons.addView(it)
        }
        val topLeft = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        topLeft.addView(topButtons, linearLp(WRAP, WRAP))
        topLeft.addView(topLabel, linearLp(WRAP, WRAP).margins(l = dp(10), t = dp(4)))
        panel.addView(topLeft, frameLp(WRAP, WRAP, Gravity.TOP or Gravity.START).margins(l = dp(44), t = dp(36)))

        // ---- top right title
        val titles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        titles.addView(title)
        titles.addView(subtitle, linearLp(WRAP, WRAP).margins(t = dp(2)))
        panel.addView(titles, frameLp(dp(420), WRAP, Gravity.TOP or Gravity.END).margins(r = dp(48), t = dp(40)))

        // ---- bottom: play, time, bar, chips
        val bottom = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        playButton.apply {
            isFocusable = true
            isClickable = true
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = focusedStates(rounded(Color.WHITE, dp(30).toFloat()), rounded(0xE6FFFFFF.toInt(), dp(30).toFloat()))
            imageTintList = android.content.res.ColorStateList.valueOf(Palette.DARK_TEXT)
            setOnClickListener { togglePlay() }
            setOnFocusChangeListener { v, has -> v.animate().scaleX(if (has) 1.08f else 1f).scaleY(if (has) 1.08f else 1f).setDuration(100).start() }
        }
        bottom.addView(playButton, linearLp(dp(58), dp(58)))

        val right = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val barRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        barRow.addView(position, linearLp(WRAP, WRAP).margins(r = dp(14)))
        bar.isFocusable = true
        bar.setOnKeyListener { _, keyCode, event -> onBarKey(keyCode, event) }
        barRow.addView(bar, linearLp(0, dp(24), 1f))
        barRow.addView(duration, linearLp(WRAP, WRAP).margins(l = dp(14)))
        right.addView(barRow, linearLp(MATCH, WRAP))
        right.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(chips)
        }, linearLp(MATCH, WRAP).margins(t = dp(10), l = dp(64)))
        bottom.addView(right, linearLp(0, WRAP, 1f).margins(l = dp(20)))
        panel.addView(bottom, frameLp(MATCH, WRAP, Gravity.BOTTOM).margins(l = dp(44), r = dp(48), b = dp(30)))

        refreshPlayButton()
        hide()
    }

    // The small caption ("BACK", "RESTART"...) follows whichever top button has focus.
    private val focusWatcher = android.view.ViewTreeObserver.OnGlobalFocusChangeListener { _, now ->
        topLabel.text = if (now != null && now.parent === topButtons) now.tag as? String ?: "" else ""
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalFocusChangeListener(focusWatcher)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalFocusChangeListener(focusWatcher)
        super.onDetachedFromWindow()
    }

    fun setHasNext(hasNext: Boolean) {
        nextButton?.visibility = if (hasNext) VISIBLE else GONE
    }

    fun setTitles(main: String, secondary: String?) {
        title.text = main
        subtitle.text = secondary ?: ""
        subtitle.visibility = if (secondary.isNullOrBlank()) GONE else VISIBLE
    }

    val isShowing: Boolean get() = panel.visibility == VISIBLE

    fun show(focusPlay: Boolean = false) {
        val wasHidden = !isShowing
        panel.visibility = VISIBLE
        removeCallbacks(tickRunnable)
        post(tickRunnable)
        if (wasHidden || focusPlay || !hasFocus()) playButton.requestFocus()
        scheduleHide()
    }

    fun hide() {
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
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_BACK) {
            if (isShowing) { hide(); return true }
            return false
        }
        when (code) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                togglePlay(); show(); return true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekBy(10_000); show(); return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { seekBy(-10_000); show(); return true }
        }
        if (!isShowing) {
            when (code) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { togglePlay(); show(); }
                KeyEvent.KEYCODE_DPAD_LEFT -> { seekBy(-10_000); show(); bar.requestFocus() }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { seekBy(10_000); show(); bar.requestFocus() }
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
            background = focusedStates(rounded(0x33FFFFFF, dp(24).toFloat()), ColorDrawable(Color.TRANSPARENT))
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
        playButton.setImageDrawable(context.icon(if (player?.isPlaying == true) R.drawable.ic_pause else R.drawable.ic_play))
    }

    private fun seekBy(ms: Long) {
        val p = player ?: return
        val base = if (scrubTarget >= 0) scrubTarget else p.currentPosition
        val dur = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        scrubTarget = (base + ms).coerceIn(0, dur)
        updateTime()
        removeCallbacks(commitScrub)
        postDelayed(commitScrub, 500)
    }

    private fun onBarKey(keyCode: Int, event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { seekBy(if (event.repeatCount > 5) -30_000 else -10_000); scheduleHide(); true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { seekBy(if (event.repeatCount > 5) 30_000 else 10_000); scheduleHide(); true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { togglePlay(); true }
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
    }

    private fun format(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%02d:%02d", m, sec)
    }

    // ---------------------------------------------------------------- audio / subtitle chips

    private fun languageName(code: String?): String? {
        if (code.isNullOrBlank() || code == "und") return null
        return Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH).takeIf { it.isNotBlank() }
            ?.replaceFirstChar { it.uppercase() }
    }

    private fun rebuildChips() {
        val p = player ?: return
        val hadFocus = chips.hasFocus()
        chips.removeAllViews()
        val groups = p.currentTracks.groups
        val audio = groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val text = groups.filter { it.type == C.TRACK_TYPE_TEXT }

        // Audio tracks
        audio.forEach { g ->
            for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                val f = g.getTrackFormat(i)
                val name = languageName(f.language) ?: f.label ?: "Audio ${chips.childCount + 1}"
                val extra = when (f.channelCount) { 8 -> " 7.1"; 6 -> " 5.1"; else -> "" }
                addChip(name + extra, g.isTrackSelected(i)) {
                    p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                        .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
                        .build()
                }
            }
        }
        if (text.isNotEmpty()) {
            if (chips.childCount > 0) chips.addView(View(context).apply { setBackgroundColor(0x55FFFFFF) }, linearLp(dp(1), dp(22)).margins(l = dp(4), r = dp(12)))
            val subsOn = text.any { g -> (0 until g.length).any { g.isTrackSelected(it) } }
            addChip("Subtitles off", !subsOn) {
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            }
            text.forEach { g ->
                for (i in 0 until g.length) {
                    if (!g.isTrackSupported(i)) continue
                    val f = g.getTrackFormat(i)
                    val name = (languageName(f.language) ?: f.label ?: "Subtitles") + " subtitles"
                    addChip(name, g.isTrackSelected(i)) {
                        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
                            .build()
                    }
                }
            }
        }
        if (hadFocus) chips.getChildAt(0)?.requestFocus()
    }

    private fun addChip(label: String, selected: Boolean, onClick: () -> Unit) {
        val chip = text(TextKind.Button, (if (selected) "✓  " else "") + label).apply {
            isFocusable = true
            isClickable = true
            textSize = 13f
            setPadding(dp(16), dp(7), dp(16), dp(7))
            background = focusedStates(rounded(Color.WHITE, dp(20).toFloat()), rounded(if (selected) 0x66FFFFFF else 0x40FFFFFF, dp(20).toFloat()))
            setTextColor(focusedColors(Palette.DARK_TEXT, Color.WHITE))
            setOnClickListener { onClick() }
        }
        chips.addView(chip, linearLp(WRAP, WRAP).margins(r = dp(10)))
    }

    private fun text(kind: TextKind, value: String) = context.text(kind, value)
}

/** Thin progress line; thicker with a round knob when focused. */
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

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val h = if (isFocused) dp(6).toFloat() else dp(3).toFloat()
        val cy = height / 2f
        val w = width.toFloat()
        rect.set(0f, cy - h / 2, w, cy + h / 2)
        canvas.drawRoundRect(rect, h, h, track)
        rect.right = w * buffered
        canvas.drawRoundRect(rect, h, h, buffer)
        rect.right = w * progress
        canvas.drawRoundRect(rect, h, h, fill)
        if (isFocused) canvas.drawCircle(w * progress, cy, dp(9).toFloat(), knob)
    }
}
