package com.kurtflix.tv.data

import com.kurtflix.tv.KurtflixApp

/**
 * Builds image URLs. Jellyfin serves resized images at
 * /Items/{id}/Images/{type}?maxWidth=...&tag=...  (the tag makes caching safe).
 */
object Images {
    private val base get() = KurtflixApp.instance.sessions.current.value?.serverUrl?.trimEnd('/')

    private fun build(itemId: String?, type: String, tag: String?, width: Int, index: Int? = null): String? {
        val b = base ?: return null
        if (itemId == null || tag == null) return null
        val idx = if (index != null) "/$index" else ""
        return "$b/Items/$itemId/Images/$type$idx?maxWidth=$width&tag=$tag&quality=90"
    }

    /** Upright poster. Episodes use their series' poster. */
    fun poster(item: BaseItem, width: Int = 320): String? =
        if (item.isEpisode && item.seriesPrimaryImageTag != null)
            build(item.seriesId, "Primary", item.seriesPrimaryImageTag, width)
        else build(item.id, "Primary", item.imageTags["Primary"], width)
            ?: build(item.seriesId, "Primary", item.seriesPrimaryImageTag, width)

    /** Wide 16:9 picture for focused cards. Episodes use their own still. */
    fun landscape(item: BaseItem, width: Int = 820): String? {
        if (item.isEpisode) {
            build(item.id, "Primary", item.imageTags["Primary"], width)?.let { return it }
        }
        // Backdrops are normally textless, so our own logo can sit on top without
        // the title appearing twice. Thumbs usually have the title printed on them.
        return backdrop(item, width)
            ?: build(item.id, "Thumb", item.imageTags["Thumb"], width)
            ?: build(item.parentThumbItemId, "Thumb", item.parentThumbImageTag, width)
            ?: poster(item, width)
    }

    /** True when the wide picture is one that already shows the title (thumb/poster). */
    fun landscapeHasTitle(item: BaseItem): Boolean =
        !item.isEpisode && backdrop(item) == null

    /** Full-screen background. */
    fun backdrop(item: BaseItem, width: Int = 1280): String? =
        build(item.id, "Backdrop", item.backdropImageTags.firstOrNull(), width, 0)
            ?: build(item.parentBackdropItemId, "Backdrop", item.parentBackdropImageTags.firstOrNull(), width, 0)

    /** Title artwork (the stylised name of the film), if the library has it. */
    fun logo(item: BaseItem, width: Int = 500): String? =
        build(item.id, "Logo", item.imageTags["Logo"], width)
            ?: build(item.parentLogoItemId, "Logo", item.parentLogoImageTag, width)

    fun userAvatar(serverUrl: String, userId: String, tag: String?, width: Int = 200): String? =
        if (tag == null) null
        else "${serverUrl.trimEnd('/')}/Users/$userId/Images/Primary?maxWidth=$width&tag=$tag&quality=90"
}
