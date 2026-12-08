package app.sart.core

/**
 * The characters the converter may use, ordered from the least ink (light) to the most ink
 * (dense).
 *
 * Users type characters in any order. [fromInput] measures each one and sorts it into place,
 * so `"@. #"` and `" .#@"` give the same result.
 */
class CharRamp private constructor(val chars: String) {

    val size: Int get() = chars.length

    operator fun get(index: Int): Char = chars[index]

    override fun equals(other: Any?): Boolean = other is CharRamp && other.chars == chars

    override fun hashCode(): Int = chars.hashCode()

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

            val sorted = accepted.sortedBy { it.second }.map { it.first }.joinToString("")
            val ramp = if (sorted.length >= MIN_SIZE) CharRamp(sorted) else null
            return Parsed(ramp, rejected)
        }

        /** Wraps characters that are already ordered from light to dense, without measuring. */
        fun ofOrdered(chars: String): CharRamp {
            require(chars.length >= MIN_SIZE) { "A ramp needs at least $MIN_SIZE characters" }
            return CharRamp(chars)
        }
    }
}
