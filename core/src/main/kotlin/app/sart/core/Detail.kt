package app.sart.core

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * The detail setting: how many characters fit across the art, from [MIN_COLUMNS] (bold and
 * graphic) to [MAX_COLUMNS] (photographic).
 *
 * The slider is logarithmic: every step multiplies the width by the same factor. At the low
 * end, where a single column is clearly visible, it stays precise; the top of the range is
 * still one drag away.
 */
object Detail {
    const val MIN_COLUMNS = 20
    const val MAX_COLUMNS = 1000
    const val DEFAULT_COLUMNS = 100

    private val RANGE = ln(MAX_COLUMNS.toDouble() / MIN_COLUMNS)

    /**
     * The columns at slider [position] (0..1). Values are rounded to steps that read well and
     * don't flicker while dragging: 1 below 100 columns, 5 below 300, 10 above.
     */
    fun columnsAt(position: Float): Int {
        val raw = MIN_COLUMNS * exp(position.coerceIn(0f, 1f) * RANGE)
        val step = when {
            raw < 100 -> 1
            raw < 300 -> 5
            else -> 10
        }
        return ((raw / step).roundToInt() * step).coerceIn(MIN_COLUMNS, MAX_COLUMNS)
    }

    /** The slider position (0..1) of [columns]: the inverse of [columnsAt]. */
    fun positionOf(columns: Int): Float =
        (ln(columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS).toDouble() / MIN_COLUMNS) / RANGE).toFloat()
}
