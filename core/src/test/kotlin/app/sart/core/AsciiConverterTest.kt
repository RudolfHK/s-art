package app.sart.core

import kotlin.random.Random
import kotlin.system.measureNanoTime
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AsciiConverterTest {

    private val ramp = CharRamp.ofOrdered(" .:#@")

    private fun solid(argb: Int, w: Int = 8, h: Int = 8) = SourceImage.fromArgb(IntArray(w * h) { argb }, w, h)

    private fun grey(level: Int) = (0xFF shl 24) or (level shl 16) or (level shl 8) or level

    private fun options(
        columns: Int = 4,
        invert: Boolean = false,
        autoContrast: Boolean = false,
        aspect: Float = 1f,
        ramp: CharRamp = this.ramp,
        dither: Boolean = false,
        color: Boolean = false,
    ) = AsciiOptions(columns, ramp, invert, cellAspect = aspect, autoContrast = autoContrast, dither = dither, color = color)

    // --- Geometry -----------------------------------------------------------------------------

    @Test
    fun `rows preserve the aspect ratio including the cell aspect`() {
        assertEquals(50, AsciiConverter.rowsFor(200, 100, 100, 1f))
        assertEquals(25, AsciiConverter.rowsFor(200, 100, 100, 0.5f))
        assertEquals(1, AsciiConverter.rowsFor(1000, 1, 10, 0.5f)) // never zero rows
    }

    @Test
    fun `output has the requested dimensions`() {
        val art = AsciiConverter.convert(solid(0xFFFFFFFF.toInt(), 40, 20), options(columns = 10, aspect = 0.5f))
        assertEquals(10, art.columns)
        assertEquals(3, art.rows) // 10 · 20/40 · 0.5 = 2.5 → 3
        assertEquals(3, art.lines.size)
        assertTrue(art.lines.all { it.length == 10 })
        assertEquals(art.lines.joinToString("\n"), art.toText())
    }

    @Test
    fun `more columns than pixels still works`() {
        val art = AsciiConverter.convert(SourceImage.fromArgb(intArrayOf(0xFF000000.toInt()), 1, 1), options(columns = 7))
        assertEquals(7, art.rows)
        assertTrue(art.lines.all { it == "@@@@@@@" })
    }

    // --- Tone ---------------------------------------------------------------------------------

    @Test
    fun `white is blank and black is densest, invert swaps them`() {
        val white = solid(0xFFFFFFFF.toInt())
        val black = solid(0xFF000000.toInt())
        assertEquals("    ", AsciiConverter.convert(white, options()).lines[0])
        assertEquals("@@@@", AsciiConverter.convert(black, options()).lines[0])
        assertEquals("@@@@", AsciiConverter.convert(white, options(invert = true)).lines[0])
        assertEquals("    ", AsciiConverter.convert(black, options(invert = true)).lines[0])
    }

    @Test
    fun `transparent pixels are background in both modes`() {
        val clear = solid(0x00000000)
        assertEquals("    ", AsciiConverter.convert(clear, options()).lines[0])
        assertEquals("    ", AsciiConverter.convert(clear, options(invert = true)).lines[0])
    }

    @Test
    fun `half transparent black counts as half ink`() {
        val art = AsciiConverter.convert(solid(0x80000000.toInt()), options(columns = 1))
        assertEquals(':', art.lines[0][0]) // 0.5 ink → middle of a 5-step ramp
    }

    @Test
    fun `a dark to light gradient gets lighter left to right`() {
        val w = 256
        val pixels = IntArray(w * 4) { i -> grey(i % w) }
        val line = AsciiConverter.convert(SourceImage.fromArgb(pixels, w, 4), options(columns = 5)).lines[0]
        assertEquals("@#:. ", line)
    }

    @Test
    fun `cells average the pixels they cover`() {
        // Left half black, right half white, two columns, one row.
        val pixels = IntArray(4 * 2) { i -> if (i % 4 < 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        val art = AsciiConverter.convert(SourceImage.fromArgb(pixels, 4, 2), options(columns = 2, aspect = 0.5f))
        assertEquals(listOf("@ "), art.lines)
    }

    @Test
    fun `characters are chosen by their real ink, not by rank`() {
        // '.' carries 10% of the ink of '@'. A 70%-ink grey is far closer to '@' than to '.'.
        val coverage = mapOf(' ' to 0f, '.' to 0.05f, '@' to 0.5f)
        val measured = CharRamp.fromInput(" .@") { coverage[it] }.ramp!!
        val art = AsciiConverter.convert(solid(grey(77)), options(columns = 1, ramp = measured))
        assertEquals('@', art.lines[0][0])
        // Evenly spaced by rank, the same grey would get the middle character.
        assertEquals('.', AsciiConverter.convert(solid(grey(77)), options(columns = 1, ramp = CharRamp.ofOrdered(" .@"))).lines[0][0])
    }

    @Test
    fun `auto contrast stretches a low contrast image to the full ramp`() {
        // Two flat halves at 40% and 60% grey.
        val pixels = IntArray(10 * 2) { i -> if (i % 10 < 5) 0xFF666666.toInt() else 0xFF999999.toInt() }
        val image = SourceImage.fromArgb(pixels, 10, 2)

        val flat = AsciiConverter.convert(image, options(columns = 2, aspect = 0.2f)).lines[0]
        val stretched = AsciiConverter.convert(image, options(columns = 2, aspect = 0.2f, autoContrast = true)).lines[0]
        assertEquals("::", flat) // 60% and 40% ink both sit nearest the middle character
        assertEquals("@ ", stretched)
    }

    @Test
    fun `auto contrast leaves a single-tone image alone`() {
        val art = AsciiConverter.convert(solid(0xFF808080.toInt()), options(autoContrast = true))
        assertEquals("::::", art.lines[0])
    }

    // --- Sharpening ---------------------------------------------------------------------------

    @Test
    fun `sharpening leaves flat areas alone and steepens edges`() {
        val flat = FloatArray(9) { 0.5f }
        AsciiConverter.sharpen(flat, 3, 3, 1f)
        assertTrue(flat.all { it == 0.5f })

        // A vertical step: left column dark (0.8), the rest light (0.2).
        val step = FloatArray(9) { if (it % 3 == 0) 0.8f else 0.2f }
        AsciiConverter.sharpen(step, 3, 3, 1f)
        assertTrue(step[3] > 0.8f, "dark side of the edge gets darker (${step[3]})")
        assertTrue(step[4] < 0.2f, "light side of the edge gets lighter (${step[4]})")
    }

    // --- Dithering ----------------------------------------------------------------------------

    @Test
    fun `dithering renders mid grey as a mix of two characters`() {
        val binary = CharRamp.ofOrdered(" @")
        val image = solid(grey(128), 64, 64)
        val plain = AsciiConverter.convert(image, options(columns = 32, ramp = binary)).toText()
        val dithered = AsciiConverter.convert(image, options(columns = 32, ramp = binary, dither = true)).toText()

        assertEquals(1, plain.filter { it != '\n' }.toSet().size, "without dithering a flat grey is one character")
        val share = dithered.count { it == '@' }.toDouble() / dithered.count { it != '\n' }
        assertTrue(share in 0.45..0.55, "about half the cells are inked (was $share)")
    }

    @Test
    fun `dithering keeps the tone of a gradient`() {
        val w = 200
        val image = SourceImage.fromArgb(IntArray(w * 100) { grey(it % w * 255 / (w - 1)) }, w, 100)
        val binary = CharRamp.ofOrdered(" @")
        val art = AsciiConverter.convert(image, options(columns = 40, ramp = binary, dither = true))
        // Ink share per column follows the gradient: dark (left) → light (right).
        val share = DoubleArray(40) { c -> art.lines.count { it[c] == '@' }.toDouble() / art.rows }
        assertTrue(share.first() > 0.9 && share.last() < 0.1, "ends are solid (${share.first()}, ${share.last()})")
        assertTrue(share[20] in 0.35..0.65, "the middle is mixed (${share[20]})")
    }

    // --- Colour -------------------------------------------------------------------------------

    @Test
    fun `colour mode averages each cell's colour`() {
        // Left half pure red, right half: alternating blue and white pixels.
        val pixels = IntArray(4 * 2) { i ->
            when {
                i % 4 < 2 -> 0xFFFF0000.toInt()
                i % 2 == 0 -> 0xFF0000FF.toInt()
                else -> 0xFFFFFFFF.toInt()
            }
        }
        val art = AsciiConverter.convert(SourceImage.fromArgb(pixels, 4, 2), options(columns = 2, aspect = 0.5f, color = true))
        assertContentEquals(intArrayOf(0xFFFF0000.toInt(), 0xFF7F7FFF.toInt()), art.colors)
    }

    @Test
    fun `colour ignores transparent pixels`() {
        val pixels = intArrayOf(0x00FFFFFF, 0xFF00FF00.toInt())
        val art = AsciiConverter.convert(SourceImage.fromArgb(pixels, 2, 1), options(columns = 1, color = true))
        assertContentEquals(intArrayOf(0xFF00FF00.toInt()), art.colors)
    }

    @Test
    fun `colours are only computed on request`() {
        assertNull(AsciiConverter.convert(solid(0xFF336699.toInt()), options()).colors)
    }

    // --- Control flow and speed ---------------------------------------------------------------

    @Test
    fun `cancellation is checked once per row and aborts`() {
        var calls = 0
        val art = AsciiConverter.convert(solid(0xFFFFFFFF.toInt(), 10, 10), options(columns = 10)) { calls++ }
        assertEquals(art.rows, calls)

        assertFailsWith<IllegalStateException> {
            AsciiConverter.convert(solid(0xFFFFFFFF.toInt(), 10, 10), options(columns = 10)) { error("cancelled") }
        }
    }

    @Test
    fun `a full resolution photo converts quickly, even with every photo feature on`() {
        // Phone photos are decoded to at most 1600 px on the long side before conversion.
        val w = 1600
        val h = 1200
        val random = Random(42)
        val image = SourceImage.fromArgb(IntArray(w * h) { 0xFF000000.toInt() or random.nextInt(0xFFFFFF) }, w, h)
        val plain = AsciiOptions(columns = 300, ramp = CharRamp.ofOrdered(Presets.DETAILED), cellAspect = 0.45f)
        val full = plain.copy(sharpen = AsciiOptions.RECOMMENDED_SHARPEN, dither = true, color = true)

        for (opts in listOf(plain, full)) {
            repeat(3) { AsciiConverter.convert(image, opts) } // JIT warm-up
            val millis = measureNanoTime { AsciiConverter.convert(image, opts) } / 1_000_000.0
            println("convert 1600x1200 → 300 columns (sharpen=${opts.sharpen}, dither=${opts.dither}, color=${opts.color}): %.1f ms".format(millis))
            assertTrue(millis < 1_000, "conversion took $millis ms")
        }
    }
}
