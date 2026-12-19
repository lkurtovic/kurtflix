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

    fun refreshIfStale() {
        if (System.currentTimeMillis() - lastLoad > 5_000) load(keepHero = true)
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
                    hero = api.random(types, limit = 10, hasBackdrop = true).firstOrNull()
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
