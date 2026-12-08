package app.sart.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Measures how much of its cell each glyph inks, so any characters the user types can be
 * ordered from light to dense automatically.
 *
 * Results are cached; each character is rendered once per process.
 */
class GlyphInkMeter(private val font: AsciiFont) {

    private val paint = font.newPaint(SIZE_PX)
    private val cellWidth = ceil(font.advanceEm * SIZE_PX).toInt()
    private val cellHeight = ceil(font.lineHeightEm * SIZE_PX).toInt()
    private val bitmap = Bitmap.createBitmap(cellWidth, cellHeight, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private val pixels = IntArray(cellWidth * cellHeight)
    private val referenceAdvance = paint.measureText("M")
    private val cache = HashMap<Char, Float?>()

    /**
     * The fraction of the cell (0..1) covered by [c], or `null` when [c] does not fit the
     * monospace grid.
     */
    @Synchronized
    fun coverage(c: Char): Float? {
        if (cache.containsKey(c)) return cache[c]
        return measure(c).also { cache[c] = it }
    }

    private fun measure(c: Char): Float? {
        val text = c.toString()
        // Glyphs missing from the font come from fallback fonts with other widths (CJK, many
        // symbols). Zero-width marks would merge with their neighbours. Neither fits the grid.
        if (abs(paint.measureText(text) - referenceAdvance) > referenceAdvance * ADVANCE_TOLERANCE) return null

        bitmap.eraseColor(Color.TRANSPARENT)
        canvas.drawText(text, 0f, font.ascentEm * SIZE_PX, paint)
        bitmap.getPixels(pixels, 0, cellWidth, 0, 0, cellWidth, cellHeight)
        var sum = 0L
        for (p in pixels) sum += p ushr 24
        return sum / (255f * pixels.size)
    }

    private companion object {
        const val SIZE_PX = 48f
        const val ADVANCE_TOLERANCE = 0.02f
    }
}
