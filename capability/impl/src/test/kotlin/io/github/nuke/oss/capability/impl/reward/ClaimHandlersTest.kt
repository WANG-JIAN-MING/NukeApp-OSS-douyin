package io.github.nuke.oss.capability.impl.reward

import io.github.nuke.oss.capability.impl.FakeChats
import io.github.nuke.oss.capability.impl.FakeContext
import io.github.nuke.oss.capability.impl.FakeHost
import io.github.nuke.oss.capability.impl.FakeQueries
import io.github.nuke.oss.capability.impl.RecordingReply
import io.github.nuke.oss.capability.impl.contact.PrivateChat
import io.github.nuke.oss.capability.impl.network.FakeNetwork
import io.github.nuke.oss.capability.model.ClaimReport
import io.github.nuke.oss.capability.model.ClaimRequest
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.host.service.ImSession
import java.io.IOException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaimHandlersTest {
    private val chats = FakeChats("8" to 3, "7" to 12, "9" to 0)
    private val host = FakeHost()
    private val context = FakeContext()
    private val network = FakeNetwork { path, body -> if (body == null) tasks(path) else claim(body) }
    private val claims get() = network.requests.filter { "/reward" in it.first || "/claim" in it.first }.map { it.second!! }

    // Sparks: what each conversation has left, by its short id.
    private val open = mutableMapOf("700" to mutableListOf("a", "b"), "800" to mutableListOf("c"))
    private var claim: (JSONObject) -> Any? = { body ->
        open.values.forEach { it.remove(body.getString("task_id")) }
        """{"status_code":0}"""
    }

    private fun task(id: String, status: Int = 2, type: String = "spark", tap: Int = 4, inside: String = "[]") =
        """{"task_id":"$id","unique_task_id":"","token":"t$id","task_status":$status,"reward":{"reward_type":"$type"},"button_config":{"interaction":{"type":$tap}},"sub_tasks":$inside}"""

    private fun tasks(url: String) =
        """{"status_code":0,"new_task_list":[${open[Regex("short_id=(\\d+)").find(url)!!.groupValues[1]].orEmpty().joinToString { task(it) }}]}"""

    private fun sparks(request: ClaimRequest = ClaimRequest()) =
        RecordingReply<ClaimReport>().also { ClaimSparksHandler(host, FakeQueries(chats.queries + network.queries)).handle(context, request, it) }

    private fun closeness(request: ClaimRequest = ClaimRequest()) =
        RecordingReply<ClaimReport>().also { ClaimClosenessHandler(host, FakeQueries(chats.queries + network.queries)).handle(context, request, it) }

    private fun friend(uid: String) = Peer(PeerType.FRIEND, "0:1:5:$uid")

    @Test fun sparksOfFriendsWithAStreak() {
        assertEquals(ClaimReport(2, null, 2, 3, 0, 0, 0, 0, emptyList()), sparks().value)
        assertEquals(listOf("a", "b", "c"), claims.map { it.getString("task_id") })
        val conversation = claims[0].getJSONObject("conversation_info")
        assertEquals(listOf("0:1:5:7", "700", 1), listOf("id", "short_id", "type").map { conversation["conversation_$it"] })
        assertTrue(network.requests.all { it.first.startsWith("https://api.amemv.com/aweme/") })
    }

    @Test fun oneFriendOrTheRest() {
        assertEquals(1 to 1, sparks(ClaimRequest(friend("8"))).value!!.let { it.total to it.claimed })
        assertEquals(0, sparks(ClaimRequest(friend("9"))).value!!.total)
        assertEquals("the first is passed over", ClaimReport(2, null, 1, 0, 0, 0, 0, 0, emptyList()), sparks(ClaimRequest(skip = 1)).value)
        assertEquals(ClaimReport(2, null, 0, 0, 0, 0, 0, 0, emptyList()), sparks(ClaimRequest(skip = 9)).value)
        assertEquals(listOf("INVALID_ARGUMENT false"), sparks(ClaimRequest(Peer(PeerType.GROUP, "1"))).log)
    }

    @Test fun onlySparksThatAreReady() {
        val list = listOf(task("done", status = 3), task("other", type = "coin"), task("todo", tap = 1, inside = "[${task("in", inside = "[${task("deep")}]")}]"))
        val answer = network.answer
        network.answer = { path, body -> if (body == null && "700" in path) """{"status_code":0,"new_task_list":$list}""" else answer(path, body) }
        sparks(ClaimRequest(friend("7")))
        assertEquals("a task claims those inside it", listOf("in"), claims.map { it.getString("task_id") })
    }

    @Test fun whatAClaimFinishedToo() {
        claim = {
            open["700"]!!.clear()
            """{"status_code":0}"""
        }
        assertEquals(1, sparks(ClaimRequest(friend("7"))).value!!.claimed)
    }

    @Test fun eachClaimEndsInOneCount() {
        val answers = ArrayDeque(listOf("""{"status_code":996004}""", """{"status_code":5}""", IOException()))
        claim = { answers.removeFirst() }
        val report = sparks().value!!
        assertEquals(listOf(0, 1, 1, 1, 0), listOf(report.claimed, report.already, report.failed, report.unknown, report.unavailable))
        assertEquals(2, report.details.size)
    }

    @Test fun tasksThatCannotBeRead() {
        network.answer = { path, _ -> if ("700" in path) """{"status_code":4}""" else 500 }
        assertEquals(ClaimReport(2, null, 0, 0, 0, 0, 0, 2, listOf("Douyin refused to list tasks with code 4", "The server answered with status 500")), sparks().value)
    }

    @Test fun nothingIsClaimedForAnotherAccount() {
        val answer = network.answer
        network.answer = { path, body -> answer(path, body).also { host.im = ImSession("6", Any()) } }
        val report = sparks().value!!
        assertEquals(emptyList<Any>(), claims)
        assertEquals(1, report.next)
        assertTrue(report.details.single(), "account changed" in report.details.single())
    }

    @Test fun aCancelledCallStops() {
        claim = {
            context.isCanceled = true
            """{"status_code":0}"""
        }
        assertEquals(1, sparks().value!!.claimed)
    }

    @Test fun beforeDouyinIsReady() {
        network.started = false
        assertEquals(listOf("NOT_READY false"), sparks().log)
        host.im = null
        assertEquals(listOf("NOT_READY true"), sparks().log)
    }

    private fun way(id: Any, time: Any?, ready: Any = true) = """{"is_claimable":$ready,"behavior_id":$id${if (time == null) "" else ""","reward_ts":$time"""}}"""
    private fun home(vararg ways: String) = """{"code":0,"data":{"closeness":{"behavior_closeness":[${ways.joinToString()}]}}}"""

    @Test fun closenessNewestFirst() {
        chats.stored += chats.loaded.removeAt(0)
        val ready = mutableListOf(way(1, 10), way(2, 20), way(3, null), way(4, 40, ready = 1))
        network.answer = { path, body ->
            if ("home" in path) {
                home(*ready.toTypedArray())
            } else {
                ready.removeAll { """"behavior_id":${body!!.getLong("behavior_id")},""" in it || """"behavior_id":${body.getLong("behavior_id")}}""" in it }
                """{"code":0}"""
            }
        }
        val report = closeness().value!!
        assertEquals("one is only in the database", 2, report.scanned)
        assertEquals(3, report.claimed)
        assertEquals(listOf(2L, 1L, 3L), claims.map { it.getLong("behavior_id") })
        assertEquals(listOf(1128, 77, 5, "700"), claims[0].let { listOf(it.get("aid"), it.get("device_id"), it.get("user_id"), it.get("conversation_short_id")) })
    }

    @Test fun aRewardThatChangedIsLeftAlone() {
        var reads = 0
        network.answer = { path, _ -> if ("home" in path) home(way(2, 20), way(1, if (++reads == 1) 10 else 11)) else """{"code":0}""" }
        assertEquals(1, closeness(ClaimRequest(friend("7"))).value!!.claimed)
    }

    @Test fun noPetIsNoError() {
        for (code in listOf(994008, 996506)) {
            network.answer = { _, _ -> """{"code":$code}""" }
            assertEquals(ClaimReport(2, null, 2, 0, 0, 0, 0, 0, emptyList()), closeness().value)
        }
    }

    @Test fun answersThatMakeNoSense() {
        for (answer in listOf("{}", """{"code":0}""", home(way(0, 1)), home(way(1, -1)), home(way(1, 1), way(1, 2)))) {
            network.answer = { _, _ -> answer }
            assertEquals(answer, 2, closeness().value!!.unavailable)
        }
        assertEquals(emptyList<Any>(), claims)
    }

    @Test fun closenessEndsWithAClaimWithoutAnAnswer() {
        network.answer = { path, _ -> if ("home" in path) home(way(2, 20), way(1, 10)) else 500 }
        val report = closeness().value!!
        assertEquals(listOf(1, 1, 1), listOf(report.unknown, report.scanned, report.next))
        assertEquals(1, claims.size)
        assertNull(report.details.getOrNull(1))
    }

    @Test fun conversationsThatCannotBeFound() {
        val answer = network.answer
        network.answer = { path, body -> if ("home" in path) home() else answer(path, body) }
        chats.loaded.removeAt(0)
        chats.silent += "0:1:5:8"
        val report = closeness().value!!
        assertEquals("nobody is left out silently", listOf(2, 1, 1), listOf(report.total, report.scanned, report.unavailable))
        assertEquals(1, report.details.size)
        assertEquals(listOf(2, 1, 1), sparks().value!!.let { listOf(it.total, it.scanned, it.unavailable) })
    }

    @Test fun aRunEndsInTime() {
        var now = 0L
        val source = object : RewardSource {
            override val alreadyClaimed = -1
            override val endsWhenUnknown = false
            override fun read(chat: PrivateChat): List<Reward> = emptyList<Reward>().also { now += 30 }
            override fun claim(chat: PrivateChat, reward: Reward) = 0
        }
        val report = ClaimRun(source, { PrivateChat(it, "1", 1) }, 40, { now }) { true }.run(List(5) { "$it" }, 1)
        assertEquals(3 to 2, report.next to report.scanned)
        now = 0
        val slow = ClaimRun(source, { now += 30; if (it == "1") throw IllegalStateException() else null }, 40, { now }) { true }.run(List(5) { "$it" }, 0)
        assertEquals("looking for them counts too", listOf(2, 0, 2), listOf(slow.next, slow.scanned, slow.unavailable))
    }
}
