package com.kurtflix.tv.ui.player

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import java.util.Locale

/** One audio or subtitle track of the playing file. */
data class TrackRef(val group: Tracks.Group, val index: Int) {
    val format: Format get() = group.getTrackFormat(index)
    fun same(other: TrackRef?) = other != null && other.group.mediaTrackGroup == group.mediaTrackGroup && other.index == index
}

data class AudioOption(
    val ref: TrackRef?,          // the player's track; null if this box can't decode it (server converts)
    val serverIndex: Int?,       // Jellyfin's stream index
    val lang: String?, val original: Boolean, val described: Boolean,
    val label: String, val shortLabel: String, val channels: Int,
)

/** Jellyfin's view of a sound track. */
data class ServerAudio(val index: Int, val language: String?, val title: String?, val channels: Int?, val isDefault: Boolean, val external: Boolean = false)

/** Set by the player for the video that is playing. */
object AudioSource {
    var streams: List<ServerAudio> = emptyList()
    /** Jellyfin stream index while the server converts; null while playing the file directly. */
    var transcodingIndex: Int? = null
    /** Restart through the server with this sound track (keeps the position). */
    var onSwitch: ((serverIndex: Int) -> Unit)? = null
    /** Subtitle language to re-select after such a restart (null = off). */
    var pendingSub: Pair<String?, Boolean>? = null
}
data class SubOption(val ref: TrackRef, val lang: String?, val forced: Boolean, val cc: Boolean, val label: String, val added: Boolean = false)

/** "English with Croatian Subtitles" style shortcut shown on the control bar. */
data class Preset(val audio: AudioOption, val sub: SubOption?, val label: String)

object TrackLanguages {
    private val CROATIAN = setOf("hr", "hrv", "scr")
    private val ENGLISH = setOf("en", "eng")

    fun norm(code: String?): String? {
        val c = code?.lowercase()?.substringBefore('-')?.takeIf { it.isNotBlank() && it != "und" } ?: return null
        return when (c) { in CROATIAN -> "hr"; in ENGLISH -> "en"; else -> c }
    }

    fun name(code: String?): String? {
        val c = norm(code) ?: return null
        return Locale.forLanguageTag(c).getDisplayLanguage(Locale.ENGLISH).takeIf { it.isNotBlank() && it != c }
            ?.replaceFirstChar { it.uppercase() }
    }

    /**
     * Sound tracks. The list comes from Jellyfin (it knows every track in the file), so a
     * track this box can't decode itself (e.g. DTS) still shows up: picking it makes the
     * server convert it (see AudioSource.onSwitch). Without server info: what the player sees.
     */
    fun audioOptions(p: Player): List<AudioOption> {
        val exoRefs = p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
            .flatMap { g -> (0 until g.length).map { TrackRef(g, it) } }
        val server = AudioSource.streams
        if (server.isEmpty()) {
            val refs = exoRefs.filter { it.group.isTrackSupported(it.index) }
            val originalRef = refs.firstOrNull { it.format.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0 } ?: refs.firstOrNull()
            return refs.mapIndexed { i, r ->
                val f = r.format
                option(r, null, f.language, f.label, f.channelCount, r === originalRef,
                    f.roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO != 0, i, refs.size)
            }
        }
        val originalIdx = (server.firstOrNull { it.isDefault } ?: server.firstOrNull { !it.external } ?: server.first()).index
        var inside = 0
        return server.mapIndexed { i, s ->
            // Playing the file directly, the player's n-th sound track is Jellyfin's n-th one
            // inside the file. A separate sound file (.mka) always goes through the server.
            val exo = if (AudioSource.transcodingIndex == null && !s.external)
                exoRefs.getOrNull(inside)?.takeIf { it.group.isTrackSupported(it.index) } else null
            if (!s.external) inside++
            option(exo, s.index, s.language, s.title?.takeIf { !s.external }, s.channels ?: exo?.format?.channelCount ?: 2,
                s.index == originalIdx, false, i, server.size)
        }
    }

    private fun option(ref: TrackRef?, serverIndex: Int?, language: String?, title: String?, channels: Int,
                       original: Boolean, describedFlag: Boolean, i: Int, count: Int): AudioOption {
        val described = describedFlag || title?.contains("descri", ignoreCase = true) == true
        val base = name(language) ?: title?.takeIf { it.isNotBlank() } ?: if (count == 1) "Original" else "Audio ${i + 1}"
        val short = base + (if (original && base != "Original") " [Original]" else "") + (if (described) " - Audio Description" else "")
        val ch = when { channels >= 8 -> " (7.1)"; channels >= 6 -> " (5.1)"; else -> "" }
        return AudioOption(ref, serverIndex, norm(language), original, described, short + ch, short, channels)
    }

    /** The sound track playing now. */
    fun currentAudio(p: Player): AudioOption? {
        val opts = audioOptions(p)
        AudioSource.transcodingIndex?.let { idx -> return opts.firstOrNull { it.serverIndex == idx } }
        val sel = selectedAudio(p) ?: return null
        return opts.firstOrNull { it.ref?.same(sel) == true }
    }

    fun isCurrent(p: Player, a: AudioOption): Boolean {
        val c = currentAudio(p) ?: return false
        return if (a.serverIndex != null) c.serverIndex == a.serverIndex else c.ref?.same(a.ref) == true
    }

    fun subtitleOptions(p: Player): List<SubOption> =
        p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
            .flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { TrackRef(g, it) } }
            .mapIndexed { i, r ->
                val f = r.format
                val forced = f.selectionFlags and C.SELECTION_FLAG_FORCED != 0 || f.label?.contains("forced", true) == true
                val cc = f.roleFlags and (C.ROLE_FLAG_CAPTION or C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND) != 0 ||
                    listOf("sdh", "cc", "hearing").any { f.label?.contains(it, true) == true }
                val base = name(f.language) ?: f.label?.takeIf { it.isNotBlank() } ?: "Subtitles ${i + 1}"
                val added = f.id?.contains("file-") == true
                SubOption(r, norm(f.language), forced, cc,
                    base + (if (cc) " (CC)" else "") + (if (forced) " (Forced)" else "") + (if (added) " (Added)" else ""),
                    added)
            }
            .let { list ->
                // Keep each language together (a subtitle file you added sits with the others in
                // its language, first among them) instead of at the very bottom.
                val order = list.map { it.lang ?: "?" }.distinct()
                list.sortedWith(compareBy({ order.indexOf(it.lang ?: "?") }, { if (it.added) 0 else 1 }))
            }

    fun selectedAudio(p: Player): TrackRef? = p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        .firstNotNullOfOrNull { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { TrackRef(g, it) } }

    fun selectedSub(p: Player): TrackRef? = p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        .firstNotNullOfOrNull { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { TrackRef(g, it) } }

    /**
     * Shortcuts for the bar: only English and Croatian sound (with Croatian or English
     * subtitles). Every other language — Hindi, Japanese, German… — is under "Other…".
     */
    fun presets(p: Player): List<Preset> {
        val subs = subtitleOptions(p).filter { !it.forced }
        // A subtitle file you added yourself wins, then normal ones, then CC.
        fun bestSub(lang: String) = subs.filter { it.lang == lang }.minByOrNull { (if (it.added) 0 else 2) + (if (it.cc) 1 else 0) }
        val hrSub = bestSub("hr"); val enSub = bestSub("en")
        // One track per language: the original one if it's English/Croatian, else the one with most channels.
        val audios = audioOptions(p).filter { !it.described && it.lang in setOf("en", "hr") }
            .groupBy { it.lang }.values
            .map { same -> same.firstOrNull { it.original } ?: same.maxBy { it.channels } }
            .sortedBy { if (it.original) 0 else if (it.lang == "en") 1 else 2 }
        fun withSubs(a: AudioOption, s: SubOption) =
            if (s.lang == a.lang) "${a.shortLabel} with Subtitles" else "${a.shortLabel} with ${name(s.lang)} Subtitles"
        val out = mutableListOf<Preset>()
        audios.forEach { a ->
            out += Preset(a, null, a.shortLabel)
            if (a.lang == "en") {
                hrSub?.let { out += Preset(a, it, withSubs(a, it)) }
                enSub?.let { out += Preset(a, it, withSubs(a, it)) }
            }
        }
        return out
    }

    fun isActive(p: Player, preset: Preset): Boolean {
        val s = selectedSub(p)
        return isCurrent(p, preset.audio) && (if (preset.sub == null) s == null else preset.sub.ref.same(s))
    }

    /** Returns false when the switch restarts playback through the server. */
    fun selectAudio(p: Player, a: AudioOption): Boolean {
        if (isCurrent(p, a)) return true
        val ref = a.ref
        if (ref != null && AudioSource.transcodingIndex == null) {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .setOverrideForType(TrackSelectionOverride(ref.group.mediaTrackGroup, ref.index)).build()
            return true
        }
        val idx = a.serverIndex ?: return true
        val sub = subtitleOptions(p).firstOrNull { it.ref.same(selectedSub(p)) }
        AudioSource.pendingSub = sub?.lang to (sub?.added == true)
        AudioSource.onSwitch?.invoke(idx)
        return false
    }

    /** After a restart through the server: turn the same subtitle language back on. */
    fun applyPendingSub(p: Player) {
        val (lang, added) = AudioSource.pendingSub ?: return
        val subs = subtitleOptions(p)
        if (lang != null && subs.isEmpty()) return            // tracks not there yet
        AudioSource.pendingSub = null
        val pick = subs.filter { it.lang == lang && !it.forced }.minByOrNull { if (it.added == added) 0 else 1 }
        selectSub(p, pick)
    }

    fun selectSub(p: Player, s: SubOption?) {
        val b = p.trackSelectionParameters.buildUpon()
        if (s == null) b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        else b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(s.ref.group.mediaTrackGroup, s.ref.index))
        p.trackSelectionParameters = b.build()
    }

    fun apply(p: Player, preset: Preset) {
        if (selectAudio(p, preset.audio)) selectSub(p, preset.sub)
        else AudioSource.pendingSub = preset.sub?.lang to (preset.sub?.added == true)
    }
}

/** Subtitle size and look, chosen under ⚙ and remembered on this TV. */
object SubtitleLook {
    val SIZES = listOf("Small" to 0.9f, "Medium" to 1.12f, "Large" to 1.4f)
    val STYLES = listOf("Drop Shadow", "Black Box", "Yellow", "Light Box")

    private fun prefs(c: Context) = c.getSharedPreferences("kurtflix", Context.MODE_PRIVATE)
    fun size(c: Context) = prefs(c).getInt("sub_size", 1).coerceIn(0, 2)
    fun style(c: Context) = prefs(c).getInt("sub_style", 0).coerceIn(0, 3)
    fun setSize(c: Context, v: Int) = prefs(c).edit().putInt("sub_size", v).apply()
    fun setStyle(c: Context, v: Int) = prefs(c).edit().putInt("sub_style", v).apply()

    val typeface: Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)

    /** (text, background, edge type) for a style. */
    fun colors(style: Int): Triple<Int, Int, Int> = when (style) {
        1 -> Triple(Color.WHITE, 0xE6000000.toInt(), CaptionStyleCompat.EDGE_TYPE_NONE)
        2 -> Triple(0xFFFFE94D.toInt(), 0xE6000000.toInt(), CaptionStyleCompat.EDGE_TYPE_NONE)
        3 -> Triple(Color.BLACK, 0xF2F2F2F2.toInt(), CaptionStyleCompat.EDGE_TYPE_NONE)
        else -> Triple(Color.WHITE, Color.TRANSPARENT, CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW)
    }

    /** Applies the chosen look to the player's subtitles. File styling is always ignored. */
    fun apply(c: Context, sub: SubtitleView) {
        val (fg, bg, edge) = colors(style(c))
        sub.setApplyEmbeddedStyles(false)
        sub.setApplyEmbeddedFontSizes(false)
        sub.setStyle(CaptionStyleCompat(fg, bg, Color.TRANSPARENT, edge, 0xE6000000.toInt(), typeface))
        sub.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * SIZES[size(c)].second)
    }

    /** Makes a TextView look like a subtitle in the given style (for previews). */
    fun preview(tv: TextView, style: Int, sizeSp: Float) {
        val (fg, bg, edge) = colors(style)
        tv.typeface = typeface
        tv.textSize = sizeSp
        tv.setTextColor(fg)
        tv.setBackgroundColor(bg)
        val pad = (tv.resources.displayMetrics.density * 6).toInt()
        tv.setPadding(if (bg != Color.TRANSPARENT) pad else 0, pad / 3, if (bg != Color.TRANSPARENT) pad else 0, pad / 3)
        if (edge == CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW) tv.setShadowLayer(6f, 2f, 2f, 0xE6000000.toInt())
        else tv.setShadowLayer(0f, 0f, 0f, 0)
    }
}
