package app.sart.core

import kotlin.math.roundToInt

/**
 * What the art looks like from a distance: one pixel per character cell, mixing paper and ink
 * in proportion to how much of its cell the character covers.
 *
 * At high detail the characters on screen can be smaller than a pixel or two. Drawing them is
 * slow and turns into noise. The preview shows this overview instead, scaled smoothly, until
 * the user zooms in far enough to read the characters. Because it is built from each
 * character's real ink, it has the same tones as the characters it stands for.
 */
object ArtOverview {

    /**
     * Opaque pixels (0xFFRRGGBB), [AsciiArt.columns] × [AsciiArt.rows], row-major.
     *
     * @param ink colour of the characters (plain mode).
     * @param paper colour of the background.
     * @param coverage the fraction (0..1) of its cell that a character inks.
     * @param wash colour mode only: how far each cell's paper moves toward the cell's colour,
     *   as in the rendered art.
     */
    fun pixels(art: AsciiArt, ink: Int, paper: Int, wash: Float, coverage: (Char) -> Float): IntArray {
        val cols = art.columns
        val colors = art.colors
        val out = IntArray(cols * art.rows)
        val cache = HashMap<Char, Float>()
        var lastChar = '\u0000'
        var lastCoverage = -1f
        for (r in 0 until art.rows) {
            val line = art.lines[r]
            for (c in 0 until cols) {
                val ch = line[c]
                // Art has long runs of the same character, so remember the last lookup.
                if (ch != lastChar || lastCoverage < 0f) {
                    lastChar = ch
                    lastCoverage = cache.getOrPut(ch) { coverage(ch).coerceIn(0f, 1f) }
                }
                val i = r * cols + c
                out[i] = if (colors == null) {
                    Tint.mix(paper, ink, lastCoverage)
                } else {
                    val cell = colors[i]
                    Tint.mix(Tint.mix(paper, cell, wash), cell, lastCoverage)
                }
            }
        }
        return out
    }
}

/** Colour arithmetic shared by the preview and the image export. */
object Tint {
    /** [from] moved [amount] (0..1) of the way toward [to], per channel; always opaque. */
    fun mix(from: Int, to: Int, amount: Float): Int {
        fun channel(shift: Int): Int {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return (a + (b - a) * amount).roundToInt().coerceIn(0, 255) shl shift
        }
        return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
    }
}
