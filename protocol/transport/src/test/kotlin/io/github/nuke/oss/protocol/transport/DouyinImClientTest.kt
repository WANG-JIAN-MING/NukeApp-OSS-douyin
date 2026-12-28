package io.github.nuke.oss.protocol.transport

import com.bytedance.im.core.proto.Request
import com.bytedance.im.core.proto.RequestBody
import com.bytedance.im.core.proto.Response
import io.github.nuke.oss.host.service.Account
import io.github.nuke.oss.host.service.HostServices
import io.github.nuke.oss.host.service.ImSession
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.SingleClassQuery
import io.github.nuke.oss.query.SingleFieldQuery
import io.github.nuke.oss.query.SingleMethodQuery
import io.github.nuke.oss.query.defs.ProtocolQueries
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import okio.ByteString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SdkContext

class SdkClient {
    val context = SdkContext()
    @Suppress("unused") fun context(): SdkContext = context
}

fun interface Listener {
    fun onFailure(error: Failure)
}

@Suppress("unused") // Read by name.
class Failure(private val code: Int) {
    fun getCode() = code
}

class RequestContext(@JvmField val request: Request, @JvmField val response: Response?)

/** Douyin's abstract request handler. */
abstract class Handler(val cmd: Int, val context: SdkContext, val listener: Listener) {
    abstract fun handle(context: RequestContext, done: Runnable)
    abstract fun isSuccess(context: RequestContext): Boolean
    fun dispatch(inbox: Int, body: RequestBody, @Suppress("UNUSED_PARAMETER") extra: Array<Any?>): Long = 1L.also { dispatched(this, inbox, body) }

    companion object {
        var dispatched: (Handler, Int, RequestBody) -> Unit = { _, _, _ -> }

        @JvmStatic fun route(@Suppress("UNUSED_PARAMETER") context: SdkContext, cmd: Int): String =
            if (cmd == 404) throw IllegalArgumentException("cmd not find!") else "v1/cmd/$cmd"
    }
}

class DouyinImClientTest {
    private class Made(cmd: Int, context: SdkContext, listener: Listener, val calls: InvocationHandler) : Handler(cmd, context, listener) {
        override fun handle(context: RequestContext, done: Runnable) {
            calls.invoke(this, method("handle"), arrayOf(context, done))
        }

        override fun isSuccess(context: RequestContext) = calls.invoke(this, method("isSuccess"), arrayOf(context)) as Boolean
    }

    private object Queries : QueryResults {
        override fun isAvailable(query: Query) = true
        override fun clazz(query: SingleClassQuery) = error("unused")
        override fun constructor(query: SingleMethodQuery) = error("unused")
        override fun field(query: SingleFieldQuery) = error("unused")
        override fun methods(query: MethodsQuery) = error("unused")
        override fun method(query: SingleMethodQuery): Method = when (query) {
            ProtocolQueries.SdkContext -> SdkClient::class.java.getDeclaredMethod("context")
            ProtocolQueries.CommandRoute -> Handler::class.java.getDeclaredMethod("route", SdkContext::class.java, Int::class.javaPrimitiveType)
            ProtocolQueries.Dispatch -> method("dispatch")
            ProtocolQueries.BuildBody -> RequestBody.Builder::class.java.getDeclaredMethod("build")
            else -> error("unused")
        }
    }

    private class Host(var session: ImSession?) : HostServices {
        override fun account(): Account? = null
        override fun im() = session
        override fun folder(name: String) = error("unused")
    }

    private val host = Host(ImSession("5", SdkClient()))
    private val client = DouyinImClient(Queries, host) { { handler, a -> Made(a[0] as Int, a[1] as SdkContext, a[2] as Listener, handler) } }
    private val results = mutableListOf<ImResult>()
    private var sent: Handler? = null

    private fun send(cmd: Int = 7, body: ByteArray = byteArrayOf(8, 1)) {
        Handler.dispatched = { handler, inbox, content ->
            sent = handler
            assertEquals(1, inbox)
            assertArrayEquals(body, content.encode())
        }
        client.send(ImRequest(cmd, 1, body), results::add)
    }

    private fun failure() = (results.single() as ImResult.Failed).reason

    @Test fun theAnswerOfTheSameRequest() {
        send()
        var done = 0
        val answer = RequestContext(Request(30), Response(7, 30, 0, byteArrayOf(24, 0)))
        assertTrue(sent!!.isSuccess(answer))
        sent!!.handle(answer) { done++ }
        sent!!.handle(answer) { done++ }
        val ok = results.single() as ImResult.Ok
        assertEquals(0, ok.status)
        assertArrayEquals(byteArrayOf(24, 0), ok.body)
        assertEquals("Douyin's own work goes on", 2, done)
    }

    @Test fun aRefusalIsAnAnswerToo() {
        send()
        val answer = RequestContext(Request(30), Response(7, 30, 5, byteArrayOf(24, 5)))
        assertFalse(sent!!.isSuccess(answer))
        sent!!.handle(answer) {}
        assertEquals(5, (results.single() as ImResult.Ok).status)
    }

    @Test fun answersOfOtherRequestsAreRefused() {
        for (response in listOf(Response(8, 30, 0, byteArrayOf()), Response(7, 31, 0, byteArrayOf()), Response(7, null, 0, byteArrayOf()))) {
            results.clear()
            send()
            sent!!.handle(RequestContext(Request(30), response)) {}
            assertEquals(ImFailure.MALFORMED, failure())
        }
    }

    @Test fun noAnswerAtAll() {
        send()
        sent!!.handle(RequestContext(Request(30), null)) {}
        assertEquals(ImFailure.HOST_ERROR, failure())
    }

    @Test fun theSdkGivesUp() {
        send()
        sent!!.listener.onFailure(Failure(-1004))
        assertEquals(-1004, (results.single() as ImResult.Failed).hostCode)
        assertEquals(sent!!.listener, sent!!.listener)
        assertEquals(1, setOf(sent!!.listener, sent!!.listener).size)
    }

    @Test fun nothingIsSentWithoutALoginOrARoute() {
        send(cmd = 404)
        assertEquals(ImFailure.UNSUPPORTED, failure())
        results.clear()
        host.session = null
        send()
        assertEquals(ImFailure.NOT_READY, failure())
        assertEquals(null, sent)
    }

    @Test fun aBodyThatDouyinWouldChangeIsNotSent() {
        RequestBody.dropsLastByte = true
        try {
            assertThrows(IllegalStateException::class.java) { send() }
        } finally {
            RequestBody.dropsLastByte = false
        }
        assertEquals(null, sent)
    }

    private companion object {
        fun method(name: String): Method = Handler::class.java.declaredMethods.single { it.name == name && !it.isSynthetic }
    }
}
