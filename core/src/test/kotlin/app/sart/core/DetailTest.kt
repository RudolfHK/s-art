package app.sart.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DetailTest {

    private val positions = (0..20_000).map { it / 20_000f }

    @Test
    fun `the slider spans the whole range`() {
        assertEquals(Detail.MIN_COLUMNS, Detail.columnsAt(0f))
        assertEquals(Detail.MAX_COLUMNS, Detail.columnsAt(1f))
        assertEquals(Detail.MIN_COLUMNS, Detail.columnsAt(-1f))
        assertEquals(Detail.MAX_COLUMNS, Detail.columnsAt(2f))
    }

    @Test
    fun `more slider means more columns`() {
        positions.zipWithNext().forEach { (a, b) ->
            assertTrue(Detail.columnsAt(a) <= Detail.columnsAt(b), "columnsAt($a) > columnsAt($b)")
        }
    }

    @Test
    fun `every width below 100 columns can be picked`() {
        val reachable = positions.map(Detail::columnsAt).toSet()
        for (columns in Detail.MIN_COLUMNS until 100) assertTrue(columns in reachable, "$columns columns can't be reached")
    }

    @Test
    fun `wider settings snap to round numbers`() {
        for (columns in positions.map(Detail::columnsAt).toSet()) {
            when {
                columns >= 300 -> assertEquals(0, columns % 10, "$columns")
                columns >= 100 -> assertEquals(0, columns % 5, "$columns")
            }
        }
    }

    @Test
    fun `positions map back to the same columns`() {
        for (columns in positions.map(Detail::columnsAt).toSet()) {
            assertEquals(columns, Detail.columnsAt(Detail.positionOf(columns)))
        }
        assertEquals(0f, Detail.positionOf(1))
        assertEquals(1f, Detail.positionOf(5000))
    }

    @Test
    fun `the default and the old maximum sit well inside the slider`() {
        // Low settings get a fair share of the slider: the old 20-300 range is about 70% of it.
        val default = Detail.positionOf(Detail.DEFAULT_COLUMNS)
        val oldMax = Detail.positionOf(300)
        assertTrue(default in 0.3f..0.5f, "default at $default")
        assertTrue(oldMax in 0.6f..0.8f, "300 columns at $oldMax")
    }
}
