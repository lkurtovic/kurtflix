package com.kurtflix.tv.ui.details

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kurtflix.tv.KurtflixApp
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Format
import com.kurtflix.tv.data.Images
import com.kurtflix.tv.ui.components.CenterMessage
import com.kurtflix.tv.ui.components.CoverImage
import com.kurtflix.tv.ui.components.ListButton
import com.kurtflix.tv.ui.components.LogoOrTitle
import com.kurtflix.tv.ui.components.MediaRow
import com.kurtflix.tv.ui.components.MediaRowData
import com.kurtflix.tv.ui.components.NoAutoScroll
import com.kurtflix.tv.ui.components.OutlineBadge
import com.kurtflix.tv.ui.components.PillButton
import com.kurtflix.tv.ui.theme.K
import com.kurtflix.tv.ui.theme.KText
import com.kurtflix.tv.ui.theme.KType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class DetailsViewModel(private val itemId: String) : ViewModel() {
    private val api = KurtflixApp.instance.api

    var item by mutableStateOf<BaseItem?>(null)
        private set
    /** For a series: the episode Play starts (next up, or episode 1). */
    var nextEpisode by mutableStateOf<BaseItem?>(null)
        private set
    var similar by mutableStateOf<List<BaseItem>>(emptyList())
        private set
    var favorite by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    init { load() }

    fun load() {
        viewModelScope.launch {
            try {
                val loaded = api.item(itemId)
                item = loaded
                favorite = loaded.userData?.isFavorite == true
                if (loaded.isSeries) nextEpisode = runCatching { api.nextEpisodeFor(loaded.id) }.getOrNull()
                similar = runCatching { api.similar(itemId) }.getOrDefault(emptyList())
            } catch (e: Exception) {
                error = e.message
            }
        }
    }

    fun toggleFavorite() {
        val target = !favorite
        favorite = target
        viewModelScope.launch {
            runCatching { api.setFavorite(itemId, target) }.onFailure { favorite = !target }
        }
    }
}

/** Full-screen page for one film or series. */
@Composable
fun DetailsScreen(
    itemId: String,
    onPlay: (item: BaseItem, fromStart: Boolean) -> Unit,
    onEpisodes: (series: BaseItem, startSeasonId: String?) -> Unit,
    onOpen: (BaseItem) -> Unit,
) {
    val vm = viewModel(key = "details-$itemId") { DetailsViewModel(itemId) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (vm.item != null) vm.load() }
    val item = vm.item

    if (item == null) {
        CenterMessage(if (vm.error != null) "Couldn't load: ${vm.error}" else "Loading…")
        return
    }

    DetailsContent(
        item = item,
        nextEpisode = vm.nextEpisode,
        similar = vm.similar,
        favorite = vm.favorite,
        onToggleFavorite = { vm.toggleFavorite() },
        onPlay = onPlay,
        onEpisodes = onEpisodes,
        onOpen = onOpen,
    )
}

/** The details page layout, without loading logic (also used for screenshots). */
@Composable
fun DetailsContent(
    item: BaseItem,
    nextEpisode: BaseItem?,
    similar: List<BaseItem>,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    onPlay: (item: BaseItem, fromStart: Boolean) -> Unit,
    onEpisodes: (series: BaseItem, startSeasonId: String?) -> Unit,
    onOpen: (BaseItem) -> Unit,
) {
    val playRequester = remember { FocusRequester() }
    var didFocus by remember { mutableStateOf(false) }
    LaunchedEffect(item.id) {
        if (!didFocus) {
            delay(100)
            runCatching { playRequester.requestFocus() }
            didFocus = true
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize().background(K.Background)) {
        // Backdrop on the right, fading into the dark background on the left.
        CoverImage(Images.backdrop(item), Modifier.fillMaxSize(), alignment = Alignment.TopEnd)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to K.Background,
                        0.38f to Color(0xE60B0D12),
                        0.7f to Color(0x330B0D12),
                        1f to Color.Transparent,
                    )
                )
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to K.Background))
        )

        NoAutoScroll {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 300.dp),
            ) {
                item(key = "header") {
                    Header(
                        item = item,
                        nextEpisode = nextEpisode,
                        favorite = favorite,
                        onToggleFavorite = onToggleFavorite,
                        playRequester = playRequester,
                        onPlay = onPlay,
                        onEpisodes = onEpisodes,
                        modifier = Modifier.onFocusChanged {
                            if (it.hasFocus) scope.launch { listState.animateScrollToItem(0) }
                        },
                    )
                }
                if (similar.isNotEmpty()) {
                    item(key = "similar") {
                        MediaRow(
                            row = MediaRowData("More Like This", similar),
                            onOpen = onOpen,
                            onRowFocused = { scope.launch { listState.animateScrollToItem(1) } },
                            startPadding = 56.dp,
                            modifier = Modifier.padding(top = 30.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(
    item: BaseItem,
    nextEpisode: BaseItem?,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    playRequester: FocusRequester,
    onPlay: (BaseItem, Boolean) -> Unit,
    onEpisodes: (BaseItem, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .padding(start = 56.dp, top = 40.dp)
            .widthIn(max = 520.dp)
    ) {
        LogoOrTitle(Images.logo(item), item.name, maxWidth = 360.dp, maxHeight = 120.dp)
        Spacer(Modifier.height(14.dp))

        // 2026 • Drama • 6 Seasons [HD] [5.1] [CC] [16+]
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val parts = buildList {
                item.productionYear?.let { add(it.toString()) }
                item.genres.firstOrNull()?.let { add(it) }
                if (item.isSeries) item.childCount?.let { add(if (it == 1) "1 Season" else "$it Seasons") }
                else Format.duration(item.runTimeTicks)?.let { add(it) }
            }
            KText(parts.joinToString("  •  "), KType.Meta, maxLines = 1)
            Format.qualityBadges(item).forEach { OutlineBadge(it) }
            item.officialRating?.let { OutlineBadge(it) }
            Format.rating(item.communityRating)?.let { KText("★ $it", KType.Meta, color = Color(0xFFFFD166)) }
        }

        val next = nextEpisode
        val tagline = when {
            item.isSeries && next != null && next.resumeTicks > 0 -> "Continue ${next.episodeLabel ?: ""}"
            item.taglines.isNotEmpty() -> item.taglines.first()
            else -> null
        }
        tagline?.let {
            Spacer(Modifier.height(12.dp))
            KText(it, KType.Body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 1)
        }
        item.overview?.let {
            Spacer(Modifier.height(8.dp))
            KText(it, KType.Body, maxLines = 4)
        }

        val cast = item.people.filter { it.type == "Actor" }.take(4).joinToString(", ") { it.name }
        val directors = item.people.filter { it.type == "Director" }.take(2).joinToString(", ") { it.name }
        if (cast.isNotEmpty() || directors.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            if (cast.isNotEmpty()) KText("Cast: $cast", KType.Small, maxLines = 1)
            if (directors.isNotEmpty()) KText("Director: $directors", KType.Small, maxLines = 1)
        }

        Spacer(Modifier.height(20.dp))

        // Buttons, stacked like the Netflix details page.
        val playTarget = if (item.isSeries) next else item
        val playLabel = when {
            item.isSeries && next != null ->
                (if (next.resumeTicks > 0) "Resume " else "Play ") + (next.episodeLabel?.replace(":", ": ") ?: "")
            item.resumeTicks > 0 -> "Resume"
            else -> "Play"
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PillButton(
                text = playLabel.trim(),
                icon = Icons.Filled.PlayArrow,
                onClick = { playTarget?.let { onPlay(it, false) } },
                requester = playRequester,
                minWidth = 300.dp,
                modifier = Modifier.width(320.dp),
            )
            if (playTarget != null && playTarget.resumeTicks > 0) {
                ListButton("Play from beginning", Icons.Outlined.Replay, onClick = { onPlay(playTarget, true) })
            }
            if (item.isSeries) {
                ListButton("Episodes & Seasons", Icons.Outlined.ViewList, onClick = { onEpisodes(item, next?.seasonId) })
            }
            ListButton(
                if (favorite) "In My List" else "Add to My List",
                if (favorite) Icons.Outlined.Check else Icons.Outlined.Add,
                onClick = onToggleFavorite,
            )
        }
        Spacer(Modifier.fillMaxWidth().height(10.dp))
    }
}
