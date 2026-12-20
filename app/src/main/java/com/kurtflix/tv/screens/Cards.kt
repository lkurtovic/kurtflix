package com.kurtflix.tv.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.imageLoader
import coil.load
import coil.request.ImageRequest
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Format
import com.kurtflix.tv.data.Images

/** Card sizes (dp). The focused card is almost half the screen wide, like Netflix. */
object CardSize {
    const val HEIGHT = 262
    const val POSTER = 174
    const val WIDE = 466
    const val GAP = 12
}

/**
 * Image requests with a fixed pixel size. A picture fetched in advance lands in
 * the memory cache under exactly the key the card asks for later, so the wide
 * picture is on screen in the same frame the card gets focus.
 */
object CardImages {
    fun posterSize(c: Context) = c.dp(CardSize.POSTER) to c.dp(CardSize.HEIGHT)
    fun wideSize(c: Context) = c.dp(CardSize.WIDE) to c.dp(CardSize.HEIGHT)
    fun logoSize(c: Context) = c.dp(220) to c.dp(80)

    fun prefetch(context: Context, items: List<BaseItem>) {
        val loader = context.imageLoader
        val (ww, wh) = wideSize(context)
        val (lw, lh) = logoSize(context)
        items.forEach { item ->
            Images.landscape(item)?.let {
                loader.enqueue(
                    ImageRequest.Builder(context).data(it).size(ww, wh)
                        .bitmapConfig(Bitmap.Config.RGB_565).build()
                )
            }
            Images.logo(item)?.let {
                loader.enqueue(ImageRequest.Builder(context).data(it).size(lw, lh).build())
            }
        }
    }
}

/**
 * One card: an upright poster that widens into a 16:9 picture with the title
 * logo when focused. Only the card's own width changes; everything inside has a
 * fixed size, so the row lays out a single view per animation frame.
 */
class CardView(context: Context) : FrameLayout(context) {
    val poster = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val posterTitle = context.text(TextKind.Meta, maxLines = 3).apply {
        gravity = Gravity.CENTER
        setPadding(dp(8), 0, dp(8), 0)
    }
    val wide = FrameLayout(context).apply { alpha = 0f; visibility = INVISIBLE }
    val wideImage = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    val logo = ImageView(context).apply {
        adjustViewBounds = true
        scaleType = ImageView.ScaleType.FIT_START
        maxWidth = dp(220)
        maxHeight = dp(80)
    }
    val logoText = context.text(TextKind.RowTitle, maxLines = 2).apply { setShadowLayer(8f, 0f, 2f, 0x99000000.toInt()) }
    val badges = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
    private val progressTrack = View(context).apply { setBackgroundColor(0x66FFFFFF) }
    private val progressFill = View(context).apply { setBackgroundColor(Palette.ACCENT) }

    init {
        isFocusable = true
        isClickable = true
        layoutParams = RecyclerView.LayoutParams(dp(CardSize.POSTER), dp(CardSize.HEIGHT))
        background = ColorDrawable(Palette.SURFACE)
        roundCorners(dp(10).toFloat())
        foreground = focusedStates(
            rounded(Color.TRANSPARENT, dp(10).toFloat(), dp(3), Color.WHITE),
            ColorDrawable(Color.TRANSPARENT),
        )

        addView(poster, frameLp(dp(CardSize.POSTER), MATCH))
        addView(posterTitle, frameLp(dp(CardSize.POSTER), MATCH))

        wide.addView(wideImage, frameLp(MATCH, MATCH))
        wide.addView(View(context).apply {
            background = gradient(GradientDrawable.Orientation.TOP_BOTTOM, 0x00000000, 0x00000000, 0xCC000000.toInt())
        }, frameLp(MATCH, MATCH))
        val bottom = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            setPadding(dp(14), 0, dp(12), dp(14))
        }
        val logoBox = FrameLayout(context)
        logoBox.addView(logo, frameLp(WRAP, WRAP, Gravity.BOTTOM or Gravity.START))
        logoBox.addView(logoText, frameLp(WRAP, WRAP, Gravity.BOTTOM or Gravity.START))
        bottom.addView(logoBox, linearLp(0, WRAP, 1f))
        bottom.addView(badges, linearLp(WRAP, WRAP))
        wide.addView(bottom, frameLp(MATCH, WRAP, Gravity.BOTTOM))
        addView(wide, frameLp(dp(CardSize.WIDE), MATCH))

        addView(progressTrack, frameLp(MATCH, dp(4), Gravity.BOTTOM))
        addView(progressFill, frameLp(0, dp(4), Gravity.BOTTOM))
    }

    fun bind(item: BaseItem, showProgress: Boolean) {
        // Back to the resting state (views get reused for other titles).
        layoutParams = (layoutParams ?: RecyclerView.LayoutParams(0, 0)).apply { width = dp(CardSize.POSTER) }
        wide.alpha = 0f
        wide.visibility = INVISIBLE

        val (pw, ph) = CardImages.posterSize(context)
        val posterUrl = Images.poster(item)
        posterTitle.text = item.seriesName ?: item.name
        posterTitle.visibility = if (posterUrl == null) VISIBLE else GONE
        if (posterUrl != null) poster.load(posterUrl) { size(pw, ph); crossfade(false) } else { poster.dispose(); poster.setImageDrawable(null) }

        // The wide picture and logo are requested now too (memory cache, exact size),
        // so they are decoded before the card is focused.
        val (ww, wh) = CardImages.wideSize(context)
        val wideUrl = Images.landscape(item)
        if (wideUrl != null) wideImage.load(wideUrl) { size(ww, wh); bitmapConfig(Bitmap.Config.RGB_565); crossfade(false) }
        else { wideImage.dispose(); wideImage.setImageDrawable(null) }

        val (lw, lh) = CardImages.logoSize(context)
        val logoUrl = Images.logo(item)
        logoText.text = item.seriesName ?: item.name
        if (wideUrl != null && Images.landscapeHasTitle(item)) {
            // The picture already has the name on it: don't print it a second time.
            logo.dispose()
            logo.visibility = GONE
            logoText.visibility = GONE
        } else if (logoUrl != null) {
            logoText.visibility = GONE
            logo.visibility = VISIBLE
            logo.load(logoUrl) {
                size(lw, lh)
                crossfade(false)
                listener(onError = { _, _ -> logo.visibility = GONE; logoText.visibility = VISIBLE })
            }
        } else {
            logo.dispose()
            logo.visibility = GONE
            logoText.visibility = VISIBLE
        }

        badges.removeAllViews()
        item.episodeLabel?.let { badges.addView(context.badge(it), badgeLp()) }
        if (!showProgress && Format.isRecentlyAdded(item)) badges.addView(context.badge("New", accent = true), badgeLp())
        Format.rating(item.communityRating)?.let { badges.addView(context.badge("★ $it"), badgeLp()) }

        val p = if (showProgress) item.progress else 0f
        progressTrack.visibility = if (p > 0f) VISIBLE else GONE
        progressFill.visibility = if (p > 0f) VISIBLE else GONE
        progressFill.tag = p
        requestLayout()
    }

    private fun badgeLp() = linearLp(WRAP, WRAP).margins(l = dp(6))

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // Progress fill follows the card's current width.
        val p = (progressFill.tag as? Float) ?: 0f
        if (p > 0f) {
            val w = ((right - left) * p).toInt()
            progressFill.layout(0, progressFill.top, w, progressFill.bottom)
        }
    }

    /** No grow/shrink animation, like Netflix: the focused card is simply wide. */
    /**
     * Netflix-style change of the big picture: the previous picture fades out over the
     * new one (~0.18 s), so moving along a row feels like motion, not a jump.
     */
    fun crossfadeFrom(previous: android.graphics.drawable.Drawable?) {
        val d = previous?.constantState?.newDrawable()?.mutate() ?: return
        val ghost = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageDrawable(d) }
        wide.addView(ghost, 1, frameLp(MATCH, MATCH))
        // Lay it out right now: added during a draw it would otherwise only appear a frame
        // later — new picture, old picture, new picture = the flicker.
        val w = dp(CardSize.WIDE); val h = dp(CardSize.HEIGHT)
        ghost.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        ghost.layout(0, 0, w, h)
        ghost.animate().alpha(0f).setDuration(220).setInterpolator(android.view.animation.DecelerateInterpolator())
            .withLayer().withEndAction { wide.removeView(ghost) }.start()
    }

    fun setFocusedLook(focused: Boolean) {
        layoutParams.width = dp(if (focused) CardSize.WIDE else CardSize.POSTER)
        wide.alpha = 1f
        wide.visibility = if (focused) VISIBLE else INVISIBLE
        requestLayout()
    }
}

private object ItemDiff : DiffUtil.ItemCallback<BaseItem>() {
    override fun areItemsTheSame(a: BaseItem, b: BaseItem) = a.id == b.id
    override fun areContentsTheSame(a: BaseItem, b: BaseItem) = a == b
}

class CardsAdapter(
    private val showProgress: Boolean,
    private val onClick: (BaseItem) -> Unit,
    private val onFocus: (BaseItem, Int, Boolean) -> Unit,
) : ListAdapter<BaseItem, CardsAdapter.Holder>(ItemDiff) {

    class Holder(val card: CardView) : RecyclerView.ViewHolder(card)

    init { setHasStableIds(true) }

    override fun getItemId(position: Int): Long = getItem(position).id.hashCode().toLong()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(CardView(parent.context))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = getItem(position)
        holder.card.bind(item, showProgress)
        holder.card.setOnClickListener { onClick(item) }
        holder.card.setOnFocusChangeListener { _, has ->
            holder.card.setFocusedLook(has)
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onFocus(getItem(pos), pos, has)
        }
    }

    override fun onViewRecycled(holder: Holder) {
        holder.card.setOnFocusChangeListener(null)
    }
}
