package com.kurtflix.tv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.request.ImageResult
import coil.request.SuccessResult
import kotlin.math.max

/**
 * Instead of downloading posters, paint a little landscape per title
 * (sky gradient, sun, mountains) so screenshots look like a real library.
 */
class FakeImages(private val context: Context) : Interceptor {

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = chain.request.data.toString()
        val bitmap = render(url)
        return SuccessResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            request = chain.request,
            dataSource = DataSource.MEMORY,
        )
    }

    private fun render(url: String): Bitmap {
        val match = Regex("/Items/([^/]+)/Images/([A-Za-z]+)").find(url)
        val id = match?.groupValues?.get(1) ?: "?"
        val type = match?.groupValues?.get(2) ?: "Primary"
        val art = FakeData.art[id] ?: FakeData.Art("?", 220f)
        return when {
            type == "Logo" -> logo(art)
            type == "Primary" && !art.episode -> poster(art)
            type == "Primary" -> scene(640, 360, art)
            else -> scene(1280, 720, art)
        }
    }

    private fun hsv(h: Float, s: Float, v: Float) = Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s, v))

    private fun scene(w: Int, h: Int, art: FakeData.Art): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val hue = art.hue

        // sky
        p.shader = LinearGradient(0f, 0f, w * 0.3f, h.toFloat(), hsv(hue, 0.55f, 0.85f), hsv(hue + 35f, 0.85f, 0.18f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

        // sun glow
        val sx = w * (0.55f + (hue % 30f) / 100f)
        val sy = h * 0.38f
        p.shader = RadialGradient(sx, sy, h * 0.55f, hsv(hue + 50f, 0.35f, 1f), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(sx, sy, h * 0.55f, p)
        p.shader = null
        p.color = hsv(hue + 50f, 0.2f, 1f)
        c.drawCircle(sx, sy, h * 0.09f, p)

        // three mountain ridges
        for (layer in 0 until 3) {
            val base = h * (0.62f + layer * 0.12f)
            val path = Path().apply {
                moveTo(0f, h.toFloat())
                lineTo(0f, base)
                var x = 0f
                var i = 0
                while (x <= w) {
                    val peak = base - h * (0.08f + 0.07f * ((i * 37 + layer * 13 + hue.toInt()) % 5) / 4f)
                    lineTo(x + w / 12f, peak)
                    lineTo(x + w / 6f, base)
                    x += w / 6f
                    i++
                }
                lineTo(w.toFloat(), h.toFloat())
                close()
            }
            p.color = hsv(hue + 10f * layer, 0.6f, 0.32f - layer * 0.09f)
            c.drawPath(path, p)
        }
        return bmp
    }

    private fun poster(art: FakeData.Art): Bitmap {
        val w = 400
        val h = 600
        val bmp = scene(w, h, art)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, h * 0.55f, 0f, h.toFloat(), Color.TRANSPARENT, Color.argb(200, 0, 0, 0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        drawTitle(c, art, w / 2f, h - 60f, maxWidth = w - 40f, size = 52f)
        return bmp
    }

    private fun logo(art: FakeData.Art): Bitmap {
        val p = titlePaint(art, 120f)
        val words = art.title.uppercase()
        val textW = p.measureText(words)
        val w = max(200, (textW + 40).toInt())
        val h = 170
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        drawTitle(c, art, w / 2f, 135f, maxWidth = w - 20f, size = 120f)
        return bmp
    }

    private fun titlePaint(art: FakeData.Art, size: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = size
        textAlign = Paint.Align.CENTER
        typeface = when ((art.hue / 60f).toInt() % 3) {
            0 -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
            1 -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            else -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        setShadowLayer(8f, 0f, 3f, Color.argb(180, 0, 0, 0))
    }

    private fun drawTitle(c: Canvas, art: FakeData.Art, cx: Float, baseline: Float, maxWidth: Float, size: Float) {
        val p = titlePaint(art, size)
        val text = art.title.uppercase()
        var s = size
        while (p.measureText(text) > maxWidth && s > 16f) {
            s -= 2f
            p.textSize = s
        }
        c.drawText(text, cx, baseline, p)
    }
}
