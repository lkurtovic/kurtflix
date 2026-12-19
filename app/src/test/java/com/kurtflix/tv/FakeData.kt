package com.kurtflix.tv

import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.MediaStream
import com.kurtflix.tv.data.Person
import com.kurtflix.tv.data.UserItemData
import java.time.OffsetDateTime

/** Made-up titles for the screenshots (no real films). */
object FakeData {
    data class Art(val title: String, val hue: Float, val episode: Boolean = false)

    val art = mutableMapOf<String, Art>()

    private val recent = OffsetDateTime.now().minusDays(3).toString()
    private val old = OffsetDateTime.now().minusDays(200).toString()

    private val streams4k = listOf(
        MediaStream(type = "Video", codec = "hevc", width = 3840, height = 2160, videoRange = "HDR", videoRangeType = "HDR10"),
        MediaStream(type = "Audio", codec = "eac3", channels = 6, displayTitle = "English - Dolby Digital+ Atmos 5.1"),
        MediaStream(type = "Subtitle", codec = "srt", language = "eng"),
    )
    private val streamsHd = listOf(
        MediaStream(type = "Video", codec = "h264", width = 1920, height = 1080),
        MediaStream(type = "Audio", codec = "ac3", channels = 6),
        MediaStream(type = "Subtitle", codec = "srt", language = "hrv"),
    )

    private var counter = 0
    private fun id(title: String, hue: Float, episode: Boolean = false): String {
        val id = "item${counter++}"
        art[id] = Art(title, hue, episode)
        return id
    }

    private val tags = mapOf("Primary" to "p", "Logo" to "l", "Thumb" to "t")

    fun movie(
        title: String, hue: Float, year: Int, minutes: Int, genre: String, rating: Double,
        overview: String, progress: Double? = null, new: Boolean = false, uhd: Boolean = true,
    ): BaseItem {
        val runtime = minutes * 60L * 10_000_000
        return BaseItem(
            id = id(title, hue),
            name = title,
            type = "Movie",
            overview = overview,
            productionYear = year,
            runTimeTicks = runtime,
            officialRating = "16+",
            communityRating = rating,
            genres = listOf(genre, "Drama"),
            dateCreated = if (new) recent else old,
            imageTags = tags,
            backdropImageTags = listOf("b"),
            mediaStreams = if (uhd) streams4k else streamsHd,
            people = listOf(
                Person("Mara Kovač", "Actor"), Person("Ivo Horvat", "Actor"),
                Person("Lea Novak", "Actor"), Person("Tomislav Barić", "Director"),
            ),
            userData = progress?.let {
                UserItemData(playbackPositionTicks = (runtime * it).toLong(), playedPercentage = it * 100)
            },
        )
    }

    fun series(title: String, hue: Float, year: Int, seasons: Int, genre: String, rating: Double, overview: String, new: Boolean = false) =
        BaseItem(
            id = id(title, hue),
            name = title,
            type = "Series",
            overview = overview,
            productionYear = year,
            officialRating = "13+",
            communityRating = rating,
            genres = listOf(genre),
            childCount = seasons,
            dateCreated = if (new) recent else old,
            imageTags = tags,
            backdropImageTags = listOf("b"),
            mediaStreams = streamsHd,
            people = listOf(Person("Nina Jurić", "Actor"), Person("Petar Kos", "Actor"), Person("Ana Šimić", "Director")),
        )

    fun season(series: BaseItem, n: Int, episodes: Int) = BaseItem(
        id = id("${series.name} S$n", 0f),
        name = "Season $n",
        type = "Season",
        seriesId = series.id,
        indexNumber = n,
        childCount = episodes,
    )

    fun episode(series: BaseItem, s: Int, e: Int, title: String, overview: String, minutes: Int, played: Boolean = false, progress: Double? = null): BaseItem {
        val runtime = minutes * 60L * 10_000_000
        val base = art.getValue(series.id)
        return BaseItem(
            id = id(title, (base.hue + e * 23f) % 360f, episode = true),
            name = title,
            type = "Episode",
            overview = overview,
            runTimeTicks = runtime,
            seriesId = series.id,
            seriesName = series.name,
            parentIndexNumber = s,
            indexNumber = e,
            imageTags = mapOf("Primary" to "p"),
            seriesPrimaryImageTag = "p",
            parentLogoItemId = series.id,
            parentLogoImageTag = "l",
            parentBackdropItemId = series.id,
            parentBackdropImageTags = listOf("b"),
            userData = UserItemData(
                played = played,
                playbackPositionTicks = progress?.let { (runtime * it).toLong() } ?: 0,
                playedPercentage = progress?.let { it * 100 },
            ),
        )
    }

    // ------------------------------------------------------------ the library

    val emberRoad = movie("Ember Road", 18f, 2025, 128, "Action", 8.1,
        "A retired getaway driver takes one last job across a burning coastline, with a stolen car and a passenger who knows too much.", new = true)
    val glassOrchard = movie("The Glass Orchard", 140f, 2024, 116, "Mystery", 7.6,
        "When her grandmother's greenhouse turns up a buried letter, a botanist unravels a secret her village swore to keep.", progress = 0.42)
    val ninthSignal = movie("The Ninth Signal", 210f, 2023, 134, "Sci-Fi", 8.4,
        "A radio astronomer catches a repeating message that only she can decode — and it is addressed to her.", progress = 0.71, new = true)
    val paperMoons = movie("Paper Moons", 290f, 2022, 102, "Comedy", 7.1,
        "Two rival puppeteers are forced to share a tiny theatre for one chaotic summer festival.")
    val northbound = movie("Northbound", 190f, 2021, 121, "Adventure", 7.8,
        "Three siblings drive their father's old truck to the Arctic Circle to scatter his ashes.", uhd = false)
    val velvetStatic = movie("Velvet Static", 320f, 2025, 109, "Thriller", 7.3,
        "A late-night radio host realises a caller is describing crimes before they happen.", new = true)
    val wolfHour = movie("Wolf Hour", 260f, 2020, 99, "Horror", 6.9,
        "Snowed in at a mountain lodge, a film crew hears something answering their howls.")
    val copperSky = movie("Copper Sky", 30f, 2024, 141, "Western", 8.0,
        "A mining town's only doctor stands between a ruthless company and the families it wants gone.")
    val quietEngine = movie("The Quiet Engine", 170f, 2023, 112, "Drama", 7.7,
        "A widowed watchmaker builds a machine to finish the symphony his wife never completed.")
    val echoValley = movie("Echo Valley", 100f, 2022, 118, "Mystery", 7.4,
        "Every voice in the valley repeats twice. A sound engineer comes to find out why.")

    val lanternBay = series("Lantern Bay", 200f, 2025, 3, "Drama", 8.3,
        "In a fishing town where the lighthouse never goes dark, a new harbour master uncovers decades of quiet smuggling.", new = true)
    val saltwaterSaints = series("Saltwater Saints", 175f, 2023, 2, "Crime", 7.9,
        "A family of divers runs a salvage business that is really a front for something much stranger.")
    val stoneSparrow = series("Stone & Sparrow", 45f, 2024, 4, "Fantasy", 8.6,
        "A stonemason's apprentice and a thief with wings must carry a city's last secret across a dying kingdom.")
    val nightFerry = series("Night Ferry", 235f, 2022, 1, "Thriller", 7.5,
        "Eight passengers, one overnight crossing, and a captain who insists they all boarded alone.")

    val lanternSeasons = listOf(season(lanternBay, 1, 8), season(lanternBay, 2, 8), season(lanternBay, 3, 6))
    val lanternEpisodes = listOf(
        episode(lanternBay, 1, 1, "The Keeper's Key", "Elin arrives in Lantern Bay to find the previous harbour master vanished mid-shift, his coffee still warm.", 54, played = true),
        episode(lanternBay, 1, 2, "Low Water", "A storm uncovers crates beneath the pier, and the town council would rather nobody looked inside.", 49, played = true),
        episode(lanternBay, 1, 3, "Second Light", "Elin follows the lighthouse's strange new signal pattern out to the reef.", 51, progress = 0.35),
        episode(lanternBay, 1, 4, "The Rock It Was Built On", "Old maps reveal the lighthouse was never meant to guide ships at all.", 47),
        episode(lanternBay, 1, 5, "Fog Bell", "A ferry goes missing in clear weather and the whole bay goes silent.", 52),
    )
    val nextUp = episode(saltwaterSaints, 2, 4, "Deep Pressure", "The family takes a job they can't refuse on a wreck that shouldn't exist.", 47, progress = 0.2)

    val hero = emberRoad

    val continueWatching = listOf(ninthSignal, lanternEpisodes[2], glassOrchard, nextUp)
    val recentlyAdded = listOf(emberRoad, velvetStatic, ninthSignal, copperSky, quietEngine, paperMoons, echoValley)
    val shows = listOf(lanternBay, stoneSparrow, saltwaterSaints, nightFerry)
    val topRated = listOf(stoneSparrow, ninthSignal, lanternBay, emberRoad, copperSky, saltwaterSaints)
    val mystery = listOf(echoValley, glassOrchard, nightFerry, wolfHour, velvetStatic)

    val searchResults = listOf(ninthSignal, nightFerry, northbound, paperMoons, emberRoad, quietEngine, lanternBay, glassOrchard, stoneSparrow, wolfHour)
    val genres = listOf("Action", "Adventure", "Comedy", "Crime", "Drama", "Fantasy", "Horror", "Mystery", "Sci-Fi", "Thriller", "Western")
}
