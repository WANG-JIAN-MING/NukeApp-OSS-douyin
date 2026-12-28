package io.github.nuke.oss.assembly

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import io.github.nuke.oss.host.service.Account
import io.github.nuke.oss.runtime.log.Log
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** The current account for the settings page, which has no network and no files: the avatar goes there as a data URL. */
internal object AccountCard {
    /** The page draws it with 46 dp; no screen has more than 4 px to one of them. */
    private const val SIZE = 184
    private const val QUALITY = 90
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val TIMEOUT_MS = 5_000

    /** Any further address leads to the same picture. */
    private const val ATTEMPTS = 3

    /** Off the main thread: the avatar comes from Douyin's own servers, as Douyin itself loads it. */
    fun read(account: () -> Account?): Map<String, Any?> {
        val current = account() ?: return mapOf("uid" to null, "nick" to null, "avatar" to null)
        val avatar = current.avatarUrls.take(ATTEMPTS).firstNotNullOfOrNull { url -> download(url)?.let(::dataUrl) }
        // Never the address in the log: it names the picture.
        if (avatar == null) Log.i("own_avatar_missing urls=${current.avatarUrls.size}")
        return mapOf("uid" to current.uid, "nick" to current.nickname, "avatar" to avatar)
    }

    private fun download(url: String): ByteArray? {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (connection.responseCode == HttpURLConnection.HTTP_OK) connection.inputStream.use(::readLimited) else null
        } catch (_: IOException) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    /** Null when there is more than an avatar has. */
    internal fun readLimited(input: InputStream): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return output.toByteArray()
            if (output.size() + count > MAX_BYTES) return null
            output.write(buffer, 0, count)
        }
    }

    /** Null when Android cannot read the image. */
    private fun dataUrl(data: ByteArray): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        val options = BitmapFactory.Options().apply { inSampleSize = maxOf(1, minOf(bounds.outWidth, bounds.outHeight) / SIZE) }
        val image = BitmapFactory.decodeByteArray(data, 0, data.size, options)
            ?: return null.also { Log.w("own_avatar_unreadable type=${bounds.outMimeType}") }
        val (format, type) = if (image.hasAlpha()) Bitmap.CompressFormat.PNG to "png" else Bitmap.CompressFormat.JPEG to "jpeg"
        val bytes = ByteArrayOutputStream().also { image.compress(format, QUALITY, it) }.toByteArray()
        return "data:image/$type;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}
