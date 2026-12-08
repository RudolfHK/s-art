package app.sart.core

import javax.imageio.ImageIO
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Regression tests on real photographs (see `src/test/resources/photos`), not synthetic shapes.
 *
 * Tone fidelity is the correlation between the tone of every chosen character and the photo's
 * darkness in that cell, both lightly blurred the way the eye blends neighbouring characters.
 * 1.0 would be a perfect tonal reproduction.
 */
class PhotoConversionTest {

    private val photos = listOf("chelsea.png", "coffee.png")
    private val columns = 80
    private val cellAspect = 0.6f / 1.32f // the app's bundled font

    @Test
    fun `photos keep their tones with the classic set`() = forEachPhoto { name, image ->
        val ramp = CharRamp.ofOrdered(Presets.CLASSIC)
        val fidelity = toneFidelity(image, AsciiOptions(columns, ramp, cellAspect = cellAspect))
        assertTrue(fidelity > 0.97, "$name: tone fidelity $fidelity")
    }

    @Test
    fun `dithering lets a five-character set reproduce photo tones`() = forEachPhoto { name, image ->
        val ramp = CharRamp.ofOrdered(Presets.BLOCKS)
        val plain = toneFidelity(image, AsciiOptions(columns, ramp, cellAspect = cellAspect))
        val dithered = toneFidelity(image, AsciiOptions(columns, ramp, cellAspect = cellAspect, dither = true))
        assertTrue(dithered > 0.98, "$name: dithered fidelity $dithered")
        assertTrue(dithered > plain, "$name: dithering should beat banding ($dithered vs $plain)")
    }

    @Test
    fun `sharpening keeps the photo recognisable`() = forEachPhoto { name, image ->
        val options = AsciiOptions(columns, CharRamp.ofOrdered(Presets.CLASSIC), cellAspect = cellAspect, sharpen = AsciiOptions.RECOMMENDED_SHARPEN)
        val fidelity = toneFidelity(image, options)
        assertTrue(fidelity > 0.93, "$name: fidelity with sharpening $fidelity")
    }

    @Test
    fun `photos use most of the character set`() = forEachPhoto { name, image ->
        val ramp = CharRamp.ofOrdered(Presets.CLASSIC)
        val art = AsciiConverter.convert(image, AsciiOptions(columns, ramp, cellAspect = cellAspect, sharpen = AsciiOptions.RECOMMENDED_SHARPEN))
        val used = art.lines.joinToString("").toSet()
        assertTrue(used.size >= ramp.size - 1, "$name used only ${used.size} of ${ramp.size} characters: $used")
    }

    @Test
    fun `colour mode keeps the photo's colours`() = forEachPhoto { name, image ->
        val art = AsciiConverter.convert(image, AsciiOptions(columns, CharRamp.ofOrdered(Presets.CLASSIC), cellAspect = cellAspect, color = true))
        val reference = cellAverages(image, art.columns, art.rows) { p -> doubleArrayOf(((p shr 16) and 0xFF).toDouble(), ((p shr 8) and 0xFF).toDouble(), (p and 0xFF).toDouble()) }
        val colors = art.colors!!
        val meanError = colors.indices.sumOf { i ->
            val c = colors[i]
            val e = reference[i]
            (kotlin.math.abs(((c shr 16) and 0xFF) - e[0]) + kotlin.math.abs(((c shr 8) and 0xFF) - e[1]) + kotlin.math.abs((c and 0xFF) - e[2])) / 3
        } / colors.size
        assertTrue(meanError < 6.0, "$name: mean colour error $meanError of 255")
    }

    // --- Helpers ------------------------------------------------------------------------------

    private fun forEachPhoto(block: (String, SourceImage) -> Unit) {
        for (name in photos) {
            val stream = requireNotNull(javaClass.getResourceAsStream("/photos/$name")) { "missing test photo $name" }
            val photo = stream.use { ImageIO.read(it) }
            val pixels = photo.getRGB(0, 0, photo.width, photo.height, null, 0, photo.width)
            block(name, SourceImage.fromArgb(pixels, photo.width, photo.height))
        }
    }

    private fun toneFidelity(image: SourceImage, options: AsciiOptions): Double {
        val art = AsciiConverter.convert(image, options)
        val tones = DoubleArray(art.columns * art.rows) { i ->
            options.ramp.tone(options.ramp.chars.indexOf(art.lines[i / art.columns][i % art.columns])).toDouble()
        }
        val darkness = cellAverages(image, art.columns, art.rows) { p ->
            doubleArrayOf(255.0 - (54 * ((p shr 16) and 0xFF) + 183 * ((p shr 8) and 0xFF) + 19 * (p and 0xFF)) / 256)
        }.map { it[0] }.toDoubleArray()
        return pearson(blur(tones, art.columns, art.rows), blur(darkness, art.columns, art.rows))
    }

    private fun cellAverages(image: SourceImage, cols: Int, rows: Int, channels: (Int) -> DoubleArray): Array<DoubleArray> {
        val sums = Array(cols * rows) { DoubleArray(3) }
        val counts = IntArray(cols * rows)
        for (y in 0 until image.height) for (x in 0 until image.width) {
            // The same spans as the converter: pixel p of L belongs to cell ((p + 1) · n − 1) / L.
            val cell = ((y + 1) * rows - 1) / image.height * cols + ((x + 1) * cols - 1) / image.width
            val values = channels(image.argb[y * image.width + x])
            for (k in values.indices) sums[cell][k] += values[k]
            counts[cell]++
        }
        return Array(cols * rows) { i -> DoubleArray(3) { k -> sums[i][k] / counts[i].coerceAtLeast(1) } }
    }

    private fun blur(v: DoubleArray, cols: Int, rows: Int) = DoubleArray(v.size) { i ->
        val r = i / cols
        val c = i % cols
        var sum = 0.0
        var n = 0
        for (rr in maxOf(0, r - 1)..minOf(rows - 1, r + 1)) for (cc in maxOf(0, c - 1)..minOf(cols - 1, c + 1)) {
            sum += v[rr * cols + cc]
            n++
        }
        sum / n
    }

    private fun pearson(a: DoubleArray, b: DoubleArray): Double {
        val ma = a.average()
        val mb = b.average()
        var ab = 0.0
        var aa = 0.0
        var bb = 0.0
        for (i in a.indices) {
            ab += (a[i] - ma) * (b[i] - mb)
            aa += (a[i] - ma) * (a[i] - ma)
            bb += (b[i] - mb) * (b[i] - mb)
        }
        return ab / sqrt(aa * bb)
    }
}
