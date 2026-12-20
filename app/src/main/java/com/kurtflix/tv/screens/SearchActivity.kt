package com.kurtflix.tv.screens

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.kurtflix.tv.KurtflixApp
import com.kurtflix.tv.R
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Images
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** On-screen keyboard and genres on the left, results grid on the right. */
class SearchActivity : ComponentActivity() {

    private val library get() = KurtflixApp.instance.library
    private lateinit var queryView: TextView
    private lateinit var title: TextView
    private lateinit var genresColumn: LinearLayout
    private val results = PosterGridAdapter { startActivity(DetailsActivity.intent(this, it.id)) }

    private var query = ""
    private var genre: String? = null
    private var recommendations: List<BaseItem> = emptyList()
    private var job: Job? = null
    private var firstKey: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Palette.BG)
            setPadding(dp(56), dp(28), 0, 0)
        }

        // ---- left: typed text, keyboard, genres
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        queryView = text(TextKind.Body, "Search movies & shows").apply {
            setTextColor(Palette.TEXT_FAINT)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(12), 0)
            background = rounded(Palette.SURFACE, dp(8).toFloat())
        }
        left.addView(queryView, linearLp(MATCH, dp(40)))
        left.addView(buildKeyboard(), linearLp(MATCH, WRAP).margins(t = dp(10)))
        genresColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(genresColumn) }, linearLp(MATCH, 0, 1f).margins(t = dp(14)))
        root.addView(left, linearLp(dp(290), MATCH))

        // ---- right: results
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        title = text(TextKind.Title, "Your Search Recommendations")
        right.addView(title, linearLp(WRAP, WRAP).margins(b = dp(14)))
        right.addView(RecyclerView(this).apply {
            layoutManager = GridLayoutManager(context, 5)
            adapter = results
            itemAnimator = null
            clipToPadding = false
            setPadding(0, dp(4), dp(36), dp(80))
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }, linearLp(MATCH, MATCH))
        root.addView(right, linearLp(0, MATCH, 1f).margins(l = dp(30)))
        setContentView(root)
        if (Perf.SHOW_HUD) Perf.attachHud(this)

        lifecycleScope.launch {
            val genres = runCatching { library.genres("Movie,Series") }.getOrDefault(emptyList())
            genres.forEach { g -> genresColumn.addView(genreButton(g), linearLp(MATCH, WRAP).margins(b = dp(2))) }
            recommendations = runCatching { library.random("Movie,Series", 24) }.getOrDefault(emptyList())
            if (query.isEmpty() && genre == null) results.submitList(recommendations)
        }
        root.postDelayed({ firstKey?.requestFocus() }, 80)
    }

    private fun buildKeyboard(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        top.addView(key(iconRes = R.drawable.ic_space) { type(" ") }, linearLp(0, dp(40), 1f).margins(r = dp(4)))
        top.addView(key(iconRes = R.drawable.ic_backspace) { updateQuery(query.dropLast(1)) }, linearLp(0, dp(40), 1f).margins(r = dp(4)))
        top.addView(key(label = "Clear") { updateQuery("") }, linearLp(0, dp(40), 1f))
        box.addView(top, linearLp(MATCH, WRAP).margins(b = dp(4)))
        val keys = ('a'..'z').map { it.toString() } + (1..9).map { it.toString() } + "0"
        keys.chunked(6).forEach { rowKeys ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowKeys.forEachIndexed { i, k ->
                val v = key(label = k) { type(k) }
                if (firstKey == null) firstKey = v
                row.addView(v, linearLp(0, dp(40), 1f).margins(r = if (i < rowKeys.size - 1) dp(4) else 0))
            }
            box.addView(row, linearLp(MATCH, WRAP).margins(b = dp(4)))
        }
        return box
    }

    private fun key(label: String? = null, iconRes: Int? = null, onClick: () -> Unit): View {
        val colors = focusedColors(Palette.DARK_TEXT, Color.WHITE)
        val frame = FrameLayout(this).apply {
            isFocusable = true
            isClickable = true
            background = focusedStates(rounded(Color.WHITE, dp(6).toFloat()), rounded(Palette.SURFACE_HIGH, dp(6).toFloat()))
            setOnClickListener { onClick() }
        }
        if (iconRes != null) {
            frame.addView(ImageView(this).apply {
                setImageDrawable(icon(iconRes)); imageTintList = colors; isDuplicateParentStateEnabled = true
            }, frameLp(dp(20), dp(20), Gravity.CENTER))
        } else if (label != null) {
            frame.addView(text(TextKind.Button, label).apply {
                setTextColor(colors); isDuplicateParentStateEnabled = true
            }, frameLp(WRAP, WRAP, Gravity.CENTER))
        }
        return frame
    }

    private fun genreButton(name: String): TextView = text(TextKind.Button, name).apply {
        isFocusable = true
        isClickable = true
        setPadding(dp(16), dp(7), dp(16), dp(7))
        background = focusedStates(rounded(Color.WHITE, dp(30).toFloat()), ColorDrawable(Color.TRANSPARENT))
        setTextColor(focusedColors(Palette.DARK_TEXT, Color.WHITE))
        setOnClickListener { pickGenre(name) }
    }

    private fun type(c: String) = updateQuery(query + c)

    private fun updateQuery(q: String) {
        query = q
        genre = null
        queryView.text = if (q.isEmpty()) "Search movies & shows" else q
        queryView.setTextColor(if (q.isEmpty()) Palette.TEXT_FAINT else Palette.TEXT)
        title.text = if (q.isBlank()) "Your Search Recommendations" else "Results for \"$q\""
        job?.cancel()
        if (q.isBlank()) {
            results.submitList(recommendations)
            return
        }
        job = lifecycleScope.launch {
            delay(300) // wait until typing pauses
            results.submitList(runCatching { library.search(q) }.getOrDefault(emptyList()))
        }
    }

    private fun pickGenre(g: String) {
        query = ""
        genre = g
        queryView.text = "Search movies & shows"
        queryView.setTextColor(Palette.TEXT_FAINT)
        title.text = g
        job?.cancel()
        job = lifecycleScope.launch {
            results.submitList(runCatching { library.byGenre(g, "Movie,Series", 60) }.getOrDefault(emptyList()))
        }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) Perf.keyPressed()
        return super.dispatchKeyEvent(event)
    }

}

/** Grid of upright posters (search results). */
class PosterGridAdapter(private val onClick: (BaseItem) -> Unit) :
    ListAdapter<BaseItem, PosterGridAdapter.Holder>(object : DiffUtil.ItemCallback<BaseItem>() {
        override fun areItemsTheSame(a: BaseItem, b: BaseItem) = a.id == b.id
        override fun areContentsTheSame(a: BaseItem, b: BaseItem) = a == b
    }) {

    class Holder(root: FrameLayout, val image: ImageView, val name: TextView) : RecyclerView.ViewHolder(root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val c = parent.context
        // 5 columns: width comes from the grid, height keeps a 2:3 poster shape.
        val root = object : FrameLayout(c) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val w = MeasureSpec.getSize(widthMeasureSpec) - c.dp(14)
                super.onMeasure(
                    MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(w * 3 / 2, MeasureSpec.EXACTLY),
                )
            }
        }.apply {
            isFocusable = true
            isClickable = true
            layoutParams = RecyclerView.LayoutParams(MATCH, WRAP).apply { bottomMargin = c.dp(14); rightMargin = c.dp(14) }
            background = ColorDrawable(Palette.SURFACE)
            roundCorners(c.dp(10).toFloat())
            foreground = focusedStates(
                rounded(Color.TRANSPARENT, c.dp(10).toFloat(), c.dp(3), Color.WHITE),
                ColorDrawable(Color.TRANSPARENT),
            )
        }
        val name = c.text(TextKind.Meta, maxLines = 3).apply { gravity = Gravity.CENTER }
        root.addView(name, frameLp(MATCH, MATCH))
        val image = ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        root.addView(image, frameLp(MATCH, MATCH))
        return Holder(root, image, name)
    }

    override fun onBindViewHolder(h: Holder, position: Int) {
        val item = getItem(position)
        h.name.text = item.name
        val url = Images.poster(item)
        if (url != null) h.image.load(url) { crossfade(false) } else h.image.setImageDrawable(null)
        h.itemView.setOnClickListener { onClick(item) }
    }
}
