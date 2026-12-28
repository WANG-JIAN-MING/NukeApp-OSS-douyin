package io.github.nuke.oss.feature.common

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The text at [url], in UTF-8. Waits for the network; follows no redirects and keeps no cookies. */
@Throws(IOException::class)
internal fun fetchText(url: String, maxBytes: Int, timeoutMs: Int, headers: Map<String, String> = emptyMap()): String {
    val connection = URL(url).openConnection() as? HttpURLConnection ?: throw IOException("This is no web address")
    try {
        connection.connectTimeout = timeoutMs
        connection.readTimeout = timeoutMs
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        headers.forEach(connection::setRequestProperty)
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
        val answer = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                answer.write(buffer, 0, count)
                if (answer.size() > maxBytes) throw IOException("The answer is too long")
            }
        }
        return answer.toByteArray().decodeToString(throwOnInvalidSequence = true)
    } finally {
        connection.disconnect()
    }
}
