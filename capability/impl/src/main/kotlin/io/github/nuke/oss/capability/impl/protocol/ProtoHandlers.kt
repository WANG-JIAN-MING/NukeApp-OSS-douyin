package io.github.nuke.oss.capability.impl.protocol

import io.github.nuke.oss.capability.CapabilityHandler
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.spec.protocol.ProtoDecode
import io.github.nuke.oss.capability.spec.protocol.ProtoEncode
import io.github.nuke.oss.capability.spi.Handler
import io.github.nuke.oss.capability.spi.HandlerContext
import io.github.nuke.oss.capability.spi.Reply
import io.github.nuke.oss.protocol.codec.ProtoException
import io.github.nuke.oss.protocol.codec.ProtoJson
import io.github.nuke.oss.protocol.codec.ProtoMessage

@CapabilityHandler(ProtoDecode::class)
internal class ProtoDecodeHandler : Handler<ProtoDecode.Request, ProtoDecode.Response> {
    override fun handle(ctx: HandlerContext, request: ProtoDecode.Request, reply: Reply<ProtoDecode.Response>) {
        val message = try {
            ProtoMessage.parse(request.bytes)
        } catch (e: ProtoException) {
            return reply.err(ErrorCode.INVALID_ARGUMENT, e.message!!)
        }
        val mode = when (request.mode) {
            ProtoDecode.Mode.STRICT -> ProtoJson.Mode.STRICT
            ProtoDecode.Mode.LENIENT -> ProtoJson.Mode.LENIENT
        }
        reply.ok(ProtoDecode.Response(ProtoJson.encode(message, mode)))
    }
}

@CapabilityHandler(ProtoEncode::class)
internal class ProtoEncodeHandler : Handler<ProtoEncode.Request, ProtoEncode.Response> {
    override fun handle(ctx: HandlerContext, request: ProtoEncode.Request, reply: Reply<ProtoEncode.Response>) {
        val message = try {
            ProtoJson.decode(request.message)
        } catch (e: IllegalArgumentException) {
            return reply.err(ErrorCode.INVALID_ARGUMENT, e.message!!)
        }
        reply.ok(ProtoEncode.Response(message.encode()))
    }
}
