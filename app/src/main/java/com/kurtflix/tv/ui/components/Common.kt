package com.kurtflix.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kurtflix.tv.data.Images
import com.kurtflix.tv.ui.theme.K
import com.kurtflix.tv.ui.theme.KText
import com.kurtflix.tv.ui.theme.KType

/**
 * A rounded "pill" button. White with dark text when focused,
 * translucent grey when not — like Play / More Info on Netflix.
 */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    requester: FocusRequester = remember { FocusRequester() },
    minWidth: Dp = 0.dp,
) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (focused) Color.White else Color(0x59FFFFFF), label = "pillBg")
    val fg by animateColorAsState(if (focused) Color(0xFF111111) else Color.White, label = "pillFg")
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "pillScale")
    Row(
        modifier = modifier
            .scale(scale)
            .rememberFocus(requester)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .widthIn(min = minWidth)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Image(icon, null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(fg))
            Spacer(Modifier.width(8.dp))
        }
        KText(text, KType.Button, color = fg, maxLines = 1)
    }
}

/** A plain list row button (icon + label), white pill when focused. Used on the details page. */
@Composable
fun ListButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    requester: FocusRequester = remember { FocusRequester() },
) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (focused) Color.White else Color.Transparent, label = "lbBg")
    val fg by animateColorAsState(if (focused) Color(0xFF111111) else Color.White, label = "lbFg")
    Row(
        modifier = modifier
            .rememberFocus(requester)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(icon, null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(fg))
        Spacer(Modifier.width(12.dp))
        KText(text, KType.Button, color = fg, maxLines = 1)
    }
}

/** "Movie • Action • 2012 • 2h 14m • 16+" */
@Composable
fun MetaLine(parts: List<String>, modifier: Modifier = Modifier) {
    if (parts.isEmpty()) return
    KText(parts.joinToString("  •  "), KType.Meta, modifier, maxLines = 1)
}

/** Small dark chip such as "Recently added" or "4K". */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier, accent: Boolean = false) {
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (accent) K.Accent else K.Badge)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        KText(text, KType.Badge, maxLines = 1)
    }
}

/** Outlined quality badge (HD, 5.1, CC) as on the details page. */
@Composable
fun OutlineBadge(text: String) {
    Box(
        Modifier
            .border(1.dp, Color(0xCCFFFFFF), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        KText(text, KType.Badge, maxLines = 1)
    }
}

/** Thin watch-progress bar. */
@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .background(K.ProgressTrack)
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(K.Accent)
        )
    }
}

/**
 * Shows the title artwork (logo) if the library has one,
 * otherwise the name in big bold letters. (Plain AsyncImage, no subcomposition: cheap.)
 */
@Composable
fun LogoOrTitle(
    logoUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 380.dp,
    maxHeight: Dp = 120.dp,
    textStyle: androidx.compose.ui.text.TextStyle = KType.Display,
    request: coil.request.ImageRequest? = null,
) {
    var failed by remember(logoUrl) { mutableStateOf(false) }
    if (logoUrl == null || failed) {
        KText(title, textStyle, modifier.widthIn(max = maxWidth + 120.dp), maxLines = 2)
        return
    }
    AsyncImage(
        model = request ?: logoUrl,
        contentDescription = title,
        contentScale = ContentScale.Fit,
        alignment = Alignment.BottomStart,
        onError = { failed = true },
        modifier = modifier.widthIn(max = maxWidth).heightIn(max = maxHeight),
    )
}

/** An image that fills its box, with a dark placeholder while it loads. */
@Composable
fun CoverImage(
    url: String?,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    crossfade: Boolean? = null, // null = the app's default (a short fade)
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Box(modifier.background(K.Surface)) {
        if (url != null) {
            val request = remember(url, crossfade) {
                coil.request.ImageRequest.Builder(context).data(url)
                    .apply { if (crossfade != null) crossfade(crossfade) }
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = alignment,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun CenterMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        KText(text, KType.Body, color = K.TextDim)
    }
}

/** Round-cornered profile picture, or the first letter on a coloured square. */
@Composable
fun ProfileImage(
    serverUrl: String,
    userId: String,
    tag: String?,
    name: String,
    size: Dp,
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
        val local = com.kurtflix.tv.data.Avatars.forUser(com.kurtflix.tv.KurtflixApp.instance.sessions, userId)
        if (local != null) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(local), null, Modifier.size(size),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        } else if (url != null) {
            CoverImage(url, Modifier.size(size))
        } else {
            KText(name.take(1).uppercase(), KType.Title.copy(fontSize = (size.value * 0.5f).sp), maxLines = 1)
        }
    }
}

