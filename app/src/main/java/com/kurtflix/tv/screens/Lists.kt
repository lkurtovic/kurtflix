package com.kurtflix.tv.screens

import android.content.Context
import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * A list that, whenever an item inside it gets focus, slides that item to the
 * start (left edge for rows, top edge for the page) instead of scrolling as
 * little as possible. That is what makes the Netflix rows feel "pinned".
 */
class PinLayoutManager(
    context: Context,
    orientation: Int,
    private val startOffsetPx: Int = 0,
) : LinearLayoutManager(context, orientation, false) {

    /**
     * Netflix doesn't animate: the focused item simply *is* at the start.
     * Instead of scrolling by a distance measured now (wrong as soon as the
     * previous card shrinks), ask for "this item at the start" and let the
     * next layout pass place it exactly, together with the new card widths.
     */
    override fun requestChildRectangleOnScreen(
        parent: RecyclerView,
        child: View,
        rect: Rect,
        immediate: Boolean,
        focusedChildVisible: Boolean,
    ): Boolean {
        val position = getPosition(child)
        val offset = if (orientation == HORIZONTAL) getDecoratedLeft(child) - paddingLeft else getDecoratedTop(child) - paddingTop
        if (offset == startOffsetPx) return false
        scrollToPositionWithOffset(position, startOffsetPx)
        return true
    }

    // Keep the next couple of items laid out off screen so moving right never waits for a new card.
    override fun calculateExtraLayoutSpace(state: RecyclerView.State, extraLayoutSpace: IntArray) {
        val extra = if (orientation == HORIZONTAL) width / 2 else height / 2
        extraLayoutSpace[0] = extra
        extraLayoutSpace[1] = extra
    }
}

/**
 * Horizontal row of cards that remembers which card was focused, so moving
 * up/down into it lands on that card (like Netflix), not on whatever card
 * happens to be under the previous one.
 */
class RowRecyclerView(context: Context) : RecyclerView(context) {
    private var lastFocusedPosition = 0

    init {
        isFocusable = false
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        setHasFixedSize(true)
        clipToPadding = false
        overScrollMode = OVER_SCROLL_NEVER
        setItemViewCacheSize(6)
    }

    override fun requestChildFocus(child: View?, focused: View?) {
        val oldPos = lastFocusedPosition
        val hadFocus = hasFocus()
        val oldPicture = (findViewHolderForAdapterPosition(oldPos)?.itemView as? CardView)?.wideImage?.drawable
        super.requestChildFocus(child, focused)
        if (child != null) {
            val pos = getChildAdapterPosition(child)
            if (pos != NO_POSITION) {
                lastFocusedPosition = pos
                if (hadFocus && pos != oldPos && kotlin.math.abs(pos - oldPos) == 1) animateStep(pos, pos - oldPos, oldPicture)
            }
        }
    }

    /**
     * Netflix's small movement when stepping along a row: the big picture cross-fades
     * and the cards on the right slide one place instead of jumping there.
     * Runs right after the new layout, as a short translation back to 0.
     */
    private fun animateStep(newPos: Int, dir: Int, oldPicture: android.graphics.drawable.Drawable?) {
        val shift = (resources.displayMetrics.density * (CardSize.POSTER + CardSize.GAP)).toInt()
        viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                viewTreeObserver.removeOnPreDrawListener(this)
                for (i in 0 until childCount) {
                    val c = getChildAt(i)
                    val p = getChildAdapterPosition(c)
                    c.animate().cancel()
                    c.translationX = 0f
                    c.alpha = 1f
                    when {
                        p == newPos -> (c as? CardView)?.crossfadeFrom(oldPicture)
                        p < newPos -> Unit                                   // the card you passed just peeks out
                        dir < 0 && p == newPos + 1 -> { c.alpha = 0f; c.animate().alpha(1f).setDuration(200).withLayer().start() }
                        else -> {
                            c.translationX = (if (dir > 0) shift else -shift).toFloat()
                            c.animate().translationX(0f).setDuration(230)
                                .setInterpolator(android.view.animation.DecelerateInterpolator(1.8f)).withLayer().start()
                        }
                    }
                }
                return true
            }
        })
    }

    override fun addFocusables(views: ArrayList<View>, direction: Int, focusableMode: Int) {
        if (!hasFocus()) {
            val remembered = layoutManager?.findViewByPosition(lastFocusedPosition)
            if (remembered != null && remembered.isFocusable) {
                views.add(remembered)
                return
            }
        }
        super.addFocusables(views, direction, focusableMode)
    }

    fun resetFocusMemory() {
        lastFocusedPosition = 0
    }
}
