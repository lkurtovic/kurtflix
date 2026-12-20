package com.kurtflix.tv

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import coil.Coil
import coil.ImageLoader
import com.kurtflix.tv.data.Session
import com.kurtflix.tv.screens.BrowseActivity
import com.kurtflix.tv.screens.DetailsActivity
import com.kurtflix.tv.screens.EpisodesActivity
import com.kurtflix.tv.screens.SearchActivity
import kotlinx.coroutines.Dispatchers
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * Opens the real Kurtflix screens with made-up titles at TV resolution
 * (1920×1080), moves around like the remote would, and saves PNGs
 * in app/build/screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ScreenshotTest {

    @Before
    fun setUp() {
        val app = KurtflixApp.instance
        // A TV has no touchscreen: leave "touch mode" so views can take remote focus.
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        app.sessions.activate(Session("http://demo.local", "user1", "Luka", "token"))
        app.library = FakeLibrary
        Coil.setImageLoader(
            ImageLoader.Builder(app)
                .components { add(FakeImages(app)) }
                .crossfade(false)
                .allowHardware(false)
                .dispatcher(Dispatchers.Unconfined)
                .build()
        )
    }

    // ------------------------------------------------------------ helpers

    private fun settle() {
        repeat(10) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120))
            Thread.sleep(20)
        }
    }

    /** What the remote's arrow keys do: find the next view in that direction and focus it. */
    private fun press(activity: Activity, direction: Int) {
        val focused = activity.window.decorView.findFocus() ?: return
        focused.focusSearch(direction)?.requestFocus(direction)
        settle()
    }

    private fun snap(activity: Activity, name: String) {
        settle()
        val view = activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ------------------------------------------------------------ screens

    @Test
    fun home() {
        val a = Robolectric.buildActivity(BrowseActivity::class.java).setup().get()
        snap(a, "01-home")
        press(a, View.FOCUS_DOWN)
        snap(a, "02-continue-watching")
        press(a, View.FOCUS_DOWN)
        snap(a, "03-next-row")
        press(a, View.FOCUS_DOWN)
        press(a, View.FOCUS_RIGHT)
        press(a, View.FOCUS_RIGHT)
        snap(a, "04-row-scrolled")
    }

    @Test
    fun menu() {
        val a = Robolectric.buildActivity(BrowseActivity::class.java).setup().get()
        settle()
        press(a, View.FOCUS_LEFT)
        snap(a, "05-menu-open")
    }

    @Test
    fun detailsMovie() {
        val a = Robolectric.buildActivity(DetailsActivity::class.java, DetailsActivity.intent(KurtflixApp.instance, FakeData.ninthSignal.id)).setup().get()
        snap(a, "06-details-movie")
    }

    @Test
    fun detailsSeries() {
        val a = Robolectric.buildActivity(DetailsActivity::class.java, DetailsActivity.intent(KurtflixApp.instance, FakeData.lanternBay.id)).setup().get()
        snap(a, "07-details-series")
    }

    @Test
    fun episodes() {
        val a = Robolectric.buildActivity(
            EpisodesActivity::class.java,
            EpisodesActivity.intent(KurtflixApp.instance, FakeData.lanternBay.id, FakeData.lanternSeasons[0].id),
        ).setup().get()
        snap(a, "08-episodes")
    }

    @Test
    fun search() {
        val a = Robolectric.buildActivity(SearchActivity::class.java).setup().get()
        snap(a, "09-search")
    }

    @Test
    fun playerControls() {
        val a = Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
        val root = android.widget.FrameLayout(a)
        root.addView(android.widget.ImageView(a).apply {
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            coil.Coil.imageLoader(a).enqueue(coil.request.ImageRequest.Builder(a).data("http://demo.local/Items/${FakeData.lanternEpisodes[2].id}/Images/Primary").target(this).build())
        })
        val controls = com.kurtflix.tv.ui.player.PlayerControls(a, onBack = {}, onNext = {})
        root.addView(controls)
        a.setContentView(root)
        controls.setTitles("Lantern Bay", "S1: E3 \"Second Light\"")
        controls.setHasNext(true)
        settle()
        controls.show(focusPlay = true)
        snap(a, "10-player")
        fun dump(v: android.view.View, depth: Int) {
            val loc = IntArray(2).also { v.getLocationOnScreen(it) }
            println("VIEWDUMP " + "  ".repeat(depth) + v.javaClass.simpleName + " vis=" + v.visibility + " at=" + loc[0] + "," + loc[1] + " size=" + v.width + "x" + v.height + " focused=" + v.isFocused)
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) dump(v.getChildAt(i), depth + 1)
        }
        dump(controls, 0)
    }
}
