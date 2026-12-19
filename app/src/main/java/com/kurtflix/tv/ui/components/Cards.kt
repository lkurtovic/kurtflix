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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Format
import com.kurtflix.tv.data.Images
import com.kurtflix.tv.ui.theme.K
import com.kurtflix.tv.ui.theme.KText
import com.kurtflix.tv.ui.theme.KType

val CardHeight = 180.dp
val PosterWidth = 120.dp
val WideWidth = 320.dp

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
 * Speed tricks:
 *  - both pictures are always loaded; focus only fades the wide one in,
 *    so it appears instantly instead of being decoded on focus;
 *  - the width animation is applied during layout, so the card is not
 *    recomposed on every animation frame.
 */
@Composable
fun MediaCard(
    item: BaseItem,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    showProgress: Boolean,
    modifier: Modifier = Modifier,
) {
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
    val posterUrl = remember(item.id) { Images.poster(item) }
    val wideUrl = remember(item.id) { Images.landscape(item, 700) }
    val logoUrl = remember(item.id) { Images.logo(item, 500) }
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
            .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
    ) {
        // Upright poster
        Box(
            Modifier
                .fillMaxHeight()
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .width(PosterWidth)
        ) {
            CoverImage(posterUrl, Modifier.fillMaxSize(), crossfade = false)
            if (posterUrl == null) {
                KText(
                    item.seriesName ?: item.name,
                    KType.Meta,
                    Modifier.align(Alignment.Center).padding(8.dp),
                    maxLines = 3,
                )
            }
        }

        // Wide picture, already loaded, faded in on focus
        Box(
            Modifier
                .fillMaxHeight()
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .width(WideWidth)
                .graphicsLayer { alpha = wideAlpha.value }
        ) {
            CoverImage(wideUrl, Modifier.fillMaxSize(), crossfade = false)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xCC000000)))
            )
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 10.dp, bottom = if (showProgress) 14.dp else 10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                LogoOrTitle(
                    logoUrl = logoUrl,
                    title = item.seriesName ?: item.name,
                    maxWidth = 150.dp,
                    maxHeight = 56.dp,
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

    // Fetch wide pictures and logos of cards further along the row in the background.
    LaunchedEffect(row.items) {
        val loader = context.imageLoader
        row.items.take(14).forEach { item ->
            listOfNotNull(Images.landscape(item, 700), Images.logo(item, 500)).forEach { url ->
                loader.enqueue(
                    ImageRequest.Builder(context)
                        .data(url)
                        .size(64, 36)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .build()
                )
            }
        }
    }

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
                contentPadding = PaddingValues(start = startPadding, end = 400.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(row.items, key = { _, it -> it.id }) { _, item ->
                    MediaCard(
                        item = item,
                        onClick = { onOpen(item) },
                        onFocused = { focusedItem.value = item },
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
