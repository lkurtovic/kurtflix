package com.kurtflix.tv.screens

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import com.kurtflix.tv.R
import com.kurtflix.tv.data.Images
import com.kurtflix.tv.data.Session

/** [always]: shown in the slim collapsed pill too (like Netflix: Search, Home, My List). */
enum class Section(val label: String, val icon: Int, val always: Boolean) {
    Search("Search", R.drawable.ic_search, true),
    Home("Home", R.drawable.ic_home, true),
    Shows("Shows", R.drawable.ic_tv, false),
    Movies("Movies", R.drawable.ic_movie, false),
    MyList("My List", R.drawable.ic_bookmark, true),
}

const val RAIL_COLLAPSED_DP = 64
/** Solid menu colour (Netflix's menu isn't see-through). */
const val RAIL_COLOR = 0xFF26272C.toInt()

/**
 * Left menu. Collapsed: a slim pill of icons. As soon as focus enters it,
 * it opens into a dark glass panel with labels and the profile.
 */
class NavRailView(
    context: Context,
    session: Session,
    private val onSelect: (Section) -> Unit,
    private val onProfile: () -> Unit,
) : FrameLayout(context) {

    var selected: Section = Section.Home
        set(value) {
            field = value
            refreshSelection()
        }

    private val scrim = View(context).apply {
        background = gradient(GradientDrawable.Orientation.LEFT_RIGHT, 0xF0000000.toInt(), 0xB0000000.toInt(), 0x00000000)
        alpha = 0f
    }
    private val pill = object : LinearLayout(context) {
        // Entering the menu from the right lands on the current section.
        override fun addFocusables(views: ArrayList<View>, direction: Int, focusableMode: Int) {
            if (!hasFocus()) {
                items[selected]?.let { views.add(it); return }
            }
            super.addFocusables(views, direction, focusableMode)
        }
    }
    private val items = LinkedHashMap<Section, LinearLayout>()
    private val labels = mutableListOf<TextView>()
    private val profileBox = LinearLayout(context)
    private val profileTexts = LinearLayout(context)
    private var expanded = false

    private val focusListener = ViewTreeObserver.OnGlobalFocusChangeListener { _, newFocus ->
        setExpanded(newFocus != null && isDescendant(newFocus))
    }

    init {
        layoutParams = FrameLayout.LayoutParams(dp(RAIL_COLLAPSED_DP), MATCH)
        clipChildren = false
        addView(scrim, frameLp(dp(420), MATCH))

        // ---- profile (top left)
        profileBox.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isClickable = true
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = focusedStates(rounded(Color.WHITE, dp(12).toFloat()), ColorDrawable(Color.TRANSPARENT))
            setOnClickListener { onProfile() }
        }
        profileBox.addView(avatar(context, session, 26), linearLp(dp(26), dp(26)))
        profileTexts.orientation = LinearLayout.VERTICAL
        profileTexts.visibility = GONE
        profileTexts.addView(context.text(TextKind.Button, session.userName).apply {
            setTextColor(focusedColors(Palette.DARK_TEXT, Color.WHITE)); isDuplicateParentStateEnabled = true
        })
        profileTexts.addView(context.text(TextKind.Small, "Switch profiles").apply {
            setTextColor(focusedColors(0xFF444444.toInt(), Palette.TEXT_DIM)); isDuplicateParentStateEnabled = true
        })
        profileTexts.isDuplicateParentStateEnabled = true
        profileBox.addView(profileTexts, linearLp(WRAP, WRAP).margins(l = dp(10), r = dp(10)))
        addView(profileBox, frameLp(WRAP, WRAP, Gravity.TOP or Gravity.START).margins(l = dp(16), t = dp(40)))

        // ---- section pill
        pill.orientation = LinearLayout.VERTICAL
        pill.setPadding(dp(4), dp(6), dp(4), dp(6))
        pill.background = rounded(RAIL_COLOR, dp(12).toFloat(), dp(1), 0x26FFFFFF)
        pill.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        Section.entries.forEach { section ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isFocusable = true
                isClickable = true
                setPadding(dp(5), 0, dp(5), 0)
                background = focusedStates(rounded(Color.WHITE, dp(8).toFloat()), ColorDrawable(Color.TRANSPARENT))
                setOnClickListener { onSelect(section) }
            }
            val colors = focusedColors(Palette.DARK_TEXT, 0xFFC9CCD6.toInt())
            row.addView(ImageView(context).apply {
                setImageDrawable(context.icon(section.icon))
                imageTintList = colors
                isDuplicateParentStateEnabled = true
                tag = "icon"
            }, linearLp(dp(17), dp(17)))
            val label = context.text(TextKind.Button, section.label).apply {
                setTextColor(colors)
                isDuplicateParentStateEnabled = true
                visibility = GONE
            }
            labels += label
            row.addView(label, linearLp(WRAP, WRAP).margins(l = dp(16)))
            pill.addView(row, linearLp(MATCH, dp(30)).margins(b = dp(2)))
            items[section] = row
        }
        addView(pill, frameLp(WRAP, WRAP, Gravity.CENTER_VERTICAL or Gravity.START).margins(l = dp(16), t = dp(20)))

        refreshSelection()
    }

    /** The menu item focus should land on when entering the menu. */
    fun entryView(): View? = items[selected]

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalFocusChangeListener(focusListener)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalFocusChangeListener(focusListener)
        super.onDetachedFromWindow()
    }

    private fun isDescendant(v: View): Boolean {
        var p: Any? = v
        while (p is View) {
            if (p === this) return true
            p = p.parent
        }
        return false
    }

    private fun refreshSelection() {
        items.forEach { (section, row) ->
            // Collapsed: only the always-on icons plus the page you're on. Open: everything.
            row.visibility = if (expanded || section.always || section == selected) VISIBLE else GONE
            row.setPadding(dp(if (expanded) 12 else 5), 0, dp(if (expanded) 20 else 5), 0)
            val icon = row.findViewWithTag<ImageView>("icon")
            val color = if (section == selected) Color.WHITE else 0xFFC9CCD6.toInt()
            if (!row.isFocused) icon.imageTintList = focusedColors(Palette.DARK_TEXT, color)
            row.background = focusedStates(
                rounded(Color.WHITE, dp(9).toFloat()),
                if (section == selected && expanded) rounded(0x33FFFFFF, dp(9).toFloat()) else ColorDrawable(Color.TRANSPARENT),
            )
        }
    }

    private fun setExpanded(value: Boolean) {
        if (value == expanded) return
        expanded = value
        labels.forEach { it.visibility = if (value) VISIBLE else GONE }
        profileTexts.visibility = if (value) VISIBLE else GONE
        pill.background = rounded(RAIL_COLOR, dp(12).toFloat(), dp(1), 0x26FFFFFF)
        (pill.layoutParams as LayoutParams).width = if (value) dp(240) else WRAP
        pill.setPadding(dp(if (value) 10 else 4), dp(if (value) 12 else 6), dp(if (value) 10 else 4), dp(if (value) 12 else 6))
        scrim.animate().alpha(if (value) 1f else 0f).setDuration(150).start()
        layoutParams = layoutParams.apply { width = if (value) dp(420) else dp(RAIL_COLLAPSED_DP) }
        refreshSelection()
    }

    companion object {
        /** Round-cornered profile picture, or the first letter on a coloured square. */
        fun avatar(context: Context, session: Session, sizeDp: Int): View {
            val box = FrameLayout(context)
            val colors = intArrayOf(0xFF8B5CF6.toInt(), 0xFFE11D48.toInt(), 0xFF0EA5E9.toInt(), 0xFF10B981.toInt(), 0xFFF59E0B.toInt())
            box.background = rounded(colors[(session.userName.hashCode() and 0x7fffffff) % colors.size], context.dp(sizeDp / 5).toFloat())
            box.roundCorners(context.dp(sizeDp / 5).toFloat())
            box.addView(context.text(TextKind.Title, session.userName.take(1).uppercase()).apply {
                textSize = sizeDp * 0.45f
                gravity = Gravity.CENTER
            }, frameLp(MATCH, MATCH))
            val local = com.kurtflix.tv.data.Avatars.forUser(com.kurtflix.tv.KurtflixApp.instance.sessions, session.userId)
            val url = Images.userAvatar(session.serverUrl, session.userId, session.avatarTag)
            if (local != null) {
                box.addView(ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageResource(local)
                }, frameLp(MATCH, MATCH))
            } else if (url != null) {
                box.addView(ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    load(url)
                }, frameLp(MATCH, MATCH))
            }
            return box
        }
    }
}
