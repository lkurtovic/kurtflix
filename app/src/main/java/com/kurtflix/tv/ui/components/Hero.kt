package com.kurtflix.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Format
import com.kurtflix.tv.data.Images

/**
 * The big featured card at the top of a home screen:
 * backdrop, title logo, info line, short description, Play and More Info.
 */
@Composable
fun HeroBillboard(
    item: BaseItem,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    playRequester: FocusRequester,
    modifier: Modifier = Modifier,
    height: Dp = 350.dp,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .border(1.dp, Color(0x55FFFFFF), shape)
    ) {
        CoverImage(Images.backdrop(item), Modifier.fillMaxSize(), alignment = Alignment.TopCenter)
        // Darken the left side and the bottom so text stays readable.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color(0xE6000000),
                        0.45f to Color(0x80000000),
                        0.75f to Color.Transparent,
                    )
                )
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color(0x99000000)))
        )

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 32.dp, bottom = 26.dp)
                .widthIn(max = 470.dp)
        ) {
            LogoOrTitle(Images.logo(item), item.name, maxWidth = 340.dp, maxHeight = 110.dp)
            Spacer(Modifier.height(14.dp))
            MetaLine(Format.metaLine(item))
            item.overview?.let {
                Spacer(Modifier.height(8.dp))
                com.kurtflix.tv.ui.theme.KText(it, com.kurtflix.tv.ui.theme.KType.Body, maxLines = 3)
            }
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.focusRestorer { playRequester },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PillButton(
                    text = if (item.resumeTicks > 0) "Resume" else "Play",
                    icon = Icons.Filled.PlayArrow,
                    onClick = onPlay,
                    requester = playRequester,
                    minWidth = 120.dp,
                )
                PillButton(text = "More Info", onClick = onInfo, minWidth = 120.dp)
            }
        }

        // Badges on the right, like "Recently added  ★ 8.1  4K"
        val badges = remember(item.id) {
            buildList {
                if (Format.isRecentlyAdded(item)) add("Recently added")
                Format.rating(item.communityRating)?.let { add("★ $it") }
                addAll(Format.qualityBadges(item).filter { it == "4K" || it == "HDR" || it == "Dolby Vision" || it == "Atmos" })
            }
        }
        if (badges.isNotEmpty()) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 22.dp, bottom = 26.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                badges.forEach { Badge(it) }
            }
        }
    }
}
