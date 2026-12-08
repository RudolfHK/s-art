package app.sart.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class ArtOverviewTest {

    private val ink = 0xFF000000.toInt()
    private val paper = 0xFFFFFFFF.toInt()
    private val coverage = mapOf(' ' to 0f, ':' to 0.5f, '#' to 1f)

    @Test
    fun `each cell mixes paper and ink by the character's coverage`() {
        val art = AsciiArt(3, 2, listOf(" :#", "# :"))
        val pixels = ArtOverview.pixels(art, ink, paper, wash = 0.35f) { coverage.getValue(it) }
        val grey = 0xFF808080.toInt() // 255 × 0.5 rounds to 128
        assertContentEquals(intArrayOf(paper, grey, ink, ink, paper, grey), pixels)
    }

    @Test
    fun `colour art uses the washed paper and the cell colour`() {
        val red = 0xFFFF0000.toInt()
        val art = AsciiArt(2, 1, listOf(" #"), colors = intArrayOf(red, red))
        val pixels = ArtOverview.pixels(art, ink, paper, wash = 0.5f) { coverage.getValue(it) }
        assertEquals(Tint.mix(paper, red, 0.5f), pixels[0]) // empty cell: washed paper only
        assertEquals(red, pixels[1]) // full cell: the character's colour
    }

    @Test
    fun `each character is measured once`() {
        val calls = mutableMapOf<Char, Int>()
        val art = AsciiArt(4, 3, listOf("#:#:", "::##", "# :#"))
        ArtOverview.pixels(art, ink, paper, wash = 0f) { c ->
            calls[c] = (calls[c] ?: 0) + 1
            coverage.getValue(c)
        }
        assertEquals(mapOf('#' to 1, ':' to 1, ' ' to 1), calls)
    }

    @Test
    fun `mixing is exact at both ends`() {
        val a = 0xFF102030.toInt()
        val b = 0xFFF0E0D0.toInt()
        assertEquals(a, Tint.mix(a, b, 0f))
        assertEquals(b, Tint.mix(a, b, 1f))
        assertEquals(0xFF000000.toInt(), Tint.mix(0x00000000, 0x00000000, 0.5f) and 0xFF000000.toInt())
    }
}
