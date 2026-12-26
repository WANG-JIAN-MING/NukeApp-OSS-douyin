package io.github.nuke.oss.capability.impl.message

import io.github.nuke.oss.capability.EventSource
import io.github.nuke.oss.capability.impl.contact.Conversations
import io.github.nuke.oss.capability.model.Element
import io.github.nuke.oss.capability.spec.message.MessageReceived
import io.github.nuke.oss.capability.spi.Bootstrappable
import io.github.nuke.oss.capability.spi.EventSink
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.host.service.HostServices
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.MessageQueries
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.HookService
import io.github.nuke.oss.runtime.hook.Outcome
import org.json.JSONException
import org.json.JSONObject

/** New messages from others. Douyin turns every message from the server into its own form at one place, also old ones that it fetches again. */
@EventSource(MessageReceived::class)
@Requires(queries = [MessageQueries.Incoming::class])
internal class MessageReceivedSource(
    private val hooks: HookService,
    private val queries: QueryResults,
    private val host: HostServices,
    private val sink: EventSink<MessageReceived.Payload>,
) : Bootstrappable {
    internal var now: () -> Long = System::currentTimeMillis

    private val seen = object : LinkedHashMap<Long, Unit>() {
        override fun removeEldestEntry(eldest: Map.Entry<Long, Unit>) = size > MEMORY
    }

    override fun bootstrap() {
        hooks.after(queries.method(MessageQueries.Incoming)) { (outcome as? Outcome.Returned)?.value?.let(::received) }
    }

    private fun received(message: Any) {
        val created = number(message, "getCreatedAt") ?: return
        if (now() - created > NEWS_MS) return
        val sender = number(message, "getSender")?.toString() ?: return
        // While nobody is known to be logged in, the user's own messages look like any other.
        if (sender == (host.im()?.uid ?: return)) return
        val id = number(message, "getMsgId")?.takeIf { it > 0 } ?: return
        val peer = (Members.call(message, "getConversationId") as? String)?.let(Conversations::peerOf) ?: return
        val content = content(number(message, "getMsgType")?.toInt() ?: return, Members.call(message, "getContent") as? String)
        if (synchronized(seen) { seen.put(id, Unit) } != null) return
        sink.emit(MessageReceived.Payload(peer, sender, id.toString(), created / 1000, content))
    }

    private fun number(message: Any, getter: String): Long? = (Members.call(message, getter) as? Number)?.toLong()

    private fun content(kind: Int, json: String?): Element {
        if (kind != TEXT || json == null) return Element.Other(kind)
        val text = try {
            JSONObject(json).opt("text") as? String
        } catch (_: JSONException) {
            null
        }
        return if (text.isNullOrEmpty()) Element.Other(kind) else Element.Text(text)
    }

    private companion object {
        const val TEXT = 7
        const val NEWS_MS = 10 * 60_000L
        const val MEMORY = 512
    }
}
