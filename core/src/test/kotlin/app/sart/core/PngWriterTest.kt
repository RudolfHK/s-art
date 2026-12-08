package app.sart.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PngWriterTest {

    private fun encode(width: Int, height: Int, pixels: IntArray): ByteArray {
        val bytes = ByteArrayOutputStream()
        PngWriter(bytes, width, height).use { png ->
            for (y in 0 until height) png.writeRow(pixels, y * width)
        }
        return bytes.toByteArray()
    }

    private fun decode(png: ByteArray): Triple<Int, Int, IntArray> {
        val image = requireNotNull(ImageIO.read(ByteArrayInputStream(png))) { "not a readable PNG" }
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        return Triple(image.width, image.height, pixels)
    }

    private fun assertRoundTrip(width: Int, height: Int, pixels: IntArray) {
        val (w, h, decoded) = decode(encode(width, height, pixels))
        assertEquals(width, w)
        assertEquals(height, h)
        assertContentEquals(pixels.map { it or (0xFF shl 24) }.toIntArray(), decoded)
    }

    @Test
    fun `tiny images round-trip`() {
        assertRoundTrip(1, 1, intArrayOf(0xFF123456.toInt()))
        assertRoundTrip(7, 3, IntArray(21) { Random(it).nextInt() })
    }

    @Test
    fun `alpha is ignored`() {
        val (_, _, decoded) = decode(encode(2, 1, intArrayOf(0x00FF0000, 0x800000FF.toInt())))
        assertContentEquals(intArrayOf(0xFFFF0000.toInt(), 0xFF0000FF.toInt()), decoded)
    }

    @Test
    fun `every filter type round-trips`() {
        // Noise, horizontal and vertical gradients and flat areas each favour a different filter.
        val width = 257
        val height = 120
        val random = Random(7)
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            when ((y / 30) % 4) {
                0 -> random.nextInt()
                1 -> (x * 0x010101) and 0xFFFFFF
                2 -> ((y * 2) * 0x010203) and 0xFFFFFF
                else -> if ((x / 8 + y / 8) % 2 == 0) 0xFBFBF8 else 0x16171A
            }
        }
        assertRoundTrip(width, height, pixels)
    }

    @Test
    fun `large images span many data chunks`() {
        val width = 1500
        val height = 900
        val random = Random(42)
        val pixels = IntArray(width * height) { random.nextInt() }
        val png = encode(width, height, pixels)
        assertTrue(png.size > 4 * 64 * 1024, "expected several IDAT chunks, got ${png.size} bytes")
        val (_, _, decoded) = decode(png)
        assertContentEquals(pixels.map { it or (0xFF shl 24) }.toIntArray(), decoded)
    }

    @Test
    fun `text art compresses well`() {
        // Dark "characters" on light paper, like an export: mostly flat with sharp edges.
        val width = 1200
        val height = 800
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            if (x % 14 in 3..9 && y % 31 in 8..22 && (x / 14 + y / 31) % 3 != 0) 0x16171A else 0xFBFBF8
        }
        val png = encode(width, height, pixels)
        assertTrue(png.size < width * height * 3 / 50, "${png.size} bytes for ${width}×$height")
        assertRoundTrip(width, height, pixels)
    }

    @Test
    fun `the row count is enforced`() {
        val row = IntArray(4)
        val tooMany = PngWriter(ByteArrayOutputStream(), 4, 1)
        tooMany.writeRow(row)
        assertFailsWith<IllegalStateException> { tooMany.writeRow(row) }
        tooMany.close()

        val tooFew = PngWriter(ByteArrayOutputStream(), 4, 2)
        tooFew.writeRow(row)
        assertFailsWith<IllegalStateException> { tooFew.close() }

        assertFailsWith<IllegalArgumentException> { PngWriter(ByteArrayOutputStream(), 0, 5) }
        assertFailsWith<IllegalArgumentException> { PngWriter(ByteArrayOutputStream(), 5, 1).writeRow(IntArray(4)) }
    }
}
