package app.sart.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CharRampTest {

    /** A fake "font": ink coverage from a lookup table; anything missing does not fit the grid. */
    private val coverage = mapOf(
        ' ' to 0f, '.' to 0.05f, ':' to 0.1f, '-' to 0.1f, '+' to 0.2f, '#' to 0.5f, '@' to 0.6f,
        '0' to 0.3f, '1' to 0.2f,
    )
    private val meter: (Char) -> Float? = { coverage[it] }

    @Test
    fun `characters are sorted from light to dense regardless of input order`() {
        assertEquals(" .+#@", CharRamp.fromInput("@#+. ", meter).ramp!!.chars)
        assertEquals(" .+#@", CharRamp.fromInput(" .+#@", meter).ramp!!.chars)
    }

    @Test
    fun `equal coverage keeps the typed order`() {
        assertEquals(":-", CharRamp.fromInput(":-", meter).ramp!!.chars)
        assertEquals("-:", CharRamp.fromInput("-:", meter).ramp!!.chars)
    }

    @Test
    fun `duplicates and control characters are dropped silently`() {
        val parsed = CharRamp.fromInput("@@\n.\t.@", meter)
        assertEquals(".@", parsed.ramp!!.chars)
        assertTrue(parsed.rejected.isEmpty())
    }

    @Test
    fun `glyphs that do not fit the grid are reported`() {
        val parsed = CharRamp.fromInput("#x .x", meter)
        assertEquals(" .#", parsed.ramp!!.chars)
        assertEquals(listOf("x"), parsed.rejected)
    }

    @Test
    fun `emoji are rejected as a whole code point`() {
        val parsed = CharRamp.fromInput("01😀", meter) // 01😀
        assertEquals("10", parsed.ramp!!.chars)
        assertEquals(listOf("😀"), parsed.rejected)
    }

    @Test
    fun `fewer than two usable characters give no ramp`() {
        assertNull(CharRamp.fromInput("", meter).ramp)
        assertNull(CharRamp.fromInput("@@@", meter).ramp)
        assertNull(CharRamp.fromInput("@xyz", meter).ramp)
    }

    @Test
    fun `every preset yields a usable ramp`() {
        for (preset in Presets.ALL) {
            val parsed = CharRamp.fromInput(preset) { 0.5f }
            assertEquals(preset.length, parsed.ramp!!.size, "preset \"$preset\" lost characters")
        }
    }

    @Test
    fun `tones are the measured coverage rescaled to 0 to 1`() {
        val ramp = CharRamp.fromInput("@ #", meter).ramp!! // coverage 0.6, 0, 0.5
        assertEquals(" #@", ramp.chars)
        assertEquals(0f, ramp.tone(0))
        assertEquals(0.5f / 0.6f, ramp.tone(1), 1e-6f)
        assertEquals(1f, ramp.tone(2))
    }

    @Test
    fun `tones span the full range even without a blank character`() {
        val ramp = CharRamp.fromInput("01", meter).ramp!! // coverage 0.3 and 0.2
        assertEquals("10", ramp.chars)
        assertEquals(0f, ramp.tone(0))
        assertEquals(1f, ramp.tone(1))
    }

    @Test
    fun `indistinguishable glyphs fall back to even tone steps`() {
        val ramp = CharRamp.fromInput("abc") { 0.4f }.ramp!!
        assertEquals(listOf(0f, 0.5f, 1f), List(ramp.size) { ramp.tone(it) })
    }

    @Test
    fun `only short ramps ask for dithering`() {
        assertTrue(CharRamp.ofOrdered(Presets.BLOCKS).benefitsFromDithering)
        assertTrue(CharRamp.ofOrdered(Presets.BINARY).benefitsFromDithering)
        assertFalse(CharRamp.ofOrdered(Presets.CLASSIC).benefitsFromDithering)
        assertFalse(CharRamp.ofOrdered(Presets.DETAILED).benefitsFromDithering)
    }

    @Test
    fun `ofOrdered requires two characters`() {
        assertFailsWith<IllegalArgumentException> { CharRamp.ofOrdered("@") }
    }
}
