package com.kurtflix.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kurtflix.tv.data.BaseItem
import com.kurtflix.tv.data.Session
import com.kurtflix.tv.ui.components.FocusMemory
import com.kurtflix.tv.ui.components.LocalFocusMemory
import com.kurtflix.tv.ui.components.NavRail
import com.kurtflix.tv.ui.components.RailCollapsedWidth
import com.kurtflix.tv.ui.components.Section
import com.kurtflix.tv.ui.details.DetailsScreen
import com.kurtflix.tv.ui.episodes.EpisodesScreen
import com.kurtflix.tv.ui.home.BrowseScreen
import com.kurtflix.tv.ui.login.AuthFlow
import com.kurtflix.tv.ui.player.PlayerActivity
import com.kurtflix.tv.ui.search.SearchScreen
import com.kurtflix.tv.ui.theme.K
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Box(Modifier.fillMaxSize().background(K.Background)) {
                val session by KurtflixApp.instance.sessions.current.collectAsState()
                val s = session
                // Signed out / switching profile: drop the old profile's cached screens.
                LaunchedEffect(s?.userId) { if (s == null) viewModelStore.clear() }
                if (s == null) {
                    AuthFlow()
                } else {
                    // A fresh shell per profile, so one profile's screens never leak into another's.
                    key(s.userId) { AppShell(s) }
                }
            }
        }
    }
}

/** Screens that open on top of the main browsing screen. */
sealed interface Overlay {
    data class Details(val itemId: String) : Overlay
    data class Episodes(val seriesId: String, val startSeasonId: String?) : Overlay
}

/**
 * The signed-in app. The browsing screen (rail + Home/Shows/...) always stays
 * underneath; details and episode pages are stacked on top of it. Because the
 * screens below are never destroyed, going Back lands focus exactly where it was.
 */
@Composable
fun AppShell(session: Session) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var section by rememberSaveable { mutableStateOf(Section.Home) }
    val stack = remember { mutableStateListOf<Overlay>() }

    fun open(item: BaseItem) {
        // Episodes open their series page.
        val id = if (item.isEpisode) item.seriesId ?: item.id else item.id
        stack.add(Overlay.Details(id))
    }

    fun play(item: BaseItem, fromStart: Boolean = false) {
        if (item.isSeries) {
            scope.launch {
                val ep = runCatching { KurtflixApp.instance.api.nextEpisodeFor(item.id) }.getOrNull()
                if (ep != null) PlayerActivity.start(context, ep.id, fromStart)
            }
        } else {
            PlayerActivity.start(context, item.id, fromStart)
        }
    }

    BackHandler(enabled = stack.isNotEmpty()) { stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.isEmpty() && section != Section.Home) { section = Section.Home }

    // ---- layer 0: browsing
    Layer(isTop = stack.isEmpty()) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(start = RailCollapsedWidth + 12.dp)) {
                key(section) {
                    when (section) {
                        Section.Search -> SearchScreen(onOpen = ::open)
                        else -> BrowseScreen(section, onOpen = ::open, onPlay = { play(it) })
                    }
                }
            }
            NavRail(
                selected = section,
                session = session,
                onSelect = { section = it },
                onProfile = { KurtflixApp.instance.sessions.deactivate() },
            )
        }
    }

    // ---- layers 1..n: details / episodes
    stack.forEachIndexed { index, overlay ->
        key(overlay, index) {
            Layer(isTop = index == stack.lastIndex) {
                when (overlay) {
                    is Overlay.Details -> DetailsScreen(
                        itemId = overlay.itemId,
                        onPlay = { item, fromStart -> play(item, fromStart) },
                        onEpisodes = { series, seasonId -> stack.add(Overlay.Episodes(series.id, seasonId)) },
                        onOpen = ::open,
                    )
                    is Overlay.Episodes -> EpisodesScreen(
                        seriesId = overlay.seriesId,
                        startSeasonId = overlay.startSeasonId,
                        onPlay = { play(it) },
                    )
                }
            }
        }
    }
}

/**
 * One full-screen layer. Only the top layer is visible and can take focus;
 * when a layer becomes the top again, focus goes back to where it was.
 */
@Composable
private fun Layer(isTop: Boolean, content: @Composable () -> Unit) {
    val memory = remember { FocusMemory() }
    var wasCovered by remember { mutableStateOf(false) }
    LaunchedEffect(isTop) {
        if (!isTop) {
            wasCovered = true
        } else if (wasCovered) {
            delay(60)
            memory.restore()
            wasCovered = false
        }
    }
    CompositionLocalProvider(LocalFocusMemory provides memory) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (isTop) 1f else 0f }
                .focusProperties {
                    // Keep focus inside the top layer; hidden layers can't be entered.
                    if (isTop) exit = { FocusRequester.Cancel } else enter = { FocusRequester.Cancel }
                }
                .focusGroup()
        ) {
            content()
        }
    }
}

