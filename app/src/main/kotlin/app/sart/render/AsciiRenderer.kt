package app.sart.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.sart.core.AsciiArt
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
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

object AsciiRenderer {

    /** Draws [art] with its top-left corner at ([x], [y]), one `drawText` per row. */
    fun draw(canvas: Canvas, art: AsciiArt, font: AsciiFont, paint: Paint, x: Float = 0f, y: Float = 0f) {
        val size = paint.textSize
        val lineHeight = font.lineHeightEm * size
        var baseline = y + font.ascentEm * size
        for (line in art.lines) {
            canvas.drawText(line, x, baseline, paint)
            baseline += lineHeight
        }
    }

    /**
     * Renders [art] to a bitmap for sharing or saving. Text is as large as possible, up to
     * [MAX_TEXT_PX], while keeping the image under [MAX_SIDE_PX] per side and [MAX_PIXELS] in total.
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
        // Rows start on whole pixels, so block characters (█) tile without hairline seams.
        val lineHeightPx = max(1f, floor(font.lineHeightEm * fitted))
        val textSize = lineHeightPx / font.lineHeightEm
        val margin = ceil(MARGIN_EM * textSize)
        val width = ceil(art.columns * font.advanceEm * textSize + 2 * margin).toInt()
        val height = (art.rows * lineHeightPx + 2 * margin).toInt()

        val bitmap = Bitmap.createBitmap(
            width.coerceIn(1, MAX_SIDE_PX.toInt()),
            height.coerceIn(1, MAX_SIDE_PX.toInt()),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(colors.paper)
        draw(canvas, art, font, font.newPaint(textSize, colors.ink), margin, margin)
        return bitmap
    }

    private const val MARGIN_EM = 1f
    private const val MAX_TEXT_PX = 24f
    private const val MAX_SIDE_PX = 4096f
    private const val MAX_PIXELS = 8_000_000f
}
