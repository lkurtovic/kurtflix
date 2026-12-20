package com.kurtflix.tv.data

import kotlinx.coroutines.awaitAll

import kotlinx.coroutines.async

/**
 * Everything the browsing screens need from the media library.
 * The real one talks to Jellyfin ([JellyfinApi]); tests use a fake one with sample titles.
 */
interface Library {
    suspend fun resume(limit: Int = 20): List<BaseItem>
    suspend fun nextUp(limit: Int = 20): List<BaseItem>
    /** When you last watched something of this series (for ordering Continue Watching). */
    suspend fun seriesLastWatched(seriesId: String): String? = null

    /**
     * Netflix-style Continue Watching: things you stopped half-way plus the next episode
     * of shows you're following, newest first, one card per show.
     */
    suspend fun continueWatching(): List<BaseItem> = kotlinx.coroutines.coroutineScope {
        val resumeJob = async { runCatching { resume() }.getOrDefault(emptyList()) }
        val nextJob = async { runCatching { nextUp() }.getOrDefault(emptyList()) }
        val resume = resumeJob.await(); val next = nextJob.await()
        val resumeIds = resume.map { it.id }.toSet()
        val resumeShows = resume.mapNotNull { it.seriesId }.toSet()
        val extra = next.filter { it.id !in resumeIds && it.seriesId !in resumeShows }.take(15)
        val extraDates = extra.map { e -> async { e.seriesId?.let { runCatching { seriesLastWatched(it) }.getOrNull() } } }.awaitAll()
        val dated = resume.map { it to it.userData?.lastPlayedDate } + extra.zip(extraDates)
        // ISO dates sort correctly as text; items without a date go last, keeping their order.
        dated.sortedByDescending { it.second ?: "" }.map { it.first }
    }
    suspend fun latest(types: String, limit: Int = 24, minYear: Int? = null): List<BaseItem>
    suspend fun topRated(types: String, limit: Int = 24, minYear: Int? = null): List<BaseItem>
    suspend fun favorites(types: String = "Movie,Series", limit: Int = 50): List<BaseItem>
    suspend fun byGenre(genre: String, types: String, limit: Int = 24, minYear: Int? = null): List<BaseItem>
    suspend fun random(types: String, limit: Int = 24, hasBackdrop: Boolean = false, minYear: Int? = null): List<BaseItem>
    /** The user's libraries (Jellyfin "views"). */
    suspend fun libraries(): List<BaseItem>
    /** Everything in one library, newest release year first. */
    suspend fun libraryItems(library: BaseItem, limit: Int = 60, withBackdrop: Boolean = false): List<BaseItem>
    /** The films/shows inside a collection, in release order. */
    suspend fun children(parentId: String): List<BaseItem>
    /** Anime: from a library with "anime" in its name, otherwise by the Anime genre. */
    suspend fun anime(limit: Int = 24, minYear: Int? = null): List<BaseItem>
    /** Trailer files stored next to the film; returns playable URLs. */
    suspend fun trailerUrls(id: String): List<String>
    suspend fun search(term: String, limit: Int = 40): List<BaseItem>
    suspend fun genres(types: String): List<String>
    suspend fun item(id: String): BaseItem
    suspend fun seasons(seriesId: String): List<BaseItem>
    suspend fun episodes(seriesId: String, seasonId: String): List<BaseItem>
    suspend fun nextEpisodeFor(seriesId: String): BaseItem?
    suspend fun similar(id: String, limit: Int = 16): List<BaseItem>
    suspend fun setFavorite(id: String, favorite: Boolean)
}
