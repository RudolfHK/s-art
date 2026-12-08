package app.sart.data

import android.content.Context
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import app.sart.core.SourceImage
import kotlin.math.max
import kotlin.math.roundToInt

object ImageLoader {

    /**
     * Longest side after decoding. At the highest detail (1000 columns) every character still
     * averages several real pixels (about 2.5 × 5.6 px in a landscape photo), and the decoded
     * copy needs about 25 MB. A 50-megapixel photo is never held at full size. A conversion
     * reads every pixel once: about 35 ms for 2560 × 1920 on a desktop JVM.
     */
    const val MAX_SIDE_PX = 2560

    /**
     * Decodes [uri] into a downsampled [SourceImage]. ImageDecoder handles what phone photos
     * throw at it: EXIF rotation, HEIF/AVIF, Ultra HDR JPEGs (SDR base image), wide-gamut colour
     * and animated formats (first frame).
     *
     * Blocking: call from a background dispatcher. Throws on unreadable or unsupported files.
     */
    fun load(context: Context, uri: Uri): SourceImage {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Hardware bitmaps live on the GPU and cannot be read with getPixels().
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            // Display P3 / HDR photos would otherwise decode wide-gamut or as 16-bit float.
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val width = info.size.width
            val height = info.size.height
            val scale = MAX_SIDE_PX.toFloat() / max(width, height)
            if (scale < 1f) {
                decoder.setTargetSize(
                    (width * scale).roundToInt().coerceAtLeast(1),
                    (height * scale).roundToInt().coerceAtLeast(1),
                )
            }
        }
        try {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            return SourceImage.fromArgb(pixels, bitmap.width, bitmap.height)
        } finally {
            bitmap.recycle()
        }
    }
}
