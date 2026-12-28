package io.github.nuke.oss.feature.common

import android.graphics.Bitmap
import io.github.nuke.oss.host.reflect.Members
import java.io.File
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/** Pictures in ByteDance's own format, which no other app reads. [decode] is DownloadQueries.DecodeVvic. */
internal class VvicPictures(private val decode: Method) {

    /** Makes [file] a PNG; leaves any other format and what is no file alone. Not on the main thread. */
    @Throws(IOException::class)
    fun toPng(file: File) {
        if (!file.isFile || mediaTypeOf(file)?.mime != VVIC) return
        if (file.length() > MAX_BYTES) throw IOException("The picture is too large")
        val bytes = file.readBytes()
        val data = try {
            decode.apply { isAccessible = true }.invoke(null, bytes, true, bytes.size, true, 0, true, 1, true, 1, 1, -1, -1, -1, -1, true)
        } catch (e: InvocationTargetException) {
            throw IOException("Douyin cannot decode the picture", e.targetException)
        } ?: throw IOException("Douyin cannot decode the picture")
        // Bitmaps of Douyin's are counted.
        val reference = Members.call(data, "newBitmap", null, Bitmap.Config.ARGB_8888) ?: throw IOException("The picture is empty")
        val png = File(file.path + ".png")
        try {
            val picture = Members.call(reference, "get") as? Bitmap ?: throw IOException("The picture is empty")
            if (!png.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } || !png.renameTo(file)) throw IOException("The picture cannot be written")
        } finally {
            png.delete()
            Members.call(reference, "close")
        }
    }

    companion object {
        const val VVIC = "image/vvic"
        private const val MAX_BYTES = 128L shl 20
    }
}
