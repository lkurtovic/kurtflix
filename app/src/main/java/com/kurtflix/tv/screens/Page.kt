package com.kurtflix.tv.screens

import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.kurtflix.tv.R
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Format
import com.kurtflix.tv.data.Images

/** One horizontal row on a page. */
data class RowData(val title: String, val items: List<BaseItem>, val continueWatching: Boolean = false)

/** What a vertical page is made of. */
sealed interface PageItem {
    /** The billboard; with more than one item it rotates through [pool]. */
    data class Hero(val item: BaseItem, val pool: List<BaseItem> = listOf(item)) : PageItem
    data class Row(val row: RowData) : PageItem
    /** A one-off view built by the screen itself (e.g. the details header). */
    class Custom(val key: String, val view: View) : PageItem
}

/**
 * The vertical list of a page: an optional billboard, custom views and rows.
 * Rows share one pool of card views, so scrolling down reuses cards instead of building new ones.
 */
class PageAdapter(
    private val contentStartPx: Int,
    private val onOpen: (BaseItem) -> Unit,
    private val onPlay: (BaseItem) -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    var items: List<PageItem> = emptyList()
        private set

    private val cardPool = RecyclerView.RecycledViewPool().apply { setMaxRecycledViews(0, 40) }
    var heroPlayButton: View? = null
        private set

    fun submit(newItems: List<PageItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    /** Replace the cards of one row in place (keeps focus and scroll position). */
    fun updateRow(title: String, newItems: List<BaseItem>) {
        val index = items.indexOfFirst { it is PageItem.Row && it.row.title == title }
        if (index < 0) return
        val old = items[index] as PageItem.Row
        items = items.toMutableList().also { it[index] = PageItem.Row(old.row.copy(items = newItems)) }
        notifyItemChanged(index, "cards")
    }

    override fun getItemCount() = items.size

    override fun getItemViewType(position: Int) = when (val it = items[position]) {
        is PageItem.Hero -> 1
        is PageItem.Row -> 2
        is PageItem.Custom -> 1000 + position
    }

    override fun getItemId(position: Int) = position.toLong()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder = when {
        viewType == 1 -> HeroHolder(HeroView(parent.context, onOpen, onPlay).apply {
            (layoutParams as RecyclerView.LayoutParams).leftMargin = contentStartPx
        }).also { heroPlayButton = it.hero.play }
        viewType == 2 -> RowHolder(RowView(parent.context, contentStartPx, cardPool, onOpen))
        else -> {
            val custom = items[viewType - 1000] as PageItem.Custom
            (custom.view.parent as? ViewGroup)?.removeView(custom.view)
            object : RecyclerView.ViewHolder(custom.view) {}
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val it = items[position]) {
            is PageItem.Hero -> (holder as HeroHolder).hero.bindPool(it.pool)
            is PageItem.Row -> (holder as RowHolder).row.bind(it.row)
            is PageItem.Custom -> {}
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: MutableList<Any>) {
        val it = items[position]
        if (payloads.contains("cards") && it is PageItem.Row && holder is RowHolder) {
            holder.row.updateCards(it.row.items)
        } else {
            onBindViewHolder(holder, position)
        }
    }

    class HeroHolder(val hero: HeroView) : RecyclerView.ViewHolder(hero)
    class RowHolder(val row: RowView) : RecyclerView.ViewHolder(row)
}

/**
 * Vertical page list. RecyclerView does its own focus search, so this is where
 * "Left" is kept inside the current row: if Left would jump to another row
 * (e.g. from the billboard's Play to a card below), [leftExit] is used instead
 * (the menu on Home).
 */
class PageRecyclerView(context: Context, private val leftExit: (() -> View?)?) : RecyclerView(context) {

    /**
     * Moving up/down between rows: the page still pins the new row instantly (so it's
     * never behind), but everything then glides the last bit into place (~0.27 s),
     * starting from where the row was on screen — smooth instead of a jump.
     */
    override fun requestChildFocus(child: View?, focused: View?) {
        val previous = focusedChild
        val before = child?.let { it.top + it.translationY }
        super.requestChildFocus(child, focused)
        if (child == null || before == null || previous == null || child === previous) return
        viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                viewTreeObserver.removeOnPreDrawListener(this)
                val dy = before - child.top
                if (kotlin.math.abs(dy) < 2f) return true
                for (i in 0 until childCount) {
                    val c = getChildAt(i)
                    c.animate().cancel()
                    c.translationY = dy
                    c.animate().translationY(0f).setDuration(270)
                        .setInterpolator(android.view.animation.DecelerateInterpolator(1.8f)).start()
                }
                return true
            }
        })
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        val next = super.focusSearch(focused, direction)
        if (direction != View.FOCUS_LEFT || focused == null || leftExit == null) return next
        if (next == null || (isInside(next) && !sameRow(focused, next))) return leftExit.invoke() ?: next
        return next
    }

    private fun isInside(v: View): Boolean {
        var p: Any? = v.parent
        while (p is View) { if (p === this) return true; p = p.parent }
        return false
    }

    private fun sameRow(a: View, b: View): Boolean {
        val ra = android.graphics.Rect().also { a.getGlobalVisibleRect(it) }
        val rb = android.graphics.Rect().also { b.getGlobalVisibleRect(it) }
        return rb.bottom > ra.top && rb.top < ra.bottom
    }
}

/** Creates the standard vertical page list used by Home, Details, etc. */
fun Context.pageList(adapter: PageAdapter, topPaddingPx: Int, leftExit: (() -> View?)? = null, pinOffsetPx: Int = 0): RecyclerView =
    PageRecyclerView(this, leftExit).apply {
        layoutManager = PinLayoutManager(context, RecyclerView.VERTICAL, pinOffsetPx)
        this.adapter = adapter
        itemAnimator = null
        clipToPadding = false
        overScrollMode = View.OVER_SCROLL_NEVER
        setPadding(0, topPaddingPx, 0, dp(420))
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        setItemViewCacheSize(4)
    }

// ---------------------------------------------------------------- row

/** Row title + horizontal cards + the focused title's details (space always reserved). */
class RowView(
    context: Context,
    private val contentStartPx: Int,
    pool: RecyclerView.RecycledViewPool,
    private val onOpen: (BaseItem) -> Unit,
) : LinearLayout(context) {

    private val title = context.text(TextKind.RowTitle)
    val cards = RowRecyclerView(context)
    private val info = LinearLayout(context).apply { orientation = VERTICAL; alpha = 0f }
    private val infoLine1 = context.text(TextKind.Meta).apply { textSize = 16f }
    private val infoLine2 = context.text(TextKind.Body, maxLines = 2).apply { textSize = 18f }
    private var data: RowData? = null
    private var adapter: CardsAdapter? = null

    init {
        orientation = VERTICAL
        layoutParams = RecyclerView.LayoutParams(MATCH, WRAP)
        addView(title, linearLp(WRAP, WRAP).margins(l = contentStartPx, b = dp(10)))
        cards.layoutManager = PinLayoutManager(context, RecyclerView.HORIZONTAL)
        cards.setRecycledViewPool(pool)
        cards.setPadding(contentStartPx, 0, dp(500), 0)
        cards.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(out: android.graphics.Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
                out.right = dp(CardSize.GAP)
            }
        })
        addView(cards, linearLp(MATCH, dp(CardSize.HEIGHT)))
        info.addView(infoLine1, linearLp(MATCH, WRAP))
        info.addView(infoLine2, linearLp(MATCH, WRAP).margins(t = dp(6)))
        addView(info, linearLp(dp(620), dp(100)).margins(l = contentStartPx, t = dp(14), b = dp(10)))
    }

    fun bind(row: RowData) {
        val sameKind = data?.continueWatching == row.continueWatching && adapter != null
        data = row
        title.text = row.title
        info.alpha = 0f
        if (!sameKind) {
            adapter = CardsAdapter(row.continueWatching, onOpen) { item, index, has -> onCardFocus(item, index, has) }
            cards.adapter = adapter
        }
        cards.resetFocusMemory()
        cards.scrollToPosition(0)
        adapter?.submitList(row.items)
        CardImages.prefetch(context, row.items.take(5))
    }

    fun updateCards(items: List<BaseItem>) {
        data = data?.copy(items = items)
        adapter?.submitList(items)
    }

    private fun onCardFocus(item: BaseItem, index: Int, has: Boolean) {
        if (has) {
            val row = data ?: return
            if (row.continueWatching) {
                infoLine1.text = if (item.isEpisode) "${item.seriesName} · ${item.episodeLabel ?: ""} ${item.name}" else item.name
                infoLine2.text = Format.timeLeft(item) ?: ""
            } else {
                infoLine1.text = Format.metaLine(item).joinToString("  •  ")
                infoLine2.text = item.overview ?: ""
            }
            info.alpha = 1f
            CardImages.prefetch(context, row.items.drop(index + 1).take(3))
        } else {
            post { if (!cards.hasFocus()) info.alpha = 0f }
        }
    }
}

// ---------------------------------------------------------------- billboard

/** The big featured card at the top of a page. */
class HeroView(
    context: Context,
    private val onOpen: (BaseItem) -> Unit,
    private val onPlay: (BaseItem) -> Unit,
) : FrameLayout(context) {

    private val backdrop = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val logo = ImageView(context).apply {
        adjustViewBounds = true
        scaleType = ImageView.ScaleType.FIT_START
        maxWidth = dp(380)
        maxHeight = dp(130)
    }
    private val titleText = context.text(TextKind.Display, maxLines = 2)
    private val meta = context.text(TextKind.Meta)
    private val overview = context.text(TextKind.Body, maxLines = 3).apply { setShadowLayer(6f, 0f, 2f, 0x99000000.toInt()) }
    val play: LinearLayout = context.pillButton("Play", R.drawable.ic_play) { current?.let(onPlay) }
    private val info = context.pillButton("More Info") { current?.let(onOpen) }
    private val badges = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private var current: BaseItem? = null

    companion object {
        /** Where trailer URLs come from (set by BrowseActivity). Empty list = no local trailer. */
        var trailerSource: (suspend (String) -> List<String>)? = null
        private const val TRAILER_DELAY_MS = 3_000L
        private val trailerCache = mutableMapOf<String, String?>()
        private const val ROTATE_MS = 10_000L
        /** Where the rotation was, so coming back to Home continues instead of restarting. */
        private var rotationIndex = 0
    }

    // ---- rotation through the billboard pool (Home: newest from Filmovi, Anime, Shows)
    private var pool: List<BaseItem> = emptyList()
    private var rotateJob: kotlinx.coroutines.Job? = null

    fun bindPool(items: List<BaseItem>) {
        if (items.isEmpty()) return
        val samePool = items.map { it.id } == pool.map { it.id }
        pool = items
        if (!samePool) rotationIndex %= items.size
        bind(items[rotationIndex % items.size])
        scheduleRotation()
    }

    private fun scheduleRotation() {
        rotateJob?.cancel()
        if (pool.size < 2) return
        val sc = scope ?: return
        rotateJob = sc.launch {
            while (true) {
                kotlinx.coroutines.delay(ROTATE_MS)
                // Wait while a trailer is playing or about to start.
                while (player != null || trailerJob?.isActive == true) kotlinx.coroutines.delay(1_000)
                if (!hasWindowFocus()) continue
                rotationIndex = (rotationIndex + 1) % pool.size
                val next = pool[rotationIndex]
                // Fade the text out, swap, fade back in; the picture crossfades.
                val text = listOf(logo, titleText, meta, overview, badges)
                text.forEach { it.animate().alpha(0f).setDuration(250).start() }
                kotlinx.coroutines.delay(260)
                bind(next)
                text.forEach { it.animate().alpha(1f).setDuration(350).start() }
            }
        }
    }

    // ---- trailer: starts 3 s after the billboard gets focus, stops as soon as focus leaves.
    private var trailerView: androidx.media3.ui.PlayerView? = null
    private var player: androidx.media3.exoplayer.ExoPlayer? = null
    private var scope: kotlinx.coroutines.CoroutineScope? = null
    private var trailerJob: kotlinx.coroutines.Job? = null
    private val focusWatcher = android.view.ViewTreeObserver.OnGlobalFocusChangeListener { _, now ->
        if (hasFocusInside(now)) scheduleTrailer() else stopTrailer()
    }

    private fun hasFocusInside(v: View? = findFocus()): Boolean {
        var p: View? = v
        while (p != null) {
            if (p === this) return true
            p = p.parent as? View
        }
        return false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = kotlinx.coroutines.MainScope()
        viewTreeObserver.addOnGlobalFocusChangeListener(focusWatcher)
        scheduleRotation()
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalFocusChangeListener(focusWatcher)
        stopTrailer(fade = false)
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) stopTrailer(fade = false) else if (hasFocusInside()) scheduleTrailer()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) stopTrailer(fade = false) else if (hasFocusInside()) scheduleTrailer()
    }

    private fun scheduleTrailer() {
        if (trailerJob?.isActive == true || player != null) return
        val item = current ?: return
        val source = trailerSource ?: return
        val sc = scope ?: return
        trailerJob = sc.launch {
            kotlinx.coroutines.delay(TRAILER_DELAY_MS)
            val url = if (trailerCache.containsKey(item.id)) trailerCache[item.id]
            else runCatching { source(item.id).firstOrNull() }.getOrNull().also { trailerCache[item.id] = it }
            if (url != null && current?.id == item.id && hasFocusInside() && hasWindowFocus()) startTrailer(url)
        }
    }

    private fun startTrailer(url: String) {
        val view = trailerView ?: (android.view.LayoutInflater.from(context)
            .inflate(R.layout.hero_trailer, this, false) as androidx.media3.ui.PlayerView).also {
            addView(it, 1, frameLp(MATCH, MATCH))   // above the still image, under the shading
            trailerView = it
        }
        val selector = androidx.media3.exoplayer.trackselection.DefaultTrackSelector(context).apply {
            parameters = buildUponParameters().setMaxVideoSize(1920, 1080).build()
        }
        val p = androidx.media3.exoplayer.ExoPlayer.Builder(context).setTrackSelector(selector).build()
        player = p
        view.player = p
        p.addListener(object : androidx.media3.common.Player.Listener {
            override fun onRenderedFirstFrame() {
                view.animate().alpha(1f).setDuration(700).start()
                overview.animate().alpha(0f).setDuration(500).start()
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == androidx.media3.common.Player.STATE_ENDED) stopTrailer()
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                stopTrailer(fade = false)
            }
        })
        p.setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
        p.prepare()
        p.playWhenReady = true
    }

    private fun stopTrailer(fade: Boolean = true) {
        trailerJob?.cancel()
        trailerJob = null
        val p = player ?: return
        player = null
        val view = trailerView
        overview.animate().alpha(1f).setDuration(300).start()
        if (fade && view != null) {
            p.volume = 0f
            view.animate().alpha(0f).setDuration(500).withEndAction {
                view.player = null
                p.release()
            }.start()
        } else {
            view?.animate()?.cancel()
            view?.alpha = 0f
            view?.player = null
            p.release()
        }
    }

    init {
        // Netflix-sized: ~70% of the screen high, from the menu almost to the right edge.
        layoutParams = RecyclerView.LayoutParams(MATCH, dp(386)).apply { rightMargin = dp(18); bottomMargin = dp(28) }
        background = ColorDrawable(Palette.SURFACE)
        roundCorners(dp(22).toFloat())
        foreground = rounded(Color.TRANSPARENT, dp(22).toFloat(), dp(1), 0x55FFFFFF)
        descendantFocusability = FOCUS_AFTER_DESCENDANTS

        addView(backdrop, frameLp(MATCH, MATCH))
        addView(View(context).apply {
            background = gradient(GradientDrawable.Orientation.LEFT_RIGHT, 0xE6000000.toInt(), 0x80000000.toInt(), 0x00000000)
        }, frameLp(MATCH, MATCH))
        addView(View(context).apply {
            background = gradient(GradientDrawable.Orientation.TOP_BOTTOM, 0x00000000, 0x00000000, 0x99000000.toInt())
        }, frameLp(MATCH, MATCH))

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), 0, 0, dp(26))
        }
        val titleBox = FrameLayout(context)
        titleBox.addView(logo, frameLp(WRAP, WRAP, Gravity.BOTTOM))
        titleBox.addView(titleText, frameLp(dp(560), WRAP, Gravity.BOTTOM))
        column.addView(titleBox, linearLp(WRAP, WRAP))
        column.addView(meta, linearLp(WRAP, WRAP).margins(t = dp(14)))
        column.addView(overview, linearLp(dp(470), WRAP).margins(t = dp(8)))
        val buttons = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(play, linearLp(WRAP, WRAP).margins(r = dp(12)))
        buttons.addView(info, linearLp(WRAP, WRAP))
        column.addView(buttons, linearLp(WRAP, WRAP).margins(t = dp(18)))
        addView(column, frameLp(WRAP, WRAP, Gravity.BOTTOM or Gravity.START))

        addView(badges, frameLp(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).margins(r = dp(22), b = dp(30)))
    }

    fun bind(item: BaseItem) {
        if (current?.id != item.id) stopTrailer(fade = false)
        current = item
        if (hasFocusInside()) scheduleTrailer()
        backdrop.load(Images.backdrop(item)) {
            crossfade(600)
            placeholder(backdrop.drawable)   // crossfade from the previous picture
        }
        // Warm up the next picture so the swap is instant.
        if (pool.size > 1) pool[(rotationIndex + 1) % pool.size].let { next ->
            Images.backdrop(next)?.let { url ->
                coil.Coil.imageLoader(context).enqueue(coil.request.ImageRequest.Builder(context).data(url).build())
            }
        }
        val logoUrl = Images.logo(item)
        titleText.text = item.name
        if (logoUrl != null) {
            titleText.visibility = GONE
            logo.visibility = VISIBLE
            logo.load(logoUrl) {
                listener(onError = { _, _ -> logo.visibility = GONE; titleText.visibility = VISIBLE })
            }
        } else {
            logo.visibility = GONE
            titleText.visibility = VISIBLE
        }
        meta.text = Format.metaLine(item).joinToString("  •  ")
        overview.text = item.overview ?: ""
        overview.visibility = if (item.overview.isNullOrBlank()) GONE else VISIBLE
        play.setButtonLabel(if (item.resumeTicks > 0) "Resume" else "Play")

        badges.removeAllViews()
        val list = buildList {
            if (Format.isRecentlyAdded(item)) add("Recently added")
            Format.rating(item.communityRating)?.let { add("★ $it") }
            addAll(Format.qualityBadges(item).filter { it in setOf("4K", "HDR", "Dolby Vision", "Atmos") })
        }
        list.forEach { badges.addView(context.badge(it), linearLp(WRAP, WRAP).margins(l = dp(8))) }
    }
}

/** Little helper used by several screens: a TextView centred on the screen. */
fun Context.centerMessage(message: String): TextView = text(TextKind.Body, message).apply {
    gravity = Gravity.CENTER
    setTextColor(Palette.TEXT_DIM)
}
