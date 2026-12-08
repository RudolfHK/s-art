package app.sart.core

/**
 * A decoded (already downsampled) image, ready for repeated conversion.
 *
 * It is built once per picked photo. Every re-render (new width, charset, invert, colour) reads
 * from these arrays instead of the bitmap, so changing a setting never touches the decoder again.
 */
class SourceImage private constructor(
    val width: Int,
    val height: Int,
    /** Original non-premultiplied ARGB pixels, row-major. Used for colour and transparency. */
    internal val argb: IntArray,
    /** Precomputed luma per pixel as unsigned bytes (0 = black … 255 = white), for the hot loop. */
    internal val luma: ByteArray,
    /** `false` when every pixel is opaque, which lets the converter skip alpha entirely. */
    val hasAlpha: Boolean,
) {
    companion object {
        /**
         * Wraps non-premultiplied ARGB pixels, the format returned by
         * `android.graphics.Bitmap.getPixels` and `java.awt.image.BufferedImage.getRGB`.
         *
         * [pixels] is used directly, not copied; do not modify it afterwards.
         */
        fun fromArgb(pixels: IntArray, width: Int, height: Int): SourceImage {
            require(width > 0 && height > 0) { "Image must not be empty (was ${width}x$height)" }
            val n = width * height
            require(pixels.size == n) { "pixels has ${pixels.size} entries, expected $n" }

            val luma = ByteArray(n)
            var hasAlpha = false
            for (i in 0 until n) {
                val p = pixels[i]
                if (p ushr 24 != 0xFF) hasAlpha = true
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                // Rec. 709 luma weights in 8.8 fixed point (54 + 183 + 19 = 256).
                luma[i] = ((54 * r + 183 * g + 19 * b) ushr 8).toByte()
            }
            return SourceImage(width, height, pixels, luma, hasAlpha)
        }
    }
}
