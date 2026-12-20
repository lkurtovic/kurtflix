package com.kurtflix.tv.screens

import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.kurtflix.tv.KurtflixApp
import com.kurtflix.tv.R
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Format
import com.kurtflix.tv.data.Images
import com.kurtflix.tv.ui.player.PlayerActivity
import kotlinx.coroutines.launch

/** Full-screen page for one film or series. */
class DetailsActivity : ComponentActivity() {

    private val library get() = KurtflixApp.instance.library
    private lateinit var itemId: String

    private lateinit var backdrop: ImageView
    private lateinit var header: LinearLayout
    private lateinit var adapter: PageAdapter
    private lateinit var page: RecyclerView
    private lateinit var status: TextView

    private var item: BaseItem? = null
    private var nextEpisode: BaseItem? = null
    private var favorite = false
    private var firstResume = true

    // header views
    private val logo by lazy { ImageView(this).apply { adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_START; maxWidth = dp(360); maxHeight = dp(120) } }
    private val titleText by lazy { text(TextKind.Display, maxLines = 2) }
    private val metaRow by lazy { LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL } }
    private val tagline by lazy { text(TextKind.Body).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD } }
    private val overview by lazy { text(TextKind.Body, maxLines = 4) }
    private val cast by lazy { text(TextKind.Small) }
    private val director by lazy { text(TextKind.Small) }
    private val playButton by lazy { pillButton("Play", R.drawable.ic_play) { onPlay(fromStart = false) } }
    private val restartButton by lazy { listButton("Play from beginning", R.drawable.ic_replay) { onPlay(fromStart = true) } }
    private val episodesButton by lazy { listButton("Episodes & Seasons", R.drawable.ic_list) { openEpisodes() } }
    private val listButtonView by lazy { listButton("Add to My List", R.drawable.ic_add) { toggleFavorite() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        itemId = intent.getStringExtra(EXTRA_ID) ?: return finish()

        val root = FrameLayout(this).apply { setBackgroundColor(Palette.BG) }
        backdrop = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        root.addView(backdrop, frameLp(MATCH, MATCH))
        root.addView(View(this).apply {
            background = gradient(GradientDrawable.Orientation.LEFT_RIGHT, Palette.BG, 0xE60B0D12.toInt(), 0x330B0D12, 0x000B0D12)
        }, frameLp(MATCH, MATCH))
        root.addView(View(this).apply {
            background = gradient(GradientDrawable.Orientation.TOP_BOTTOM, 0x000B0D12, 0x000B0D12, Palette.BG)
        }, frameLp(MATCH, MATCH))

        header = buildHeader()
        adapter = PageAdapter(contentStartPx = dp(56), onOpen = { open(it) }, onPlay = {})
        page = pageList(adapter, topPaddingPx = 0)
        root.addView(page, frameLp(MATCH, MATCH))
        status = centerMessage("Loading…")
        root.addView(status, frameLp(MATCH, MATCH))
        setContentView(root)
        if (Perf.SHOW_HUD) Perf.attachHud(this)

        load(focus = true)
    }

    override fun onResume() {
        super.onResume()
        if (firstResume) { firstResume = false; return }
        load(focus = false) // e.g. resume position changed after watching
    }

    private fun buildHeader(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(56), dp(40), 0, dp(20))
        layoutParams = RecyclerView.LayoutParams(dp(620), WRAP)
        descendantFocusability = android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS

        val titleBox = FrameLayout(context)
        titleBox.addView(logo, frameLp(WRAP, WRAP, Gravity.BOTTOM))
        titleBox.addView(titleText, frameLp(dp(560), WRAP, Gravity.BOTTOM))
        addView(titleBox, linearLp(WRAP, WRAP))
        addView(metaRow, linearLp(WRAP, WRAP).margins(t = dp(14)))
        addView(tagline, linearLp(dp(520), WRAP).margins(t = dp(12)))
        addView(overview, linearLp(dp(520), WRAP).margins(t = dp(8)))
        addView(cast, linearLp(dp(520), WRAP).margins(t = dp(10)))
        addView(director, linearLp(dp(520), WRAP))
        val buttons = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        buttons.addView(playButton, linearLp(dp(320), WRAP).margins(b = dp(6)))
        buttons.addView(restartButton, linearLp(WRAP, WRAP).margins(b = dp(2)))
        buttons.addView(episodesButton, linearLp(WRAP, WRAP).margins(b = dp(2)))
        buttons.addView(listButtonView, linearLp(WRAP, WRAP))
        addView(buttons, linearLp(WRAP, WRAP).margins(t = dp(20)))
    }

    private var collection: List<BaseItem> = emptyList()

    private fun load(focus: Boolean) {
        lifecycleScope.launch {
            try {
                val loaded = library.item(itemId)
                item = loaded
                if (loaded.isCollection && collection.isEmpty())
                    collection = runCatching { library.children(loaded.id) }.getOrDefault(emptyList())
                favorite = loaded.userData?.isFavorite == true
                nextEpisode = when {
                    loaded.isSeries -> runCatching { library.nextEpisodeFor(loaded.id) }.getOrNull()
                    loaded.isCollection -> collection.let { list ->
                        list.firstOrNull { it.userData?.played != true } ?: list.firstOrNull()
                    }
                    else -> null
                }
                fillHeader(loaded)
                status.visibility = View.GONE
                if (adapter.itemCount == 0) {
                    val similar = if (loaded.isCollection) emptyList()
                        else runCatching { library.similar(itemId) }.getOrDefault(emptyList())
                    adapter.submit(buildList {
                        add(PageItem.Custom("header", header))
                        if (collection.isNotEmpty()) add(PageItem.Row(RowData("In This Collection", collection)))
                        if (similar.isNotEmpty()) add(PageItem.Row(RowData("More Like This", similar)))
                    })
                }
                if (focus) page.postDelayed({ playButton.requestFocus() }, 60)
            } catch (e: Exception) {
                status.text = "Couldn't load: ${e.message}"
            }
        }
    }

    private fun fillHeader(it: BaseItem) {
        backdrop.load(Images.backdrop(it)) { crossfade(200) }
        titleText.text = it.name
        val logoUrl = Images.logo(it)
        if (logoUrl != null) {
            titleText.visibility = View.GONE
            logo.visibility = View.VISIBLE
            logo.load(logoUrl) { listener(onError = { _, _ -> logo.visibility = View.GONE; titleText.visibility = View.VISIBLE }) }
        } else {
            logo.visibility = View.GONE
            titleText.visibility = View.VISIBLE
        }

        metaRow.removeAllViews()
        val parts = buildList {
            it.productionYear?.let { y -> add(y.toString()) }
            it.genres.firstOrNull()?.let { g -> add(g) }
            if (it.isSeries) it.childCount?.let { c -> add(if (c == 1) "1 Season" else "$c Seasons") }
            else Format.duration(it.runTimeTicks)?.let { d -> add(d) }
        }
        metaRow.addView(text(TextKind.Meta, parts.joinToString("  •  ")))
        (Format.qualityBadges(it) + listOfNotNull(it.officialRating)).forEach { b ->
            metaRow.addView(outlineBadge(b), linearLp(WRAP, WRAP).margins(l = dp(8)))
        }
        Format.rating(it.communityRating)?.let { r ->
            metaRow.addView(text(TextKind.Meta, "★ $r").apply { setTextColor(0xFFFFD166.toInt()) }, linearLp(WRAP, WRAP).margins(l = dp(8)))
        }

        val next = nextEpisode
        val tag = when {
            it.isSeries && next != null && next.resumeTicks > 0 -> "Continue ${next.episodeLabel ?: ""}"
            it.taglines.isNotEmpty() -> it.taglines.first()
            else -> null
        }
        tagline.text = tag ?: ""
        tagline.visibility = if (tag == null) View.GONE else View.VISIBLE
        overview.text = it.overview ?: ""
        val actors = it.people.filter { p -> p.type == "Actor" }.take(4).joinToString(", ") { p -> p.name }
        val directors = it.people.filter { p -> p.type == "Director" }.take(2).joinToString(", ") { p -> p.name }
        cast.text = "Cast: $actors"
        cast.visibility = if (actors.isEmpty()) View.GONE else View.VISIBLE
        director.text = "Director: $directors"
        director.visibility = if (directors.isEmpty()) View.GONE else View.VISIBLE

        val target = playTarget()
        playButton.setButtonLabel(
            when {
                it.isSeries && next != null -> (if (next.resumeTicks > 0) "Resume " else "Play ") + (next.episodeLabel?.replace(":", ": ") ?: "")
                it.resumeTicks > 0 -> "Resume"
                else -> "Play"
            }.trim()
        )
        restartButton.visibility = if (target != null && target.resumeTicks > 0) View.VISIBLE else View.GONE
        episodesButton.visibility = if (it.isSeries) View.VISIBLE else View.GONE
        updateFavoriteButton()
    }

    private fun playTarget(): BaseItem? = item?.let { if (it.isSeries || it.isCollection) nextEpisode else it }

    private fun updateFavoriteButton() {
        listButtonView.setButtonLabel(if (favorite) "In My List" else "Add to My List")
        listButtonView.findViewWithTag<ImageView>("icon")?.setImageDrawable(icon(if (favorite) R.drawable.ic_check else R.drawable.ic_add))
    }

    private fun onPlay(fromStart: Boolean) {
        playTarget()?.let { PlayerActivity.start(this, it.id, fromStart) }
    }

    private fun openEpisodes() {
        val it = item ?: return
        startActivity(EpisodesActivity.intent(this, it.id, nextEpisode?.seasonId))
    }

    private fun toggleFavorite() {
        val target = !favorite
        favorite = target
        updateFavoriteButton()
        lifecycleScope.launch {
            runCatching { library.setFavorite(itemId, target) }.onFailure {
                favorite = !target
                updateFavoriteButton()
            }
        }
    }

    private fun open(other: BaseItem) {
        val id = if (other.isEpisode) other.seriesId ?: other.id else other.id
        startActivity(Companion.intent(this, id))
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) Perf.keyPressed()
        return super.dispatchKeyEvent(event)
    }

    companion object {
        private const val EXTRA_ID = "id"
        fun intent(context: Context, id: String) = Intent(context, DetailsActivity::class.java).putExtra(EXTRA_ID, id)
    }
}
