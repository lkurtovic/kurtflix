package com.kurtflix.tv.ui.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material.icons.outlined.SpaceBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kurtflix.tv.KurtflixApp
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Images
import com.kurtflix.tv.ui.components.CoverImage
import com.kurtflix.tv.ui.components.rememberFocus
import com.kurtflix.tv.ui.theme.K
import com.kurtflix.tv.ui.theme.KText
import com.kurtflix.tv.ui.theme.KType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SearchViewModel : ViewModel() {
    private val api = KurtflixApp.instance.api

    var query by mutableStateOf("")
        private set
    var genre by mutableStateOf<String?>(null)
        private set
    var results by mutableStateOf<List<BaseItem>>(emptyList())
        private set
    var genres by mutableStateOf<List<String>>(emptyList())
        private set
    private var recommendations: List<BaseItem> = emptyList()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            genres = runCatching { api.genres("Movie,Series") }.getOrDefault(emptyList())
            recommendations = runCatching { api.random("Movie,Series", 24) }.getOrDefault(emptyList())
            if (query.isEmpty() && genre == null) results = recommendations
        }
    }

    val title: String
        get() = when {
            query.isNotBlank() -> "Results for \"$query\""
            genre != null -> genre!!
            else -> "Your Search Recommendations"
        }

    fun type(c: String) = updateQuery(query + c)
    fun backspace() = updateQuery(query.dropLast(1))
    fun clear() = updateQuery("")

    private fun updateQuery(q: String) {
        query = q
        genre = null
        job?.cancel()
        if (q.isBlank()) {
            results = recommendations
            return
        }
        job = viewModelScope.launch {
            delay(300) // wait until typing pauses
            results = runCatching { api.search(q) }.getOrDefault(emptyList())
        }
    }

    fun pickGenre(g: String) {
        query = ""
        genre = g
        job?.cancel()
        job = viewModelScope.launch {
            results = runCatching { api.byGenre(g, "Movie,Series", 60) }.getOrDefault(emptyList())
        }
    }
}

/** On-screen keyboard and genres on the left, results grid on the right. */
@Composable
fun SearchScreen(onOpen: (BaseItem) -> Unit, modifier: Modifier = Modifier) {
    val vm = viewModel(key = "search") { SearchViewModel() }
    SearchContent(
        query = vm.query,
        title = vm.title,
        genres = vm.genres,
        selectedGenre = vm.genre,
        results = vm.results,
        onKey = { vm.type(it) },
        onBackspace = { vm.backspace() },
        onClear = { vm.clear() },
        onGenre = { vm.pickGenre(it) },
        onOpen = onOpen,
        modifier = modifier,
    )
}

/** Keyboard, genres and results grid (also used for screenshots). */
@Composable
fun SearchContent(
    query: String,
    title: String,
    genres: List<String>,
    selectedGenre: String?,
    results: List<BaseItem>,
    onKey: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onGenre: (String) -> Unit,
    onOpen: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstKey = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { firstKey.requestFocus() }
    }

    Row(modifier.fillMaxSize().padding(top = 28.dp)) {
        Column(Modifier.width(290.dp).fillMaxHeight()) {
            // What has been typed so far
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(K.Surface)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                KText(
                    if (query.isEmpty()) "Search movies & shows" else query,
                    KType.Body,
                    color = if (query.isEmpty()) K.TextFaint else K.Text,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(10.dp))
            Keyboard(firstKey, onKey, onBackspace, onClear)
            Spacer(Modifier.height(14.dp))
            LazyColumn(
                Modifier.weight(1f).focusRestorer(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(bottom = 40.dp),
            ) {
                items(genres, key = { it }) { g ->
                    GenreItem(g, selected = g == selectedGenre) { onGenre(g) }
                }
            }
        }

        Spacer(Modifier.width(30.dp))

        Column(Modifier.weight(1f).fillMaxHeight()) {
            KText(title, KType.Title.copy(fontSize = KType.RowTitle.fontSize * 1.4f), maxLines = 1)
            Spacer(Modifier.height(14.dp))
            if (results.isEmpty() && query.isNotBlank()) {
                KText("No matches yet. Try another word.", KType.Body, color = K.TextDim)
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                modifier = Modifier.fillMaxSize().focusRestorer(),
                contentPadding = PaddingValues(end = 36.dp, bottom = 80.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(results, key = { it.id }) { item ->
                    PosterTile(item) { onOpen(item) }
                }
            }
        }
    }
}

@Composable
private fun Keyboard(firstKey: FocusRequester, onKey: (String) -> Unit, onBackspace: () -> Unit, onClear: () -> Unit) {
    val keys = ('a'..'z').map { it.toString() } + (1..9).map { it.toString() } + "0"
    Column(Modifier.focusRestorer().focusGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KeyButton(Modifier.weight(1f), icon = Icons.Outlined.SpaceBar) { onKey(" ") }
            KeyButton(Modifier.weight(1f), icon = Icons.Outlined.Backspace) { onBackspace() }
            KeyButton(Modifier.weight(1f), label = "Clear") { onClear() }
        }
        keys.chunked(6).forEachIndexed { r, rowKeys ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                rowKeys.forEachIndexed { c, k ->
                    KeyButton(
                        Modifier.weight(1f),
                        label = k,
                        requester = if (r == 0 && c == 0) firstKey else null,
                    ) { onKey(k) }
                }
            }
        }
    }
}

@Composable
private fun KeyButton(
    modifier: Modifier,
    label: String? = null,
    icon: ImageVector? = null,
    requester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (focused) Color.White else K.SurfaceHigh, label = "keyBg")
    val fg = if (focused) Color(0xFF111111) else Color.White
    Box(
        modifier
            .height(40.dp)
            .then(if (requester != null) Modifier.rememberFocus(requester) else Modifier.rememberFocus())
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Image(icon, label, Modifier.size(20.dp), colorFilter = ColorFilter.tint(fg))
        else if (label != null) KText(label, KType.Button, color = fg)
    }
}

@Composable
private fun GenreItem(name: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (focused) Color.White else Color.Transparent, label = "genreBg")
    Box(
        Modifier
            .fillMaxWidth()
            .rememberFocus()
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        KText(
            name,
            KType.Button,
            color = when {
                focused -> Color(0xFF111111)
                selected -> K.AccentSoft
                else -> Color.White
            },
            maxLines = 1,
        )
    }
}

@Composable
private fun PosterTile(item: BaseItem, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .rememberFocus()
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
    ) {
        val url = Images.poster(item)
        CoverImage(url, Modifier.fillMaxSize())
        if (url == null) {
            KText(item.name, KType.Meta, Modifier.align(Alignment.Center).padding(8.dp), maxLines = 3)
        }
    }
}
