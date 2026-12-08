package app.sart.core

import java.io.Closeable
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import kotlin.math.abs

/**
 * Writes an opaque RGB PNG one row at a time, top to bottom.
 *
 * Very detailed art makes images of tens of megapixels. Held as one bitmap, they would need
 * hundreds of megabytes; streamed like this, the exporter renders and writes them in strips
 * with a few megabytes at a time.
 *
 * Each row gets the PNG filter (none, sub, up or Paeth) whose output is smallest by the usual
 * sum-of-absolute-values heuristic. Call [writeRow] exactly [height] times, then [close].
 * Closing does not close [out].
 */
class PngWriter(
    private val out: OutputStream,
    val width: Int,
    val height: Int,
    compressionLevel: Int = DEFAULT_COMPRESSION,
) : Closeable {

    init {
        require(width in 1..MAX_SIDE && height in 1..MAX_SIDE) { "unsupported size $width × $height" }
    }

    private val deflater = Deflater(compressionLevel)
    private val stride = width * BYTES_PER_PIXEL
    private var current = ByteArray(stride)
    private var previous = ByteArray(stride) // the row above; zeros for the first row
    private val candidates = Array(FILTERS) { ByteArray(1 + stride) }
    private val chunk = ByteArray(CHUNK_SIZE)
    private var chunkLength = 0
    private val crc = CRC32()
    private var rowsWritten = 0
    private var closed = false

    init {
        out.write(SIGNATURE)
        val header = ByteArray(13)
        putInt(header, 0, width)
        putInt(header, 4, height)
        header[8] = 8 // bits per channel
        header[9] = 2 // colour type: RGB
        // compression, filter method and interlace: 0 (the only standard values / none)
        writeChunk(IHDR, header, header.size)
    }

    /** Writes the next row: [width] pixels (0xAARRGGBB; alpha is ignored) from [pixels] at [offset]. */
    fun writeRow(pixels: IntArray, offset: Int = 0) {
        check(!closed) { "already closed" }
        check(rowsWritten < height) { "all $height rows are already written" }
        require(offset >= 0 && offset + width <= pixels.size) { "row out of bounds" }
        for (x in 0 until width) {
            val p = pixels[offset + x]
            val i = x * BYTES_PER_PIXEL
            current[i] = (p shr 16).toByte()
            current[i + 1] = (p shr 8).toByte()
            current[i + 2] = p.toByte()
        }
        val best = filterRow()
        deflate(candidates[best], 1 + stride)
        val swap = previous
        previous = current
        current = swap
        rowsWritten++
    }

    /** Finishes the image. Fails if fewer than [height] rows were written. */
    override fun close() {
        if (closed) return
        closed = true
        try {
            check(rowsWritten == height) { "only $rowsWritten of $height rows were written" }
            deflater.finish()
            while (!deflater.finished()) drain()
            flushChunk()
            writeChunk(IEND, chunk, 0)
        } finally {
            deflater.end()
        }
    }

    /** Fills [candidates] with every filter's output and returns the index of the best one. */
    private fun filterRow(): Int {
        val none = candidates[0]
        val sub = candidates[1]
        val up = candidates[2]
        val paeth = candidates[3]
        none[0] = 0
        sub[0] = 1
        up[0] = 2
        paeth[0] = 4
        var sumNone = 0L
        var sumSub = 0L
        var sumUp = 0L
        var sumPaeth = 0L
        for (i in 0 until stride) {
            val x = current[i].toInt() and 0xFF
            val a = if (i >= BYTES_PER_PIXEL) current[i - BYTES_PER_PIXEL].toInt() and 0xFF else 0
            val b = previous[i].toInt() and 0xFF
            val c = if (i >= BYTES_PER_PIXEL) previous[i - BYTES_PER_PIXEL].toInt() and 0xFF else 0
            val fNone = x.toByte()
            val fSub = (x - a).toByte()
            val fUp = (x - b).toByte()
            val fPaeth = (x - paethPredictor(a, b, c)).toByte()
            none[i + 1] = fNone
            sub[i + 1] = fSub
            up[i + 1] = fUp
            paeth[i + 1] = fPaeth
            // Bytes count as signed values: small differences either way are cheap to compress.
            sumNone += abs(fNone.toInt())
            sumSub += abs(fSub.toInt())
            sumUp += abs(fUp.toInt())
            sumPaeth += abs(fPaeth.toInt())
        }
        var best = 0
        var bestSum = sumNone
        if (sumSub < bestSum) { best = 1; bestSum = sumSub }
        if (sumUp < bestSum) { best = 2; bestSum = sumUp }
        if (sumPaeth < bestSum) best = 3
        return best
    }

    private fun deflate(data: ByteArray, length: Int) {
        deflater.setInput(data, 0, length)
        while (!deflater.needsInput()) drain()
    }

    private fun drain() {
        chunkLength += deflater.deflate(chunk, chunkLength, chunk.size - chunkLength)
        if (chunkLength == chunk.size) flushChunk()
    }

    private fun flushChunk() {
        if (chunkLength == 0) return
        writeChunk(IDAT, chunk, chunkLength)
        chunkLength = 0
    }

    private fun writeChunk(type: ByteArray, data: ByteArray, length: Int) {
        val lengthBytes = ByteArray(4).also { putInt(it, 0, length) }
        out.write(lengthBytes)
        out.write(type)
        out.write(data, 0, length)
        crc.reset()
        crc.update(type)
        crc.update(data, 0, length)
        out.write(ByteArray(4).also { putInt(it, 0, crc.value.toInt()) })
    }

    private companion object {
        const val BYTES_PER_PIXEL = 3
        const val FILTERS = 4

        /** The PNG format allows up to 2³¹ − 1; this keeps one row's buffers modest. */
        const val MAX_SIDE = 1 shl 20

        /** Fast, and close to the smallest size for text on flat paper. */
        const val DEFAULT_COMPRESSION = 6

        const val CHUNK_SIZE = 64 * 1024

        val SIGNATURE = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A, 0x1A, 0x0A)
        val IHDR = "IHDR".toByteArray(Charsets.US_ASCII)
        val IDAT = "IDAT".toByteArray(Charsets.US_ASCII)
        val IEND = "IEND".toByteArray(Charsets.US_ASCII)

        fun putInt(target: ByteArray, at: Int, value: Int) {
            target[at] = (value ushr 24).toByte()
            target[at + 1] = (value ushr 16).toByte()
            target[at + 2] = (value ushr 8).toByte()
            target[at + 3] = value.toByte()
        }

        fun paethPredictor(a: Int, b: Int, c: Int): Int {
            val p = a + b - c
            val pa = abs(p - a)
            val pb = abs(p - b)
            val pc = abs(p - c)
            return when {
                pa <= pb && pa <= pc -> a
                pb <= pc -> b
                else -> c
            }
        }
    }
}
