package io.github.nuke.oss.capability.impl.network

import io.github.nuke.oss.capability.impl.FakeQueries
import java.io.IOException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PageNetworkTest {
    private val fake = FakeNetwork { _, _ -> """{"a":1}""" }
    private val network = PageNetwork(FakeQueries(fake.queries), timeoutMs = 50)

    private fun post() = network.service("https://host", "/path", linkedMapOf("k" to "v"), JSONObject().put("n", 5L))
    private fun sent(request: () -> Unit) = assertThrows(NetworkException::class.java) { request() }.sent

    @Test fun getAndPost() {
        assertEquals(1, network.request("https://host/a", null).getInt("a"))
        assertEquals(1, network.request("https://host/b", JSONObject().put("x", 2)).getInt("a"))
        assertEquals(listOf("https://host/a" to null, "https://host/b" to """{"x":2}"""), fake.requests.map { (url, body) -> url to body?.toString() })
    }

    @Test fun serviceWithEitherProvider() {
        for (new in listOf(true, false)) {
            fake.newRetrofit = new
            assertEquals(1, post().getInt("a"))
        }
        assertEquals(List(2) { "https://host/path?k=v" to """{"n":5}""" }, fake.requests.map { (url, body) -> url to body.toString() })
        assertEquals(FakeNetwork.Header("Content-Type", "application/json"), fake.headers.first())
        assertEquals("77", network.commonParameters()["device_id"])
    }

    @Test fun anythingButJsonIsAnErrorOfARequestThatWasSent() {
        for (answer in listOf(500, 302, "[]", "", IOException("secret"), IllegalArgumentException(), null)) {
            fake.answer = { _, _ -> answer }
            assertTrue("get $answer", sent { network.request("https://host", null) })
            assertTrue("post $answer", sent { network.request("https://host", JSONObject()) })
            assertTrue("service $answer", sent { post() })
        }
        assertTrue("each is given up", fake.cancelled >= 7)
    }

    @Test fun messagesOfDouyinStayOut() {
        fake.answer = { _, _ -> IOException("secret") }
        assertFalse(assertThrows(NetworkException::class.java) { post() }.message!!.contains("secret"))
    }

    @Test fun nothingWasSent() {
        fake.startFails = true
        assertFalse(sent { post() })
        fake.started = false
        assertFalse(sent { network.request("https://host", null) })
        assertFalse(sent { post() })
        assertFalse(network.isStarted)
        assertEquals(emptyList<Any>(), fake.requests)
    }
}
