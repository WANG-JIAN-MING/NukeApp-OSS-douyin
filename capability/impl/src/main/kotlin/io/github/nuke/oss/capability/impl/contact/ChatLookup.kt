package io.github.nuke.oss.capability.impl.contact

import io.github.nuke.oss.host.reflect.HostProxy
import io.github.nuke.oss.host.reflect.Members
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/** A conversation with one friend, as the server names it. */
internal class PrivateChat(val id: String, val shortId: String, val type: Int)

/** Douyin did not say in time whether there is such a conversation. */
internal class LookupException : Exception("Douyin's list of conversations did not answer")

/** Finds conversations with friends in [contacts]' list. */
internal class ChatLookup(private val contacts: ContactReader, private val timeoutMs: Long = 5_000) {
    /** Those that Douyin has in memory; null while there is no list for [account]. */
    fun loaded(account: String): List<PrivateChat>? = contacts.loaded(contacts.model(account) ?: return null)?.mapNotNull { it?.let(::privateChat) }

    /** Looks in the database too, and waits for it. Null when there is no such conversation. May throw [LookupException]. */
    fun find(account: String, id: String): PrivateChat? {
        val model = contacts.model(account) ?: return null
        val conversation = Members.call(model, "getConversation", id) ?: stored(model, id) ?: return null
        return privateChat(conversation)?.takeIf { it.id == id }
    }

    private fun stored(model: Any, id: String): Any? {
        val lookup = model.javaClass.methods.firstOrNull { it.name == "getConversationAsync" && it.parameterCount == 2 && !it.isBridge } ?: return null
        val answers = ArrayBlockingQueue<List<Any?>>(1)
        val listener = HostProxy.create(lookup.parameterTypes[1]) { event, arguments ->
            if (event.name == "onSuccess" || event.name == "onFailure") answers.offer(if (event.name == "onSuccess") arguments.take(1) else emptyList())
            null
        }
        Members.call(model, "getConversationAsync", id, listener)
        return (answers.poll(timeoutMs, TimeUnit.MILLISECONDS) ?: throw LookupException()).firstOrNull()
    }

    private fun privateChat(conversation: Any): PrivateChat? {
        if (Members.call(conversation, "isSingleChat") != true || Members.call(conversation, "getDeleted") != 0) return null
        val id = (Members.call(conversation, "getConversationId") as? String)?.ifBlank { null } ?: return null
        // A conversation without messages has no number yet.
        val shortId = (Members.call(conversation, "getConversationShortId") as? Number)?.toLong()?.takeIf { it > 0 } ?: return null
        return PrivateChat(id, shortId.toString(), (Members.call(conversation, "getConversationType") as Number).toInt())
    }
}
