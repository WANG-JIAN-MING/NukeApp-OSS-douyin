package io.github.nuke.oss.feature.common

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/** The text at [url], in UTF-8. Waits for the network; follows no redirects and keeps no cookies. */
@Throws(IOException::class)
internal fun fetchText(url: String, maxBytes: Int, timeoutMs: Int, headers: Map<String, String> = emptyMap()): String {
    val answer = ByteArrayOutputStream()
    fetch(url, answer, maxBytes.toLong(), timeoutMs, headers, redirects = false)
    return answer.toByteArray().decodeToString(throwOnInvalidSequence = true)
}

/** Puts what is at [url] into [target]. Waits for the network. */
@Throws(IOException::class)
internal fun download(url: String, target: File, maxBytes: Long, timeoutMs: Int = 15_000) {
    target.outputStream().use { fetch(url, it, maxBytes, timeoutMs, mapOf("User-Agent" to "Mozilla/5.0"), redirects = true) }
    if (target.length() == 0L) throw IOException("The file is empty")
}

private fun fetch(url: String, out: OutputStream, maxBytes: Long, timeoutMs: Int, headers: Map<String, String>, redirects: Boolean) {
    val connection = URL(url).openConnection() as? HttpURLConnection ?: throw IOException("This is no web address")
    try {
        connection.connectTimeout = timeoutMs
        connection.readTimeout = timeoutMs
        connection.instanceFollowRedirects = redirects
        connection.useCaches = false
        headers.forEach(connection::setRequestProperty)
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
        connection.inputStream.use { input ->
            val buffer = ByteArray(16 * 1024)
            var size = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                size += count
                if (size > maxBytes) throw IOException("The answer is too long")
                out.write(buffer, 0, count)
            }
        }
    } finally {
        connection.disconnect()
    }
}
