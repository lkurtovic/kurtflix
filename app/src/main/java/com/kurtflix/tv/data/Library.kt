package com.kurtflix.tv.data

/**
 * Everything the browsing screens need from the media library.
 * The real one talks to Jellyfin ([JellyfinApi]); tests use a fake one with sample titles.
 */
interface Library {
    suspend fun resume(limit: Int = 20): List<BaseItem>
    suspend fun nextUp(limit: Int = 20): List<BaseItem>
    suspend fun latest(types: String, limit: Int = 24): List<BaseItem>
    suspend fun topRated(types: String, limit: Int = 24): List<BaseItem>
    suspend fun favorites(types: String = "Movie,Series", limit: Int = 50): List<BaseItem>
    suspend fun byGenre(genre: String, types: String, limit: Int = 24): List<BaseItem>
    suspend fun random(types: String, limit: Int = 24, hasBackdrop: Boolean = false): List<BaseItem>
    suspend fun search(term: String, limit: Int = 40): List<BaseItem>
    suspend fun genres(types: String): List<String>
    suspend fun item(id: String): BaseItem
    suspend fun seasons(seriesId: String): List<BaseItem>
    suspend fun episodes(seriesId: String, seasonId: String): List<BaseItem>
    suspend fun nextEpisodeFor(seriesId: String): BaseItem?
    suspend fun similar(id: String, limit: Int = 16): List<BaseItem>
    suspend fun setFavorite(id: String, favorite: Boolean)
}
