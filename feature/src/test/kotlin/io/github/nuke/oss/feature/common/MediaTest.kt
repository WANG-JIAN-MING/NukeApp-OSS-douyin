package io.github.nuke.oss.feature.common

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import javax.imageio.ImageIO
import javax.imageio.metadata.IIOMetadataNode
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaTest {
    private fun type(start: String, isAudio: Boolean = false) = mediaTypeOf(start.toByteArray(Charsets.ISO_8859_1), isAudio)?.mime

    @Test fun filesAreKnownByTheirStart() {
        val known = mapOf(
            "\u0089PNG\r\n\u001a\n" to "image/png", "\u00ff\u00d8\u00ff\u00e0" to "image/jpeg", "GIF89a" to "image/gif", "RIFF1234WEBPVP8 " to "image/webp",
            "RIFF1234WAVEfmt " to "audio/wav", "#!AMR\n" to "audio/amr", "ID3\u0004" to "audio/mpeg", "\u00ff\u00fb\u0090" to "audio/mpeg", "\u00ff\u00f1\u0050" to "audio/aac",
            "1234ftypvvic" to "image/vvic", "1234ftypheic" to "image/heic", "1234ftypM4A " to "audio/mp4", "1234ftypisom" to "video/mp4",
        )
        for ((start, mime) in known) assertEquals(mime, type(start))
        assertEquals("audio/mp4", type("1234ftypisom", isAudio = true))
        for (other in listOf("", "<html>", "RIFF1234AVI ", "\u00ff")) assertNull(type(other))
    }

    @Test fun addressesMayBeEncoded() {
        val encoded = Base64.getEncoder().encodeToString("http://b/2".toByteArray())
        assertEquals(listOf("https://a/1", "http://b/2", "https://c/3"), mediaUrls(listOf(" https://a/1", encoded, "//c/3", "https://a/1", "ftp://d", "?", null, 5)))
    }

    /** Reads it with the decoder of the JDK: each frame's colours, and its time in hundredths of a second. */
    private fun read(gif: ByteArray): List<Pair<IntArray, Int>> {
        val reader = ImageIO.getImageReadersByFormatName("gif").next()
        reader.input = ImageIO.createImageInputStream(ByteArrayInputStream(gif))
        return List(reader.getNumImages(true)) { index ->
            val image = reader.read(index)
            val tree = reader.getImageMetadata(index).getAsTree("javax_imageio_gif_image_1.0") as IIOMetadataNode
            val control = tree.getElementsByTagName("GraphicControlExtension").item(0) as IIOMetadataNode
            image.getRGB(0, 0, image.width, image.height, null, 0, image.width) to control.getAttribute("delayTime").toInt()
        }
    }

    private fun gif(width: Int, height: Int, vararg frames: Pair<IntArray, Int>): ByteArray {
        val out = ByteArrayOutputStream()
        GifWriter(out).use { writer -> for ((pixels, ms) in frames) writer.add(pixels, width, height, ms) }
        return out.toByteArray()
    }

    @Test fun fewColoursStayExact() {
        val colors = intArrayOf(0xff000000.toInt(), 0xffffffff.toInt(), 0xfffe2c55.toInt(), 0xff25f4ee.toInt(), 0xff123456.toInt())
        // Long runs and short ones, at all lengths that end between two codes.
        for (width in 1..40) {
            val pixels = IntArray(width * 30) { colors[(it / 7 * 3 + it % 2) % colors.size] }
            val (shown, time) = read(gif(width, 30, pixels to 120)).single()
            assertEquals("$width", pixels.toList(), shown.toList())
            assertEquals(12, time)
        }
    }

    @Test fun manyColoursComeClose() {
        // Noise fills the table of codes more than once.
        val random = Random(1)
        val noise = IntArray(200 * 150) { 0xff000000.toInt() or random.nextInt(1 shl 24) }
        val slope = IntArray(200 * 150) { 0xff000000.toInt() or (it % 200 shl 16) or (it / 200 shl 8) or 0x40 }
        val frames = read(gif(200, 150, noise to 40, slope to 5, noise to 1_000_000))
        assertEquals(listOf(4, 2, 0xffff), frames.map { it.second })
        fun distance(one: IntArray, other: IntArray) = one.indices.maxOf { at -> (0..2).maxOf { part -> abs((one[at] shr 8 * part and 255) - (other[at] shr 8 * part and 255)) } }
        assertTrue("${distance(slope, frames[1].first)}", distance(slope, frames[1].first) <= 16)
        assertTrue("${distance(noise, frames[0].first)}", distance(noise, frames[0].first) <= 80)
    }

    /** Reads the codes of the only frame, strictly: the JDK stops at the last pixel and does not see how the data ends. */
    private fun pixelsUntilTheEnd(gif: ByteArray): Int {
        fun byte(at: Int) = gif[at].toInt() and 0xff
        // Header, screen and loop, then the control of the frame, its place and its colours.
        var at = 13 + 19 + 8 + 10 + 768
        assertEquals(8, byte(at++))
        val data = ByteArrayOutputStream()
        while (byte(at) != 0) {
            data.write(gif, at + 1, byte(at))
            at += 1 + byte(at)
        }
        assertEquals(listOf(0x3b, gif.size), listOf(byte(at + 1), at + 2))
        val bytes = data.toByteArray()
        var bit = 0
        fun code(length: Int) = (0 until length).sumOf { (bytes[(bit + it) / 8].toInt() shr (bit + it) % 8 and 1) shl it }.also { bit += length }
        val lengths = IntArray(4096) { 1 }
        var next = 258
        var length = 9
        var last = -1
        var pixels = 0
        while (true) {
            val code = code(length)
            when {
                code == 257 -> return pixels.also { assertEquals("nothing after the end", bytes.size, (bit + 7) / 8) }
                code == 256 -> {
                    next = 258
                    length = 9
                    last = -1
                    continue
                }
                last >= 0 && next < 4096 -> lengths[next++] = lengths[last] + 1
            }
            if (next == 1 shl length && length < 12) length++
            pixels += lengths[code]
            last = code
        }
    }

    @Test fun theDataEndsWhereItSays() {
        // No two colours stand next to each other twice, so every pixel makes a code. Only after the table of codes was
        // emptied twice does a bit too few before the end cost a byte: 2 * 3839 codes and the 767 until they have 11 bits.
        for (size in (1..3) + (250..260) + (3835..3845) + (8440..8450)) {
            var color = 0
            val pixels = IntArray(size) {
                color = color + 2 * (it / 256) + 1 and 0xff
                0xff000000.toInt() or (color / 32 shl 19) or (color % 32 shl 11)
            }
            assertEquals(size, pixelsUntilTheEnd(gif(size, 1, pixels to 100)))
        }
    }

    @Test fun framesHaveOneSize() {
        val writer = GifWriter(ByteArrayOutputStream())
        writer.add(IntArray(4), 2, 2, 100)
        assertThrows(IllegalArgumentException::class.java) { writer.add(IntArray(4), 4, 1, 100) }
        assertThrows(IllegalArgumentException::class.java) { writer.add(IntArray(3), 2, 2, 100) }
    }

    @Test fun theSearchKeepsWholeSections() {
        val sections = listOf(DetailSection("Author", listOf(DetailRow("Name", "Ann"), DetailRow("UID", "17"))), DetailSection("Music", listOf(DetailRow("Title", "Song"), DetailRow("Artist", "Anna"))))
        assertEquals(sections, sections.search(" "))
        assertEquals(listOf(sections[0]), sections.search("AUTHOR"))
        assertEquals(listOf("Author" to "Ann", "Music" to "Anna"), sections.search("ann").map { it.title to it.rows.single().value })
        assertEquals(listOf("UID"), sections.search("uid").single().rows.map { it.label })
        assertEquals(emptyList<DetailSection>(), sections.search("x"))
        assertEquals("[Author]\nName: Ann\nUID: 17\n\n[Music]\nTitle: Song\nArtist: Anna", sections.asText())
    }
}
