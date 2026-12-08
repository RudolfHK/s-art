package app.sart.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import app.sart.core.ArtOverview
import app.sart.core.AsciiArt
import app.sart.core.ImageLayout
import app.sart.core.ImageSize
import app.sart.core.PngWriter
import app.sart.core.Tint
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min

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
            val washed = IntArray(colors.size) { Tint.mix(paper, colors[it], WASH) }
            val wash = Bitmap.createBitmap(washed, art.columns, art.rows, Bitmap.Config.ARGB_8888)
            return CellColors(ink, wash)
        }
    }
}

/**
 * One conversion, ready for the preview: prepared off the main thread, so even the highest
 * detail never stalls the UI.
 */
class PreparedArt private constructor(
    val art: AsciiArt,
    val colors: ArtColors,
    val cellColors: CellColors?,
    /**
     * One pixel per character cell, in the tone the character gives its cell. The preview
     * shows it, scaled smoothly, while characters are too small to read on screen.
     */
    val overview: Bitmap,
) {
    companion object {
        /** [coverage]: the fraction of its cell a character inks (see [GlyphInkMeter]). */
        fun prepare(art: AsciiArt, colors: ArtColors, coverage: (Char) -> Float): PreparedArt {
            val pixels = ArtOverview.pixels(art, colors.ink, colors.paper, CellColors.WASH, coverage)
            val overview = Bitmap.createBitmap(pixels, art.columns, art.rows, Bitmap.Config.ARGB_8888)
            // Mipmaps keep the overview smooth when it is shown smaller than one pixel per cell.
            overview.setHasMipMap(true)
            return PreparedArt(art, colors, CellColors.of(art, colors.paper), overview)
        }
    }
}

object AsciiRenderer {

    /**
     * Draws the cells of [art] in [rows] × [columns] (clamped to the art), with the art's
     * top-left corner at ([x], [y]). Only those characters are laid out and drawn, so the cost
     * follows what is visible, not the size of the art.
     */
    fun draw(
        canvas: Canvas,
        art: AsciiArt,
        font: AsciiFont,
        paint: Paint,
        cellColors: CellColors? = null,
        x: Float = 0f,
        y: Float = 0f,
        rows: IntRange = 0 until art.rows,
        columns: IntRange = 0 until art.columns,
    ) {
        val firstRow = max(0, rows.first)
        val lastRow = min(art.rows - 1, rows.last)
        val firstColumn = max(0, columns.first)
        val lastColumn = min(art.columns - 1, columns.last)
        if (firstRow > lastRow || firstColumn > lastColumn) return

        val size = paint.textSize
        val cellWidth = font.advanceEm * size * paint.textScaleX
        val lineHeight = font.lineHeightEm * size
        val bounds = RectF(
            x + firstColumn * cellWidth,
            y + firstRow * lineHeight,
            x + (lastColumn + 1) * cellWidth,
            y + (lastRow + 1) * lineHeight,
        )

        if (cellColors != null) {
            val cells = Rect(firstColumn, firstRow, lastColumn + 1, lastRow + 1)
            canvas.drawBitmap(cellColors.wash, cells, bounds, CELLS)
            val layer = canvas.saveLayer(bounds, null)
            drawText(canvas, art, font, paint, x, y, cellWidth, lineHeight, firstRow..lastRow, firstColumn..lastColumn)
            // Keep the glyph shapes, take each cell's colour.
            canvas.drawBitmap(cellColors.ink, cells, bounds, COLOR_GLYPHS)
            canvas.restoreToCount(layer)
        } else {
            drawText(canvas, art, font, paint, x, y, cellWidth, lineHeight, firstRow..lastRow, firstColumn..lastColumn)
        }
    }

    /**
     * Rows are drawn in chunks of [CHUNK] columns that always start at the same columns. While
     * panning, the same chunks are drawn again, so the system's text layout cache keeps
     * hitting, and chunks off screen are skipped.
     */
    private fun drawText(
        canvas: Canvas,
        art: AsciiArt,
        font: AsciiFont,
        paint: Paint,
        x: Float,
        y: Float,
        cellWidth: Float,
        lineHeight: Float,
        rows: IntRange,
        columns: IntRange,
    ) {
        val firstChunk = columns.first / CHUNK * CHUNK
        val ascent = font.ascentEm * paint.textSize
        for (r in rows) {
            val line = art.lines[r]
            val baseline = y + ascent + r * lineHeight
            var start = firstChunk
            while (start <= columns.last) {
                val end = min(start + CHUNK, art.columns)
                canvas.drawText(line, start, end, x + start * cellWidth, baseline, paint)
                start = end
            }
        }
    }

    /**
     * Writes [art] as a PNG of the given [size] to [out].
     *
     * The image is rendered in horizontal strips of a few megapixels and streamed to a PNG
     * encoder, so even the largest size (64 megapixels) needs only a few megabytes of memory.
     * [checkCancelled] is called before every strip; throw from it to stop.
     */
    fun writePng(
        art: AsciiArt,
        font: AsciiFont,
        colors: ArtColors,
        size: ImageSize,
        out: OutputStream,
        checkCancelled: () -> Unit = {},
    ) {
        val layout = ImageLayout.plan(art.columns, art.rows, font.advanceEm, font.lineHeightEm, size)
        val paint = font.newPaint(layout.textSize, colors.ink).apply { textScaleX = layout.textScaleX(font.advanceEm) }
        val cellColors = CellColors.of(art, colors.paper)
        val stripHeight = (STRIP_PIXELS / layout.width).coerceIn(1, layout.height)
        val strip = Bitmap.createBitmap(layout.width, stripHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(strip)
        val pixels = IntArray(layout.width * stripHeight)
        val margin = layout.margin.toFloat()
        try {
            PngWriter(out, layout.width, layout.height).use { png ->
                var top = 0
                while (top < layout.height) {
                    checkCancelled()
                    val height = min(stripHeight, layout.height - top)
                    canvas.drawColor(colors.paper)
                    canvas.save()
                    canvas.translate(0f, -top.toFloat())
                    // The text rows in this strip, plus one on either side for glyphs that
                    // reach past their cell.
                    val firstRow = Math.floorDiv(top - layout.margin, layout.lineHeight) - 1
                    val lastRow = Math.floorDiv(top + height - layout.margin, layout.lineHeight) + 1
                    draw(canvas, art, font, paint, cellColors, margin, margin, firstRow..lastRow)
                    canvas.restore()
                    strip.getPixels(pixels, 0, layout.width, 0, 0, layout.width, height)
                    for (y in 0 until height) png.writeRow(pixels, y * layout.width)
                    top += height
                }
            }
        } finally {
            strip.recycle()
        }
    }

    /** Nearest-neighbour scaling: one sharp-edged block of colour per character cell. */
    private val CELLS = Paint().apply { isFilterBitmap = false }

    private val COLOR_GLYPHS = Paint().apply {
        isFilterBitmap = false
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    }

    private const val CHUNK = 32

    /** Pixels per export strip: 8 MB as a bitmap, the same again as an IntArray. */
    private const val STRIP_PIXELS = 2_000_000
}
