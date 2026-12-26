package io.github.nuke.oss.capability.impl.contact

import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.host.service.ImageUrls
import org.json.JSONException
import org.json.JSONObject

internal object Avatars {
    /** Douyin's IM user keeps each picture as an object or as the JSON that it has not read yet. */
    private val FIELDS = listOf("_avatarThumb" to "_avatarStr", "_avatarSmall" to "_avatarSmallStr", "avatarLarger" to null)

    fun of(user: Any): String? = FIELDS.firstNotNullOfOrNull { (model, json) ->
        ImageUrls.of(Members.fieldOrNull(user, model)).firstOrNull()
            ?: json?.let { Members.fieldOrNull(user, it) as? String }?.let(::urls).orEmpty().firstNotNullOfOrNull(ImageUrls::downloadable)
    }

    private fun urls(json: String): List<Any?> = try {
        val list = JSONObject(json).optJSONArray("url_list")
        List(list?.length() ?: 0) { list!!.opt(it) }
    } catch (_: JSONException) {
        emptyList()
    }
}
