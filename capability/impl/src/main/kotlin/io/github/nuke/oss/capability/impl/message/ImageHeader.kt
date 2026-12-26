package io.github.nuke.oss.capability.impl.message

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream

internal class ImageSize(val width: Int, val height: Int)

/** Reads the size of a picture from the start of its file. */
internal object ImageHeader {
    private const val IHDR = 0x49484452

    /** Null when it is neither a JPEG nor a PNG file. */
    fun read(input: InputStream): ImageSize? {
        val data = DataInputStream(input)
        return try {
            when (data.readUnsignedShort()) {
                0xFFD8 -> jpeg(data)
                0x8950 -> png(data)
                else -> null
            }?.takeIf { it.width > 0 && it.height > 0 }
        } catch (_: EOFException) {
            null
        }
    }

    private fun png(data: DataInputStream): ImageSize? {
        if (data.readInt() != 0x4E470D0A || data.readUnsignedShort() != 0x1A0A) return null
        data.readInt()
        return if (data.readInt() == IHDR) ImageSize(data.readInt(), data.readInt()) else null
    }

    /** Goes from one segment to the next until the one that starts the picture. */
    private fun jpeg(data: DataInputStream): ImageSize? {
        while (true) {
            if (data.readUnsignedByte() != 0xFF) return null
            var marker = data.readUnsignedByte()
            while (marker == 0xFF) marker = data.readUnsignedByte()
            if (marker in 0xD0..0xD9 || marker <= 0x01) return null
            val length = data.readUnsignedShort()
            if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                data.readUnsignedByte()
                val height = data.readUnsignedShort()
                return ImageSize(data.readUnsignedShort(), height)
            }
            repeat(length - 2) { data.readUnsignedByte() }
        }
    }
}
