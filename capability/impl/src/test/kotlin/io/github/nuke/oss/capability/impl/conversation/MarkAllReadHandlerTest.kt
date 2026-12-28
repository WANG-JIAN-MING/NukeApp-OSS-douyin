package io.github.nuke.oss.capability.impl.conversation

import io.github.nuke.oss.capability.impl.FakeChats
import io.github.nuke.oss.capability.impl.FakeContext
import io.github.nuke.oss.capability.impl.FakeHost
import io.github.nuke.oss.capability.impl.FakeQueries
import io.github.nuke.oss.capability.impl.RecordingReply
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkAllReadHandlerTest {
    private val chats = FakeChats()
    private val host = FakeHost()
    private fun mark() = RecordingReply<Unit>().also { MarkAllReadHandler(host, FakeQueries(chats.queries)).handle(FakeContext(), Unit, it) }.log

    @Test fun marks() {
        assertEquals(listOf("ok"), mark())
        assertEquals(1, chats.marked)
    }

    @Test fun onlyForTheLoggedInAccount() {
        chats.uid = 6
        assertEquals(listOf("NOT_READY true"), mark())
        host.im = null
        assertEquals(listOf("NOT_READY true"), mark())
        assertEquals(0, chats.marked)
    }
}
