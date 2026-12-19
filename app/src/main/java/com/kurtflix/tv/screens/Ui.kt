package com.kurtflix.tv.screens

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/** Colours shared by all screens. */
object Palette {
    const val BG = 0xFF0B0D12.toInt()
    const val SURFACE = 0xFF161A22.toInt()
    const val SURFACE_HIGH = 0xFF232836.toInt()
    const val GLASS = 0xF01C2030.toInt()
    const val ACCENT = 0xFF8B5CF6.toInt()
    const val ACCENT_SOFT = 0xFFB79CFF.toInt()
    const val TEXT = Color.WHITE
    const val TEXT_DIM = 0xFFB8BCC8.toInt()
    const val TEXT_FAINT = 0xFF7D8290.toInt()
    const val DARK_TEXT = 0xFF111111.toInt()
    const val BADGE = 0xCC12141B.toInt()
    const val PILL = 0x59FFFFFF
}

fun Context.dp(v: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()
fun Context.dp(v: Int): Int = dp(v.toFloat())
fun View.dp(v: Int): Int = context.dp(v)

// ------------------------------------------------------------ layout params shortcuts

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun lp(w: Int, h: Int) = ViewGroup.MarginLayoutParams(w, h)
fun frameLp(w: Int, h: Int, gravity: Int = Gravity.NO_GRAVITY) = FrameLayout.LayoutParams(w, h, gravity)
fun linearLp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

fun <T : ViewGroup.MarginLayoutParams> T.margins(l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0): T =
    apply { setMargins(l, t, r, b) }

// ------------------------------------------------------------ text

enum class TextKind(val sp: Float, val bold: Boolean, val color: Int, val shadow: Boolean = false) {
    Display(40f, true, Palette.TEXT, true),
    Title(26f, true, Palette.TEXT, true),
    RowTitle(17f, true, Palette.TEXT),
    Meta(13f, true, Palette.TEXT),
    Body(14f, false, Palette.TEXT),
    Small(12f, false, Palette.TEXT_DIM),
    Button(15f, true, Palette.TEXT),
    Badge(11f, true, Palette.TEXT),
}

fun Context.text(kind: TextKind, value: CharSequence? = null, maxLines: Int = 1): TextView =
    TextView(this).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, kind.sp)
        setTextColor(kind.color)
        typeface = if (kind.bold) Typeface.DEFAULT_BOLD else Typeface.create("sans-serif-medium", Typeface.NORMAL)
        if (kind.shadow) setShadowLayer(8f, 0f, 2f, 0x99000000.toInt())
        this.maxLines = maxLines
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        if (value != null) text = value
        if (kind == TextKind.Body) setLineSpacing(dp(4).toFloat(), 1f)
    }

// ------------------------------------------------------------ shapes

fun rounded(color: Int, radiusPx: Float, strokePx: Int = 0, strokeColor: Int = 0): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx
        if (strokePx > 0) setStroke(strokePx, strokeColor)
    }

fun gradient(orientation: GradientDrawable.Orientation, vararg colors: Int) =
    GradientDrawable(orientation, colors)

/** Clip a view (and its image) to rounded corners, done by the GPU. */
fun View.roundCorners(radiusPx: Float) {
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
        }
    }
    clipToOutline = true
}

fun focusedStates(focused: Drawable, normal: Drawable) = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_focused), focused)
    addState(intArrayOf(), normal)
}

fun focusedColors(focused: Int, normal: Int) = ColorStateList(
    arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
    intArrayOf(focused, normal),
)

fun Context.icon(res: Int): Drawable = ContextCompat.getDrawable(this, res)!!.mutate()

/** Grow slightly when focused, like the buttons on Netflix. */
fun View.scaleOnFocus(scale: Float = 1.06f) {
    val previous = onFocusChangeListener
    setOnFocusChangeListener { v, has ->
        v.animate().scaleX(if (has) scale else 1f).scaleY(if (has) scale else 1f).setDuration(120).start()
        previous?.onFocusChange(v, has)
    }
}

// ------------------------------------------------------------ buttons

/**
 * Rounded "pill" button: white with dark text when focused, translucent grey otherwise.
 * [iconRes] is optional (e.g. a play triangle).
 */
fun Context.pillButton(label: String, iconRes: Int? = null, onClick: () -> Unit): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        minimumWidth = dp(130)
        setPadding(dp(22), dp(10), dp(22), dp(10))
        background = focusedStates(
            rounded(Color.WHITE, dp(30).toFloat()),
            rounded(Palette.PILL, dp(30).toFloat()),
        )
        val colors = focusedColors(Palette.DARK_TEXT, Color.WHITE)
        if (iconRes != null) {
            addView(ImageView(context).apply {
                setImageDrawable(context.icon(iconRes))
                imageTintList = colors
                isDuplicateParentStateEnabled = true
            }, linearLp(dp(20), dp(20)).margins(r = dp(8)))
        }
        addView(text(TextKind.Button, label).apply {
            setTextColor(colors)
            isDuplicateParentStateEnabled = true
            tag = "label"
        })
        setOnClickListener { onClick() }
        scaleOnFocus()
    }

/** Plain list button (icon + label) that becomes a white pill when focused. */
fun Context.listButton(label: String, iconRes: Int, onClick: () -> Unit): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isClickable = true
        setPadding(dp(18), dp(9), dp(22), dp(9))
        background = focusedStates(rounded(Color.WHITE, dp(30).toFloat()), ColorDrawable(Color.TRANSPARENT))
        val colors = focusedColors(Palette.DARK_TEXT, Color.WHITE)
        addView(ImageView(context).apply {
            setImageDrawable(context.icon(iconRes))
            imageTintList = colors
            isDuplicateParentStateEnabled = true
            tag = "icon"
        }, linearLp(dp(20), dp(20)).margins(r = dp(12)))
        addView(text(TextKind.Button, label).apply {
            setTextColor(colors)
            isDuplicateParentStateEnabled = true
            tag = "label"
        })
        setOnClickListener { onClick() }
    }

fun LinearLayout.setButtonLabel(label: String) {
    (findViewWithTag<TextView>("label"))?.text = label
}

/** Small dark chip ("Recently added", "4K", "★ 8.1"). */
fun Context.badge(label: String, accent: Boolean = false): TextView =
    text(TextKind.Badge, label).apply {
        setPadding(dp(8), dp(4), dp(8), dp(4))
        background = rounded(if (accent) Palette.ACCENT else Palette.BADGE, dp(6).toFloat())
    }

/** Outlined chip (HD, 5.1, CC, 16+) for the details page. */
fun Context.outlineBadge(label: String): TextView =
    text(TextKind.Badge, label).apply {
        setPadding(dp(6), dp(2), dp(6), dp(2))
        background = rounded(Color.TRANSPARENT, dp(4).toFloat(), dp(1), 0xCCFFFFFF.toInt())
    }

fun ViewGroup.addAll(vararg views: View) = views.forEach { addView(it) }
