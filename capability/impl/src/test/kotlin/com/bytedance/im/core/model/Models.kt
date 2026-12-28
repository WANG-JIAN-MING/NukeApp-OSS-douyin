@file:Suppress("unused") // Read by name.

package com.bytedance.im.core.model

/** Stand-ins for the classes of Douyin's IM SDK that the module knows by name. */
class Conversation

class Message(
    private val id: Long = 0, private val ext: Map<String, String> = emptyMap(), private val conversation: String = "", private val sender: Long = 0,
    private val type: Int = 7, private val content: String? = null, private val created: Long = 0,
) {
    fun getMsgId() = id
    fun getLocalExt() = ext
    fun getConversationId() = conversation
    fun getSender() = sender
    fun getMsgType() = type
    fun getContent() = content
    fun getCreatedAt() = created
}

class IMError(private val code: Int, private val message: String?) {
    fun getCode() = code
    fun getStatusMsg() = message
}
