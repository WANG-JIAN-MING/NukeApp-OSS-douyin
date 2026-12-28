package io.github.nuke.oss.feature.comments

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Asks Douyin's page on the web, which shows what everybody sees, for one comment. */
internal object CommentCheck {
    enum class Result { VISIBLE, IN_REVIEW, FRIENDS_ONLY, HIDDEN, NOT_LISTED }

    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val TIMEOUT_MS = 10_000

    /** Of Douyin's program for Windows, for which the server answers. */
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) douyin/7.8.201 " +
        "Chrome/136.0.7103.59 Electron/36.4.0-rs.29.release.pgo.0 TTElectron/36.4.0-rs.29.release.pgo.0 Safari/537.36 " +
        "awemePcClient/7.8.201 buildId/364345186 osName/Windows"

    /** Waits for the network. [cookie] goes to Douyin's own server only. */
    @Throws(IOException::class)
    fun ask(videoId: String, id: String, cookie: String): Result {
        // The server puts a comment named in insert_ids first, if it is listed at all.
        val connection = URL(
            "https://www.douyin.com/aweme/v1/web/comment/list/?aid=6383&cursor=0&count=1&cookie_enabled=true" +
                "&aweme_id=${URLEncoder.encode(videoId, "UTF-8")}&insert_ids=${URLEncoder.encode(id, "UTF-8")}",
        ).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept", "application/json, text/plain, */*")
            connection.setRequestProperty("Accept-Language", "zh-CN")
            connection.setRequestProperty("Referer", "https://www.douyin.com/jingxuan")
            connection.setRequestProperty("Cookie", cookie)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            val answer = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    answer.write(buffer, 0, count)
                    if (answer.size() > MAX_BYTES) throw IOException("The answer is too long")
                }
            }
            return read(answer.toByteArray().toString(Charsets.UTF_8), id)
        } finally {
            connection.disconnect()
        }
    }

    @Throws(IOException::class)
    internal fun read(answer: String, id: String): Result = try {
        val root = JSONObject(answer)
        val code = root.optInt("status_code")
        if (code != 0) throw IOException("Status $code")
        val comments = objects(root.optJSONArray("comments"))
        val found = (comments + comments.flatMap { objects(it.optJSONArray("reply_comment")) }).firstOrNull { it.optString("cid") == id }
        when (found?.getInt("status")) {
            null -> Result.NOT_LISTED
            1 -> Result.VISIBLE
            7 -> Result.IN_REVIEW
            0 -> Result.FRIENDS_ONLY
            else -> Result.HIDDEN
        }
    } catch (e: JSONException) {
        throw IOException("Not the answer that was expected", e)
    }

    private fun objects(array: JSONArray?): List<JSONObject> = List(array?.length() ?: 0) { array?.optJSONObject(it) }.filterNotNull()
}
