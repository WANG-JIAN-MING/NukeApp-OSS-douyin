@file:Suppress("unused", "PropertyName") // Read by name.

package com.bytedance.im.core.proto

import okio.ByteString

/** Stand-ins for Douyin's Wire messages. */
class Request(@JvmField val sequence_id: Long?)

class Response(@JvmField val cmd: Int?, @JvmField val sequence_id: Long?, @JvmField val status_code: Int?, private val bytes: ByteArray) {
    fun encode() = bytes
}

class RequestBody private constructor(private val bytes: ByteArray) {
    fun encode() = if (dropsLastByte) bytes.copyOf(bytes.size - 1) else bytes

    open class MessageBuilder {
        protected var unknown = byteArrayOf()
        fun addUnknownFields(content: ByteString) = apply { unknown += content.bytes }
    }

    class Builder : MessageBuilder() {
        fun build() = RequestBody(unknown)
    }

    companion object {
        @JvmStatic var dropsLastByte = false
    }
}
