package app.sart.core

/**
 * A compact 8-bit luminance copy of a decoded image (plus alpha, only when the image has any
 * transparency).
 *
 * It is built once per picked image. Every re-render (new width, charset, invert) reads from
 * this array instead of the bitmap, so changing a setting never touches the decoder again.
 */
class GrayImage(
    val width: Int,
    val height: Int,
    /** Luma per pixel, row-major, as unsigned bytes: 0 = black … 255 = white. */
    internal val luma: ByteArray,
    /** Alpha per pixel as unsigned bytes, or `null` when every pixel is opaque. */
    internal val alpha: ByteArray?,
) {
    init {
        require(width > 0 && height > 0) { "Image must not be empty (was ${width}x$height)" }
        require(luma.size == width * height) { "luma has ${luma.size} entries, expected ${width * height}" }
        require(alpha == null || alpha.size == width * height) { "alpha size does not match" }
    }

    val hasAlpha: Boolean get() = alpha != null

    companion object {
        /**
         * Builds a [GrayImage] from non-premultiplied ARGB pixels, the format returned by
         * `android.graphics.Bitmap.getPixels` and `java.awt.image.BufferedImage.getRGB`.
         */
        fun fromArgb(pixels: IntArray, width: Int, height: Int): GrayImage {
            require(width > 0 && height > 0) { "Image must not be empty (was ${width}x$height)" }
            val n = width * height
            require(pixels.size >= n) { "pixels has ${pixels.size} entries, expected at least $n" }

            val luma = ByteArray(n)
            var alpha: ByteArray? = null
            for (i in 0 until n) {
                val p = pixels[i]
                val a = p ushr 24
                if (a != 0xFF && alpha == null) {
                    // First non-opaque pixel: every earlier pixel was opaque.
                    alpha = ByteArray(n) { OPAQUE }
                }
                if (alpha != null) alpha[i] = a.toByte()

                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                // Rec. 709 luma weights in 8.8 fixed point (54 + 183 + 19 = 256).
                luma[i] = ((54 * r + 183 * g + 19 * b) ushr 8).toByte()
            }
            return GrayImage(width, height, luma, alpha)
        }

        private const val OPAQUE: Byte = -1 // 0xFF
    }
}
