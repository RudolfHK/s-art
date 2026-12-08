package app.sart.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Settings for one conversion. */
data class AsciiOptions(
    /** Output width in characters. */
    val columns: Int,
    val ramp: CharRamp,
    /**
     * `false`: dark pixels get dense characters, for dark text on a light background.
     * `true`: bright pixels get dense characters, for light text on a dark background.
     */
    val invert: Boolean = false,
    /**
     * Width ÷ height of one character cell in the font that displays the result. Monospace
     * cells are tall, so without this correction the art would look vertically stretched.
     */
    val cellAspect: Float = 0.5f,
    /** Stretch the tonal range so the image uses the whole ramp (1st–99th percentile). */
    val autoContrast: Boolean = true,
    /**
     * Unsharp-mask strength on the character grid (0 = off). Photos lose their outlines when
     * hundreds of pixels collapse into one character; this brings them back. The app uses
     * [RECOMMENDED_SHARPEN].
     */
    val sharpen: Float = 0f,
    /**
     * Error-diffusion dithering (serpentine Floyd–Steinberg). Ramps with few characters then
     * render smooth photographic gradients instead of flat bands. See
     * [CharRamp.benefitsFromDithering].
     */
    val dither: Boolean = false,
    /** Also compute the average colour of every cell ([AsciiArt.colors]). */
    val color: Boolean = false,
) {
    init {
        require(columns >= 1) { "columns must be >= 1 (was $columns)" }
        require(cellAspect > 0f) { "cellAspect must be > 0 (was $cellAspect)" }
        require(sharpen >= 0f) { "sharpen must be >= 0 (was $sharpen)" }
    }

    companion object {
        /**
         * Chosen by side-by-side comparison on real photos (portrait, pet, food, night scene):
         * it clearly restores outlines (hair, shoulders, cup rims) without visible noise in fur.
         * 1.0 starts to look gritty in textures.
         */
        const val RECOMMENDED_SHARPEN = 0.75f
    }
}

/** The result of a conversion: [rows] lines of exactly [columns] characters each. */
class AsciiArt(
    val columns: Int,
    val rows: Int,
    val lines: List<String>,
    /**
     * Opaque RGB colour (0xFFRRGGBB) of every cell, row-major, or `null` when colour was not
     * requested. Transparent areas are black, but they are blank characters anyway.
     */
    val colors: IntArray? = null,
) {
    fun toText(): String = lines.joinToString("\n")
}

object AsciiConverter {

    /** The number of text rows that keeps the picture's aspect ratio. */
    fun rowsFor(imageWidth: Int, imageHeight: Int, columns: Int, cellAspect: Float): Int =
        max(1, (columns.toDouble() * imageHeight / imageWidth * cellAspect).roundToInt())

    /**
     * Converts [image] to ASCII art.
     *
     * Each character cell is the box-filtered average (area average) of the pixels it covers.
     * This is accurate at any scale and touches every pixel once, with no extra buffers sized
     * to the image. Tone processing (contrast, sharpening, dithering) then runs on the small
     * grid of cells, not on the pixels.
     *
     * @param checkCancelled called once per output row; throw from it to abort. Coroutine
     *   callers pass `{ coroutineContext.ensureActive() }`.
     */
    fun convert(image: SourceImage, options: AsciiOptions, checkCancelled: () -> Unit = {}): AsciiArt {
        val w = image.width
        val h = image.height
        val cols = options.columns
        val rows = rowsFor(w, h, cols, options.cellAspect)

        // Pixel span of every column and row. Each cell covers at least one pixel, even when
        // there are more cells than pixels (tiny images).
        val x0 = IntArray(cols)
        val x1 = IntArray(cols)
        spans(w, cols, x0, x1)
        val y0 = IntArray(rows)
        val y1 = IntArray(rows)
        spans(h, rows, y0, y1)

        val ink = FloatArray(cols * rows) // 0 = background, 1 = fully inked
        val colors = if (options.color) IntArray(cols * rows) else null

        // Per-column accumulators for the current row of cells. Every sum is alpha-weighted
        // (alpha = 255 for opaque images), so transparency is handled by the same arithmetic.
        val sumL = LongArray(cols) // Σ a·luma
        val sumA = LongArray(cols) // Σ a
        val sumR = LongArray(if (colors != null) cols else 0)
        val sumG = LongArray(sumR.size)
        val sumB = LongArray(sumR.size)

        val argb = image.argb
        val luma = image.luma
        val hasAlpha = image.hasAlpha
        val invert = options.invert

        for (r in 0 until rows) {
            checkCancelled()
            sumL.fill(0)
            sumA.fill(0)
            if (colors != null) {
                sumR.fill(0)
                sumG.fill(0)
                sumB.fill(0)
            }
            for (y in y0[r] until y1[r]) {
                val rowOffset = y * w
                for (c in 0 until cols) {
                    var sl = 0L
                    var sa = 0L
                    var sr = 0L
                    var sg = 0L
                    var sb = 0L
                    for (i in rowOffset + x0[c] until rowOffset + x1[c]) {
                        val a = if (hasAlpha) argb[i] ushr 24 else 0xFF
                        sl += a * (luma[i].toInt() and 0xFF)
                        sa += a
                        if (colors != null) {
                            val p = argb[i]
                            sr += a * ((p shr 16) and 0xFF)
                            sg += a * ((p shr 8) and 0xFF)
                            sb += a * (p and 0xFF)
                        }
                    }
                    sumL[c] += sl
                    sumA[c] += sa
                    if (colors != null) {
                        sumR[c] += sr
                        sumG[c] += sg
                        sumB[c] += sb
                    }
                }
            }

            val cellHeight = y1[r] - y0[r]
            for (c in 0 until cols) {
                val n = (x1[c] - x0[c]).toDouble() * cellHeight
                // Transparent pixels count as background: they never add ink, in either mode.
                val inked = if (invert) sumL[c].toDouble() else 255.0 * sumA[c] - sumL[c]
                ink[r * cols + c] = (inked / (255.0 * 255.0 * n)).toFloat()
                if (colors != null) {
                    val a = sumA[c]
                    colors[r * cols + c] = if (a == 0L) {
                        OPAQUE_BLACK
                    } else {
                        OPAQUE_BLACK or ((sumR[c] / a).toInt() shl 16) or ((sumG[c] / a).toInt() shl 8) or (sumB[c] / a).toInt()
                    }
                }
            }
        }

        if (options.autoContrast) stretchContrast(ink)
        if (options.sharpen > 0f) sharpen(ink, cols, rows, options.sharpen)

        val lines = if (options.dither) mapDithered(ink, cols, rows, options.ramp) else mapNearest(ink, cols, rows, options.ramp)
        return AsciiArt(cols, rows, lines, colors)
    }

    /** Splits `length` pixels into `parts` spans of at least one pixel each. */
    private fun spans(length: Int, parts: Int, start: IntArray, end: IntArray) {
        for (i in 0 until parts) {
            val s = min(length - 1, (i.toLong() * length / parts).toInt())
            val e = ((i + 1).toLong() * length / parts).toInt()
            start[i] = s
            end[i] = max(s + 1, min(length, e))
        }
    }

    /** Each cell gets the character whose tone (real ink) is closest to the cell's ink. */
    private fun mapNearest(ink: FloatArray, cols: Int, rows: Int, ramp: CharRamp): List<String> {
        val nearest = nearestToneTable(ramp)
        val line = CharArray(cols)
        return List(rows) { r ->
            for (c in 0 until cols) line[c] = ramp[nearest[tableIndex(ink[r * cols + c])]]
            String(line)
        }
    }

    /**
     * Serpentine Floyd–Steinberg error diffusion. Each cell's error (its ink minus the chosen
     * character's tone) is pushed onto its unvisited neighbours: 7/16 ahead, and 3/16 + 5/16 +
     * 1/16 on the next row. Local averages then keep the photo's tone, even with two characters.
     */
    private fun mapDithered(ink: FloatArray, cols: Int, rows: Int, ramp: CharRamp): List<String> {
        val nearest = nearestToneTable(ramp)
        val work = ink.copyOf()
        val line = CharArray(cols)
        return List(rows) { r ->
            val forward = r % 2 == 0
            val step = if (forward) 1 else -1
            for (k in 0 until cols) {
                val c = if (forward) k else cols - 1 - k
                val i = r * cols + c
                val v = work[i].coerceIn(0f, 1f)
                val level = nearest[tableIndex(v)]
                line[c] = ramp[level]
                val error = v - ramp.tone(level)
                val ahead = c + step
                val behind = c - step
                if (ahead in 0 until cols) work[i + step] += error * 7f / 16f
                if (r + 1 < rows) {
                    val below = i + cols
                    if (behind in 0 until cols) work[below - step] += error * 3f / 16f
                    work[below] += error * 5f / 16f
                    if (ahead in 0 until cols) work[below + step] += error * 1f / 16f
                }
            }
            String(line)
        }
    }

    /** For every quantised ink value 0..1, the index of the ramp character with the nearest tone. */
    private fun nearestToneTable(ramp: CharRamp): IntArray {
        val table = IntArray(TONE_TABLE_SIZE)
        var level = 0
        for (q in table.indices) {
            val v = q.toFloat() / (TONE_TABLE_SIZE - 1)
            // Tones ascend, so the nearest one only ever moves forward.
            while (level + 1 < ramp.size && abs(ramp.tone(level + 1) - v) <= abs(ramp.tone(level) - v)) level++
            table[q] = level
        }
        return table
    }

    private fun tableIndex(ink: Float): Int = (ink.coerceIn(0f, 1f) * (TONE_TABLE_SIZE - 1)).roundToInt()

    /**
     * Maps the 1st…99th percentile of [values] (all in 0..1) onto 0..1, in place.
     * Images that are already flat (a single tone) are left alone.
     */
    internal fun stretchContrast(values: FloatArray) {
        if (values.isEmpty()) return
        val bins = 256
        val histogram = IntArray(bins)
        for (v in values) histogram[(v * (bins - 1)).roundToInt().coerceIn(0, bins - 1)]++

        val clip = values.size / 100
        val lo = percentileBin(histogram, clip, fromTop = false)
        val hi = percentileBin(histogram, clip, fromTop = true)
        if (hi - lo < MIN_TONAL_RANGE_BINS) return

        val low = lo / (bins - 1f)
        val range = (hi - lo) / (bins - 1f)
        for (i in values.indices) values[i] = ((values[i] - low) / range).coerceIn(0f, 1f)
    }

    /**
     * Unsharp mask on the cell grid: `v + amount · (v − mean of the 3×3 neighbourhood)`.
     * Values may leave 0..1; the mapping clamps them.
     */
    internal fun sharpen(values: FloatArray, cols: Int, rows: Int, amount: Float) {
        val source = values.copyOf()
        for (r in 0 until rows) {
            val r0 = max(0, r - 1)
            val r1 = min(rows - 1, r + 1)
            for (c in 0 until cols) {
                val c0 = max(0, c - 1)
                val c1 = min(cols - 1, c + 1)
                var sum = 0f
                for (rr in r0..r1) for (cc in c0..c1) sum += source[rr * cols + cc]
                val mean = sum / ((r1 - r0 + 1) * (c1 - c0 + 1))
                val i = r * cols + c
                values[i] = source[i] + amount * (source[i] - mean)
            }
        }
    }

    private fun percentileBin(histogram: IntArray, clip: Int, fromTop: Boolean): Int {
        var seen = 0
        val indices = if (fromTop) histogram.indices.reversed() else histogram.indices
        for (i in indices) {
            seen += histogram[i]
            if (seen > clip) return i
        }
        return if (fromTop) 0 else histogram.lastIndex
    }

    /** Resolution of the ink → character lookup; far finer than any visible difference. */
    private const val TONE_TABLE_SIZE = 1024

    /** Ranges narrower than this (out of 255) are treated as flat. */
    private const val MIN_TONAL_RANGE_BINS = 8

    private const val OPAQUE_BLACK = 0xFF shl 24
}
