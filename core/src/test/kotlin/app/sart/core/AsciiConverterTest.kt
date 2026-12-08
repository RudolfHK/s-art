package app.sart.core

import kotlin.random.Random
import kotlin.system.measureNanoTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AsciiConverterTest {

    private val ramp = CharRamp.ofOrdered(" .:#@")

    private fun solid(argb: Int, w: Int = 8, h: Int = 8) = GrayImage.fromArgb(IntArray(w * h) { argb }, w, h)

    private fun options(columns: Int = 4, invert: Boolean = false, autoContrast: Boolean = false, aspect: Float = 1f) =
        AsciiOptions(columns, ramp, invert, cellAspect = aspect, autoContrast = autoContrast)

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
        val pixels = IntArray(w * 4) { i -> val v = i % w; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        val line = AsciiConverter.convert(GrayImage.fromArgb(pixels, w, 4), options(columns = 5)).lines[0]
        assertEquals("@#:. ", line)
    }

    @Test
    fun `cells average the pixels they cover`() {
        // Left half black, right half white, two columns, one row.
        val pixels = IntArray(4 * 2) { i -> if (i % 4 < 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        val art = AsciiConverter.convert(GrayImage.fromArgb(pixels, 4, 2), options(columns = 2, aspect = 0.5f))
        assertEquals(listOf("@ "), art.lines)
    }

    @Test
    fun `auto contrast stretches a low contrast image to the full ramp`() {
        // Two flat halves at 40% and 60% grey.
        val dark = 0xFF666666.toInt()
        val light = 0xFF999999.toInt()
        val pixels = IntArray(10 * 2) { i -> if (i % 10 < 5) dark else light }
        val image = GrayImage.fromArgb(pixels, 10, 2)

        val flat = AsciiConverter.convert(image, options(columns = 2, aspect = 0.2f)).lines[0]
        val stretched = AsciiConverter.convert(image, options(columns = 2, aspect = 0.2f, autoContrast = true)).lines[0]
        assertEquals("#:", flat) // 60% and 40% ink
        assertEquals("@ ", stretched)
    }

    @Test
    fun `auto contrast leaves a single-tone image alone`() {
        val art = AsciiConverter.convert(solid(0xFF808080.toInt()), options(autoContrast = true))
        assertEquals("::::", art.lines[0])
    }

    @Test
    fun `more columns than pixels still works`() {
        val art = AsciiConverter.convert(GrayImage.fromArgb(intArrayOf(0xFF000000.toInt()), 1, 1), options(columns = 7))
        assertEquals(7, art.rows)
        assertTrue(art.lines.all { it == "@@@@@@@" })
    }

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
    fun `a full resolution photo converts quickly`() {
        // Phone images are decoded to at most 1600 px on the long side before conversion.
        val w = 1600
        val h = 1200
        val random = Random(42)
        val image = GrayImage.fromArgb(IntArray(w * h) { 0xFF000000.toInt() or random.nextInt(0xFFFFFF) }, w, h)
        val opts = AsciiOptions(columns = 300, ramp = CharRamp.ofOrdered(Presets.DETAILED), cellAspect = 0.45f)

        repeat(3) { AsciiConverter.convert(image, opts) } // JIT warm-up
        val millis = measureNanoTime { AsciiConverter.convert(image, opts) } / 1_000_000.0
        println("convert 1600x1200 → 300 columns: %.1f ms".format(millis))
        assertTrue(millis < 1_000, "conversion took $millis ms")
    }
}
