package app.sart.core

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
) {
    init {
        require(columns >= 1) { "columns must be >= 1 (was $columns)" }
        require(cellAspect > 0f) { "cellAspect must be > 0 (was $cellAspect)" }
    }
}

/** The result of a conversion: [rows] lines of exactly [columns] characters each. */
class AsciiArt(val columns: Int, val rows: Int, val lines: List<String>) {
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
     * to the image.
     *
     * @param checkCancelled called once per output row; throw from it to abort. Coroutine
     *   callers pass `{ coroutineContext.ensureActive() }`.
     */
    fun convert(image: GrayImage, options: AsciiOptions, checkCancelled: () -> Unit = {}): AsciiArt {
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
        val sumL = LongArray(cols) // Σ luma (opaque) or Σ alpha·luma (with alpha)
        val sumA = LongArray(cols) // Σ alpha (only used with alpha)
        val luma = image.luma
        val alpha = image.alpha
        val invert = options.invert

        for (r in 0 until rows) {
            checkCancelled()
            sumL.fill(0)
            sumA.fill(0)
            for (y in y0[r] until y1[r]) {
                val rowOffset = y * w
                for (c in 0 until cols) {
                    var sl = 0L
                    var sa = 0L
                    val start = rowOffset + x0[c]
                    val end = rowOffset + x1[c]
                    if (alpha == null) {
                        for (i in start until end) sl += luma[i].toInt() and 0xFF
                    } else {
                        for (i in start until end) {
                            val a = alpha[i].toInt() and 0xFF
                            sl += a * (luma[i].toInt() and 0xFF)
                            sa += a
                        }
                    }
                    sumL[c] += sl
                    sumA[c] += sa
                }
            }

            val cellHeight = y1[r] - y0[r]
            for (c in 0 until cols) {
                val n = (x1[c] - x0[c]).toDouble() * cellHeight
                // Transparent pixels count as background: they never add ink, in either mode.
                ink[r * cols + c] = if (alpha == null) {
                    val mean = sumL[c] / (255.0 * n)
                    (if (invert) mean else 1.0 - mean).toFloat()
                } else {
                    val inked = if (invert) sumL[c].toDouble() else 255.0 * sumA[c] - sumL[c]
                    (inked / (255.0 * 255.0 * n)).toFloat()
                }
            }
        }

        if (options.autoContrast) stretchContrast(ink)

        val ramp = options.ramp
        val levels = ramp.size
        val line = CharArray(cols)
        val lines = ArrayList<String>(rows)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val v = ink[r * cols + c]
                line[c] = ramp[min(levels - 1, max(0, (v * levels).toInt()))]
            }
            lines += String(line)
        }
        return AsciiArt(cols, rows, lines)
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

    /**
     * Maps the 1st…99th percentile of [values] (all in 0..1) onto 0..1, in place.
     * Images that are already flat (a single tone) are left alone.
     */
    internal fun stretchContrast(values: FloatArray) {
        if (values.isEmpty()) return
        val bins = 256
        val histogram = IntArray(bins)
        for (v in values) histogram[min(bins - 1, max(0, (v * (bins - 1)).roundToInt()))]++

        val clip = values.size / 100
        val lo = percentileBin(histogram, clip, fromTop = false)
        val hi = percentileBin(histogram, clip, fromTop = true)
        if (hi - lo < MIN_TONAL_RANGE_BINS) return

        val low = lo / (bins - 1f)
        val range = (hi - lo) / (bins - 1f)
        for (i in values.indices) values[i] = ((values[i] - low) / range).coerceIn(0f, 1f)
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

    /** Ranges narrower than this (out of 255) are treated as flat. */
    private const val MIN_TONAL_RANGE_BINS = 8
}
