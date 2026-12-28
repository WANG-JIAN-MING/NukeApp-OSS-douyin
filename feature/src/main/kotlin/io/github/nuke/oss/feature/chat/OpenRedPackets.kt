package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.enumOption
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.api.peerListOption
import io.github.nuke.oss.feature.api.stringListOption
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.query.defs.MessageQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome
import java.lang.reflect.Modifier
import org.json.JSONException
import org.json.JSONObject

/** Opens the red packets that arrive in chats, with Douyin's own request. */
@Feature(id = "chat.open_red_packets", category = Category.CHAT_EXTRAS, hotToggle = true)
@Requires(queries = [MessageQueries.Incoming::class, ChatQueries.RedPacketApi::class])
object OpenRedPackets : FeatureEntry {
    enum class Mode { UNLISTED, LISTED }

    val mode = enumOption(Mode.UNLISTED)

    /** Each mode has its own list, so that changing the mode loses neither. */
    val skippedChats = peerListOption()
    val allowedChats = peerListOption()
    val skippedWords = stringListOption()
    val delayMs = intOption(500, 0..60_000)

    private const val RED_PACKET = 74

    override fun FeatureScope.install() {
        val api = queries.method(ChatQueries.RedPacketApi).declaringClass.declaredMethods
            .single { it.name == "LIZ" && it.parameterCount == 0 && Modifier.isStatic(it.modifiers) }.apply { isAccessible = true }
        // Douyin fetches messages again when a chat is opened.
        val seen = MessageIds(512)
        after(MessageQueries.Incoming) {
            val message = ChatMessage((outcome as? Outcome.Returned)?.value ?: return@after)
            val order = args[2]?.let { orderOf(it, message.conversation ?: return@after) } ?: return@after
            if (message.id <= 0 || !seen.add(message)) return@after
            post(config[delayMs].toLong()) {
                background { Members.call(open(api.invoke(null)!!, order, message.id), "subscribe") }
            }
        }
    }

    /** 0 and "0" mean an ordinary packet; the last is the version of the client's side. */
    private fun open(api: Any, order: String, messageId: Long): Any =
        checkNotNull(Members.call(api, "openRedPacket", order, "0", messageId, 0, 0, "8.0.6")) { "Douyin made no request" }

    /** Of a message from the server, when its packet is to be opened. */
    private fun FeatureScope.orderOf(raw: Any, chat: String): String? {
        if (Members.fieldOrNull(raw, "message_type") != RED_PACKET) return null
        val isWanted = if (config[mode] == Mode.LISTED) chat in config[allowedChats] else chat !in config[skippedChats]
        if (!isWanted) return null
        val packet = try {
            JSONObject(Members.fieldOrNull(raw, "content") as? String ?: return null)
        } catch (_: JSONException) {
            return null
        }
        val words = packet.optString("open_command")
        return packet.optString("order_no").takeIf { it.isNotEmpty() && config[skippedWords].none { word -> word.isNotBlank() && word in words } }
    }
}
