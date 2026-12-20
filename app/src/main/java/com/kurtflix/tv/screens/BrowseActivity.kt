package com.kurtflix.tv.screens

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.kurtflix.tv.KurtflixApp
import com.kurtflix.tv.MainActivity
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.ui.player.PlayerActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Home / Shows / Movies / My List with the left menu.
 * Built from plain Android views and RecyclerViews, which stay smooth on TV boxes.
 */
class BrowseActivity : ComponentActivity() {

    companion object {
        /** Home shows one row per library, in this order (names compared without accents/case). */
        val BILLBOARD_LIBRARIES = listOf("filmovi", "anime", "shows")
        val LIBRARY_ORDER = listOf("anime", "shows", "filmovi", "collections", "domaci", "cartoons", "memories")

        fun normalize(name: String) = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "").replace("đ", "d").replace("Đ", "D").lowercase().trim()

        fun orderLibraries(libs: List<com.kurtflix.tv.data.BaseItem>) = libs.sortedBy { lib ->
            LIBRARY_ORDER.indexOf(normalize(lib.name)).let { if (it < 0) Int.MAX_VALUE else it }
        }
    }

    private val app get() = KurtflixApp.instance
    private val library get() = app.library

    private lateinit var page: RecyclerView
    private lateinit var adapter: PageAdapter
    private lateinit var rail: NavRailView
    private lateinit var status: View

    private var section = Section.Home
    private val cache = mutableMapOf<Section, List<PageItem>>()
    private var loadJob: Job? = null
    private var firstResume = true
    private var lastLoad = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HeroView.trailerSource = { id -> library.trailerUrls(id) }
        val session = app.sessions.current.value ?: return goToProfiles()

        // Like Netflix: a lighter black at the top fading to pure black by the first row.
        // Black page; at the very top a dark-grey-to-black gradient shows behind the billboard.
        // As soon as you go down into the rows it fades away (like Netflix).
        val root = FrameLayout(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        topGlow = View(this).apply {
            background = gradient(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                0xFF2C2C31.toInt(), 0xFF161618.toInt(), 0xFF050505.toInt(), 0xFF000000.toInt(),
            )
        }
        root.addView(topGlow, frameLp(MATCH, MATCH))
        // Pressing Left only moves along the same row; from the first item of a row
        // (or the billboard's Play) it opens the menu instead of jumping to another row.
        val content = object : FrameLayout(this) {
            override fun focusSearch(focused: View?, direction: Int): View? {
                val next = super.focusSearch(focused, direction)
                if (direction != View.FOCUS_LEFT || focused == null || !::rail.isInitialized) return next
                if (next != null && isInRail(next)) return next
                if (next == null || !sameRow(focused, next)) return rail.entryView() ?: next
                return next
            }
        }
        // The page runs under the menu so the card you scrolled past still peeks out on the left (like Netflix).
        adapter = PageAdapter(contentStartPx = dp(RAIL_COLLAPSED_DP + 6), onOpen = ::open, onPlay = ::play)
        // Whatever has focus sits this far down the screen (Netflix keeps the row well below the top).
        page = pageList(adapter, topPaddingPx = dp(42), leftExit = { if (::rail.isInitialized) rail.entryView() else null }, pinOffsetPx = dp(32))
        content.addView(page, frameLp(MATCH, MATCH))
        status = centerMessage("Loading…")
        content.addView(status, frameLp(MATCH, MATCH))
        root.addView(content, frameLp(MATCH, MATCH))

        rail = NavRailView(this, session, onSelect = ::selectSection, onProfile = ::switchProfile)
        root.addView(rail, frameLp(dp(RAIL_COLLAPSED_DP), MATCH, Gravity.START))
        setContentView(root)
        // Gradient only while the page is scrolled to the very top.
        page.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) = updateTopGlow()
        })
        root.viewTreeObserver.addOnGlobalFocusChangeListener { _, _ -> page.post { updateTopGlow() } }
        if (Perf.SHOW_HUD) Perf.attachHud(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    rail.hasFocus() -> adapter.heroPlayButton?.requestFocus() ?: page.requestFocus()
                    section != Section.Home -> selectSection(Section.Home)
                    else -> finish()
                }
            }
        })

        // Signed out elsewhere (e.g. the server revoked the login) → back to profiles.
        lifecycleScope.launch {
            app.sessions.current.first { it == null }
            goToProfiles()
        }

        load(Section.Home)
        Updater.check(this, lifecycleScope)
    }

    override fun onResume() {
        super.onResume()
        Updater.check(this, lifecycleScope)
        if (firstResume) { firstResume = false; return }
        refreshChangingRows()
    }

    // ---------------------------------------------------------------- navigation

    private fun isInRail(v: View): Boolean {
        var p: Any? = v
        while (p is View) { if (p === rail) return true; p = p.parent }
        return false
    }

    private fun sameRow(a: View, b: View): Boolean {
        val ra = android.graphics.Rect().also { a.getGlobalVisibleRect(it) }
        val rb = android.graphics.Rect().also { b.getGlobalVisibleRect(it) }
        return rb.bottom > ra.top && rb.top < ra.bottom
    }

    private fun open(item: BaseItem) {
        val id = if (item.isEpisode) item.seriesId ?: item.id else item.id
        startActivity(DetailsActivity.intent(this, id))
    }

    private fun play(item: BaseItem) {
        if (item.isSeries) {
            lifecycleScope.launch {
                runCatching { library.nextEpisodeFor(item.id) }.getOrNull()?.let {
                    PlayerActivity.start(this@BrowseActivity, it.id)
                }
            }
        } else {
            PlayerActivity.start(this, item.id)
        }
    }

    private fun selectSection(s: Section) {
        if (s == Section.Search) {
            startActivity(Intent(this, SearchActivity::class.java))
            return
        }
        if (s == section && adapter.itemCount > 0) {
            focusContent()
            return
        }
        load(s)
    }

    private fun switchProfile() {
        app.sessions.deactivate()
    }

    private fun goToProfiles() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    /** Put focus on the billboard's Play button once the page has been laid out. */
    private fun focusContent(attempt: Int = 0) {
        page.postDelayed({
            val play = adapter.heroPlayButton
            when {
                play != null && play.isAttachedToWindow -> play.requestFocus()
                adapter.items.firstOrNull() is PageItem.Hero && attempt < 5 -> focusContent(attempt + 1)
                else -> page.requestFocus()
            }
        }, 60)
    }

    // ---------------------------------------------------------------- data

    private fun load(s: Section) {
        section = s
        rail.selected = s
        loadJob?.cancel()
        val cached = cache[s]
        if (cached != null) {
            show(cached)
            return
        }
        adapter.submit(emptyList())
        status.visibility = View.VISIBLE
        (status as android.widget.TextView).text = "Loading…"
        loadJob = lifecycleScope.launch {
            try {
                val items = buildPage(s)
                cache[s] = items
                lastLoad = System.currentTimeMillis()
                if (section == s) show(items)
            } catch (e: Exception) {
                (status as android.widget.TextView).text = "Couldn't load your library\n${e.message ?: ""}"
            }
        }
    }

    private fun show(items: List<PageItem>) {
        status.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        if (items.isEmpty()) (status as android.widget.TextView).text = "Nothing here yet"
        page.scrollToPosition(0)
        adapter.submit(items)
        focusContent()
    }

    /**
     * Home billboard: the 5 newest (by release year) from Filmovi, Anime and Shows,
     * interleaved film → anime → show → film…, rotating every 10 s.
     */
    private suspend fun homeBillboard(): PageItem.Hero? = coroutineScope {
        val libs = runCatching { library.libraries() }.getOrDefault(emptyList())
        val groups = BILLBOARD_LIBRARIES.mapNotNull { wanted -> libs.firstOrNull { normalize(it.name) == wanted } }
            .map { lib -> async { runCatching { library.libraryItems(lib, limit = 5, withBackdrop = true) }.getOrDefault(emptyList()) } }
            .awaitAll()
        val order = (0 until 5).flatMap { i -> groups.mapNotNull { it.getOrNull(i) } }
        if (order.isEmpty()) return@coroutineScope null
        // Full details (logo, quality badges) for each, in parallel.
        val detailed = order.map { item -> async { runCatching { library.item(item.id) }.getOrDefault(item) } }.awaitAll()
        PageItem.Hero(detailed.first(), detailed)
    }

    private lateinit var topGlow: View
    private var glowShown = true

    private fun updateTopGlow() {
        val atTop = !page.canScrollVertically(-1)
        if (atTop == glowShown) return
        glowShown = atTop
        topGlow.animate().cancel()
        topGlow.animate().alpha(if (atTop) 1f else 0f).setDuration(250).start()
    }

    private fun typesFor(s: Section) = when (s) {
        Section.Shows -> "Series"
        Section.Movies -> "Movie"
        else -> "Movie,Series"
    }

    private suspend fun buildPage(s: Section): List<PageItem> = coroutineScope {
        val types = typesFor(s)
        suspend fun row(title: String, cw: Boolean = false, block: suspend () -> List<BaseItem>): RowData? =
            runCatching { RowData(title, block(), cw) }.getOrNull()

        val minYear: Int? = null
        val heroJob = async {
            if (s == Section.MyList) null
            else if (s == Section.Home) homeBillboard()
            else runCatching {
                val pick = library.random(types, limit = 10, hasBackdrop = true, minYear = minYear).firstOrNull()
                pick?.let { runCatching { library.item(it.id) }.getOrDefault(it) }
            }.getOrNull()
        }
        val fixed = when (s) {
            Section.Home -> listOf(
                async { row("Continue Watching", cw = true) { library.resume() } },
                async { row("Next Up", cw = true) { library.nextUp() } },
            ) + orderLibraries(runCatching { library.libraries() }.getOrDefault(emptyList()))
                .map { lib -> async { row(lib.name) { library.libraryItems(lib) } } }
            Section.Shows, Section.Movies -> listOf(
                async { row("Recently Added") { library.latest(types) } },
                async { row("Top Rated") { library.topRated(types) } },
                async { row("My List") { library.favorites(types) } },
            )
            Section.MyList -> listOf(
                async { row("Movies") { library.favorites("Movie") } },
                async { row("Shows") { library.favorites("Series") } },
            )
            Section.Search -> emptyList()
        }.awaitAll().filterNotNull()

        val genreRows = if (s == Section.MyList || s == Section.Home) emptyList() else {
            val genres = runCatching { library.genres(types) }.getOrDefault(emptyList())
                .filter { s != Section.Home || !it.equals("Anime", ignoreCase = true) }
                .shuffled()
                .take(if (s == Section.Home) 3 else 8)
            genres.map { g -> async { row(g) { library.byGenre(g, types, minYear = minYear) } } }.awaitAll().filterNotNull()
        }

        buildList {
            heroJob.await()?.let { add(it as? PageItem.Hero ?: PageItem.Hero(it as BaseItem)) }
            (fixed + genreRows).filter { it.items.isNotEmpty() }.forEach { add(PageItem.Row(it)) }
        }
    }

    /** After watching something: refresh only the rows that change, in place. */
    private fun refreshChangingRows() {
        if (System.currentTimeMillis() - lastLoad < 3_000) return
        lastLoad = System.currentTimeMillis()
        val s = section
        lifecycleScope.launch {
            val fresh = mutableMapOf<String, List<BaseItem>>()
            runCatching {
                when (s) {
                    Section.Home -> {
                        fresh["Continue Watching"] = library.resume()
                        fresh["Next Up"] = library.nextUp()
                        fresh["My List"] = library.favorites()
                    }
                    Section.Shows -> fresh["My List"] = library.favorites("Series")
                    Section.Movies -> fresh["My List"] = library.favorites("Movie")
                    Section.MyList -> {
                        fresh["Movies"] = library.favorites("Movie")
                        fresh["Shows"] = library.favorites("Series")
                    }
                    Section.Search -> {}
                }
            }
            if (section != s) return@launch
            fresh.forEach { (title, items) -> if (items.isNotEmpty()) adapter.updateRow(title, items) }
            cache[s] = adapter.items
        }
    }
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) Perf.keyPressed()
        return super.dispatchKeyEvent(event)
    }

}
