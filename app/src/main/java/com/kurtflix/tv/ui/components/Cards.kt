package com.kurtflix.tv.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Format
import com.kurtflix.tv.data.Images
import com.kurtflix.tv.ui.theme.K
import com.kurtflix.tv.ui.theme.KText
import com.kurtflix.tv.ui.theme.KType

// Netflix-sized: the focused card takes almost half the screen width.
val CardHeight = 230.dp
val PosterWidth = 153.dp
val WideWidth = 409.dp

/**
 * Image requests with a fixed pixel size. Because the size is fixed, a picture
 * fetched in advance lands in the memory cache under exactly the key the card
 * asks for later, so it shows in the same frame the card gets focus.
 */
object CardImages {
    private fun px(context: android.content.Context, dp: androidx.compose.ui.unit.Dp) =
        (dp.value * context.resources.displayMetrics.density).toInt()

    fun poster(context: android.content.Context, url: String) = ImageRequest.Builder(context)
        .data(url)
        .size(px(context, PosterWidth), px(context, CardHeight))
        .crossfade(false)
        .build()

    fun wide(context: android.content.Context, url: String) = ImageRequest.Builder(context)
        .data(url)
        .size(px(context, WideWidth), px(context, CardHeight))
        .bitmapConfig(android.graphics.Bitmap.Config.RGB_565) // half the memory, invisible for photos
        .crossfade(false)
        .build()

    fun logo(context: android.content.Context, url: String) = ImageRequest.Builder(context)
        .data(url)
        .size(px(context, 190.dp), px(context, 70.dp))
        .crossfade(false)
        .build()

    /** Warm the memory cache for these cards' focused look. */
    fun prefetch(context: android.content.Context, items: List<BaseItem>) {
        val loader = context.imageLoader
        items.forEach { item ->
            Images.landscape(item)?.let { loader.enqueue(wide(context, it)) }
            Images.logo(item)?.let { loader.enqueue(logo(context, it)) }
        }
    }
}

/** One row on a home screen. */
@androidx.compose.runtime.Immutable
data class MediaRowData(
    val title: String,
    val items: List<BaseItem>,
    val continueWatching: Boolean = false,
)

/**
 * A card that is an upright poster normally and widens to a 16:9 picture
 * with the title logo when it gets focus (the Netflix 2025+ TV effect).
 *
 * Only the poster is built for unfocused cards (cheap); the wide picture and
 * logo were fetched in advance into memory, so they appear the moment the card
 * is focused. The width animation runs in the layout phase (no recomposition).
 */
@Composable
fun MediaCard(
    item: BaseItem,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    showProgress: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    val widthAnim = animateDpAsState(
        targetValue = if (focused) WideWidth else PosterWidth,
        animationSpec = tween(160),
        label = "cardWidth",
    )
    val wideAlpha = animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(120),
        label = "wideAlpha",
    )
    val shape = RoundedCornerShape(10.dp)
    val posterReq = remember(item.id) { Images.poster(item)?.let { CardImages.poster(context, it) } }
    val wideReq = remember(item.id) { Images.landscape(item)?.let { CardImages.wide(context, it) } }
    val logoUrl = remember(item.id) { Images.logo(item) }
    val logoReq = remember(item.id) { logoUrl?.let { CardImages.logo(context, it) } }
    val isNew = remember(item.id) { Format.isRecentlyAdded(item) }
    val rating = remember(item.id) { Format.rating(item.communityRating) }

    Box(
        modifier
            .layout { measurable, _ ->
                val w = widthAnim.value.roundToPx()
                val h = CardHeight.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) { placeable.place(0, 0) }
            }
            .rememberFocus()
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clip(shape)
            .background(K.Surface)
            .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
    ) {
        // Upright poster (always)
        Box(
            Modifier
                .fillMaxHeight()
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .width(PosterWidth)
        ) {
            if (posterReq != null) {
                AsyncImage(posterReq, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                KText(
                    item.seriesName ?: item.name,
                    KType.Meta,
                    Modifier.align(Alignment.Center).padding(8.dp),
                    maxLines = 3,
                )
            }
        }

        // Wide picture + logo, only while focused
        if (focused) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .width(WideWidth)
                    .graphicsLayer { alpha = wideAlpha.value }
            ) {
                if (wideReq != null) {
                    AsyncImage(wideReq, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xCC000000)))
                )
                Row(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 12.dp, bottom = if (showProgress) 16.dp else 12.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    LogoOrTitle(
                        logoUrl = logoUrl,
                        request = logoReq,
                        title = item.seriesName ?: item.name,
                        maxWidth = 190.dp,
                        maxHeight = 70.dp,
                        textStyle = KType.RowTitle,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item.episodeLabel?.let { Badge(it) }
                        if (isNew && !showProgress) Badge("New", accent = true)
                        rating?.let { Badge("★ $it") }
                    }
                }
            }
        }

        if (showProgress && item.progress > 0f) {
            ProgressBar(item.progress, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** Height always reserved under every row for the focused title's details, so rows never change size. */
private val InfoHeight = 84.dp

/**
 * Row title + horizontally scrolling cards. When the row has focus,
 * the focused title's details appear underneath it.
 */
@Composable
fun MediaRow(
    row: MediaRowData,
    onOpen: (BaseItem) -> Unit,
    onRowFocused: () -> Unit,
    modifier: Modifier = Modifier,
    startPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val rowFocused = remember { mutableStateOf(false) }
    val focusedItem = remember { mutableStateOf<BaseItem?>(null) }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    // As soon as the row is on screen, prepare the focused look of its first cards.
    LaunchedEffect(row.items) { CardImages.prefetch(context, row.items.take(5)) }

    Column(
        modifier.onFocusChanged {
            rowFocused.value = it.hasFocus
            if (it.hasFocus) onRowFocused()
        }
    ) {
        KText(row.title, KType.RowTitle, Modifier.padding(start = startPadding, bottom = 10.dp))
        PinToStart {
            LazyRow(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CardHeight)
                    .focusRestorer(),
                contentPadding = PaddingValues(start = startPadding, end = 500.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(row.items, key = { _, it -> it.id }) { index, item ->
                    MediaCard(
                        item = item,
                        onClick = { onOpen(item) },
                        onFocused = {
                            focusedItem.value = item
                            // ...and of the next few cards, before you get there.
                            CardImages.prefetch(context, row.items.drop(index + 1).take(3))
                        },
                        showProgress = row.continueWatching,
                    )
                }
            }
        }
        RowInfo(
            focused = rowFocused,
            item = focusedItem,
            continueWatching = row.continueWatching,
            modifier = Modifier.padding(start = startPadding, top = 14.dp),
        )
    }
}
/** The details under a row. Only this small part redraws when focus moves along the row. */
@Composable
private fun RowInfo(
    focused: State<Boolean>,
    item: State<BaseItem?>,
    continueWatching: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .height(InfoHeight)
            .widthIn(max = 560.dp)
            .graphicsLayer { alpha = if (focused.value) 1f else 0f }
    ) {
        val it = item.value ?: return@Column
        if (continueWatching) {
            KText(
                if (it.isEpisode) "${it.seriesName} · ${it.episodeLabel ?: ""} ${it.name}" else it.name,
                KType.Body,
                maxLines = 1,
            )
            Format.timeLeft(it)?.let { t -> KText(t, KType.Meta, Modifier.padding(top = 4.dp)) }
        } else {
            MetaLine(Format.metaLine(it))
            it.overview?.let { o -> KText(o, KType.Body, Modifier.padding(top = 6.dp), maxLines = 2) }
        }
    }
}
