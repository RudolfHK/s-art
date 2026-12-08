package app.sart.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SourceImageTest {

    private fun SourceImage.lumaAt(i: Int) = luma[i].toInt() and 0xFF

    @Test
    fun `pure colours map to Rec 709 luma`() {
        val img = SourceImage.fromArgb(
            intArrayOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt()),
            width = 5, height = 1,
        )
        assertEquals(255, img.lumaAt(0))
        assertEquals(0, img.lumaAt(1))
        assertEquals(53, img.lumaAt(2)) // 0.2126 · 255 ≈ 54
        assertEquals(182, img.lumaAt(3)) // 0.7152 · 255 ≈ 182
        assertEquals(18, img.lumaAt(4)) // 0.0722 · 255 ≈ 18
    }

    @Test
    fun `opaque images report no alpha`() {
        assertFalse(SourceImage.fromArgb(IntArray(4) { 0xFF808080.toInt() }, 2, 2).hasAlpha)
    }

    @Test
    fun `a single translucent pixel marks the image as having alpha`() {
        assertTrue(SourceImage.fromArgb(intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000), 3, 1).hasAlpha)
    }

    @Test
    fun `colours are kept for colour mode`() {
        val pixels = intArrayOf(0xFF123456.toInt(), 0xFFABCDEF.toInt())
        assertEquals(pixels.toList(), SourceImage.fromArgb(pixels, 2, 1).argb.toList())
    }

    @Test
    fun `empty or mismatched images are rejected`() {
        assertFailsWith<IllegalArgumentException> { SourceImage.fromArgb(IntArray(0), 0, 0) }
        assertFailsWith<IllegalArgumentException> { SourceImage.fromArgb(IntArray(3), 2, 2) }
    }
}
