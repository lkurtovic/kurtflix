package com.kurtflix.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.ImageLoader
import com.kurtflix.tv.data.Session
import com.kurtflix.tv.ui.components.MediaRowData
import com.kurtflix.tv.ui.components.NavRail
import com.kurtflix.tv.ui.components.RailCollapsedWidth
import com.kurtflix.tv.ui.components.Section
import com.kurtflix.tv.ui.details.DetailsContent
import com.kurtflix.tv.ui.episodes.EpisodesContent
import com.kurtflix.tv.ui.home.BrowseContent
import com.kurtflix.tv.ui.search.SearchContent
import com.kurtflix.tv.ui.theme.K
import kotlinx.coroutines.Dispatchers
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the real Kurtflix screens with made-up titles at TV resolution
 * (1920×1080) and saves them as PNGs in app/build/screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ScreenshotTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val session = Session("http://demo.local", "user1", "Luka", "token")

    @Before
    fun setUp() {
        val app = KurtflixApp.instance
        app.sessions.activate(session)
        Coil.setImageLoader(
            ImageLoader.Builder(app)
                .components { add(FakeImages(app)) }
                .crossfade(false)
                .dispatcher(Dispatchers.Unconfined)
                .build()
        )
    }

    // ------------------------------------------------------------ helpers

    /** Show [content] and give the window and the Compose view keyboard focus, like a real TV does. */
    private fun show(content: @Composable () -> Unit) {
        rule.setContent(content)
        rule.runOnUiThread {
            val decor = rule.activity.window.decorView
            decor.dispatchWindowFocusChanged(true)
            val root = rule.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
            val composeView = (root as? android.view.ViewGroup)?.getChildAt(0) ?: root
            composeView.isFocusableInTouchMode = true
            composeView.requestFocus()
        }
        settle()
    }

    private fun settle() {
        repeat(8) {
            rule.mainClock.advanceTimeBy(200)
            rule.waitForIdle()
            Thread.sleep(40)
        }
    }

    private fun press(keyCode: Int) {
        rule.runOnUiThread {
            rule.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            rule.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
        settle()
    }

    private fun snap(name: String) {
        settle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bmp)) }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    private fun Home() {
        val play = remember { FocusRequester() }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(120)
            runCatching { play.requestFocus() }
        }
        Box(Modifier.fillMaxSize().background(K.Background)) {
            Box(Modifier.fillMaxSize().padding(start = RailCollapsedWidth + 12.dp)) {
                BrowseContent(
                    hero = FakeData.hero,
                    rows = listOf(
                        MediaRowData("Continue Watching", FakeData.continueWatching, continueWatching = true),
                        MediaRowData("Recently Added Movies", FakeData.recentlyAdded),
                        MediaRowData("Recently Added Shows", FakeData.shows),
                        MediaRowData("Top Rated", FakeData.topRated),
                        MediaRowData("Mystery", FakeData.mystery),
                    ),
                    onOpen = {},
                    onPlay = {},
                    playRequester = play,
                )
            }
            NavRail(selected = Section.Home, session = session, onSelect = {}, onProfile = {})
        }
    }

    // ------------------------------------------------------------ screens

    @Test
    fun home() {
        show { Home() }
        snap("01-home")
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        snap("02-continue-watching")
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        snap("03-recently-added")
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        snap("04-row-scrolled")
    }

    @Test
    fun menu() {
        show { Home() }
        settle()
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        snap("05-menu-open")
    }

    @Test
    fun detailsMovie() {
        show {
            DetailsContent(
                item = FakeData.ninthSignal,
                nextEpisode = null,
                similar = FakeData.recentlyAdded,
                favorite = true,
                onToggleFavorite = {},
                onPlay = { _, _ -> },
                onEpisodes = { _, _ -> },
                onOpen = {},
            )
        }
        snap("06-details-movie")
    }

    @Test
    fun detailsSeries() {
        show {
            DetailsContent(
                item = FakeData.lanternBay,
                nextEpisode = FakeData.lanternEpisodes[2],
                similar = FakeData.shows,
                favorite = false,
                onToggleFavorite = {},
                onPlay = { _, _ -> },
                onEpisodes = { _, _ -> },
                onOpen = {},
            )
        }
        snap("07-details-series")
    }

    @Test
    fun episodes() {
        show {
            EpisodesContent(
                series = FakeData.lanternBay,
                seasons = FakeData.lanternSeasons,
                selectedSeason = 0,
                episodes = FakeData.lanternEpisodes,
                onSelectSeason = {},
                onPlay = {},
            )
        }
        snap("08-episodes")
    }

    @Test
    fun search() {
        show {
            Box(Modifier.fillMaxSize().background(K.Background)) {
                Box(Modifier.fillMaxSize().padding(start = RailCollapsedWidth + 12.dp)) {
                    SearchContent(
                        query = "n",
                        title = "Results for \"n\"",
                        genres = FakeData.genres,
                        selectedGenre = null,
                        results = FakeData.searchResults,
                        onKey = {},
                        onBackspace = {},
                        onClear = {},
                        onGenre = {},
                        onOpen = {},
                    )
                }
                NavRail(selected = Section.Search, session = session, onSelect = {}, onProfile = {})
            }
        }
        snap("09-search")
    }
}
