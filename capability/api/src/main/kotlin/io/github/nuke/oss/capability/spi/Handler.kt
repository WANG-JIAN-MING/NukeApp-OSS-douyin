package io.github.nuke.oss.capability.spi

import io.github.nuke.oss.capability.client.Caller
import io.github.nuke.oss.capability.client.CapabilityClient
import io.github.nuke.oss.capability.client.ErrorCode

/** Carries out a capability (docs/05 section 8). It takes Douyin's objects from its constructor, never from [HandlerContext]. */
interface Handler<Q : Any, R : Any> {
    /** Answers through [reply] exactly once, now or later, on any thread. */
    fun handle(ctx: HandlerContext, request: Q, reply: Reply<R>)
}

interface HandlerContext {
    val caller: Caller

    /** True once nobody waits for the reply any more. */
    val isCanceled: Boolean

    /** Calls the capabilities that the handler declares with @Requires. */
    val caps: CapabilityClient
}

interface Reply<R : Any> {
    fun ok(value: R)

    fun err(code: ErrorCode, message: String, retryable: Boolean = false)

    /** An unexpected [error] in a callback; what [Handler.handle] throws is treated the same. */
    fun fail(error: Throwable)

    /** Douyin itself refused, with its own [hostCode]. */
    fun hostRejected(hostCode: Int, message: String, retryable: Boolean = false)
}

/** A handler or event source that installs hooks before its first use. */
interface Bootstrappable {
    fun bootstrap()
}

/** Where an event source puts its events; [emit] only queues, so it may be called inside a hook. */
fun interface EventSink<E : Any> {
    fun emit(event: E)
}
