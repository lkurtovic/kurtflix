package com.kurtflix.tv.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/** One signed-in Jellyfin user ("profile"). */
@Serializable
data class Session(
    val serverUrl: String,
    val userId: String,
    val userName: String,
    val token: String,
    val avatarTag: String? = null,
)

/**
 * Keeps the server address, the active profile and every profile that has
 * signed in on this box, so switching profiles needs no password the second time.
 */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("kurtflix", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    /** A stable id for this device; Jellyfin uses it to tell clients apart. */
    val deviceId: String = prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
        prefs.edit().putString("device_id", it).apply()
    }

    var serverUrl: String?
        get() = prefs.getString("server_url", null)
        set(value) { prefs.edit().putString("server_url", value).apply() }

    private val _current = MutableStateFlow(loadCurrent())
    val current: StateFlow<Session?> = _current

    val savedSessions: List<Session>
        get() = prefs.getString("sessions", null)
            ?.let { runCatching { json.decodeFromString<List<Session>>(it) }.getOrNull() }
            ?: emptyList()

    private fun loadCurrent(): Session? {
        val id = prefs.getString("current_user", null) ?: return null
        return savedSessions.firstOrNull { it.userId == id }
    }

    /** Store (or replace) a profile and make it the active one. */
    fun activate(session: Session) {
        val list = savedSessions.filterNot { it.userId == session.userId } + session
        prefs.edit()
            .putString("sessions", json.encodeToString(list))
            .putString("current_user", session.userId)
            .putString("server_url", session.serverUrl)
            .apply()
        _current.value = session
    }

    /** Leave the profile picker without an active profile (tokens stay saved). */
    fun deactivate() {
        prefs.edit().remove("current_user").apply()
        _current.value = null
    }

    /** Sign the profile out completely and forget its token. */
    fun forget(userId: String) {
        val list = savedSessions.filterNot { it.userId == userId }
        prefs.edit().putString("sessions", json.encodeToString(list)).apply()
        if (_current.value?.userId == userId) deactivate()
    }
}
