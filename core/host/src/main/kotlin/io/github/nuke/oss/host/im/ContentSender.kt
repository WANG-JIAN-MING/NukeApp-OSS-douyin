package io.github.nuke.oss.host.im

import io.github.nuke.oss.host.reflect.HostProxy
import io.github.nuke.oss.host.reflect.Members
import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

/** Classes of the IM SDK, whose names are not obfuscated. */
object ImModels {
    const val MESSAGE = "com.bytedance.im.core.model.Message"
    const val CONVERSATION = "com.bytedance.im.core.model.Conversation"
    const val ERROR = "com.bytedance.im.core.model.IMError"
}

/** Who gets a message, as Douyin's sender wants to know it. */
sealed interface Address {
    class User(val uid: String) : Address
    class Conversation(val id: String) : Address
}

sealed interface Receipt {
    /** The server has the message. [codes] are its remarks. */
    class Sent(val msgId: String?, val codes: List<String>) : Receipt
    class Failed(val code: Int?, val message: String) : Receipt
}

/** Sends the way Douyin's chat screen does: makes a sender, gives it the content and the receiver, and listens. */
class ContentSender(
    private val newSender: Method,
    private val setContent: Method,
    private val setUser: Method,
    private val send: Method,
    private val senderTask: Field,
    private val taskConversation: Field,
) {
    /** [callback] is called at most once, on any thread. Nothing is ever sent again. */
    fun send(address: Address, content: Any, callback: (Receipt) -> Unit) {
        val sender = checkNotNull(call(newSender, null, null)) { "Douyin made no sender" }
        call(setContent, sender, content)
        when (address) {
            is Address.User -> call(setUser, sender, address.uid)
            is Address.Conversation -> {
                val task = checkNotNull(senderTask.apply { isAccessible = true }.get(sender)) { "The sender has no task" }
                taskConversation.apply { isAccessible = true }.set(task, address.id)
            }
        }
        val answered = AtomicBoolean()
        val listener = HostProxy.create(send.parameterTypes.single()) { method, arguments ->
            receipt(method, arguments)?.let { if (answered.compareAndSet(false, true)) callback(it) }
        }
        call(send, sender, listener)
    }

    /** Null for the steps on the way, such as the message being in the database. */
    private fun receipt(event: Method, arguments: Array<Any?>): Receipt? = when (event.parameterTypes.map { it.name }) {
        SENT -> sent(arguments[1])
        FAILED -> failed(arguments[2])
        BATCH -> {
            val errors = (arguments[2] as? Map<*, *>).orEmpty()
            if (errors.isEmpty()) sent((arguments[1] as? List<*>)?.singleOrNull()) else failed(errors.values.first())
        }
        else -> null
    }

    private fun sent(message: Any?): Receipt {
        val id = message?.let { Members.callOrNull(it, "getMsgId") as? Long }?.takeIf { it > 0 }
        val extra = message?.let { Members.callOrNull(it, "getLocalExt") as? Map<*, *> }.orEmpty()
        return Receipt.Sent(id?.toString(), CODES.mapNotNull { extra[it]?.toString() })
    }

    private fun failed(error: Any?): Receipt {
        val message = error?.let { Members.callOrNull(it, "getStatusMsg") as? String }?.ifBlank { null }
        return Receipt.Failed(error?.let { Members.callOrNull(it, "getCode") as? Int }, message ?: "Douyin did not say why")
    }

    private fun call(method: Method, owner: Any?, vararg arguments: Any?): Any? = try {
        method.apply { isAccessible = true }.invoke(owner, *arguments)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }

    private companion object {
        val SENT = listOf(ImModels.CONVERSATION, ImModels.MESSAGE)
        val FAILED = SENT + ImModels.ERROR
        val BATCH = listOf(ImModels.CONVERSATION, "java.util.List", "java.util.Map")
        val CODES = listOf("s:send_response_extra_code", "s:send_response_check_code")
    }
}
