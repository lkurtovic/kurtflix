package com.kurtflix.tv.screens

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.kurtflix.tv.KurtflixApp
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Format
import com.kurtflix.tv.data.Images
import com.kurtflix.tv.ui.player.PlayerActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Seasons on the left, the selected season's episodes on the right. */
class EpisodesActivity : ComponentActivity() {

    private val library get() = KurtflixApp.instance.library
    private lateinit var seriesId: String
    private var startSeasonId: String? = null

    private lateinit var seasonsColumn: LinearLayout
    private lateinit var seasonTitle: TextView
    private lateinit var episodesList: RecyclerView
    private val episodesAdapter = EpisodesAdapter { PlayerActivity.start(this, it.id) }
    private lateinit var logo: ImageView
    private lateinit var titleText: TextView
    private lateinit var meta: TextView

    private var seasons: List<BaseItem> = emptyList()
    private var selected = -1
    private var seasonJob: Job? = null
    private var didInitialFocus = false
    private var firstResume = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        seriesId = intent.getStringExtra(EXTRA_SERIES) ?: return finish()
        startSeasonId = intent.getStringExtra(EXTRA_SEASON)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Palette.BG)
        }

        // ---- left
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(56), dp(44), dp(24), 0)
        }
        logo = ImageView(this).apply { adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_START; maxWidth = dp(260); maxHeight = dp(90) }
        titleText = text(TextKind.Title, maxLines = 2)
        val titleBox = FrameLayout(this)
        titleBox.addView(logo, frameLp(WRAP, WRAP))
        titleBox.addView(titleText, frameLp(MATCH, WRAP))
        left.addView(titleBox, linearLp(MATCH, WRAP))
        meta = text(TextKind.Meta)
        left.addView(meta, linearLp(WRAP, WRAP).margins(t = dp(10)))
        seasonsColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(seasonsColumn) }, linearLp(MATCH, 0, 1f).margins(t = dp(22)))
        root.addView(left, linearLp(dp(340), MATCH))

        // ---- right
        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(44), 0, 0)
        }
        seasonTitle = text(TextKind.Title)
        right.addView(seasonTitle, linearLp(WRAP, WRAP).margins(b = dp(14)))
        episodesList = RecyclerView(this).apply {
            layoutManager = PinLayoutManager(context, RecyclerView.VERTICAL)
            adapter = episodesAdapter
            itemAnimator = null
            clipToPadding = false
            setPadding(0, 0, dp(48), dp(300))
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        right.addView(episodesList, linearLp(MATCH, MATCH))
        root.addView(right, linearLp(0, MATCH, 1f))
        setContentView(root)
        if (Perf.SHOW_HUD) Perf.attachHud(this)

        lifecycleScope.launch {
            try {
                val series = library.item(seriesId)
                titleText.text = series.name
                val logoUrl = Images.logo(series)
                if (logoUrl != null) {
                    titleText.visibility = View.GONE
                    logo.load(logoUrl) { listener(onError = { _, _ -> logo.visibility = View.GONE; titleText.visibility = View.VISIBLE }) }
                }
                seasons = library.seasons(seriesId)
                meta.text = listOfNotNull(series.productionYear?.toString(), "${seasons.size} Seasons").joinToString("  •  ")
                buildSeasonButtons()
                val idx = seasons.indexOfFirst { it.id == startSeasonId }.takeIf { it >= 0 } ?: 0
                selectSeason(idx, immediate = true)
            } catch (e: Exception) {
                seasonTitle.text = "Couldn't load: ${e.message}"
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (firstResume) { firstResume = false; return }
        // Refresh watched marks / progress after playing an episode.
        val s = seasons.getOrNull(selected) ?: return
        lifecycleScope.launch {
            runCatching { library.episodes(seriesId, s.id) }.onSuccess { episodesAdapter.submitList(it) }
        }
    }

    private fun buildSeasonButtons() {
        seasonsColumn.removeAllViews()
        seasons.forEachIndexed { i, season ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isFocusable = true
                isClickable = true
                setPadding(dp(18), dp(9), dp(18), dp(9))
                tag = i
                setOnFocusChangeListener { _, has -> if (has) selectSeason(i, immediate = false); refreshSeasonLook() }
                setOnClickListener { selectSeason(i, immediate = true) }
            }
            row.addView(text(TextKind.Button, season.name).apply {
                setTextColor(focusedColors(Palette.DARK_TEXT, Color.WHITE)); isDuplicateParentStateEnabled = true
            }, linearLp(0, WRAP, 1f))
            season.childCount?.let {
                row.addView(text(TextKind.Small, "$it episodes").apply {
                    setTextColor(focusedColors(0xFF333333.toInt(), Palette.TEXT_DIM)); isDuplicateParentStateEnabled = true
                })
            }
            seasonsColumn.addView(row, linearLp(MATCH, WRAP).margins(b = dp(4)))
        }
        refreshSeasonLook()
    }

    private fun refreshSeasonLook() {
        for (i in 0 until seasonsColumn.childCount) {
            val v = seasonsColumn.getChildAt(i)
            v.background = focusedStates(
                rounded(Color.WHITE, dp(30).toFloat()),
                if (i == selected) rounded(0x40FFFFFF, dp(30).toFloat()) else ColorDrawable(Color.TRANSPARENT),
            )
        }
    }

    private fun selectSeason(index: Int, immediate: Boolean) {
        if (index !in seasons.indices || (index == selected && episodesAdapter.itemCount > 0)) return
        selected = index
        refreshSeasonLook()
        seasonTitle.text = seasons[index].name
        seasonJob?.cancel()
        seasonJob = lifecycleScope.launch {
            if (!immediate) delay(150) // scrolling quickly through seasons doesn't spam the server
            val eps = runCatching { library.episodes(seriesId, seasons[index].id) }.getOrDefault(emptyList())
            episodesAdapter.submitList(eps) {
                episodesList.scrollToPosition(0)
                if (!didInitialFocus && eps.isNotEmpty()) {
                    didInitialFocus = true
                    val target = eps.indexOfFirst { !(it.userData?.played ?: false) }.coerceAtLeast(0)
                    (episodesList.layoutManager as PinLayoutManager).scrollToPositionWithOffset(target, 0)
                    episodesList.postDelayed({
                        episodesList.layoutManager?.findViewByPosition(target)?.requestFocus()
                    }, 80)
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) Perf.keyPressed()
        return super.dispatchKeyEvent(event)
    }

    companion object {
        private const val EXTRA_SERIES = "series"
        private const val EXTRA_SEASON = "season"
        fun intent(context: Context, seriesId: String, seasonId: String?) =
            Intent(context, EpisodesActivity::class.java).putExtra(EXTRA_SERIES, seriesId).putExtra(EXTRA_SEASON, seasonId)
    }
}

/** One episode: still on the left, title, description and length on the right. */
class EpisodesAdapter(private val onClick: (BaseItem) -> Unit) :
    ListAdapter<BaseItem, EpisodesAdapter.Holder>(object : DiffUtil.ItemCallback<BaseItem>() {
        override fun areItemsTheSame(a: BaseItem, b: BaseItem) = a.id == b.id
        override fun areContentsTheSame(a: BaseItem, b: BaseItem) = a == b
    }) {

    class Holder(
        root: LinearLayout,
        val thumb: ImageView,
        val label: TextView,
        val watched: TextView,
        val progress: View,
        val progressTrack: View,
        val title: TextView,
        val overview: TextView,
        val length: TextView,
    ) : RecyclerView.ViewHolder(root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val c = parent.context
        val root = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isClickable = true
            layoutParams = RecyclerView.LayoutParams(MATCH, WRAP).apply { bottomMargin = c.dp(16) }
        }
        val frame = FrameLayout(c).apply {
            background = ColorDrawable(Palette.SURFACE)
            roundCorners(c.dp(10).toFloat())
            isDuplicateParentStateEnabled = true
            foreground = focusedStates(
                rounded(Color.TRANSPARENT, c.dp(10).toFloat(), c.dp(3), Color.WHITE),
                ColorDrawable(Color.TRANSPARENT),
            )
        }
        val thumb = ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        frame.addView(thumb, frameLp(MATCH, MATCH))
        val label = c.text(TextKind.Meta).apply { setShadowLayer(6f, 0f, 2f, 0xCC000000.toInt()) }
        frame.addView(label, frameLp(WRAP, WRAP, Gravity.BOTTOM or Gravity.START).margins(l = c.dp(10), b = c.dp(10)))
        val watched = c.badge("✓ Watched")
        frame.addView(watched, frameLp(WRAP, WRAP, Gravity.TOP or Gravity.END).margins(t = c.dp(8), r = c.dp(8)))
        val track = View(c).apply { setBackgroundColor(0x66FFFFFF) }
        frame.addView(track, frameLp(MATCH, c.dp(4), Gravity.BOTTOM))
        val progress = View(c).apply { setBackgroundColor(Palette.ACCENT) }
        frame.addView(progress, frameLp(0, c.dp(4), Gravity.BOTTOM))
        root.addView(frame, linearLp(c.dp(240), c.dp(135)))

        val texts = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val title = c.text(TextKind.RowTitle).apply { setTextColor(focusedColors(Color.WHITE, Palette.TEXT_DIM)); isDuplicateParentStateEnabled = true }
        val overview = c.text(TextKind.Small, maxLines = 3).apply { setTextColor(focusedColors(Color.WHITE, Palette.TEXT_DIM)); isDuplicateParentStateEnabled = true }
        val length = c.text(TextKind.Small)
        texts.isDuplicateParentStateEnabled = true
        texts.addView(title)
        texts.addView(overview, linearLp(MATCH, WRAP).margins(t = c.dp(4)))
        texts.addView(length, linearLp(WRAP, WRAP).margins(t = c.dp(4)))
        root.addView(texts, linearLp(0, WRAP, 1f).margins(l = c.dp(22)))
        return Holder(root, thumb, label, watched, progress, track, title, overview, length)
    }

    override fun onBindViewHolder(h: Holder, position: Int) {
        val ep = getItem(position)
        val c = h.itemView.context
        h.thumb.load(Images.landscape(ep, 600)) { size(c.dp(240), c.dp(135)); crossfade(false) }
        h.label.text = ep.episodeLabel ?: ""
        h.title.text = ep.name
        h.overview.text = ep.overview ?: ""
        h.length.text = Format.duration(ep.runTimeTicks)?.let { "($it)" } ?: ""
        h.watched.visibility = if (ep.userData?.played == true) View.VISIBLE else View.GONE
        val p = ep.progress
        h.progressTrack.visibility = if (p > 0f) View.VISIBLE else View.GONE
        h.progress.visibility = if (p > 0f) View.VISIBLE else View.GONE
        h.progress.layoutParams = h.progress.layoutParams.apply { width = (c.dp(240) * p).toInt() }
        h.itemView.setOnClickListener { onClick(ep) }
    }
}
