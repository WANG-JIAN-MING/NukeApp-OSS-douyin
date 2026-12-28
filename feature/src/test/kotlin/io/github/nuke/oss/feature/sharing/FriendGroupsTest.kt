package io.github.nuke.oss.feature.sharing

import io.github.nuke.oss.feature.api.PeerGroup
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** The fakes have the shapes of Douyin's classes. */
@Suppress("unused", "UNUSED_PARAMETER")
class FriendGroupsTest {
    class User(private val uid: String?) {
        fun getUid() = uid
    }

    interface Listener {
        fun onPreShare(thing: Any?): Boolean
        fun onShareSuccessWithSingleUser(thing: Any?, user: Any?)
        fun onShareSuccessWithUser(thing: Any?, users: List<*>?)
        fun onShareFailedWithUser(thing: Any?, users: List<*>?)
        fun onShareFailed(thing: Any?)
        fun onShareCancel(thing: Any?)
        fun onShareSessionEnd()
    }

    class Service(private val answer: Listener.(List<*>) -> Unit) {
        val calls = ArrayList<Pair<Any?, List<*>>>()
        fun shareWithCallBack(thing: Any?, users: List<*>, listener: Listener, tip: Any?) {
            calls += thing to users
            check(!listener.onPreShare(thing))
            listener.answer(users)
        }
    }

    private val send = Service::class.java.declaredMethods.single { it.name == "shareWithCallBack" }
    private val users = listOf(User("1"), User("2"), User("3"))
    private fun shared(service: Any?, timeoutMs: Long = 5_000) = GroupShare(send, timeoutMs) { it() }.run({ service }, "post", users)
    private fun ShareResult.numbers() = listOf(done, failed, unknown)

    @Test fun everybodyGetsItInOneCall() {
        val service = Service { onShareSuccessWithUser(null, it) }
        val result = shared(service)
        assertEquals(listOf("post" to users), service.calls)
        assertEquals(listOf(3, 0, 0), result.numbers())
        assertEquals(true to null, result.wasSent to result.error)
    }

    @Test fun answersAreAddedUp() {
        val mixed = Service {
            onShareSuccessWithSingleUser(null, it[0])
            onShareSuccessWithSingleUser(null, User("9"))
            onShareFailedWithUser(null, listOf(it[1]))
            onShareSessionEnd()
            // Too late: the end was told.
            thread { onShareSuccessWithSingleUser(null, it[2]) }.join()
        }
        assertEquals("before the result is read", listOf(2, 1, 0), shared(mixed).numbers())
        val failed = Service { onShareSuccessWithSingleUser(null, it[0]); onShareFailed(null) }
        assertEquals("some had it before", listOf(1, 2, 0), shared(failed).numbers())
        val cancelled = Service { onShareCancel(null) }
        assertEquals(listOf(0, 0, 3), shared(cancelled).numbers())
        val silent = shared(Service { }, timeoutMs = 20)
        assertEquals(listOf(0, 0, 3), silent.numbers())
        assertEquals(true to "Douyin did not answer", silent.wasSent to silent.error)
    }

    @Test fun whatWasNotSentIsSaid() {
        for (service in listOf(null, "another")) {
            val result = shared(service)
            assertEquals(false to "Douyin's share service is not there", result.wasSent to result.error)
        }
        val broken = shared(Service { throw IllegalStateException("broken") })
        assertEquals("nobody knows how far it came", true to "broken", broken.wasSent to broken.error)
    }

    @Test fun nothingIsSentAfterGivingUp() {
        val main = Executors.newSingleThreadScheduledExecutor()
        try {
            val service = Service { onShareSuccessWithUser(null, it) }
            val result = GroupShare(send, 20) { main.schedule(it, 200, TimeUnit.MILLISECONDS) }.run({ service }, "post", users)
            assertEquals(false, result.wasSent)
            main.shutdown()
            main.awaitTermination(5, TimeUnit.SECONDS)
            assertEquals(emptyList<Any>(), service.calls)
        } finally {
            main.shutdownNow()
        }
    }

    @Test fun aGroupIsAllOrNothing() {
        fun usersOf(vararg peers: String, account: String = "7") = FriendGroups.usersOf(PeerGroup("a", peers.asList()), account, users + User(null))
        val found = usersOf("0:1:3:7", "0:1:1:7")!!
        assertEquals(2, found.size)
        assertSame(users[2], found[0])
        assertSame(users[0], found[1])
        assertNull("no friend any more", usersOf("0:1:1:7", "0:1:7:8"))
        assertNull("of another account", usersOf("0:1:1:7", account = "8"))
    }

    @Test fun cellsStandBeforeTheFirstLine() {
        val list = GroupCells(isSideways = false, lanes = 1, groups = 2, width = 76f, height = 100f)
        assertEquals(listOf(200f, 0f, 0f), listOf(0, 1, -1).map(list::roomBefore))
        assertEquals(listOf(Cell(0, 5f, 10f, 300f, 100f), Cell(1, 5f, 110f, 300f, 100f)), list.place(listOf(Anchor(0, 5f, 210f, 300f), Anchor(1, 5f, 260f, 300f))))
        val grid = GroupCells(isSideways = false, lanes = 4, groups = 5, width = 76f, height = 100f)
        assertEquals(listOf(200f, 200f, 0f), listOf(0, 3, 4).map(grid::roomBefore))
        // The second column is not on the screen.
        assertEquals(listOf(0 to 0f, 2 to 0f, 4 to 100f), grid.place(listOf(Anchor(0, 0f, 200f, 80f), Anchor(2, 160f, 200f, 80f))).map { it.index to it.top })
        val row = GroupCells(isSideways = true, lanes = 1, groups = 3, width = 76f, height = 100f)
        assertEquals(228f, row.roomBefore(0))
        assertEquals(listOf(Cell(0, 0f, 7f, 76f, 100f), Cell(1, 76f, 7f, 76f, 100f), Cell(2, 152f, 7f, 76f, 100f)), row.place(listOf(Anchor(0, 228f, 7f, 60f))))
        assertEquals(emptyList<Cell>(), row.place(emptyList()))
        assertEquals(listOf(true, false, false), listOf(76f to 7f, 152f to 7f, 80f to 107f).map { (x, y) -> Cell(1, 76f, 7f, 76f, 100f).contains(x, y) })
    }

    @Test fun onlyATapCounts() {
        val taps = TapFilter(8f)
        fun touch(down: Int?, up: Int?, x: Float = 0f, move: Float = 0f): Int? {
            taps.down(down, 0f, 0f)
            taps.move(0f, move)
            return taps.up(up, x, 0f)
        }
        assertEquals(1, touch(1, 1, x = 8f))
        assertNull("another group", touch(1, 2))
        assertNull("no group", touch(null, null))
        assertNull("too far", touch(1, 1, x = 9f))
        assertNull("there and back", touch(1, 1, move = 9f))
        taps.down(1, 0f, 0f)
        taps.cancel()
        assertNull(taps.up(1, 0f, 0f))
        assertEquals(1, touch(1, 1))
        assertNull("once", taps.up(1, 0f, 0f))
    }
}
