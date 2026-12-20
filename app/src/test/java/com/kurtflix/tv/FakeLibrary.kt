package com.kurtflix.tv

import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Library

/** Sample library for screenshots: returns the made-up titles from [FakeData]. */
object FakeLibrary : Library {
    private val all: List<BaseItem> by lazy {
        (FakeData.recentlyAdded + FakeData.shows + FakeData.topRated + FakeData.mystery + FakeData.searchResults +
            FakeData.continueWatching + FakeData.lanternEpisodes + FakeData.lanternSeasons + listOf(FakeData.nextUp, FakeData.wolfHour, FakeData.northbound))
            .distinctBy { it.id }
    }

    override suspend fun resume(limit: Int) = FakeData.continueWatching
    override suspend fun nextUp(limit: Int) = listOf(FakeData.nextUp)
    override suspend fun latest(types: String, limit: Int, minYear: Int?) = if (types == "Series") FakeData.shows else FakeData.recentlyAdded
    override suspend fun topRated(types: String, limit: Int, minYear: Int?) = FakeData.topRated
    override suspend fun favorites(types: String, limit: Int) = FakeData.topRated.take(4)
    override suspend fun byGenre(genre: String, types: String, limit: Int, minYear: Int?) = FakeData.mystery
    override suspend fun random(types: String, limit: Int, hasBackdrop: Boolean, minYear: Int?) =
        if (hasBackdrop) listOf(FakeData.hero) else FakeData.searchResults
    override suspend fun search(term: String, limit: Int) = FakeData.searchResults
    override suspend fun genres(types: String) = FakeData.genres
    override suspend fun item(id: String) = all.first { it.id == id }
    override suspend fun seasons(seriesId: String) = FakeData.lanternSeasons
    override suspend fun episodes(seriesId: String, seasonId: String) = FakeData.lanternEpisodes
    override suspend fun nextEpisodeFor(seriesId: String) = FakeData.lanternEpisodes[2]
    override suspend fun similar(id: String, limit: Int) = FakeData.recentlyAdded
    override suspend fun setFavorite(id: String, favorite: Boolean) {}
    override suspend fun anime(limit: Int, minYear: Int?) = FakeData.shows
    override suspend fun trailerUrls(id: String) = emptyList<String>()
    override suspend fun libraries() = listOf("Anime", "Shows", "Filmovi").mapIndexed { i, n ->
        com.kurtflix.tv.data.BaseItem(id = "lib$i", name = n, type = "CollectionFolder")
    }
    override suspend fun libraryItems(library: com.kurtflix.tv.data.BaseItem, limit: Int, withBackdrop: Boolean) = when (library.name) {
        "Shows", "Anime" -> FakeData.shows
        else -> FakeData.recentlyAdded
    }
    override suspend fun children(parentId: String) = FakeData.recentlyAdded
}
