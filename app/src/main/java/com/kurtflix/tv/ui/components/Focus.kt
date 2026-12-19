package com.kurtflix.tv.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * Remembers which element had focus last on a screen, so that coming back
 * (closing the details page, for example) puts focus exactly where it was.
 */
class FocusMemory {
    var last: FocusRequester? = null
    fun restore(): Boolean = runCatching {
        val r = last ?: return false
        r.requestFocus()
        true
    }.getOrDefault(false)
}

val LocalFocusMemory = compositionLocalOf { FocusMemory() }

/** Attach to any focusable element (before .clickable) to have it remembered. */
@Composable
fun Modifier.rememberFocus(requester: FocusRequester = remember { FocusRequester() }): Modifier {
    val memory = LocalFocusMemory.current
    return this
        .focusRequester(requester)
        .onFocusChanged { if (it.isFocused) memory.last = requester }
}

/**
 * Netflix-style horizontal scrolling: the focused card always slides to the
 * left edge of the row instead of the list scrolling only as little as needed.
 */
private object PinToStartSpec : BringIntoViewSpec {
    override val scrollAnimationSpec: AnimationSpec<Float> = tween(durationMillis = 260)
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset
}

/** Vertical lists scroll themselves (see rows), so automatic scrolling is switched off. */
private object NoAutoScrollSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

@Composable
fun PinToStart(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalBringIntoViewSpec provides PinToStartSpec, content = content)

@Composable
fun NoAutoScroll(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalBringIntoViewSpec provides NoAutoScrollSpec, content = content)
