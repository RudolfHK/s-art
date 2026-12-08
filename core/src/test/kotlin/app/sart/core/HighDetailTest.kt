package app.sart.core

import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The top of the detail range, on an image as large as the app decodes (2560 px). */
class HighDetailTest {

    private val width = 2560
    private val height = 1920
    private val cellAspect = 0.6f / 1.32f

    /** Fine vertical stripes, 6 px per period, on a soft diagonal gradient. */
    private val image: SourceImage by lazy {
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            val base = 40 + 140 * (x + y) / (width + height)
            val v = if (x % 6 < 3) base else base + 70
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        SourceImage.fromArgb(pixels, width, height)
    }

    private fun options(columns: Int) =
        AsciiOptions(columns, CharRamp.ofOrdered(Presets.CLASSIC), cellAspect = cellAspect, sharpen = AsciiOptions.RECOMMENDED_SHARPEN)

    @Test
    fun `the maximum detail converts quickly`() {
        AsciiConverter.convert(image, options(Detail.MAX_COLUMNS)) // warm up the JIT
        val start = System.nanoTime()
        val art = AsciiConverter.convert(image, options(Detail.MAX_COLUMNS))
        val millis = (System.nanoTime() - start) / 1e6
        println("1000 columns from ${width}×$height: ${art.columns}×${art.rows} characters in %.1f ms".format(millis))

        assertEquals(Detail.MAX_COLUMNS, art.columns)
        assertEquals(AsciiConverter.rowsFor(width, height, Detail.MAX_COLUMNS, cellAspect), art.rows)
        assertTrue(art.lines.all { it.length == Detail.MAX_COLUMNS })
        // Generous: shared CI machines are slow. A desktop JVM takes a few tens of milliseconds.
        assertTrue(millis < 2000, "took $millis ms")
    }

    @Test
    fun `more columns resolve finer detail`() {
        // At 200 columns a character covers about two stripes and averages them away; at 1000
        // columns each character is narrower than a stripe, so the stripes come through.
        fun stripeContrast(columns: Int): Double {
            val ramp = CharRamp.ofOrdered(Presets.CLASSIC)
            val art = AsciiConverter.convert(image, options(columns).copy(ramp = ramp))
            val row = art.lines[art.rows / 2]
            val tones = row.map { ramp.tone(ramp.chars.indexOf(it)).toDouble() }
            // Neighbouring characters differ when the stripes are resolved.
            val diffs = tones.zipWithNext { a, b -> (a - b) * (a - b) }
            return sqrt(diffs.average())
        }
        val coarse = stripeContrast(200)
        val fine = stripeContrast(Detail.MAX_COLUMNS)
        println("stripe contrast: 200 columns %.3f, 1000 columns %.3f".format(coarse, fine))
        assertTrue(fine > 0.2, "1000 columns should show the stripes ($fine)")
        assertTrue(fine > 3 * coarse, "1000 columns ($fine) vs 200 columns ($coarse)")
    }
}
