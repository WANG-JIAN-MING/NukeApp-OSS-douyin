package io.github.nuke.oss.feature.chat

import org.json.JSONException
import org.json.JSONObject

/** The message of a game of chance. It lists a picture for every result, and shows the one of its own. */
internal class GameContent private constructor(private val message: JSONObject, val kind: Kind) {
    enum class Kind { HANDS, DICE }

    /** The same message with another result: 0 to 2 for scissors, rock and paper, 0 to 5 for the points; null when it has no such picture. */
    fun withResult(result: Int): String? {
        val all = message.optJSONArray("potential_static_url_list") ?: return null
        val pictures = List(all.length()) { all.optJSONObject(it) }
        val picture = when (kind) {
            Kind.HANDS -> pictures.firstOrNull { it?.optJSONObject("static_url")?.optString("uri").orEmpty().contains(HANDS[result]) }
            Kind.DICE -> pictures.takeIf { it.size >= 6 }?.get(result)
        }
        val image = picture?.optJSONObject("static_url") ?: return null
        return JSONObject(message.toString()).put("url", image).put("width", image.optInt("width", 100)).put("height", image.optInt("height", 100))
            .put("image_type", picture.optString("static_type").ifEmpty { "png" }).toString()
    }

    companion object {
        /** 剪刀, 石头 and 布 in hex, as the names of the pictures have them. */
        private val HANDS = listOf("e589aae58880", "e79fb3e5a4b4", "e5b883")

        /** Null for every other message. */
        fun of(content: String?): GameContent? {
            val message = try {
                JSONObject(content ?: return null)
            } catch (_: JSONException) {
                return null
            }
            val kind = when (message.optString("display_name").takeIf { message.optInt("aweType") == 507 }) {
                "猜拳" -> Kind.HANDS // i18n-ignore
                "摇骰子" -> Kind.DICE // i18n-ignore
                else -> return null
            }
            return GameContent(message, kind)
        }
    }
}
