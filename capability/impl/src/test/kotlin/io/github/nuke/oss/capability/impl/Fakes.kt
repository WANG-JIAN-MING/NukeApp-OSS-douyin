package io.github.nuke.oss.capability.impl

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.Event
import io.github.nuke.oss.capability.client.Call
import io.github.nuke.oss.capability.client.CallOptions
import io.github.nuke.oss.capability.client.Caller
import io.github.nuke.oss.capability.client.CapabilityClient
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.client.EventSubscription
import io.github.nuke.oss.capability.spi.HandlerContext
import io.github.nuke.oss.capability.spi.Reply

class FakeContext : HandlerContext {
    override val caller: Caller = Caller.System
    override var isCanceled = false
    override val caps = object : CapabilityClient {
        override fun <Q : Any, R : Any> newCall(capability: Capability<Q, R>, request: Q, options: CallOptions): Call<R> = error("unused")
        override fun <E : Any> subscribe(event: Event<E>, listener: (E) -> Unit): EventSubscription = error("unused")
    }
}

class RecordingReply<R : Any> : Reply<R> {
    val log = mutableListOf<String>()
    var value: R? = null

    override fun ok(value: R) {
        this.value = value
        log += "ok"
    }

    override fun err(code: ErrorCode, message: String, retryable: Boolean) {
        log += "$code $retryable"
    }

    override fun hostRejected(hostCode: Int, message: String, retryable: Boolean) {
        log += "rejected $hostCode $message"
    }

    override fun fail(error: Throwable) {
        log += "fail ${error.javaClass.simpleName}"
    }
}
