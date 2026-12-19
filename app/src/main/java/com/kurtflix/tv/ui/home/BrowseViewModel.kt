package com.kurtflix.tv.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kurtflix.tv.KurtflixApp
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.ui.components.MediaRowData
import com.kurtflix.tv.ui.components.Section
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Loads the featured title and the rows for Home, Shows, Movies or My List.
 * One instance per section, so switching sections back and forth is instant.
 */
class BrowseViewModel(private val section: Section) : ViewModel() {
    private val api = KurtflixApp.instance.api

    var hero by mutableStateOf<BaseItem?>(null)
        private set
    var rows by mutableStateOf<List<MediaRowData>>(emptyList())
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(true)
        private set

    private var lastLoad = 0L

    init { load() }

    /**
     * Coming back from the player: only the rows that change when you watch something
     * are reloaded, so the screen doesn't reshuffle under you.
     */
    fun refreshIfStale() {
        if (rows.isEmpty() || System.currentTimeMillis() - lastLoad < 5_000) return
        lastLoad = System.currentTimeMillis()
        viewModelScope.launch {
            val fresh = mutableMapOf<String, List<BaseItem>>()
            runCatching {
                when (section) {
                    Section.Home -> {
                        fresh["Continue Watching"] = api.resume()
                        fresh["Next Up"] = api.nextUp()
                        fresh["My List"] = api.favorites()
                    }
                    Section.Shows -> fresh["My List"] = api.favorites("Series")
                    Section.Movies -> fresh["My List"] = api.favorites("Movie")
                    Section.MyList -> {
                        fresh["Movies"] = api.favorites("Movie")
                        fresh["Shows"] = api.favorites("Series")
                    }
                    Section.Search -> {}
                }
            }
            if (fresh.isEmpty()) return@launch
            val updated = rows.map { r -> fresh[r.title]?.let { r.copy(items = it) } ?: r }.toMutableList()
            // A row that was empty before (e.g. nothing to continue) appears at the top.
            if (section == Section.Home) {
                listOf("Next Up", "Continue Watching").forEach { t ->
                    val items = fresh[t].orEmpty()
                    if (items.isNotEmpty() && updated.none { it.title == t }) {
                        updated.add(0, MediaRowData(t, items, continueWatching = true))
                    }
                }
            }
            rows = updated.filter { it.items.isNotEmpty() }
        }
    }

    fun load(keepHero: Boolean = false) {
        lastLoad = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                error = null
                val types = when (section) {
                    Section.Shows -> "Series"
                    Section.Movies -> "Movie"
                    else -> "Movie,Series"
                }
                if (!keepHero || hero == null) {
                    // Rows are fetched light; the billboard gets the full details (for 4K/HDR/Atmos badges).
                    val pick = api.random(types, limit = 10, hasBackdrop = true).firstOrNull()
                    hero = pick?.let { runCatching { api.item(it.id) }.getOrDefault(it) }
                }
                rows = buildRows(types)
            } catch (e: Exception) {
                error = e.message ?: "Could not reach the server"
            } finally {
                loading = false
            }
        }
    }

    private suspend fun buildRows(types: String): List<MediaRowData> = coroutineScope {
        // Each row loads in parallel; a row that fails or is empty is simply left out.
        suspend fun row(title: String, cw: Boolean = false, block: suspend () -> List<BaseItem>) =
            runCatching { MediaRowData(title, block(), cw) }.getOrNull()

        val jobs = when (section) {
            Section.Home -> listOf(
                async { row("Continue Watching", cw = true) { api.resume() } },
                async { row("Next Up", cw = true) { api.nextUp() } },
                async { row("Recently Added Movies") { api.latest("Movie") } },
                async { row("Recently Added Shows") { api.latest("Series") } },
                async { row("My List") { api.favorites() } },
                async { row("Top Rated") { api.topRated("Movie,Series") } },
            )
            Section.Shows, Section.Movies -> listOf(
                async { row("Recently Added") { api.latest(types) } },
                async { row("Top Rated") { api.topRated(types) } },
                async { row("My List") { api.favorites(types) } },
            )
            Section.MyList -> listOf(
                async { row("Movies") { api.favorites("Movie") } },
                async { row("Shows") { api.favorites("Series") } },
            )
            Section.Search -> emptyList()
        }
        val fixed = jobs.awaitAll().filterNotNull()

        // Genre rows ("Action", "Comedy"...) for variety.
        val genreRows = if (section == Section.MyList) emptyList() else {
            val genres = runCatching { api.genres(types) }.getOrDefault(emptyList()).shuffled()
                .take(if (section == Section.Home) 3 else 8)
            genres.map { g -> async { row(g) { api.byGenre(g, types) } } }.awaitAll().filterNotNull()
        }

        (fixed + genreRows).filter { it.items.isNotEmpty() }
    }
}
