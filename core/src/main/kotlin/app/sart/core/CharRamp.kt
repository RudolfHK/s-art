package app.sart.core

/**
 * The characters the converter may use, ordered from the least ink (light) to the most ink
 * (dense), together with each character's relative tone.
 *
 * Users type characters in any order. [fromInput] measures each one and sorts it into place,
 * so `"@. #"` and `" .#@"` give the same result.
 */
class CharRamp private constructor(
    val chars: String,
    /** Relative ink per character, ascending: 0 = the lightest in this ramp, 1 = the densest. */
    private val tones: FloatArray,
) {

    val size: Int get() = chars.length

    operator fun get(index: Int): Char = chars[index]

    /** The tone (0..1) of the character at [index]. */
    fun tone(index: Int): Float = tones[index]

    /**
     * Ramps with only a few characters show visible bands in photos; error-diffusion dithering
     * turns those into smooth gradients. Longer ramps only gain noise from it.
     */
    val benefitsFromDithering: Boolean get() = size <= DITHER_MAX_SIZE

    override fun equals(other: Any?): Boolean =
        other is CharRamp && other.chars == chars && other.tones.contentEquals(tones)

    override fun hashCode(): Int = 31 * chars.hashCode() + tones.contentHashCode()

    override fun toString(): String = "CharRamp(\"$chars\")"

    /** The outcome of parsing user input into a ramp. */
    class Parsed(
        /** The usable ramp, or `null` when fewer than [MIN_SIZE] usable characters remain. */
        val ramp: CharRamp?,
        /** Characters that were typed but cannot be drawn on the monospace grid, in input order. */
        val rejected: List<String>,
    )

    companion object {
        /** A single character cannot express any tone, so at least two are required. */
        const val MIN_SIZE = 2

        /** Upper bound on distinct characters; longer ramps add nothing visible. */
        const val MAX_SIZE = 256

        /** See [benefitsFromDithering]. */
        const val DITHER_MAX_SIZE = 6

        /**
         * Parses free-form user input into a ramp.
         *
         * - Control characters such as newlines and tabs are ignored silently.
         * - Duplicates are removed, keeping the first occurrence.
         * - Characters for which [inkCoverage] returns `null` are reported in [Parsed.rejected],
         *   as are characters outside the Basic Multilingual Plane (emoji and similar). These
         *   are wider than a monospace cell or missing from the font, and would break the grid.
         * - The rest is sorted by ascending coverage. The sort is stable, so characters with
         *   equal coverage keep the order they were typed in.
         * - Each character's tone is its measured coverage, rescaled so the lightest character
         *   is 0 and the densest is 1. The converter then picks the character whose real ink
         *   matches each tone of the photo, instead of spacing characters evenly by rank.
         *
         * @param inkCoverage the fraction of a character cell (0..1) the glyph covers, or `null`
         *   when the glyph does not fit the grid.
         */
        fun fromInput(input: String, inkCoverage: (Char) -> Float?): Parsed {
            val seen = HashSet<Int>()
            val accepted = ArrayList<Pair<Char, Float>>()
            val rejected = ArrayList<String>()

            var i = 0
            while (i < input.length) {
                val cp = input.codePointAt(i)
                i += Character.charCount(cp)
                if (Character.isISOControl(cp) || !seen.add(cp)) continue

                val coverage = if (Character.isBmpCodePoint(cp) && !Character.isSurrogate(cp.toChar())) {
                    inkCoverage(cp.toChar())
                } else {
                    null
                }
                when {
                    coverage == null -> rejected += String(Character.toChars(cp))
                    accepted.size < MAX_SIZE -> accepted += cp.toChar() to coverage
                }
            }

            if (accepted.size < MIN_SIZE) return Parsed(null, rejected)

            val sorted = accepted.sortedBy { it.second }
            val lightest = sorted.first().second
            val range = sorted.last().second - lightest
            val tones = if (range < MIN_COVERAGE_RANGE) {
                uniformTones(sorted.size) // indistinguishable glyphs: fall back to even steps
            } else {
                FloatArray(sorted.size) { (sorted[it].second - lightest) / range }
            }
            return Parsed(CharRamp(sorted.map { it.first }.joinToString(""), tones), rejected)
        }

        /** Wraps characters already ordered light → dense, spaced evenly in tone. */
        fun ofOrdered(chars: String): CharRamp {
            require(chars.length >= MIN_SIZE) { "A ramp needs at least $MIN_SIZE characters" }
            return CharRamp(chars, uniformTones(chars.length))
        }

        private fun uniformTones(n: Int) = FloatArray(n) { it.toFloat() / (n - 1) }

        /** Coverage differences below this are invisible. */
        private const val MIN_COVERAGE_RANGE = 1e-3f
    }
}
