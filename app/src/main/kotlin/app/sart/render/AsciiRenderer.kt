package app.sart.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import app.sart.core.AsciiArt
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Ink and paper colours (ARGB). The preview and the exported PNG use the same pair. */
data class ArtColors(val ink: Int, val paper: Int) {
    companion object {
        private val DARK_ON_LIGHT = ArtColors(ink = 0xFF16171A.toInt(), paper = 0xFFFBFBF8.toInt())
        private val LIGHT_ON_DARK = ArtColors(ink = 0xFFEDEDE8.toInt(), paper = 0xFF101113.toInt())

        /** Inverted art has dense characters for bright pixels, so it needs light ink on dark paper. */
        fun forInvert(invert: Boolean) = if (invert) LIGHT_ON_DARK else DARK_ON_LIGHT
    }
}

/**
 * Colour mode, as two tiny bitmaps with one pixel per character cell. They are drawn scaled up
 * with nearest-neighbour sampling, so colour costs two bitmap draws, not one draw per character.
 */
class CellColors private constructor(
    /** Each cell's average photo colour: the colour of its character. */
    val ink: Bitmap,
    /** Each cell's paper: plain paper moved [WASH] of the way toward the cell colour. */
    val wash: Bitmap,
) {
    companion object {
        /**
         * Thin glyph strokes cover only 10–30% of a cell, so coloured characters alone look dim.
         * Tinting each cell's paper as well makes photos instantly recognisable. Chosen by
         * comparison on real photos: 35% keeps the characters readable on top.
         */
        const val WASH = 0.35f

        /** `null` when [art] was converted without colour. */
        fun of(art: AsciiArt, paper: Int): CellColors? {
            val colors = art.colors ?: return null
            val ink = Bitmap.createBitmap(colors, art.columns, art.rows, Bitmap.Config.ARGB_8888)
            val washed = IntArray(colors.size) { mix(paper, colors[it], WASH) }
            val wash = Bitmap.createBitmap(washed, art.columns, art.rows, Bitmap.Config.ARGB_8888)
            return CellColors(ink, wash)
        }

        private fun mix(from: Int, to: Int, amount: Float): Int {
            fun channel(shift: Int): Int {
                val a = (from shr shift) and 0xFF
                val b = (to shr shift) and 0xFF
                return (a + (b - a) * amount).roundToInt() shl shift
            }
            return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
        }
    }
}

object AsciiRenderer {

    /**
     * Draws [art] with its top-left corner at ([x], [y]): one `drawText` per row, plus two
     * bitmap draws in colour mode.
     */
    fun draw(
        canvas: Canvas,
        art: AsciiArt,
        font: AsciiFont,
        paint: Paint,
        cellColors: CellColors? = null,
        x: Float = 0f,
        y: Float = 0f,
    ) {
        val size = paint.textSize
        val cellWidth = font.advanceEm * size * paint.textScaleX
        val lineHeight = font.lineHeightEm * size
        val bounds = RectF(x, y, x + art.columns * cellWidth, y + art.rows * lineHeight)

        if (cellColors != null) {
            canvas.drawBitmap(cellColors.wash, null, bounds, CELLS)
            val layer = canvas.saveLayer(bounds, null)
            drawRows(canvas, art, font, paint, x, y, lineHeight)
            // Keep the glyph shapes, take each cell's colour.
            canvas.drawBitmap(cellColors.ink, null, bounds, COLOR_GLYPHS)
            canvas.restoreToCount(layer)
        } else {
            drawRows(canvas, art, font, paint, x, y, lineHeight)
        }
    }

    private fun drawRows(canvas: Canvas, art: AsciiArt, font: AsciiFont, paint: Paint, x: Float, y: Float, lineHeight: Float) {
        var baseline = y + font.ascentEm * paint.textSize
        for (line in art.lines) {
            canvas.drawText(line, x, baseline, paint)
            baseline += lineHeight
        }
    }

    /**
     * Renders [art] to a bitmap for sharing or saving. Text is as large as possible, up to
     * [MAX_TEXT_PX], while keeping the image under [MAX_SIDE_PX] per side and [MAX_PIXELS] in
     * total.
     */
    fun renderBitmap(art: AsciiArt, font: AsciiFont, colors: ArtColors): Bitmap {
        val widthEm = art.columns * font.advanceEm + 2 * MARGIN_EM
        val heightEm = art.rows * font.lineHeightEm + 2 * MARGIN_EM
        val fitted = minOf(
            MAX_TEXT_PX,
            MAX_SIDE_PX / widthEm,
            MAX_SIDE_PX / heightEm,
            sqrt(MAX_PIXELS / (widthEm * heightEm)),
        )
        // Every cell gets whole-pixel edges: an exact line height, and a horizontal text scale
        // (at most a few percent) that makes the advance an integer. Block characters (█ ▓ ▒ ░)
        // then tile with no hairline seams between rows or columns.
        val lineHeightPx = max(1f, floor(font.lineHeightEm * fitted))
        val textSize = lineHeightPx / font.lineHeightEm
        val margin = ceil(MARGIN_EM * textSize)
        val exactAdvance = font.advanceEm * textSize
        var cellWidthPx = max(1f, exactAdvance.roundToInt().toFloat())
        if (art.columns * cellWidthPx + 2 * margin > MAX_SIDE_PX) cellWidthPx = max(1f, floor(exactAdvance))

        val width = (art.columns * cellWidthPx + 2 * margin).toInt()
        val height = (art.rows * lineHeightPx + 2 * margin).toInt()
        val bitmap = Bitmap.createBitmap(
            width.coerceIn(1, MAX_SIDE_PX.toInt()),
            height.coerceIn(1, MAX_SIDE_PX.toInt()),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(colors.paper)
        val paint = font.newPaint(textSize, colors.ink).apply { textScaleX = cellWidthPx / exactAdvance }
        draw(canvas, art, font, paint, CellColors.of(art, colors.paper), margin, margin)
        return bitmap
    }

    /** Nearest-neighbour scaling: one sharp-edged block of colour per character cell. */
    private val CELLS = Paint().apply { isFilterBitmap = false }

    private val COLOR_GLYPHS = Paint().apply {
        isFilterBitmap = false
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    }

    private const val MARGIN_EM = 1f
    private const val MAX_TEXT_PX = 24f
    private const val MAX_SIDE_PX = 4096f
    private const val MAX_PIXELS = 8_000_000f
}
