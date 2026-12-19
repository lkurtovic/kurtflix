package com.kurtflix.tv.ui.episodes

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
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
import com.kurtflix.tv.ui.components.LogoOrTitle
import com.kurtflix.tv.ui.components.NoAutoScroll
import com.kurtflix.tv.ui.components.ProgressBar
import com.kurtflix.tv.ui.components.rememberFocus
import com.kurtflix.tv.ui.theme.K
import com.kurtflix.tv.ui.theme.KText
import com.kurtflix.tv.ui.theme.KType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class EpisodesViewModel(private val seriesId: String, startSeasonId: String?) : ViewModel() {
    private val api = KurtflixApp.instance.api

    var series by mutableStateOf<BaseItem?>(null)
        private set
    var seasons by mutableStateOf<List<BaseItem>>(emptyList())
        private set
    var selectedSeason by mutableStateOf(0)
        private set
    var episodes by mutableStateOf<List<BaseItem>>(emptyList())
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var wantedSeasonId = startSeasonId
    private var episodesJob: Job? = null

    init {
        viewModelScope.launch {
            try {
                series = api.item(seriesId)
                seasons = api.seasons(seriesId)
                val idx = seasons.indexOfFirst { it.id == wantedSeasonId }.takeIf { it >= 0 } ?: 0
                selectSeason(idx)
            } catch (e: Exception) {
                error = e.message
            }
        }
    }

    fun selectSeason(index: Int) {
        if (index !in seasons.indices) return
        if (index == selectedSeason && episodes.isNotEmpty()) return
        selectedSeason = index
        episodesJob?.cancel()
        episodesJob = viewModelScope.launch {
            delay(150) // small pause so quickly scrolling through seasons doesn't spam the server
            episodes = runCatching { api.episodes(seriesId, seasons[index].id) }.getOrDefault(emptyList())
        }
    }

    fun refreshEpisodes() {
        val s = seasons.getOrNull(selectedSeason) ?: return
        viewModelScope.launch {
            runCatching { api.episodes(seriesId, s.id) }.onSuccess { episodes = it }
        }
    }
}

/** Seasons on the left, the selected season's episodes on the right. */
@Composable
fun EpisodesScreen(
    seriesId: String,
    startSeasonId: String?,
    onPlay: (BaseItem) -> Unit,
) {
    val vm = viewModel(key = "episodes-$seriesId") { EpisodesViewModel(seriesId, startSeasonId) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshEpisodes() }
    val series = vm.series

    if (series == null) {
        CenterMessage(if (vm.error != null) "Couldn't load: ${vm.error}" else "Loading…")
        return
    }

    EpisodesContent(
        series = series,
        seasons = vm.seasons,
        selectedSeason = vm.selectedSeason,
        episodes = vm.episodes,
        onSelectSeason = { vm.selectSeason(it) },
        onPlay = onPlay,
    )
}

/** Seasons + episodes layout, without loading logic (also used for screenshots). */
@Composable
fun EpisodesContent(
    series: BaseItem,
    seasons: List<BaseItem>,
    selectedSeason: Int,
    episodes: List<BaseItem>,
    onSelectSeason: (Int) -> Unit,
    onPlay: (BaseItem) -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val firstUnwatched = remember { FocusRequester() }
    var didFocus by remember { mutableStateOf(false) }
    val targetIndex = episodes.indexOfFirst { !(it.userData?.played ?: false) }.coerceAtLeast(0)

    LaunchedEffect(episodes) {
        if (!didFocus && episodes.isNotEmpty()) {
            listState.scrollToItem(targetIndex)
            delay(80)
            runCatching { firstUnwatched.requestFocus() }
            didFocus = true
        }
    }

    Row(Modifier.fillMaxSize().background(K.Background)) {
        // ---- left: title + seasons
        Column(
            Modifier
                .width(340.dp)
                .fillMaxHeight()
                .padding(start = 56.dp, top = 44.dp, end = 24.dp)
        ) {
            LogoOrTitle(Images.logo(series), series.name, maxWidth = 260.dp, maxHeight = 90.dp, textStyle = KType.Title)
            Spacer(Modifier.height(10.dp))
            KText(
                listOfNotNull(series.productionYear?.toString(), "${seasons.size} Seasons").joinToString("  •  "),
                KType.Meta,
            )
            Spacer(Modifier.height(22.dp))
            Column(
                Modifier.focusRestorer().focusGroup(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                seasons.forEachIndexed { i, season ->
                    SeasonItem(
                        season = season,
                        selected = i == selectedSeason,
                        onFocus = {
                            onSelectSeason(i)
                            didFocus = true
                        },
                    )
                }
            }
        }

        // ---- right: episodes
        Column(Modifier.weight(1f).fillMaxHeight().padding(top = 44.dp)) {
            val season = seasons.getOrNull(selectedSeason)
            KText(season?.name ?: "", KType.Title.copy(fontSize = KType.RowTitle.fontSize * 1.3f))
            Spacer(Modifier.height(14.dp))
            NoAutoScroll { LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().focusRestorer(),
                contentPadding = PaddingValues(bottom = 200.dp, end = 48.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(episodes, key = { _, e -> e.id }) { i, ep ->
                    EpisodeItem(
                        ep = ep,
                        onClick = { onPlay(ep) },
                        modifier = if (i == targetIndex) Modifier.focusRequester(firstUnwatched) else Modifier,
                        onFocused = { scope.launch { listState.animateScrollToItem(i) } },
                    )
                }
            } }
        }
    }
}

@Composable
private fun SeasonItem(season: BaseItem, selected: Boolean, onFocus: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        when {
            focused -> Color.White
            selected -> Color(0x40FFFFFF)
            else -> Color.Transparent
        },
        label = "seasonBg",
    )
    val fg = if (focused) Color(0xFF111111) else Color.White
    Row(
        Modifier
            .fillMaxWidth()
            .rememberFocus()
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onFocus() }
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KText(season.name, KType.Button, color = fg, modifier = Modifier.weight(1f), maxLines = 1)
        season.childCount?.let {
            KText("$it episodes", KType.Small, color = if (focused) Color(0xFF333333) else K.TextDim)
        }
    }
}

@Composable
private fun EpisodeItem(ep: BaseItem, onClick: () -> Unit, onFocused: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .rememberFocus()
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(240.dp)
                .height(135.dp)
                .clip(shape)
                .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, shape)
        ) {
            CoverImage(Images.landscape(ep, 600), Modifier.fillMaxSize())
            ep.episodeLabel?.let {
                KText(it, KType.Meta, Modifier.align(Alignment.BottomStart).padding(10.dp))
            }
            if (ep.progress > 0f) ProgressBar(ep.progress, Modifier.align(Alignment.BottomCenter))
            if (ep.userData?.played == true) {
                KText("✓ Watched", KType.Badge, Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
        }
        Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f)) {
            KText(ep.name, KType.RowTitle, maxLines = 1, color = if (focused) Color.White else K.TextDim)
            ep.overview?.let {
                Spacer(Modifier.height(4.dp))
                KText(it, KType.Small, maxLines = 3, color = if (focused) K.Text else K.TextDim)
            }
            Format.duration(ep.runTimeTicks)?.let {
                Spacer(Modifier.height(4.dp))
                KText("($it)", KType.Small)
            }
        }
    }
}
