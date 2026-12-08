package app.sart.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImageLayoutTest {

    // JetBrains Mono, the app's font.
    private val advanceEm = 0.6f
    private val lineHeightEm = 1.32f

    private fun plan(columns: Int, rows: Int, size: ImageSize) = ImageLayout.plan(columns, rows, advanceEm, lineHeightEm, size)

    private val grids = listOf(1 to 1, 20 to 9, 100 to 45, 100 to 200, 300 to 136, 600 to 272, 1000 to 454, 1000 to 606, 1000 to 2500)

    @Test
    fun `every layout stays within its size`() {
        for (size in ImageSize.entries) for ((columns, rows) in grids) {
            val layout = plan(columns, rows, size)
            assertTrue(layout.width <= size.maxSidePx && layout.height <= size.maxSidePx, "$size $columns×$rows: $layout")
            assertTrue(layout.width.toLong() * layout.height <= size.maxPixels, "$size $columns×$rows: $layout")
            assertTrue(layout.textSize <= size.maxTextPx, "$size $columns×$rows: $layout")
        }
    }

    @Test
    fun `cells have whole-pixel edges`() {
        for (size in ImageSize.entries) for ((columns, rows) in grids) {
            val layout = plan(columns, rows, size)
            assertTrue(layout.cellWidth >= 1 && layout.lineHeight >= 1, "$layout")
            assertEquals(columns * layout.cellWidth + 2 * layout.margin, layout.width)
            assertEquals(rows * layout.lineHeight + 2 * layout.margin, layout.height)
            // The line height is exactly one row of text; the width is rounded to a whole pixel
            // (down, when rounding up would break a limit).
            assertEquals(layout.lineHeight.toFloat(), layout.textSize * lineHeightEm, 1e-3f)
            val stretch = abs(layout.cellWidth - advanceEm * layout.textSize)
            assertTrue(stretch < 1f || layout.cellWidth == 1, "$layout stretched by $stretch px")
            assertEquals(layout.cellWidth.toFloat(), layout.textScaleX(advanceEm) * advanceEm * layout.textSize, 1e-3f)
        }
    }

    @Test
    fun `larger sizes never shrink the art`() {
        for ((columns, rows) in grids) {
            val sizes = ImageSize.entries.map { plan(columns, rows, it) }
            sizes.zipWithNext().forEach { (smaller, larger) ->
                assertTrue(larger.textSize >= smaller.textSize, "$columns×$rows: $smaller then $larger")
            }
        }
    }

    @Test
    fun `typical art uses the full text size`() {
        val layout = plan(100, 45, ImageSize.STANDARD)
        assertEquals(31, layout.lineHeight) // floor(1.32 × 24)
        assertEquals(14, layout.cellWidth)
    }

    @Test
    fun `characters stay readable at the highest detail in the largest size`() {
        for (rows in listOf(454, 606)) { // landscape and portrait photos at 1000 columns
            val maximum = plan(1000, rows, ImageSize.MAXIMUM)
            assertTrue(maximum.cellWidth >= 6, "1000×$rows: $maximum")
            val standard = plan(1000, rows, ImageSize.STANDARD)
            assertTrue(standard.cellWidth < maximum.cellWidth, "$standard vs $maximum")
        }
    }

    @Test
    fun `extreme art gets one-pixel cells instead of failing`() {
        val layout = plan(1000, 40_000, ImageSize.STANDARD)
        assertEquals(1, layout.lineHeight)
        assertEquals(1, layout.cellWidth)
    }
}
