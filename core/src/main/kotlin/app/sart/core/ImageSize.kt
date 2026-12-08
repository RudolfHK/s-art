package app.sart.core

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * How large exported images are. Characters are drawn as large as the size allows, so highly
 * detailed art keeps readable characters at the larger sizes.
 */
enum class ImageSize(
    /** Characters are never drawn larger than this text size, in pixels. */
    val maxTextPx: Float,
    /** Neither side is longer than this. */
    val maxSidePx: Int,
    /** At most this many pixels in total. */
    val maxPixels: Long,
) {
    /** Shares quickly anywhere; fine for up to a few hundred columns. */
    STANDARD(maxTextPx = 24f, maxSidePx = 4096, maxPixels = 8_000_000),

    /** Keeps characters readable to about 600 columns. */
    LARGE(maxTextPx = 48f, maxSidePx = 8192, maxPixels = 24_000_000),

    /** Readable characters at the highest detail; large files. */
    MAXIMUM(maxTextPx = 96f, maxSidePx = 16384, maxPixels = 64_000_000),
}

/**
 * The pixel layout of an exported image. Every character cell has whole-pixel edges (an
 * integer line height and cell width), so block characters (█ ▓ ▒ ░) tile without hairline
 * seams.
 */
class ImageLayout private constructor(
    val columns: Int,
    val rows: Int,
    /** Text size in pixels. */
    val textSize: Float,
    val cellWidth: Int,
    val lineHeight: Int,
    /** Paper around the art on every side. */
    val margin: Int,
) {
    val width: Int get() = columns * cellWidth + 2 * margin
    val height: Int get() = rows * lineHeight + 2 * margin

    /** The horizontal text scale that makes each glyph advance exactly [cellWidth] pixels. */
    fun textScaleX(advanceEm: Float): Float = cellWidth / (advanceEm * textSize)

    private fun fits(size: ImageSize) =
        width <= size.maxSidePx && height <= size.maxSidePx && width.toLong() * height <= size.maxPixels

    override fun toString() = "ImageLayout(${width}×$height, text ${textSize}px, cell ${cellWidth}×$lineHeight)"

    companion object {
        /** Paper around the art, in em. */
        const val MARGIN_EM = 1f

        /**
         * The largest layout for [columns] × [rows] characters within [size]. Font metrics are
         * in em: [advanceEm] is the width of a character, [lineHeightEm] the height of a row.
         *
         * Art too large to fit even at one pixel per cell (extremely tall or wide pictures)
         * gets one-pixel cells and exceeds the limits rather than failing.
         */
        fun plan(columns: Int, rows: Int, advanceEm: Float, lineHeightEm: Float, size: ImageSize): ImageLayout {
            require(columns >= 1 && rows >= 1) { "empty art: $columns × $rows" }
            val widthEm = columns * advanceEm + 2 * MARGIN_EM
            val heightEm = rows * lineHeightEm + 2 * MARGIN_EM
            val fitted = minOf(
                size.maxTextPx,
                size.maxSidePx / widthEm,
                size.maxSidePx / heightEm,
                sqrt(size.maxPixels / (widthEm.toDouble() * heightEm)).toFloat(),
            )
            var lineHeight = max(1, floor(lineHeightEm * fitted).toInt())
            while (true) {
                val textSize = lineHeight / lineHeightEm
                val margin = ceil(MARGIN_EM * textSize).toInt()
                val exactAdvance = advanceEm * textSize
                // Round the cell width to the nearest pixel (a text scale of a few percent);
                // if that is just too wide, round down instead.
                val rounded = ImageLayout(columns, rows, textSize, max(1, exactAdvance.roundToInt()), lineHeight, margin)
                if (rounded.fits(size)) return rounded
                val floored = ImageLayout(columns, rows, textSize, max(1, floor(exactAdvance).toInt()), lineHeight, margin)
                if (floored.fits(size) || lineHeight == 1) return floored
                lineHeight--
            }
        }
    }
}
