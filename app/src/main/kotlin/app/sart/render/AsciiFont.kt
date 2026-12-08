package app.sart.render

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import app.sart.R

/**
 * The bundled monospace font (JetBrains Mono). The preview, the PNG export and the glyph
 * measurement all use it, so what you see is what you share.
 *
 * Metrics are in em, that is in multiples of the text size.
 */
class AsciiFont private constructor(val typeface: Typeface) {

    /** Horizontal advance of every glyph (monospace). */
    val advanceEm: Float

    /** Distance from the top of a text row to its baseline. */
    val ascentEm: Float

    /** Height of one text row. Matches the full block "█", so block art tiles seamlessly. */
    val lineHeightEm: Float

    init {
        val paint = newPaint(REFERENCE_SIZE_PX)
        advanceEm = paint.measureText("M") / REFERENCE_SIZE_PX
        val metrics = paint.fontMetrics
        ascentEm = -metrics.ascent / REFERENCE_SIZE_PX
        lineHeightEm = (metrics.descent - metrics.ascent) / REFERENCE_SIZE_PX
    }

    /** Cell width ÷ cell height: how much taller than wide each character is. */
    val cellAspect: Float get() = advanceEm / lineHeightEm

    fun newPaint(textSizePx: Float, color: Int = Color.BLACK): Paint =
        // Linear + subpixel text keeps advances fractional, so columns never drift at small sizes
        // or while zooming.
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            typeface = this@AsciiFont.typeface
            textSize = textSizePx
            this.color = color
            // The font's coding ligatures would merge neighbouring characters ("==", "->", "www").
            fontFeatureSettings = FONT_FEATURES
        }

    companion object {
        /** Disables ligatures and contextual alternates (CSS font-feature-settings syntax). */
        const val FONT_FEATURES = "'liga' 0, 'calt' 0"

        private const val REFERENCE_SIZE_PX = 100f

        @Volatile
        private var instance: AsciiFont? = null

        fun get(context: Context): AsciiFont = instance ?: synchronized(this) {
            instance ?: AsciiFont(context.resources.getFont(R.font.jetbrains_mono)).also { instance = it }
        }
    }
}
