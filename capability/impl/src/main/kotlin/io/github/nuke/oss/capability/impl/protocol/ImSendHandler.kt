package io.github.nuke.oss.capability.impl.protocol

import io.github.nuke.oss.capability.CapabilityHandler
import io.github.nuke.oss.capability.client.Caller
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.impl.notReady
import io.github.nuke.oss.capability.spec.protocol.ImSend
import io.github.nuke.oss.capability.spi.Handler
import io.github.nuke.oss.capability.spi.HandlerContext
import io.github.nuke.oss.capability.spi.Reply
import io.github.nuke.oss.host.service.HostServices
import io.github.nuke.oss.protocol.codec.ProtoException
import io.github.nuke.oss.protocol.codec.ProtoMessage
import io.github.nuke.oss.protocol.codec.ProtoWriter
import io.github.nuke.oss.protocol.transport.DouyinImClient
import io.github.nuke.oss.protocol.transport.ImClient
import io.github.nuke.oss.protocol.transport.ImFailure
import io.github.nuke.oss.protocol.transport.ImRequest
import io.github.nuke.oss.protocol.transport.ImResult
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.ProtocolQueries
import io.github.nuke.oss.runtime.annotation.Requires

/** Requests within a minute, for one caller and for all of them. Any thread. */
internal class SendLimiter(private val perCaller: Int = 10, private val global: Int = 30, private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private val sent = ArrayDeque<Pair<Long, Caller>>()

    @Synchronized
    fun tryAcquire(caller: Caller): Boolean {
        val time = now()
        while (sent.isNotEmpty() && time - sent.first().first >= 60_000) sent.removeFirst()
        if (sent.size >= global || sent.count { it.second == caller } >= perCaller) return false
        sent += time to caller
        return true
    }
}

/** Sends what a caller put together by hand, within the limits of docs/08 section 6. */
@CapabilityHandler(ImSend::class)
@Requires(queries = [ProtocolQueries.SdkContext::class, ProtocolQueries.BuildBody::class, ProtocolQueries.Dispatch::class, ProtocolQueries.CommandRoute::class])
internal class ImSendHandler(private val host: HostServices, queries: QueryResults) : Handler<ImSend.Request, ImSend.Response> {
    /** Replaced in tests. */
    internal var client: ImClient = DouyinImClient(queries, host)
    internal var limiter = SendLimiter()

    override fun handle(ctx: HandlerContext, request: ImSend.Request, reply: Reply<ImSend.Response>) {
        if (request.body.size > MAX_REQUEST) return reply.err(ErrorCode.INVALID_ARGUMENT, "The body has more than $MAX_REQUEST bytes")
        if (host.im() == null) return reply.notReady()
        if (!limiter.tryAcquire(ctx.caller)) return reply.err(ErrorCode.RATE_LIMITED, "Too many raw requests within a minute", retryable = true)
        val tag = request.bodyTag
        val body = if (tag == null) request.body else ProtoWriter().bytes(tag, request.body).toByteArray()
        client.send(ImRequest(request.cmd, request.inboxType, body)) { result ->
            // Nothing may be thrown into Douyin's callback.
            try {
                answer(result, reply)
            } catch (t: Throwable) {
                reply.fail(t)
            }
        }
    }

    private fun answer(result: ImResult, reply: Reply<ImSend.Response>) {
        when (result) {
            is ImResult.Ok -> {
                if (result.body.size > MAX_RESPONSE) return reply.err(ErrorCode.PROTOCOL_ERROR, "The answer has more than $MAX_RESPONSE bytes")
                val text = try {
                    ProtoMessage.parse(result.body).bytes(ERROR_TEXT)?.decodeToString()?.ifEmpty { null }
                } catch (_: ProtoException) {
                    return reply.err(ErrorCode.PROTOCOL_ERROR, "The answer is no protobuf message")
                }
                reply.ok(ImSend.Response(result.status, text, result.body))
            }
            is ImResult.Failed -> {
                val code = result.hostCode
                when (result.reason) {
                    ImFailure.NOT_READY -> reply.err(ErrorCode.NOT_READY, result.message, retryable = true)
                    ImFailure.UNSUPPORTED -> reply.err(ErrorCode.INVALID_ARGUMENT, result.message)
                    ImFailure.HOST_ERROR -> if (code != null) reply.hostRejected(code, result.message) else reply.err(ErrorCode.PROTOCOL_ERROR, result.message)
                    ImFailure.MALFORMED -> reply.err(ErrorCode.PROTOCOL_ERROR, result.message)
                }
            }
        }
    }

    private companion object {
        const val MAX_REQUEST = 4 * 1024 * 1024

        /** Base64 makes a third more of it, and MCP clients get no answer that is much larger. */
        const val MAX_RESPONSE = 700 * 1024
        const val ERROR_TEXT = 4
    }
}
