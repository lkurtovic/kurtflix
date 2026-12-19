package com.kurtflix.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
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
data class MediaRowData(
    val title: String,
    val items: List<BaseItem>,
    val continueWatching: Boolean = false,
)

/**
 * A card that is an upright poster normally and widens to a 16:9 picture
 * with the title logo when it gets focus (the Netflix 2025+ TV effect).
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
    val width by animateDpAsState(
        targetValue = if (focused) WideWidth else PosterWidth,
        animationSpec = tween(260),
        label = "cardWidth",
    )
    val shape = RoundedCornerShape(10.dp)

    Box(
        modifier
            .width(width)
            .height(CardHeight)
            .rememberFocus()
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clip(shape)
            .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
    ) {
        if (focused) {
            // Wide picture + logo + badges
            CoverImage(Images.landscape(item), Modifier.fillMaxSize())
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
                    logoUrl = Images.logo(item, 500),
                    title = item.seriesName ?: item.name,
                    maxWidth = 150.dp,
                    maxHeight = 56.dp,
                    textStyle = KType.RowTitle,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.episodeLabel?.let { Badge(it) }
                    if (Format.isRecentlyAdded(item) && !showProgress) Badge("New", accent = true)
                    Format.rating(item.communityRating)?.let { Badge("★ $it") }
                }
            }
        } else {
            CoverImage(Images.poster(item), Modifier.fillMaxSize())
            if (Images.poster(item) == null) {
                KText(
                    item.seriesName ?: item.name,
                    KType.Meta,
                    Modifier.align(Alignment.Center).padding(8.dp),
                    maxLines = 3,
                )
            }
        }
        if (showProgress && item.progress > 0f) {
            ProgressBar(item.progress, Modifier.align(Alignment.BottomCenter))
        }
    }
}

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
    var rowFocused by remember { mutableStateOf(false) }
    var focusedItem by remember { mutableStateOf<BaseItem?>(null) }
    val listState = rememberLazyListState()

    Column(
        modifier.onFocusChanged {
            rowFocused = it.hasFocus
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
                        onFocused = { focusedItem = item },
                        showProgress = row.continueWatching,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = rowFocused && focusedItem != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            val item = focusedItem
            if (item != null) {
                Column(Modifier.padding(start = startPadding, top = 14.dp).widthIn(max = 560.dp)) {
                    if (row.continueWatching) {
                        KText(
                            if (item.isEpisode) "${item.seriesName} · ${item.episodeLabel ?: ""} ${item.name}" else item.name,
                            KType.Body,
                            maxLines = 1,
                        )
                        Format.timeLeft(item)?.let { KText(it, KType.Meta, Modifier.padding(top = 4.dp)) }
                    } else {
                        MetaLine(Format.metaLine(item))
                        item.overview?.let {
                            KText(it, KType.Body, Modifier.padding(top = 6.dp), maxLines = 3)
                        }
                    }
                }
            }
        }
    }
}
