package com.kurtflix.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, message: String) : Exception(message)

/**
 * A small hand-written client for the parts of the Jellyfin REST API Kurtflix needs.
 * Every call runs on the IO thread and returns parsed Kotlin objects.
 */
class JellyfinApi(private val store: SessionStore) : Library {

    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val session get() = store.current.value

    /** Fields we ask for in lists (kept light) and on the details page (everything). */
    private val listFields = "Overview,Genres,ChildCount,DateCreated"
    private val detailFields = "Overview,Genres,ChildCount,DateCreated,People,Taglines,Studios,MediaSources,MediaStreams"

    // ---------------------------------------------------------------- plumbing

    private fun authHeader(token: String?, deviceId: String): String {
        val base = "MediaBrowser Client=\"Kurtflix\", Device=\"Android TV\", " +
            "DeviceId=\"$deviceId\", Version=\"0.1.0\""
        return if (token != null) "$base, Token=\"$token\"" else base
    }

    private fun url(base: String, path: String, params: Map<String, Any?> = emptyMap()): HttpUrl {
        val b = base.trimEnd('/').toHttpUrl().newBuilder().addPathSegments(path.trimStart('/'))
        params.forEach { (k, v) -> if (v != null) b.addQueryParameter(k, v.toString()) }
        return b.build()
    }

    private suspend fun send(
        method: String,
        url: HttpUrl,
        body: String? = null,
        token: String? = session?.token,
        deviceId: String = store.activeDeviceId,
    ): String = withContext(Dispatchers.IO) {
        val reqBody = body?.toRequestBody("application/json".toMediaType())
            ?: if (method == "POST") "".toRequestBody(null) else null
        val request = Request.Builder()
            .url(url)
            .header("Authorization", authHeader(token, deviceId))
            .header("Accept", "application/json")
            .method(method, reqBody)
            .build()
        val started = android.os.SystemClock.elapsedRealtime()
        http.newCall(request).execute().use { resp ->
            com.kurtflix.tv.screens.Perf.api(android.os.SystemClock.elapsedRealtime() - started)
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401 && token != null && token == session?.token) {
                // The server no longer accepts this profile's token: back to "Who's watching?".
                session?.let { store.forget(it.userId) }
            }
            if (!resp.isSuccessful) throw ApiException(resp.code, "HTTP ${resp.code}: ${text.take(200)}")
            text
        }
    }

    private fun requireSession(): Session =
        session ?: throw IllegalStateException("Not signed in")

    private suspend inline fun <reified T> get(path: String, params: Map<String, Any?> = emptyMap()): T {
        val s = requireSession()
        return json.decodeFromString(send("GET", url(s.serverUrl, path, params)))
    }

    private suspend fun items(params: Map<String, Any?>): List<BaseItem> {
        val s = requireSession()
        val all = mapOf(
            "userId" to s.userId,
            "fields" to listFields,
            "enableUserData" to true,
            "imageTypeLimit" to 1,
            "enableImageTypes" to "Primary,Backdrop,Logo,Thumb",
        ) + params
        return get<ItemsResult>("Items", all).items
    }

    // ---------------------------------------------------------------- server & login

    suspend fun publicInfo(serverUrl: String): PublicSystemInfo =
        json.decodeFromString(send("GET", url(serverUrl, "System/Info/Public"), token = null))

    suspend fun publicUsers(serverUrl: String): List<UserDto> =
        json.decodeFromString(send("GET", url(serverUrl, "Users/Public"), token = null))

    suspend fun authenticate(serverUrl: String, username: String, password: String): AuthResult {
        val body = buildJsonObject {
            put("Username", username)
            put("Pw", password)
        }.toString()
        return json.decodeFromString(
            send("POST", url(serverUrl, "Users/AuthenticateByName"), body, token = null, deviceId = store.deviceIdFor(username))
        )
    }

    /** Upload a PNG as this profile's picture on the server (so other Jellyfin apps show it too). */
    suspend fun uploadAvatar(session: Session, png: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val body = android.util.Base64.encodeToString(png, android.util.Base64.NO_WRAP)
        val deviceId = session.deviceId ?: store.deviceId
        listOf(
            url(session.serverUrl, "UserImage", mapOf("userId" to session.userId)),       // 10.9+
            url(session.serverUrl, "Users/${session.userId}/Images/Primary"),            // older servers
        ).any { target ->
            runCatching {
                val request = Request.Builder()
                    .url(target)
                    .header("Authorization", authHeader(session.token, deviceId))
                    .post(body.toRequestBody("image/png".toMediaType()))
                    .build()
                http.newCall(request).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }
    }

    // ---------------------------------------------------------------- home rows

    override suspend fun resume(limit: Int): List<BaseItem> = items(
        mapOf(
            "filters" to "IsResumable",
            "recursive" to true,
            "includeItemTypes" to "Movie,Episode",
            "sortBy" to "DatePlayed",
            "sortOrder" to "Descending",
            "limit" to limit,
        )
    )

    override suspend fun nextUp(limit: Int): List<BaseItem> {
        val s = requireSession()
        return get<ItemsResult>(
            "Shows/NextUp",
            mapOf(
                "userId" to s.userId,
                "limit" to limit,
                "fields" to listFields,
                "enableUserData" to true,
                "imageTypeLimit" to 1,
            )
        ).items
    }

    override suspend fun seriesLastWatched(seriesId: String): String? = items(
        mapOf(
            "parentId" to seriesId,
            "recursive" to true,
            "includeItemTypes" to "Episode",
            "filters" to "IsPlayed",
            "sortBy" to "DatePlayed",
            "sortOrder" to "Descending",
            "limit" to 1,
        )
    ).firstOrNull()?.userData?.lastPlayedDate

    /** "2021,2022,...,next year" for Jellyfin's years filter. */
    private fun years(minYear: Int?): String? =
        minYear?.let { (it..java.time.Year.now().value + 1).joinToString(",") }

    override suspend fun latest(types: String, limit: Int, minYear: Int?): List<BaseItem> = items(
        mapOf(
            "recursive" to true,
            "includeItemTypes" to types,
            "sortBy" to "DateCreated",
            "sortOrder" to "Descending",
            "limit" to limit,
            "years" to years(minYear),
        )
    )

    override suspend fun topRated(types: String, limit: Int, minYear: Int?): List<BaseItem> = items(
        mapOf(
            "recursive" to true,
            "includeItemTypes" to types,
            "sortBy" to "CommunityRating",
            "sortOrder" to "Descending",
            "limit" to limit,
            "years" to years(minYear),
        )
    )

    override suspend fun favorites(types: String, limit: Int): List<BaseItem> = items(
        mapOf(
            "recursive" to true,
            "filters" to "IsFavorite",
            "includeItemTypes" to types,
            "sortBy" to "SortName",
            "limit" to limit,
        )
    )

    override suspend fun byGenre(genre: String, types: String, limit: Int, minYear: Int?): List<BaseItem> = items(
        mapOf(
            "recursive" to true,
            "genres" to genre,
            "includeItemTypes" to types,
            "sortBy" to "ProductionYear,PremiereDate,SortName",
            "sortOrder" to "Descending,Descending,Ascending",
            "limit" to limit,
            "years" to years(minYear),
        )
    )

    override suspend fun libraries(): List<BaseItem> {
        val s = requireSession()
        return runCatching {
            get<ItemsResult>("UserViews", mapOf("userId" to s.userId)).items
        }.recoverCatching {
            get<ItemsResult>("Users/${s.userId}/Views").items
        }.getOrDefault(emptyList())
    }

    override suspend fun libraryItems(library: BaseItem, limit: Int, withBackdrop: Boolean): List<BaseItem> = items(
        buildMap {
            put("parentId", library.id)
            put("recursive", true)
            put("includeItemTypes", when (library.collectionType) {
                "movies" -> "Movie"
                "tvshows" -> "Series"
                "boxsets" -> "BoxSet"
                "homevideos" -> "Video,Movie"
                else -> "Movie,Series,BoxSet,Video"
            })
            put("sortBy", "ProductionYear,PremiereDate,SortName")
            put("sortOrder", "Descending,Descending,Ascending")
            put("limit", limit)
            if (withBackdrop) put("imageTypes", "Backdrop")
        }
    )

    override suspend fun children(parentId: String): List<BaseItem> = items(
        mapOf(
            "parentId" to parentId,
            "sortBy" to "ProductionYear,PremiereDate,SortName",
            "sortOrder" to "Ascending",
        )
    )

    override suspend fun anime(limit: Int, minYear: Int?): List<BaseItem> {
        val s = requireSession()
        val library = runCatching {
            get<ItemsResult>("UserViews", mapOf("userId" to s.userId)).items
        }.recoverCatching {
            get<ItemsResult>("Users/${s.userId}/Views").items   // servers older than 10.9
        }.getOrDefault(emptyList()).firstOrNull { it.name.contains("anime", ignoreCase = true) }
        return if (library != null) items(
            mapOf(
                "parentId" to library.id,
                "recursive" to true,
                "includeItemTypes" to "Series,Movie",
                "sortBy" to "DateCreated",
                "sortOrder" to "Descending",
                "limit" to limit,
                "years" to years(minYear),
            )
        ) else byGenre("Anime", "Series,Movie", limit, minYear)
    }

    override suspend fun trailerUrls(id: String): List<String> {
        val s = requireSession()
        val trailers: List<BaseItem> = try {
            json.decodeFromString(send("GET", url(s.serverUrl, "Items/$id/LocalTrailers", mapOf("userId" to s.userId))))
        } catch (e: ApiException) {
            if (e.code != 404) throw e
            json.decodeFromString(send("GET", url(s.serverUrl, "Users/${s.userId}/Items/$id/LocalTrailers")))
        }
        val base = s.serverUrl.trimEnd('/')
        return trailers.map { "$base/Videos/${it.id}/stream?static=true&api_key=${s.token}" }
    }

    override suspend fun random(types: String, limit: Int, hasBackdrop: Boolean, minYear: Int?): List<BaseItem> = items(
        buildMap {
            put("recursive", true)
            put("includeItemTypes", types)
            put("sortBy", "Random")
            put("limit", limit)
            if (hasBackdrop) put("imageTypes", "Backdrop")
            years(minYear)?.let { put("years", it) }
        }
    )

    override suspend fun search(term: String, limit: Int): List<BaseItem> = items(
        mapOf(
            "recursive" to true,
            "searchTerm" to term,
            "includeItemTypes" to "Movie,Series",
            "limit" to limit,
        )
    )

    override suspend fun genres(types: String): List<String> {
        val s = requireSession()
        return get<ItemsResult>(
            "Genres",
            mapOf(
                "userId" to s.userId,
                "includeItemTypes" to types,
                "recursive" to true,
                "sortBy" to "SortName",
            )
        ).items.map { it.name }
    }

    // ---------------------------------------------------------------- details

    override suspend fun item(id: String): BaseItem {
        val s = requireSession()
        return get<ItemsResult>(
            "Items",
            mapOf(
                "userId" to s.userId,
                "ids" to id,
                "fields" to detailFields,
                "enableUserData" to true,
            )
        ).items.firstOrNull() ?: throw ApiException(404, "Item not found")
    }

    /** Seek-preview frames for an item, if the server has made them (Jellyfin 10.9+). */
    suspend fun trickplay(id: String): Map<String, Map<String, TrickplayInfo>> {
        val s = requireSession()
        return runCatching {
            get<ItemsResult>("Items", mapOf("userId" to s.userId, "ids" to id, "fields" to "Trickplay"))
                .items.firstOrNull()?.trickplay
        }.getOrNull() ?: emptyMap()
    }

    override suspend fun seasons(seriesId: String): List<BaseItem> {
        val s = requireSession()
        return get<ItemsResult>(
            "Shows/$seriesId/Seasons",
            mapOf("userId" to s.userId, "fields" to "ChildCount", "enableUserData" to true)
        ).items
    }

    override suspend fun episodes(seriesId: String, seasonId: String): List<BaseItem> {
        val s = requireSession()
        return get<ItemsResult>(
            "Shows/$seriesId/Episodes",
            mapOf(
                "userId" to s.userId,
                "seasonId" to seasonId,
                "fields" to "Overview",
                "enableUserData" to true,
            )
        ).items
    }

    /** The episode to start when pressing Play on a series. */
    override suspend fun nextEpisodeFor(seriesId: String): BaseItem? {
        val s = requireSession()
        val next = get<ItemsResult>(
            "Shows/NextUp",
            mapOf("userId" to s.userId, "seriesId" to seriesId, "limit" to 1, "enableUserData" to true)
        ).items.firstOrNull()
        if (next != null) return next
        // Nothing in progress: start from the very first episode.
        return get<ItemsResult>(
            "Shows/$seriesId/Episodes",
            mapOf("userId" to s.userId, "limit" to 1, "enableUserData" to true)
        ).items.firstOrNull()
    }

    override suspend fun similar(id: String, limit: Int): List<BaseItem> {
        val s = requireSession()
        return get<ItemsResult>(
            "Items/$id/Similar",
            mapOf("userId" to s.userId, "limit" to limit, "fields" to listFields)
        ).items
    }

    override suspend fun setFavorite(id: String, favorite: Boolean) {
        val s = requireSession()
        val method = if (favorite) "POST" else "DELETE"
        try {
            // Jellyfin 10.9+
            send(method, url(s.serverUrl, "UserFavoriteItems/$id", mapOf("userId" to s.userId)))
        } catch (e: ApiException) {
            if (e.code != 404) throw e
            // Older servers
            send(method, url(s.serverUrl, "Users/${s.userId}/FavoriteItems/$id"))
        }
    }

    // ---------------------------------------------------------------- playback reporting

    private suspend fun postSession(path: String, body: JsonObject) {
        val s = requireSession()
        runCatching { send("POST", url(s.serverUrl, path), body.toString()) }
    }

    suspend fun reportStart(itemId: String, mediaSourceId: String?, playSessionId: String, positionMs: Long, method: String) =
        postSession("Sessions/Playing", buildJsonObject {
            put("ItemId", itemId)
            mediaSourceId?.let { put("MediaSourceId", it) }
            put("PlaySessionId", playSessionId)
            put("PositionTicks", positionMs * 10_000)
            put("PlayMethod", method)
            put("CanSeek", true)
        })

    suspend fun reportProgress(itemId: String, mediaSourceId: String?, playSessionId: String, positionMs: Long, paused: Boolean, method: String) =
        postSession("Sessions/Playing/Progress", buildJsonObject {
            put("ItemId", itemId)
            mediaSourceId?.let { put("MediaSourceId", it) }
            put("PlaySessionId", playSessionId)
            put("PositionTicks", positionMs * 10_000)
            put("IsPaused", paused)
            put("PlayMethod", method)
            put("CanSeek", true)
        })

    suspend fun reportStopped(itemId: String, mediaSourceId: String?, playSessionId: String, positionMs: Long) =
        postSession("Sessions/Playing/Stopped", buildJsonObject {
            put("ItemId", itemId)
            mediaSourceId?.let { put("MediaSourceId", it) }
            put("PlaySessionId", playSessionId)
            put("PositionTicks", positionMs * 10_000)
        })
}
