package com.bytedance.im.core.model

class Conversation

class IMError(private val message: String) {
    fun getStatusMsg() = message
    fun getCode() = 7
}

/** As much of the IM SDK's class as the features read and write. */
class Message() {
    var msgId = 0L
    var uuid: String? = null
    var conversationId: String? = null
    var conversationType = 0
    var msgType = 0
    var content: String? = null
    var createdAt = 0L
    var sender = 0L
    var msgStatus = 0
    var isSelf = false
    var isDeleted = false
    var isRecalled = false
}
