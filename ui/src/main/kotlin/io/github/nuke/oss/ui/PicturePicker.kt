package io.github.nuke.oss.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import android.util.Base64
import io.github.nuke.oss.host.ui.FilePicker
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** Gives the settings page a picture of the user's, small enough to be passed as text. */
class PicturePicker(private val files: FilePicker) {

    /** Main thread. [done] gets a data URL, a reason why there is none, or two nulls when the user chose nothing; on any thread. */
    fun pick(activity: Activity, side: Int, done: (data: String?, error: String?) -> Unit) = files.pick(activity, "image/*", MAX_BYTES) { result ->
        when (result) {
            is FilePicker.Result.Cancelled -> done(null, null)
            is FilePicker.Result.Failed -> done(null, result.reason)
            is FilePicker.Result.Picked -> {
                val data = try {
                    encode(decode(result.file, side))
                } catch (e: Exception) {
                    // Decoders throw all kinds for a broken file.
                    return@pick done(null, e.message ?: e.javaClass.simpleName)
                } finally {
                    result.file.delete()
                }
                done(data, null)
            }
        }
    }

    /** At most [side] pixels wide and high, and upright where Android can tell. */
    private fun decode(file: File, side: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val (width, height) = fit(info.size.width, info.size.height, side)
                decoder.setTargetSize(width, height)
                // The other kind cannot be read back.
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        options.inJustDecodeBounds = false
        options.inSampleSize = maxOf(options.outWidth, options.outHeight) / side
        val picture = BitmapFactory.decodeFile(file.path, options) ?: throw IOException("This is no picture")
        val (width, height) = fit(picture.width, picture.height, side)
        return Bitmap.createScaledBitmap(picture, width, height, true)
    }

    private fun encode(picture: Bitmap): String {
        val bytes = ByteArrayOutputStream()
        val format = if (picture.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        if (!picture.compress(format, 90, bytes)) throw IOException("The picture cannot be written")
        return "data:image/${if (picture.hasAlpha()) "png" else "jpeg"};base64,${Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)}"
    }

    internal companion object {
        private const val MAX_BYTES = 50L shl 20

        /** The size of a picture that fits into a square of [side]; small ones stay as they are. */
        fun fit(width: Int, height: Int, side: Int): Pair<Int, Int> {
            val longest = maxOf(width, height)
            if (longest <= side) return width to height
            return (width.toLong() * side / longest).toInt().coerceAtLeast(1) to (height.toLong() * side / longest).toInt().coerceAtLeast(1)
        }
    }
}
