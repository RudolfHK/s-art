package app.sart.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GrayImageTest {

    private fun GrayImage.lumaAt(i: Int) = luma[i].toInt() and 0xFF

    @Test
    fun `pure colours map to Rec 709 luma`() {
        val img = GrayImage.fromArgb(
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
    fun `opaque images carry no alpha channel`() {
        val img = GrayImage.fromArgb(IntArray(4) { 0xFF808080.toInt() }, 2, 2)
        assertFalse(img.hasAlpha)
    }

    @Test
    fun `alpha is kept once any pixel is translucent and earlier pixels stay opaque`() {
        val img = GrayImage.fromArgb(intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000), 3, 1)
        assertTrue(img.hasAlpha)
        val alpha = img.alpha!!
        assertEquals(255, alpha[0].toInt() and 0xFF)
        assertEquals(255, alpha[1].toInt() and 0xFF)
        assertEquals(0, alpha[2].toInt() and 0xFF)
    }

    @Test
    fun `empty images are rejected`() {
        assertFailsWith<IllegalArgumentException> { GrayImage.fromArgb(IntArray(0), 0, 0) }
        assertFailsWith<IllegalArgumentException> { GrayImage.fromArgb(IntArray(3), 2, 2) }
    }
}
