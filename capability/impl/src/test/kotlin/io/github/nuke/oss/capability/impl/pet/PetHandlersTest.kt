package io.github.nuke.oss.capability.impl.pet

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.Event
import io.github.nuke.oss.capability.client.Call
import io.github.nuke.oss.capability.client.CallOptions
import io.github.nuke.oss.capability.client.Caller
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.client.CapabilityClient
import io.github.nuke.oss.capability.client.EventSubscription
import io.github.nuke.oss.capability.impl.FakeChats
import io.github.nuke.oss.capability.impl.FakeHost
import io.github.nuke.oss.capability.impl.FakeQueries
import io.github.nuke.oss.capability.impl.RecordingReply
import io.github.nuke.oss.capability.impl.network.FakeNetwork
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.capability.spec.pet.FeedPet
import io.github.nuke.oss.capability.spec.pet.GetPet
import io.github.nuke.oss.capability.spi.HandlerContext
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PetHandlersTest {
    private val chats = FakeChats("7" to 1)
    private val host = FakeHost()
    private var secUid: String? = "me"
    private var isOver = false

    /** Seconds; the food that the user gave last. */
    private var fed: Triple<Long, Long, Long>? = Triple(3, NOW - 500, NOW - 100)
    private var feeding: () -> Any? = {
        fed = Triple(1, NOW, NOW + 100)
        state()
    }
    private var foods = """{"food_id":1,"is_free":true,"price":9,"cfg":"{\"foodName\":\"Grass\"}"},{"food_id":"2","is_free":false,"price":"30"}"""
    private val network: FakeNetwork = FakeNetwork { path, _ -> if ("/feed/get" in path) state() else feeding() }
    private val feedings get() = network.requests.filter { "/feed?" in it.first }.map { it.second!! }

    private fun action() = fed?.let { (id, start, end) -> """{"food_id":$id,"start_ts":$start,"end_ts":"$end"}""" }
    private fun state(own: String? = action()) =
        """{"code":0,"server_time":${NOW * 1000},"data":{"food_info":{"list":[$foods]},"info":{"left":{"sec_uid":"friend"},"right":{"sec_uid":"me","action":$own}}}}"""

    private val context = object : HandlerContext {
        override val caller = Caller.System
        override val isCanceled get() = isOver
        override val caps = object : CapabilityClient {
            override fun <E : Any> subscribe(event: Event<E>, listener: (E) -> Unit): EventSubscription = error("unused")
            override fun <Q : Any, R : Any> newCall(capability: Capability<Q, R>, request: Q, options: CallOptions) = object : Call<R> {
                @Suppress("UNCHECKED_CAST")
                override fun execute() = CapResult.Ok(GetAccount.Response("5", null, secUid)) as CapResult<R>
                override fun enqueue(callback: (CapResult<R>) -> Unit) = error("unused")
                override fun cancel() = error("unused")
            }
        }
    }

    private fun get(uid: String = "7") = RecordingReply<GetPet.Response>()
        .also { GetPetHandler(host, FakeQueries(chats.queries + network.queries)).handle(context, GetPet.Request(Peer(PeerType.FRIEND, "0:1:5:$uid")), it) }

    private var time = 0L
    private val feeder by lazy { FeedPetHandler(host, FakeQueries(chats.queries + network.queries), FeedPetHandler.Uncertain { time }) }
    private fun feed(cycle: String = get().value!!.cycle, food: String? = null, maxPrice: Long = 0) = RecordingReply<FeedPet.Response>()
        .also { feeder.handle(context, FeedPet.Request(Peer(PeerType.FRIEND, "0:1:5:7"), cycle, food, maxPrice), it) }

    @Test fun whatThePetHas() {
        val pet = get().value!!
        assertEquals(listOf(GetPet.Food("1", "Grass", 0), GetPet.Food("2", "2", 30)), pet.foods)
        assertEquals(listOf((NOW - 100) * 1000, NOW * 1000, "3"), listOf(pet.fedUntil, pet.serverTime, pet.foodId))
        fed = null
        val hungry = get().value!!
        assertEquals(null to null, hungry.fedUntil to hungry.foodId)
        assertNotEquals(pet.cycle, hungry.cycle)
        fed = Triple(0, 0, 0)
        assertEquals("zeros are no food either", hungry, get().value)
    }

    @Test fun foodsWhosePriceIsNotCertain() {
        foods = """{"food_id":1,"is_free":true,"price":0},{"food_id":1,"is_free":false,"price":5},{"food_id":2,"price":5},{"food_id":3,"is_free":false},""" +
            """{"food_id":4,"is_free":true,"price":0,"is_duoshan_exclusive":true},{"food_id":0,"is_free":true,"price":0}"""
        assertEquals(emptyList<Any>(), get().value!!.foods)
    }

    @Test fun aReadIsRepeatedOnce() {
        val answers = ArrayDeque(listOf(IOException(), state()))
        network.answer = { _, _ -> answers.removeFirst() }
        assertEquals(listOf("ok"), get().log)
        network.answer = { _, _ -> 500 }
        network.requests.clear()
        assertEquals(listOf("PROTOCOL_ERROR true"), get().log)
        assertEquals(2, network.requests.size)
    }

    @Test fun petsThatCannotBeRead() {
        assertEquals(listOf("NOT_FOUND false"), get("8").log)
        for ((answer, reply) in listOf(
            """{"code":994008}""" to "NOT_FOUND false", """{"code":7}""" to "rejected 7 Douyin refused to show the pet", "{}" to "PROTOCOL_ERROR false",
            state("5") to "PROTOCOL_ERROR false", state("""{"food_id":1,"start_ts":9}""") to "PROTOCOL_ERROR false",
            state("""{"food_id":1,"start_ts":${NOW + 5},"end_ts":${NOW + 9}}""") to "PROTOCOL_ERROR false",
        )) {
            network.answer = { _, _ -> answer }
            assertEquals(answer, listOf(reply), get().log)
        }
        secUid = "someone"
        network.answer = { _, _ -> state() }
        assertEquals(listOf("PROTOCOL_ERROR false"), get().log)
        secUid = null
        assertEquals(listOf("NOT_READY true"), get().log)
    }

    @Test fun feedsFreeFood() {
        assertEquals(FeedPet.Response(true, (NOW + 100) * 1000), feed().value)
        assertEquals(listOf(1 to 0), feedings.map { it.getInt("food_id") to it.getInt("food_price") })
    }

    @Test fun theNewFoodMayShowLater() {
        feeding = {
            state().also { fed = Triple(1, NOW, NOW + 100) }
        }
        assertEquals(true, feed().value!!.confirmed)
        fed = Triple(3, NOW - 500, NOW - 100)
        feeding = { """{"code":0}""" }
        assertEquals(FeedPet.Response(false, null), feed().value)
    }

    @Test fun paidFoodNeedsItsPrice() {
        assertEquals(listOf("INVALID_ARGUMENT false"), feed(maxPrice = 30).log)
        assertEquals(listOf("INVALID_ARGUMENT false"), feed(food = "2", maxPrice = 29).log)
        assertEquals(listOf("NOT_FOUND false"), feed(food = "8", maxPrice = 30).log)
        assertEquals(0, feedings.size)
        feed(food = "2", maxPrice = 30)
        assertEquals(30, feedings.single().getInt("food_price"))
        foods = """{"food_id":"2","is_free":false,"price":"30"}"""
        fed = null
        assertEquals("no free food", listOf("NOT_FOUND false"), feed().log)
    }

    @Test fun neverTwiceInOneCycle() {
        val cycle = get().value!!.cycle
        fed = Triple(1, NOW, NOW + 100)
        assertEquals("still has food", listOf("NOT_READY true"), feed(cycle).log)
        fed = Triple(1, NOW - 90, NOW - 50)
        assertEquals("another cycle", listOf("INVALID_ARGUMENT false"), feed(cycle).log)
        assertEquals(0, feedings.size)
    }

    @Test fun whetherAFeedingMayHaveWorked() {
        val refusals = listOf(102104, 300001, 300002, 300003, 994008, 996001).map { """{"code":$it}""" to "rejected $it Douyin refused the feeding" }
        for ((answer, reply) in refusals + listOf(500, IOException(), "{}", """{"code":1}""", """{"code":-1}""").map { it to "TIMEOUT false" }) {
            feeding = { answer }
            time += FeedPetHandler.UNCERTAIN_MS
            assertEquals("$answer", listOf(reply), feed().log)
        }
    }

    @Test fun anUncertainFeedingIsNotRepeatedAtOnce() {
        for (answer in listOf<Any>(500, """{"code":0}""")) {
            feedings.size.let { before ->
                feeding = { answer }
                val cycle = get().value!!.cycle
                feed(cycle)
                assertEquals("it may show any moment", listOf("NOT_READY true"), feed(cycle).log)
                assertEquals(before + 1, feedings.size)
            }
            time += FeedPetHandler.UNCERTAIN_MS
        }
        feeding = { """{"code":300001}""" }
        feed()
        assertEquals("a refusal is certain", "rejected 300001 Douyin refused the feeding", feed().log.single())
    }

    @Test fun oneFeedingAtATime() {
        var second: List<String>? = null
        val cycle = get().value!!.cycle
        val answer = network.answer
        network.answer = { path, body ->
            // Both would see a hungry pet.
            if (second == null) {
                second = emptyList()
                second = thread { feed(cycle) }
            }
            answer(path, body)
        }
        assertEquals(true, feed(cycle).value!!.confirmed)
        assertEquals(listOf("NOT_READY true") to 1, second to feedings.size)
        fed = null
        feeding = {
            fed = Triple(1, NOW, NOW + 100)
            state()
        }
        val hungry = get().value!!.cycle
        time += FeedPetHandler.UNCERTAIN_MS
        assertEquals(true, feed(hungry).value!!.confirmed)
        fed = null
        assertEquals("the same cycle as the day before", true, feed(hungry).value!!.confirmed)
    }

    /** Runs [work] on another thread, as another client's call does. */
    private fun thread(work: () -> RecordingReply<*>): List<String> {
        lateinit var log: List<String>
        Thread { log = work().log }.apply { start(); join() }
        return log
    }

    @Test fun aConversationThatIsNotFoundInTime() {
        chats.loaded.clear()
        chats.silent += "0:1:5:7"
        assertEquals(listOf("NOT_READY true"), get().log)
    }

    @Test fun notForAnotherAccountNorAfterTheEnd() {
        val cycle = get().value!!.cycle
        isOver = true
        assertEquals(listOf("CANCELLED false"), feed(cycle).log)
        isOver = false
        host.im = null
        assertEquals(listOf("CANCELLED false"), feed(cycle).log)
        assertEquals(0, feedings.size)
    }

    private companion object {
        const val NOW = 1_790_000_000L
    }
}
