package io.github.nuke.oss.capability.impl.protocol

import io.github.nuke.oss.capability.client.Caller
import io.github.nuke.oss.capability.impl.FakeContext
import io.github.nuke.oss.capability.impl.FakeHost
import io.github.nuke.oss.capability.impl.FakeQueries
import io.github.nuke.oss.capability.impl.RecordingReply
import io.github.nuke.oss.capability.spec.protocol.ImSend
import io.github.nuke.oss.capability.spec.protocol.ProtoDecode
import io.github.nuke.oss.capability.spec.protocol.ProtoEncode
import io.github.nuke.oss.protocol.codec.ProtoWriter
import io.github.nuke.oss.protocol.transport.ImClient
import io.github.nuke.oss.protocol.transport.ImFailure
import io.github.nuke.oss.protocol.transport.ImRequest
import io.github.nuke.oss.protocol.transport.ImResult
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProtocolHandlersTest {
    private val sent = mutableListOf<ImRequest>()
    private var answer: ImResult = ImResult.Ok(0, byteArrayOf())
    private var now = 0L
    private val host = FakeHost()
    private val handler = ImSendHandler(host, FakeQueries(emptyMap())).also {
        it.client = ImClient { request, callback -> sent += request; callback(answer) }
        it.limiter = SendLimiter(perCaller = 2, global = 3) { now }
    }

    private fun send(request: ImSend.Request = ImSend.Request(100, byteArrayOf(8, 5))) =
        RecordingReply<ImSend.Response>().also { handler.handle(FakeContext(), request, it) }.also { now += 60_000 }

    @Test fun rawRequests() {
        val body = ProtoWriter().varint(3, 7).string(4, "denied").toByteArray()
        answer = ImResult.Ok(7, body)
        val value = send().value!!
        assertEquals(7 to "denied", value.status to value.error)
        assertArrayEquals(body, value.body)
        assertEquals(100 to 1, sent.single().let { it.cmd to it.inboxType })
        assertArrayEquals(byteArrayOf(8, 5), sent.single().body)
        answer = ImResult.Ok(null, byteArrayOf())
        assertNull(send().value!!.error)
    }

    @Test fun onlyThePartOfTheCommand() {
        send(ImSend.Request(100, byteArrayOf(8, 5), bodyTag = 100, inboxType = 0))
        assertArrayEquals(ProtoWriter().bytes(100, byteArrayOf(8, 5)).toByteArray(), sent.single().body)
        assertEquals(0, sent.single().inboxType)
    }

    @Test fun failuresAreToldApart() {
        val expected = mapOf(
            ImFailure.NOT_READY to "NOT_READY true", ImFailure.UNSUPPORTED to "INVALID_ARGUMENT false",
            ImFailure.HOST_ERROR to "PROTOCOL_ERROR false", ImFailure.MALFORMED to "PROTOCOL_ERROR false",
        )
        for ((reason, log) in expected) {
            answer = ImResult.Failed(reason, "m")
            assertEquals(listOf(log), send().log)
        }
        answer = ImResult.Failed(ImFailure.HOST_ERROR, "m", -1000)
        assertEquals(listOf("rejected -1000 m"), send().log)
        answer = ImResult.Ok(0, byteArrayOf(8))
        assertEquals(listOf("PROTOCOL_ERROR false"), send().log)
        answer = ImResult.Ok(0, ByteArray(700 * 1024 + 1))
        assertEquals(listOf("PROTOCOL_ERROR false"), send().log)
    }

    @Test fun whatIsNotSent() {
        assertEquals(listOf("INVALID_ARGUMENT false"), send(ImSend.Request(1, ByteArray(4 * 1024 * 1024 + 1))).log)
        host.im = null
        assertEquals(listOf("NOT_READY true"), send().log)
        assertEquals(0, sent.size)
    }

    @Test fun sendingHasARate() {
        fun quick() = RecordingReply<ImSend.Response>().also { handler.handle(FakeContext(), ImSend.Request(1, byteArrayOf()), it) }.log
        assertEquals(listOf("ok", "ok", "RATE_LIMITED true"), List(3) { quick().single() })
        now = 60_000
        assertEquals(listOf("ok"), quick())
        val shared = SendLimiter(perCaller = 2, global = 3) { 0 }
        assertEquals(listOf(true, true, false, true, false), listOf("a", "a", "a", "b", "b").map { shared.tryAcquire(Caller.Mcp(it)) })
    }

    @Test fun convertingNeedsNoNetwork() {
        val decoded = RecordingReply<ProtoDecode.Response>()
        ProtoDecodeHandler().handle(FakeContext(), ProtoDecode.Request(byteArrayOf(8, 5)), decoded)
        assertEquals("{\"1\":5}", decoded.value!!.message.toString())
        val broken = RecordingReply<ProtoDecode.Response>()
        ProtoDecodeHandler().handle(FakeContext(), ProtoDecode.Request(byteArrayOf(8)), broken)
        assertEquals(listOf("INVALID_ARGUMENT false"), broken.log)
        val encoded = RecordingReply<ProtoEncode.Response>()
        ProtoEncodeHandler().handle(FakeContext(), ProtoEncode.Request(JSONObject("{\"1\":5}")), encoded)
        assertArrayEquals(byteArrayOf(8, 5), encoded.value!!.bytes)
    }
}
