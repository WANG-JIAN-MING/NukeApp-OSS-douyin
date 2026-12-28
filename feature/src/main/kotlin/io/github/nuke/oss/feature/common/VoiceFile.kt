package io.github.nuke.oss.feature.common

import me.yun.silk.AacCodec
import me.yun.silk.SilkCodec
import java.io.File
import java.io.IOException

/**
 * Makes sound files into M4A, as Douyin records them. The sample rate is fixed, since the library does not tell that of what it
 * decodes; 24 kHz is the most that SILK has, which is good for a voice.
 */
internal object VoiceFile {
    private const val RATE = 24_000

    // Answers of SilkCodec.getFileType.
    private const val SILK = 1
    private val SOUND = 2..5
    private const val M4A = 7
    private const val MP4 = 8

    /** Takes a while. Returns the length in ms. */
    @Throws(IOException::class)
    fun toM4a(input: File, output: File): Long {
        val codec = try {
            SilkCodec()
        } catch (e: LinkageError) {
            // The loader for Zygisk does not know where the module's libraries are.
            throw IOException("The sound library cannot be loaded", e)
        }
        val code = when (codec.getFileType(input.path)) {
            M4A -> 0.also { input.copyTo(output, overwrite = true) }
            SILK -> AacCodec.silkToM4a(input.path, output.path, codec, RATE)
            in SOUND -> {
                val silk = File(output.path + ".silk")
                try {
                    codec.autoToSilk(input.path, silk.path, RATE).takeIf { it != 0 } ?: AacCodec.silkToM4a(silk.path, output.path, codec, RATE)
                } finally {
                    silk.delete()
                }
            }
            MP4 -> AacCodec.mp4ToM4a(input.path, output.path, RATE)
            else -> throw IOException("Unknown sound format")
        }
        val length = if (code == 0) AacCodec.getDuration(output.path) else 0
        if (length <= 0) {
            output.delete()
            throw IOException(if (code == 0) "The file has no sound" else AacCodec.getErrorMessage(code))
        }
        return length
    }
}
