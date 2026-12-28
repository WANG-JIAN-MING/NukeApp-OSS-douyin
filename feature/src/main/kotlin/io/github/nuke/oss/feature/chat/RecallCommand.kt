package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.host.reflect.Members

/** A command of the server that takes a message back; [body] is the command as it came. */
internal class RecallCommand private constructor(private val body: Any, private val extras: Map<*, *>, private val isRecall: Boolean, val uuid: String?, val messageId: Long?) {
    /** Whether it is about [message], and whether that is somebody else's and still there. [account] is the user's id. */
    fun mayTake(message: ChatMessage, account: Long): Boolean {
        if (uuid != null && message.uuid != uuid || messageId != null && message.id != messageId) return false
        if (message.isOwn || message.read("isDeleted") != false || message.read("isRecalled") != false) return false
        if (account <= 0 || message.sender <= 0 || message.sender == account) return false
        val conversation = message.conversation?.ifBlank { null } ?: return false
        return conversation in listOf("conversation_id", "security_conversation_id").map { Members.fieldOrNull(body, it) }
    }

    /**
     * The command's own id, by which the IM SDK remembers it as if it were a message. Null for a change of extras: it goes by
     * the id of [message], which would then be remembered as deleted.
     */
    fun ownUuid(message: ChatMessage): String? {
        val id = (Members.fieldOrNull(body, "server_message_id") as? Number)?.toLong() ?: 0
        return text(extras, "s:client_message_id")?.takeIf { isRecall && it != message.uuid && id > 0 && id != message.id }
    }

    companion object {
        private const val RECALL = 40001
        private const val CHANGE_EXTRAS = 50002

        /** Null for every other command. */
        fun of(body: Any): RecallCommand? {
            val extras = Members.fieldOrNull(body, "ext") as? Map<*, *> ?: return null
            val isRecall = when ((Members.fieldOrNull(body, "message_type") as? Number)?.toInt()) {
                RECALL -> true
                CHANGE_EXTRAS -> if (listOf("s:is_recalled", "s:recalled").any { extras[it] == "true" }) false else return null
                else -> return null
            }
            val target = if (isRecall) "s:target_" else "s:"
            val uuid = text(extras, target + "client_message_id")
            val id = text(extras, target + "server_message_id")?.toLongOrNull()?.takeIf { it > 0 }
            return if (uuid == null && id == null) null else RecallCommand(body, extras, isRecall, uuid, id)
        }

        private fun text(extras: Map<*, *>, key: String): String? = (extras[key] as? String)?.ifBlank { null }
    }
}
