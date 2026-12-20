package com.kurtflix.tv.screens

import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.kurtflix.tv.KurtflixApp
import com.kurtflix.tv.R
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Format
import com.kurtflix.tv.data.Images
import com.kurtflix.tv.ui.player.PlayerActivity
import kotlinx.coroutines.launch

/** Full-screen page for one film or series. */
class DetailsActivity : ComponentActivity() {

    private val library get() = KurtflixApp.instance.library
    private lateinit var itemId: String

    private lateinit var backdrop: ImageView
    private lateinit var header: LinearLayout
    private lateinit var adapter: PageAdapter
    private lateinit var page: RecyclerView
    private lateinit var status: TextView

    private var item: BaseItem? = null
    private var nextEpisode: BaseItem? = null
    private var favorite = false
    private var firstResume = true

    // header views
    private val logo by lazy { ImageView(this).apply { adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_START; maxWidth = dp(340); maxHeight = dp(100) } }
    private val titleText by lazy { text(TextKind.Display, maxLines = 2) }
    private val metaRow by lazy { LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL } }
    private val tagline by lazy { text(TextKind.Body).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD } }
    private val overview by lazy { text(TextKind.Body, maxLines = 3) }
    private val cast by lazy { text(TextKind.Small) }
    private val director by lazy { text(TextKind.Small) }
    private val playButton by lazy { pillButton("Play", R.drawable.ic_play) { onPlay(fromStart = false) } }
    private val restartButton by lazy { listButton("Play from beginning", R.drawable.ic_replay) { onPlay(fromStart = true) } }
    private val episodesButton by lazy { listButton("More Episodes", R.drawable.ic_episodes) { openEpisodes() } }
    private val collectionButton by lazy { listButton("In This Collection", R.drawable.ic_episodes) { openRowPanel("In This Collection", collection) } }
    private val similarButton by lazy { listButton("More Like This", R.drawable.ic_grid) { openSimilar() } }
    private val audioButton by lazy { listButton("Audio & Subtitles", R.drawable.ic_subtitles) { openAudioSubtitles() } }
    private val listButtonView by lazy { listButton("Add to My List", R.drawable.ic_add) { toggleFavorite() } }
    private val creditsButton by lazy { listButton("Credits & More Info", R.drawable.ic_info) { openCredits() } }

    // Netflix-style sub-pages (More Like This, Audio & Subtitles, Credits) open over the page.
    private lateinit var root: FrameLayout
    private var panel: View? = null
    private var panelOpener: View? = null
    private var similar: List<BaseItem>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        itemId = intent.getStringExtra(EXTRA_ID) ?: return finish()

        root = FrameLayout(this).apply { setBackgroundColor(Palette.BG) }
        backdrop = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        root.addView(backdrop, frameLp(MATCH, MATCH))
        root.addView(View(this).apply {
            background = gradient(GradientDrawable.Orientation.LEFT_RIGHT, Palette.BG, 0xE60B0D12.toInt(), 0x330B0D12, 0x000B0D12)
        }, frameLp(MATCH, MATCH))
        root.addView(View(this).apply {
            background = gradient(GradientDrawable.Orientation.TOP_BOTTOM, 0x000B0D12, 0x000B0D12, Palette.BG)
        }, frameLp(MATCH, MATCH))

        header = buildHeader()
        adapter = PageAdapter(contentStartPx = dp(56), onOpen = { open(it) }, onPlay = {})
        page = pageList(adapter, topPaddingPx = 0)
        root.addView(page, frameLp(MATCH, MATCH))
        status = centerMessage("Loading…")
        root.addView(status, frameLp(MATCH, MATCH))
        setContentView(root)
        if (Perf.SHOW_HUD) Perf.attachHud(this)

        load(focus = true)

        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (panel != null) closePanel() else finish() }
        })
    }

    override fun onResume() {
        super.onResume()
        if (firstResume) { firstResume = false; return }
        load(focus = false) // e.g. resume position changed after watching
    }

    private fun buildHeader(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(56), dp(30), 0, dp(20))
        layoutParams = RecyclerView.LayoutParams(dp(620), WRAP)
        descendantFocusability = android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS

        val titleBox = FrameLayout(context)
        titleBox.addView(logo, frameLp(WRAP, WRAP, Gravity.BOTTOM))
        titleBox.addView(titleText, frameLp(dp(560), WRAP, Gravity.BOTTOM))
        addView(titleBox, linearLp(WRAP, WRAP))
        addView(metaRow, linearLp(WRAP, WRAP).margins(t = dp(10)))
        addView(tagline, linearLp(dp(520), WRAP).margins(t = dp(8)))
        addView(overview, linearLp(dp(520), WRAP).margins(t = dp(8)))
        addView(cast, linearLp(dp(520), WRAP).margins(t = dp(6)))
        addView(director, linearLp(dp(520), WRAP))
        // One column of actions, like Netflix: Play, then the rest as a list. Only a few
        // show at once; the list glides along as you move through it.
        val buttons = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        buttons.addView(playButton, linearLp(dp(340), WRAP).margins(b = dp(6)))
        listOf(restartButton, episodesButton, collectionButton, similarButton, audioButton, listButtonView, creditsButton).forEach {
            it.setPadding(dp(18), dp(6), dp(22), dp(6))
            (it.findViewWithTag<TextView>("label"))?.textSize = 14f
            buttons.addView(it, linearLp(dp(340), WRAP))
        }
        val window = ActionWindow(context).apply { addView(buttons) }
        addView(window, linearLp(dp(360), dp(156)).margins(t = dp(14)))
    }

    private var collection: List<BaseItem> = emptyList()

    private fun load(focus: Boolean) {
        lifecycleScope.launch {
            try {
                val loaded = library.item(itemId)
                item = loaded
                if (loaded.isCollection && collection.isEmpty())
                    collection = runCatching { library.children(loaded.id) }.getOrDefault(emptyList())
                favorite = loaded.userData?.isFavorite == true
                nextEpisode = when {
                    loaded.isSeries -> runCatching { library.nextEpisodeFor(loaded.id) }.getOrNull()
                    loaded.isCollection -> collection.let { list ->
                        list.firstOrNull { it.userData?.played != true } ?: list.firstOrNull()
                    }
                    else -> null
                }
                fillHeader(loaded)
                status.visibility = View.GONE
                if (adapter.itemCount == 0) adapter.submit(listOf(PageItem.Custom("header", header)))
                if (focus) page.postDelayed({ playButton.requestFocus() }, 60)
            } catch (e: Exception) {
                status.text = "Couldn't load: ${e.message}"
            }
        }
    }

    private fun fillHeader(it: BaseItem) {
        backdrop.load(Images.backdrop(it)) { crossfade(200) }
        titleText.text = it.name
        val logoUrl = Images.logo(it)
        if (logoUrl != null) {
            titleText.visibility = View.GONE
            logo.visibility = View.VISIBLE
            logo.load(logoUrl) { listener(onError = { _, _ -> logo.visibility = View.GONE; titleText.visibility = View.VISIBLE }) }
        } else {
            logo.visibility = View.GONE
            titleText.visibility = View.VISIBLE
        }

        metaRow.removeAllViews()
        val parts = buildList {
            it.productionYear?.let { y -> add(y.toString()) }
            it.genres.firstOrNull()?.let { g -> add(g) }
            if (it.isSeries) it.childCount?.let { c -> add(if (c == 1) "1 Season" else "$c Seasons") }
            else Format.duration(it.runTimeTicks)?.let { d -> add(d) }
        }
        metaRow.addView(text(TextKind.Meta, parts.joinToString("  •  ")))
        (Format.qualityBadges(it) + listOfNotNull(it.officialRating)).forEach { b ->
            metaRow.addView(outlineBadge(b), linearLp(WRAP, WRAP).margins(l = dp(8)))
        }
        Format.rating(it.communityRating)?.let { r ->
            metaRow.addView(text(TextKind.Meta, "★ $r").apply { setTextColor(0xFFFFD166.toInt()) }, linearLp(WRAP, WRAP).margins(l = dp(8)))
        }

        val next = nextEpisode
        val tag = when {
            it.isSeries && next != null && next.resumeTicks > 0 -> "Continue ${next.episodeLabel ?: ""}"
            it.taglines.isNotEmpty() -> it.taglines.first()
            else -> null
        }
        tagline.text = tag ?: ""
        tagline.visibility = if (tag == null) View.GONE else View.VISIBLE
        overview.text = it.overview ?: ""
        val actors = it.people.filter { p -> p.type == "Actor" }.take(4).joinToString(", ") { p -> p.name }
        val directors = it.people.filter { p -> p.type == "Director" }.take(2).joinToString(", ") { p -> p.name }
        cast.text = "Cast: $actors"
        cast.visibility = if (actors.isEmpty()) View.GONE else View.VISIBLE
        director.text = "Director: $directors"
        director.visibility = if (directors.isEmpty()) View.GONE else View.VISIBLE

        val target = playTarget()
        playButton.setButtonLabel(
            when {
                it.isSeries && next != null -> (if (next.resumeTicks > 0) "Resume " else "Play ") + (next.episodeLabel?.replace(":", ": ") ?: "")
                it.resumeTicks > 0 -> "Resume"
                else -> "Play"
            }.trim()
        )
        restartButton.visibility = if (target != null && target.resumeTicks > 0) View.VISIBLE else View.GONE
        episodesButton.visibility = if (it.isSeries) View.VISIBLE else View.GONE
        collectionButton.visibility = if (it.isCollection && collection.isNotEmpty()) View.VISIBLE else View.GONE
        similarButton.visibility = if (it.isCollection) View.GONE else View.VISIBLE
        audioButton.visibility = if (it.isCollection) View.GONE else View.VISIBLE
        updateFavoriteButton()
    }

    private fun playTarget(): BaseItem? = item?.let { if (it.isSeries || it.isCollection) nextEpisode else it }

    private fun updateFavoriteButton() {
        listButtonView.setButtonLabel(if (favorite) "In My List" else "Add to My List")
        listButtonView.findViewWithTag<ImageView>("icon")?.setImageDrawable(icon(if (favorite) R.drawable.ic_check else R.drawable.ic_add))
    }

    private fun onPlay(fromStart: Boolean) {
        playTarget()?.let { PlayerActivity.start(this, it.id, fromStart) }
    }

    private fun openEpisodes() {
        val it = item ?: return
        startActivity(EpisodesActivity.intent(this, it.id, nextEpisode?.seasonId))
    }

    private fun toggleFavorite() {
        val target = !favorite
        favorite = target
        updateFavoriteButton()
        lifecycleScope.launch {
            runCatching { library.setFavorite(itemId, target) }.onFailure {
                favorite = !target
                updateFavoriteButton()
            }
        }
    }

    // ---------------------------------------------------------------- sub-pages

    private fun openPanel(content: View, focus: View?) {
        closePanel(restore = false)
        panelOpener = currentFocus
        val layer = FrameLayout(this).apply {
            background = gradient(GradientDrawable.Orientation.LEFT_RIGHT, 0xF50B0D12.toInt(), 0xE60B0D12.toInt(), 0xB30B0D12.toInt())
            isClickable = true
        }
        layer.addView(content, frameLp(MATCH, MATCH))
        page.descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
        page.animate().alpha(0f).setDuration(150).start()      // the page text mustn't show through
        root.addView(layer, frameLp(MATCH, MATCH))
        panel = layer
        (focus ?: content).let { v -> v.post { v.requestFocus() } }
    }

    private fun closePanel(restore: Boolean = true) {
        val p = panel ?: return
        root.removeView(p)
        panel = null
        page.descendantFocusability = android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS
        page.animate().alpha(1f).setDuration(150).start()
        if (restore) (panelOpener ?: playButton).requestFocus()
    }

    private fun panelTitle(t: String) = text(TextKind.Title, t)

    /** A titled row of cards (More Like This, In This Collection). */
    private fun openRowPanel(title: String, items: List<BaseItem>) {
        if (items.isEmpty()) return
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        val small = text(TextKind.Meta, item?.name ?: "").apply { setTextColor(Palette.TEXT_DIM) }
        box.addView(small, linearLp(WRAP, WRAP).margins(l = dp(56), b = dp(4)))
        val a = PageAdapter(contentStartPx = dp(56), onOpen = { open(it) }, onPlay = {})
        val list = pageList(a, topPaddingPx = 0)
        a.submit(listOf(PageItem.Row(RowData(title, items))))
        box.addView(list, linearLp(MATCH, MATCH))
        box.setPadding(0, dp(70), 0, 0)
        openPanel(box, list)
    }

    private fun openSimilar() {
        val cached = similar
        if (cached != null) { openRowPanel("More Like This", cached); return }
        lifecycleScope.launch {
            val list = runCatching { library.similar(itemId) }.getOrDefault(emptyList())
            similar = list
            if (list.isEmpty()) openInfoPanel("More Like This", listOf("" to listOf("Nothing similar in your library yet.")))
            else openRowPanel("More Like This", list)
        }
    }

    /** Scrollable text page with sections: list of (heading, lines). */
    private fun openInfoPanel(title: String, sections: List<Pair<String, List<String>>>, columns: Boolean = false) {
        val scroll = android.widget.ScrollView(this).apply { isFocusable = true; isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(56), dp(50), dp(56), dp(50)) }
        col.addView(panelTitle(title), linearLp(WRAP, WRAP).margins(b = dp(22)))
        val body = LinearLayout(this).apply { orientation = if (columns) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL }
        sections.filter { it.second.isNotEmpty() }.forEach { (heading, lines) ->
            val sec = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            if (heading.isNotEmpty()) sec.addView(text(TextKind.RowTitle, heading), linearLp(WRAP, WRAP).margins(b = dp(8)))
            lines.forEach { l -> sec.addView(text(TextKind.Body, l, maxLines = 3).apply { textSize = 15f }, linearLp(WRAP, WRAP).margins(b = dp(5))) }
            body.addView(sec, if (columns) linearLp(dp(320), WRAP).margins(r = dp(40)) else linearLp(dp(700), WRAP).margins(b = dp(22)))
        }
        col.addView(body)
        scroll.addView(col)
        openPanel(scroll, scroll)
    }

    private fun openAudioSubtitles() {
        val it = item ?: return
        lifecycleScope.launch {
            // A series has no streams itself: look at the episode you'd play.
            val source = if (it.isSeries) nextEpisode?.let { e -> runCatching { library.item(e.id) }.getOrNull() } ?: it else it
            val streams = source.mediaSources.firstOrNull()?.mediaStreams?.takeIf { s -> s.isNotEmpty() } ?: source.mediaStreams
            fun lang(code: String?) = com.kurtflix.tv.ui.player.TrackLanguages.name(code)
            val audio = streams.filter { s -> s.type == "Audio" }.map { s ->
                val ch = when { (s.channels ?: 0) >= 8 -> " (7.1)"; (s.channels ?: 0) >= 6 -> " (5.1)"; else -> "" }
                (lang(s.language) ?: s.title ?: s.displayTitle ?: "Unknown") + (if (s.isDefault) " [Original]" else "") + ch
            }.distinct()
            val subs = streams.filter { s -> s.type == "Subtitle" }.map { s ->
                val name = lang(s.language) ?: s.title ?: s.displayTitle ?: "Unknown"
                val t = (s.title ?: "").lowercase()
                name + (if ("sdh" in t || "cc" in t) " (CC)" else "") + (if ("forced" in t) " (Forced)" else "")
            }.distinct()
            openInfoPanel(
                "Audio & Subtitles",
                listOf("Audio" to audio.ifEmpty { listOf("—") }, "Subtitles" to subs.ifEmpty { listOf("None") }),
                columns = true,
            )
        }
    }

    private fun openCredits() {
        val it = item ?: return
        fun people(type: String) = it.people.filter { p -> p.type == type }.map { p -> p.name }
        val details = buildList {
            it.productionYear?.let { y -> add("Year: $y") }
            if (it.genres.isNotEmpty()) add("Genres: " + it.genres.joinToString(", "))
            it.officialRating?.let { r -> add("Maturity rating: $r") }
            if (!it.isSeries) Format.duration(it.runTimeTicks)?.let { d -> add("Runtime: $d") }
            if (it.studios.isNotEmpty()) add("Studio: " + it.studios.joinToString(", ") { s -> s.name })
            Format.rating(it.communityRating)?.let { r -> add("Rating: ★ $r") }
        }
        openInfoPanel(
            it.name,
            listOf(
                "Cast" to people("Actor").take(30),
                "Director" to people("Director"),
                "Writers" to people("Writer"),
                "Producers" to people("Producer").take(8),
                "More Info" to details,
            ),
        )
    }

    private fun open(other: BaseItem) {
        val id = if (other.isEpisode) other.seriesId ?: other.id else other.id
        startActivity(Companion.intent(this, id))
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) Perf.keyPressed()
        return super.dispatchKeyEvent(event)
    }

    companion object {
        private const val EXTRA_ID = "id"
        fun intent(context: Context, id: String) = Intent(context, DetailsActivity::class.java).putExtra(EXTRA_ID, id)
    }
}

/**
 * Netflix's action list: a short window (3–4 actions visible) that scrolls smoothly so
 * the focused action sits at most third from the top; the ones above fade out at the edge.
 */
private class ActionWindow(context: Context) : android.widget.ScrollView(context) {
    init {
        isVerticalScrollBarEnabled = false
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(context.dp(26))
        overScrollMode = OVER_SCROLL_NEVER
        isSmoothScrollingEnabled = true
        clipToPadding = false
    }

    // We decide where to scroll ourselves (below), not the default "just enough".
    override fun computeScrollDeltaToGetChildRectOnScreen(rect: android.graphics.Rect?): Int = 0

    override fun requestChildFocus(child: View?, focused: View?) {
        super.requestChildFocus(child, focused)
        val list = getChildAt(0) as? ViewGroup ?: return
        val visible = (0 until list.childCount).map { list.getChildAt(it) }.filter { it.visibility == View.VISIBLE }
        val i = visible.indexOfFirst { it === focused || (focused != null && isAncestor(it, focused)) }
        if (i < 0) return
        val anchor = visible[maxOf(0, i - 2)].top
        val max = maxOf(0, list.height - height)
        smoothScrollTo(0, anchor.coerceIn(0, max))
    }

    private fun isAncestor(parent: View, v: View): Boolean {
        var p: Any? = v.parent
        while (p is View) { if (p === parent) return true; p = p.parent }
        return false
    }

    // Fade only at the top while scrolled, and at the bottom while more is below.
    override fun getTopFadingEdgeStrength(): Float = if (scrollY > 0) 1f else 0f
    override fun getBottomFadingEdgeStrength(): Float {
        val list = getChildAt(0) ?: return 0f
        return if (scrollY + height < list.height) 1f else 0f
    }
}
