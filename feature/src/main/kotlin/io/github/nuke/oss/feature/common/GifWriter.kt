package io.github.nuke.oss.feature.common

import java.io.OutputStream

/** Writes an animation without end, frame by frame, each with the 256 colours that suit it. [close] ends the file. */
internal class GifWriter(private val out: OutputStream) : AutoCloseable {
    private var width = 0
    private var height = 0
    private val lzw = LzwWriter(out)

    /** [pixels] are ARGB, row by row; all frames have the size of the first one. */
    fun add(pixels: IntArray, width: Int, height: Int, durationMs: Int) {
        require(width in 1..0xffff && height in 1..0xffff && pixels.size == width * height) { "Wrong size: $width x $height" }
        if (this.width == 0) start(width, height)
        require(width == this.width && height == this.height) { "The frames have different sizes" }
        val colors = Palette(pixels)
        // Shows the frame for hundredths of a second; browsers slow down what is faster than two of them.
        out.write(byteArrayOf(0x21, 0xf9.toByte(), 4, 0))
        short(((durationMs + 5) / 10).coerceIn(2, 0xffff))
        out.write(byteArrayOf(0, 0))
        // At the top left, with a table of 256 colours of its own.
        out.write(0x2c)
        short(0)
        short(0)
        short(width)
        short(height)
        out.write(0x87)
        for (color in colors.table) repeat(3) { out.write(color shr 16 - 8 * it and 0xff) }
        lzw.write(pixels.size) { colors.indexOf(pixels[it]) }
    }

    private fun start(width: Int, height: Int) {
        this.width = width
        this.height = height
        out.write("GIF89a".toByteArray())
        short(width)
        short(height)
        out.write(byteArrayOf(0x70, 0, 0))
        // Forever.
        out.write(byteArrayOf(0x21, 0xff.toByte(), 11) + "NETSCAPE2.0".toByteArray() + byteArrayOf(3, 1, 0, 0, 0))
    }

    private fun short(value: Int) {
        out.write(value and 0xff)
        out.write(value shr 8)
    }

    override fun close() {
        out.write(0x3b)
        out.close()
    }
}

/** At most 256 colours for a picture: the space of its colours, in steps of eight, is cut in halves with as many pixels each. */
private class Palette(pixels: IntArray) {
    /** 0xRRGGBB; black fills it up. */
    val table = IntArray(SIZE)
    private val places = ByteArray(1 shl 15)
    private val counts = IntArray(places.size)

    fun indexOf(color: Int): Int = places[bucket(color)].toInt() and 0xff

    init {
        // The true colours are averaged, so that a picture of few colours keeps them.
        val sums = Array(3) { LongArray(places.size) }
        for (color in pixels) {
            val bucket = bucket(color)
            counts[bucket]++
            for (part in 0..2) sums[part][bucket] += (color shr 16 - 8 * part and 0xff).toLong()
        }
        val boxes = arrayListOf(Box(counts.indices.filter { counts[it] > 0 }.toIntArray()))
        while (boxes.size < SIZE) {
            val widest = boxes.indices.filter { boxes[it].spread > 0 }.maxByOrNull { boxes[it].count * boxes[it].spread } ?: break
            val (low, high) = boxes[widest].halves()
            boxes[widest] = low
            boxes += high
        }
        boxes.forEachIndexed { index, box ->
            table[index] = (0..2).fold(0) { color, part -> color shl 8 or (box.buckets.sumOf { sums[part][it] } / box.count).toInt() }
            for (bucket in box.buckets) places[bucket] = index.toByte()
        }
    }

    private inner class Box(val buckets: IntArray) {
        val count = buckets.sumOf { counts[it].toLong() }

        /** Red, green or blue, whichever differs the most, and by how many steps. */
        private val part = (0..2).maxBy { part -> buckets.maxOf { step(it, part) } - buckets.minOf { step(it, part) } }
        val spread = buckets.maxOf { step(it, part) } - buckets.minOf { step(it, part) }

        fun halves(): Pair<Box, Box> {
            val atStep = LongArray(32)
            for (bucket in buckets) atStep[step(bucket, part)] += counts[bucket].toLong()
            var passed = 0L
            val middle = atStep.indices.first { passed += atStep[it]; passed * 2 >= count }
            // Neither half may be empty.
            val last = minOf(middle, buckets.maxOf { step(it, part) } - 1)
            val (low, high) = buckets.partition { step(it, part) <= last }
            return Box(low.toIntArray()) to Box(high.toIntArray())
        }
    }

    private fun step(bucket: Int, part: Int) = bucket shr 10 - 5 * part and 31
    private fun bucket(color: Int) = (color shr 9 and 0x7c00) or (color shr 6 and 0x3e0) or (color shr 3 and 0x1f)

    private companion object {
        const val SIZE = 256
    }
}

/** The compression of GIF for bytes: codes for known sequences, from 9 to 12 bits long, in blocks of up to 255 bytes. */
private class LzwWriter(private val out: OutputStream) {
    /** The code for a known sequence and one more byte; 0 is none, since the codes start at 258. */
    private val known = ShortArray(MAX_CODES shl 8)
    private val block = ByteArray(255)
    private var filled = 0
    private var bits = 0
    private var bitCount = 0

    fun write(size: Int, byteAt: (Int) -> Int) {
        out.write(8)
        known.fill(0)
        var next = FIRST
        var length = 9
        code(CLEAR, length)
        var current = byteAt(0)
        for (index in 1 until size) {
            val byte = byteAt(index)
            val longer = current shl 8 or byte
            if (known[longer] != 0.toShort()) {
                current = known[longer].toInt()
                continue
            }
            code(current, length)
            current = byte
            if (next < MAX_CODES) {
                // The reader learns this code one step later, so the length grows only when the code itself needs it.
                if (next == 1 shl length) length++
                known[longer] = next++.toShort()
            } else {
                code(CLEAR, length)
                known.fill(0)
                next = FIRST
                length = 9
            }
        }
        code(current, length)
        if (next == 1 shl length && next < MAX_CODES) length++
        code(END, length)
        if (bitCount > 0) byte(bits)
        bits = 0
        bitCount = 0
        if (filled > 0) flush()
        out.write(0)
    }

    private fun code(code: Int, length: Int) {
        bits = bits or (code shl bitCount)
        bitCount += length
        while (bitCount >= 8) {
            byte(bits)
            bits = bits ushr 8
            bitCount -= 8
        }
    }

    private fun byte(value: Int) {
        block[filled++] = value.toByte()
        if (filled == block.size) flush()
    }

    private fun flush() {
        out.write(filled)
        out.write(block, 0, filled)
        filled = 0
    }

    private companion object {
        const val CLEAR = 256
        const val END = 257
        const val FIRST = 258
        const val MAX_CODES = 4096
    }
}
