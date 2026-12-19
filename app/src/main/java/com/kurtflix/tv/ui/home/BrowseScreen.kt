package com.kurtflix.tv.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.ui.components.CenterMessage
import com.kurtflix.tv.ui.components.HeroBillboard
import com.kurtflix.tv.ui.components.MediaRow
import com.kurtflix.tv.ui.components.MediaRowData
import com.kurtflix.tv.ui.components.NoAutoScroll
import com.kurtflix.tv.ui.components.PillButton
import com.kurtflix.tv.ui.components.Section
import com.kurtflix.tv.ui.theme.K
import com.kurtflix.tv.ui.theme.KText
import com.kurtflix.tv.ui.theme.KType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Home / Shows / Movies / My List: the featured billboard on top and rows below.
 * Moving down to a row slides that row to the top of the screen.
 */
@Composable
fun BrowseScreen(
    section: Section,
    onOpen: (BaseItem) -> Unit,
    onPlay: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm = viewModel(key = section.name) { BrowseViewModel(section) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshIfStale() }

    val playRequester = remember { FocusRequester() }
    val hero = vm.hero

    // When the section opens, put focus on the Play button.
    LaunchedEffect(hero != null) {
        if (hero != null) {
            delay(120)
            runCatching { playRequester.requestFocus() }
        }
    }

    if (hero == null && vm.rows.isEmpty()) {
        if (vm.error != null) {
            Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                KText("Couldn't load your library", KType.Title)
                Spacer(Modifier.height(8.dp))
                KText(vm.error ?: "", KType.Small, color = K.TextDim)
                Spacer(Modifier.height(20.dp))
                val retry = remember { FocusRequester() }
                PillButton("Try again", onClick = { vm.load() }, requester = retry)
                LaunchedEffect(Unit) { runCatching { retry.requestFocus() } }
            }
        } else {
            CenterMessage(if (vm.loading) "Loading…" else "Nothing here yet", modifier)
        }
        return
    }

    BrowseContent(
        hero = hero,
        rows = vm.rows,
        onOpen = onOpen,
        onPlay = onPlay,
        playRequester = playRequester,
        modifier = modifier,
    )
}

/** The billboard and rows themselves, without any loading logic (also used for screenshots). */
@Composable
fun BrowseContent(
    hero: BaseItem?,
    rows: List<MediaRowData>,
    onOpen: (BaseItem) -> Unit,
    onPlay: (BaseItem) -> Unit,
    playRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val heroOffset = if (hero != null) 1 else 0

    Box(modifier.fillMaxSize()) {
        NoAutoScroll {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 22.dp, bottom = 420.dp),
                verticalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                if (hero != null) {
                    item(key = "hero") {
                        HeroBillboard(
                            item = hero,
                            onPlay = { onPlay(hero) },
                            onInfo = { onOpen(hero) },
                            playRequester = playRequester,
                            modifier = Modifier
                                .padding(end = 30.dp)
                                .onFocusChanged {
                                    if (it.hasFocus) scope.launch { listState.animateScrollToItem(0) }
                                },
                        )
                    }
                }
                itemsIndexed(rows, key = { _, r -> r.title }) { index, row ->
                    MediaRow(
                        row = row,
                        onOpen = onOpen,
                        onRowFocused = { scope.launch { listState.animateScrollToItem(index + heroOffset) } },
                    )
                }
            }
        }
    }
}
