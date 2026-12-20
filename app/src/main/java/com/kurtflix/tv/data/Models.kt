package com.kurtflix.tv.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Jellyfin sends JSON with PascalCase keys ("Name", "RunTimeTicks"...),
// so every field is mapped with @SerialName.

@Serializable
data class PublicSystemInfo(
    @SerialName("ServerName") val serverName: String? = null,
    @SerialName("Version") val version: String? = null,
    @SerialName("Id") val id: String? = null,
)

@Serializable
data class UserDto(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String = "",
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,
    @SerialName("HasPassword") val hasPassword: Boolean = true,
)

@Serializable
data class AuthResult(
    @SerialName("User") val user: UserDto,
    @SerialName("AccessToken") val accessToken: String,
    @SerialName("ServerId") val serverId: String? = null,
)

@Serializable
data class ItemsResult(
    @SerialName("Items") val items: List<BaseItem> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0,
)

@Serializable
data class UserItemData(
    @SerialName("PlaybackPositionTicks") val playbackPositionTicks: Long = 0,
    @SerialName("PlayedPercentage") val playedPercentage: Double? = null,
    @SerialName("Played") val played: Boolean = false,
    @SerialName("IsFavorite") val isFavorite: Boolean = false,
    @SerialName("UnplayedItemCount") val unplayedItemCount: Int? = null,
    @SerialName("LastPlayedDate") val lastPlayedDate: String? = null,
)

@Serializable
data class MediaStream(
    @SerialName("Type") val type: String? = null,           // Video, Audio, Subtitle
    @SerialName("Codec") val codec: String? = null,
    @SerialName("Language") val language: String? = null,
    @SerialName("DisplayTitle") val displayTitle: String? = null,
    @SerialName("Title") val title: String? = null,
    @SerialName("Profile") val profile: String? = null,
    @SerialName("Channels") val channels: Int? = null,
    @SerialName("Width") val width: Int? = null,
    @SerialName("Height") val height: Int? = null,
    @SerialName("VideoRange") val videoRange: String? = null,   // SDR / HDR
    @SerialName("VideoRangeType") val videoRangeType: String? = null, // HDR10, DOVI...
    @SerialName("Index") val index: Int = 0,
    @SerialName("IsExternal") val isExternal: Boolean = false,
    @SerialName("IsDefault") val isDefault: Boolean = false,
    @SerialName("IsForced") val isForced: Boolean = false,
)

/** Jellyfin "trickplay": a sheet of small frames from the video, used for seek previews. */
@Serializable
data class TrickplayInfo(
    @SerialName("Width") val width: Int = 0,
    @SerialName("Height") val height: Int = 0,
    @SerialName("TileWidth") val tileWidth: Int = 10,
    @SerialName("TileHeight") val tileHeight: Int = 10,
    @SerialName("ThumbnailCount") val thumbnailCount: Int = 0,
    @SerialName("Interval") val interval: Int = 10_000, // ms between frames
)

@Serializable
data class MediaSource(
    @SerialName("Id") val id: String? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("MediaStreams") val mediaStreams: List<MediaStream> = emptyList(),
)

@Serializable
data class Person(
    @SerialName("Name") val name: String = "",
    @SerialName("Type") val type: String? = null, // Actor, Director, Writer...
    @SerialName("Role") val role: String? = null,
)

@Serializable
data class NameId(
    @SerialName("Name") val name: String = "",
    @SerialName("Id") val id: String = "",
)

@Immutable
@Serializable
data class BaseItem(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String = "",
    @SerialName("Type") val type: String = "",              // Movie, Series, Season, Episode, BoxSet...
    @SerialName("CollectionType") val collectionType: String? = null, // for libraries: movies, tvshows...
    @SerialName("Overview") val overview: String? = null,
    @SerialName("Taglines") val taglines: List<String> = emptyList(),
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("OfficialRating") val officialRating: String? = null,
    @SerialName("CommunityRating") val communityRating: Double? = null,
    @SerialName("Genres") val genres: List<String> = emptyList(),
    @SerialName("People") val people: List<Person> = emptyList(),
    @SerialName("Studios") val studios: List<NameId> = emptyList(),
    @SerialName("ChildCount") val childCount: Int? = null,
    @SerialName("DateCreated") val dateCreated: String? = null,
    @SerialName("PremiereDate") val premiereDate: String? = null,
    @SerialName("Status") val status: String? = null,

    // Episode / season information
    @SerialName("SeriesId") val seriesId: String? = null,
    @SerialName("SeriesName") val seriesName: String? = null,
    @SerialName("SeasonId") val seasonId: String? = null,
    @SerialName("SeasonName") val seasonName: String? = null,
    @SerialName("IndexNumber") val indexNumber: Int? = null,
    @SerialName("ParentIndexNumber") val parentIndexNumber: Int? = null,

    // Images. ImageTags holds Primary/Logo/Thumb, backdrops are a separate list.
    @SerialName("ImageTags") val imageTags: Map<String, String> = emptyMap(),
    @SerialName("BackdropImageTags") val backdropImageTags: List<String> = emptyList(),
    @SerialName("SeriesPrimaryImageTag") val seriesPrimaryImageTag: String? = null,
    @SerialName("ParentLogoItemId") val parentLogoItemId: String? = null,
    @SerialName("ParentLogoImageTag") val parentLogoImageTag: String? = null,
    @SerialName("ParentBackdropItemId") val parentBackdropItemId: String? = null,
    @SerialName("ParentBackdropImageTags") val parentBackdropImageTags: List<String> = emptyList(),
    @SerialName("ParentThumbItemId") val parentThumbItemId: String? = null,
    @SerialName("ParentThumbImageTag") val parentThumbImageTag: String? = null,

    @SerialName("UserData") val userData: UserItemData? = null,
    // mediaSourceId -> (width -> info)
    @SerialName("Trickplay") val trickplay: Map<String, Map<String, TrickplayInfo>> = emptyMap(),
    @SerialName("MediaSources") val mediaSources: List<MediaSource> = emptyList(),
    @SerialName("MediaStreams") val mediaStreams: List<MediaStream> = emptyList(),
) {
    val isSeries get() = type == "Series"
    val isEpisode get() = type == "Episode"
    val isCollection get() = type == "BoxSet"
    val isMovie get() = type == "Movie"

    /** Progress 0..1 for the red/purple bar under "Continue watching" cards. */
    val progress: Float
        get() {
            val pct = userData?.playedPercentage
            if (pct != null) return (pct / 100.0).toFloat().coerceIn(0f, 1f)
            val total = runTimeTicks ?: return 0f
            val pos = userData?.playbackPositionTicks ?: 0
            return if (total > 0) (pos.toFloat() / total).coerceIn(0f, 1f) else 0f
        }

    val resumeTicks: Long get() = userData?.playbackPositionTicks ?: 0

    /** "S1:E3" label for episodes. */
    val episodeLabel: String?
        get() = if (isEpisode && parentIndexNumber != null && indexNumber != null)
            "S$parentIndexNumber:E$indexNumber" else null
}
