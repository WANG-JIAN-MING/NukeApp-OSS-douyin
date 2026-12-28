package io.github.nuke.oss.capability.impl.message

import com.bytedance.im.core.model.Message
import io.github.nuke.oss.capability.impl.FakeHooks
import io.github.nuke.oss.capability.impl.FakeHost
import io.github.nuke.oss.capability.impl.FakeQueries
import io.github.nuke.oss.capability.impl.methodOf
import io.github.nuke.oss.capability.model.Element
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.message.MessageReceived
import io.github.nuke.oss.query.defs.MessageQueries
import io.github.nuke.oss.runtime.hook.Outcome
import org.junit.Assert.assertEquals
import org.junit.Test

@Suppress("unused", "UNUSED_PARAMETER") // Read by name.
class MessageReceivedSourceTest {
    object Converter {
        @JvmStatic fun convert(conversation: Any?, old: Any?, raw: Any?): Message? = null
    }

    private val convert = methodOf(Converter::class.java, "convert")
    private val hooks = FakeHooks()
    private val host = FakeHost()
    private val events = mutableListOf<MessageReceived.Payload>()

    init {
        MessageReceivedSource(hooks.service, FakeQueries(mapOf(MessageQueries.Incoming to convert)), host, events::add).also { it.now = { NOW } }.bootstrap()
    }

    private fun arrive(
        id: Long = 1, sender: Long = 7, conversation: String = "0:1:5:7", type: Int = 7, content: String? = """{"text":"hi"}""", age: Long = 0,
    ) = hooks.end(convert, Outcome.Returned(Message(id, emptyMap(), conversation, sender, type, content, NOW - age)), null, null, null)

    @Test fun textsFromFriendsAndGroups() {
        arrive()
        arrive(id = 2, conversation = "71")
        assertEquals(
            listOf(PeerType.FRIEND to "0:1:5:7", PeerType.GROUP to "71").mapIndexed { i, (type, id) ->
                MessageReceived.Payload(Peer(type, id), "7", "${i + 1}", NOW / 1000, Element.Text("hi"))
            },
            events,
        )
    }

    @Test fun everythingElseHasItsKind() {
        arrive(id = 1, type = 74)
        arrive(id = 2, content = null)
        arrive(id = 3, content = "no json")
        arrive(id = 4, content = """{"text":""}""")
        arrive(id = 5, content = """{"text":5}""")
        assertEquals(listOf(74, 7, 7, 7, 7).map(Element::Other), events.map { it.content })
    }

    @Test fun eachOnceAndOnlyNews() {
        arrive()
        arrive()
        arrive(id = 2, age = 10 * 60_000)
        arrive(id = 3, age = 10 * 60_000 + 1)
        arrive(id = 0)
        assertEquals(listOf("1", "2"), events.map { it.msgId })
    }

    @Test fun notTheUsersOwn() {
        arrive(sender = 5)
        host.im = null
        arrive()
        assertEquals(emptyList<Any>(), events)
    }

    @Test fun conversationsWithoutAPeerAndFailedCalls() {
        arrive(conversation = "2:1:5:7")
        hooks.end(convert, Outcome.Returned(null), null, null, null)
        hooks.end(convert, Outcome.Thrown(IllegalStateException()), null, null, null)
        assertEquals(emptyList<Any>(), events)
    }

    private companion object {
        const val NOW = 1_790_000_000_000L
    }
}
