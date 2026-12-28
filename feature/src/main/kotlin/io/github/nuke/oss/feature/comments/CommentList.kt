package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.host.storage.AtomicFile
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Comments to find again, the newest first, in a file. Waits for the disk; every method throws IOException. */
internal class CommentList(file: File) {
    class Entry(val videoId: String, val id: String, val text: String, val createdAt: Long)

    private val file = AtomicFile(file)

    /** Again at the front when it is in there. */
    fun add(entry: Entry) = change { old -> (listOf(entry) + old.filter { it.id != entry.id }).take(MAX) }

    /** Also when it is damaged. */
    fun clear() {
        file.update { "[]" }
    }

    fun read(): List<Entry> = parse(file.read())

    private fun change(how: (List<Entry>) -> List<Entry>) {
        file.update { text ->
            val array = JSONArray()
            for (entry in how(parse(text))) array.put(JSONObject().put("video", entry.videoId).put("id", entry.id).put("text", entry.text).put("at", entry.createdAt))
            array.toString()
        }
    }

    private fun parse(text: String?): List<Entry> = try {
        val array = JSONArray(text ?: "[]")
        List(array.length()) { at -> array.getJSONObject(at).run { Entry(getString("video"), getString("id"), getString("text"), getLong("at")) } }
    } catch (e: JSONException) {
        throw IOException("${file.file} cannot be read", e)
    }

    private companion object {
        const val MAX = 200
    }
}
