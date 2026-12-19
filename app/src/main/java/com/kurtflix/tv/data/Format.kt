package com.kurtflix.tv.data

import java.util.Locale

/** Small helpers that turn Jellyfin data into the text shown on screen. */
object Format {

    fun duration(ticks: Long?): String? {
        if (ticks == null || ticks <= 0) return null
        val totalMin = ticks / 10_000_000 / 60
        val h = totalMin / 60
        val m = totalMin % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    fun timeLeft(item: BaseItem): String? {
        val total = item.runTimeTicks ?: return null
        val left = total - item.resumeTicks
        if (left <= 0) return null
        return duration(left)?.let { "$it left" }
    }

    /** "Movie • Action • 2012 • 2h 14m • 16+" */
    fun metaLine(item: BaseItem): List<String> = buildList {
        when {
            item.isMovie -> add("Movie")
            item.isSeries -> add("Show")
            item.isEpisode -> item.seriesName?.let { add(it) }
        }
        item.genres.firstOrNull()?.let { add(it) }
        item.productionYear?.let { add(it.toString()) }
        if (item.isSeries) {
            item.childCount?.let { add(if (it == 1) "1 Season" else "$it Seasons") }
        } else {
            duration(item.runTimeTicks)?.let { add(it) }
        }
        item.officialRating?.let { add(it) }
    }

    fun rating(value: Double?): String? = value?.let { String.format(Locale.US, "%.1f", it) }

    /** Badges like 4K / HDR / 5.1 / Atmos from the file's streams. */
    fun qualityBadges(item: BaseItem): List<String> {
        val streams = item.mediaStreams.ifEmpty { item.mediaSources.firstOrNull()?.mediaStreams.orEmpty() }
        val video = streams.firstOrNull { it.type == "Video" }
        val audio = streams.filter { it.type == "Audio" }
        return buildList {
            val w = video?.width ?: 0
            when {
                w >= 3200 -> add("4K")
                w >= 1200 -> add("HD")
            }
            val range = (video?.videoRangeType ?: video?.videoRange).orEmpty()
            when {
                range.contains("DOVI", true) -> add("Dolby Vision")
                range.contains("HDR", true) || range.contains("HLG", true) -> add("HDR")
            }
            val best = audio.maxByOrNull { it.channels ?: 0 }
            if (audio.any { (it.profile.orEmpty() + it.displayTitle.orEmpty()).contains("Atmos", true) }) add("Atmos")
            when (best?.channels) {
                8 -> add("7.1")
                6 -> add("5.1")
                else -> {}
            }
            if (streams.any { it.type == "Subtitle" }) add("CC")
        }
    }

    /** Is the item new (added in the last 14 days)? */
    fun isRecentlyAdded(item: BaseItem): Boolean {
        val created = item.dateCreated ?: return false
        return runCatching {
            val then = java.time.OffsetDateTime.parse(created.let { if (it.endsWith("Z") || it.contains("+")) it else it + "Z" })
            java.time.Duration.between(then, java.time.OffsetDateTime.now()).toDays() <= 14
        }.getOrDefault(false)
    }
}
