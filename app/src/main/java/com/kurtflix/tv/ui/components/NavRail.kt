package com.kurtflix.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kurtflix.tv.data.Images
import com.kurtflix.tv.data.Session
import com.kurtflix.tv.ui.theme.K
import com.kurtflix.tv.ui.theme.KText
import com.kurtflix.tv.ui.theme.KType

enum class Section(val label: String, val icon: ImageVector) {
    Search("Search", Icons.Outlined.Search),
    Home("Home", Icons.Outlined.Home),
    Shows("Shows", Icons.Outlined.Tv),
    Movies("Movies", Icons.Outlined.Movie),
    MyList("My List", Icons.Outlined.BookmarkBorder),
}

val RailCollapsedWidth = 84.dp
private val RailExpandedWidth = 250.dp

/**
 * Left navigation. Collapsed it is a slim pill of icons; as soon as focus
 * moves into it, it opens into a glass panel with labels and the profile.
 */
@Composable
fun NavRail(
    selected: Section,
    session: Session,
    onSelect: (Section) -> Unit,
    onProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val requesters = remember { Section.entries.associateWith { FocusRequester() } }
    val width by animateDpAsState(if (expanded) RailExpandedWidth + 160.dp else RailCollapsedWidth, label = "railWidth")

    Box(
        modifier
            .zIndex(10f)
            .fillMaxHeight()
            .width(width)
    ) {
        // Dark veil behind the open panel so the screen behind fades back.
        AnimatedVisibility(expanded, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.horizontalGradient(0f to Color(0xEE000000), 1f to Color.Transparent))
            )
        }

        // Profile avatar (top left)
        Avatar(
            session = session,
            showName = expanded,
            onClick = onProfile,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 22.dp, top = 22.dp),
        )

        // The pill with the sections
        Column(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp)
                .width(if (expanded) RailExpandedWidth - 32.dp else 52.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(if (expanded) K.Glass else Color(0x80222633))
                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(26.dp))
                .focusProperties { enter = { requesters.getValue(selected) } }
                .onFocusChanged { expanded = it.hasFocus }
                .focusGroup()
                .padding(vertical = 10.dp, horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Section.entries.forEach { section ->
                RailItem(
                    section = section,
                    selected = section == selected,
                    expanded = expanded,
                    requester = requesters.getValue(section),
                    onClick = { onSelect(section) },
                )
            }
        }

        // Small brand mark (bottom left)
        KText(
            "K",
            KType.Title.copy(color = K.Accent, fontWeight = FontWeight.Black, fontSize = 30.sp),
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 30.dp, bottom = 22.dp),
        )
    }
}

@Composable
private fun RailItem(
    section: Section,
    selected: Boolean,
    expanded: Boolean,
    requester: FocusRequester,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        when {
            focused -> Color.White
            selected && expanded -> Color(0x33FFFFFF)
            else -> Color.Transparent
        },
        label = "railBg",
    )
    val fg = when {
        focused -> Color(0xFF111111)
        selected -> Color.White
        else -> Color(0xFFC9CCD6)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(section.icon, section.label, Modifier.size(22.dp), colorFilter = ColorFilter.tint(fg))
        if (expanded) {
            Spacer(Modifier.width(14.dp))
            KText(section.label, KType.Button, color = fg, maxLines = 1)
        }
    }
}

@Composable
private fun Avatar(session: Session, showName: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) Color.White else Color.Transparent)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileImage(session.serverUrl, session.userId, session.avatarTag, session.userName, 36.dp)
        if (showName || focused) {
            Spacer(Modifier.width(10.dp))
            Column(Modifier.padding(end = 10.dp)) {
                KText(session.userName, KType.Button, color = if (focused) Color(0xFF111111) else Color.White, maxLines = 1)
                KText("Switch profiles", KType.Small, color = if (focused) Color(0xFF444444) else K.TextDim, maxLines = 1)
            }
        }
    }
}

/** Round-cornered profile picture, or the first letter on a coloured square. */
@Composable
fun ProfileImage(
    serverUrl: String,
    userId: String,
    tag: String?,
    name: String,
    size: androidx.compose.ui.unit.Dp,
) {
    val url = Images.userAvatar(serverUrl, userId, tag)
    val colors = listOf(Color(0xFF8B5CF6), Color(0xFFE11D48), Color(0xFF0EA5E9), Color(0xFF10B981), Color(0xFFF59E0B))
    val color = colors[(name.hashCode() and 0x7fffffff) % colors.size]
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size / 5))
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            CoverImage(url, Modifier.size(size))
        } else {
            KText(name.take(1).uppercase(), KType.Title.copy(fontSize = (size.value * 0.5f).sp), maxLines = 1)
        }
    }
}

