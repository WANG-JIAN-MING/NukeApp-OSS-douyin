package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.host.reflect.Members

/** A message as Douyin's IM SDK has it; what its class offers is not obfuscated. */
internal class ChatMessage(val host: Any) {
    /** 0 until the server knows the message. */
    val id: Long get() = (read("getMsgId") as? Number)?.toLong() ?: 0
    val uuid: String get() = read("getUuid") as? String ?: ""
    val conversation: String? get() = read("getConversationId") as? String
    val kind: Int? get() = (read("getMsgType") as? Number)?.toInt()
    val content: String? get() = read("getContent") as? String
    val createdAt: Long? get() = (read("getCreatedAt") as? Number)?.toLong()?.takeIf { it > 0 }
    val sender: Long get() = (read("getSender") as? Number)?.toLong() ?: 0
    val isOwn: Boolean get() = read("isSelf") == true

    fun read(getter: String): Any? = Members.callOrNull(host, getter)
}
