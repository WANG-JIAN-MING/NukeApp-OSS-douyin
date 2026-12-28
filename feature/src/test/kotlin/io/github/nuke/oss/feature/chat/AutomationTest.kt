package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.capability.client.CapError
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.model.ClaimReport
import io.github.nuke.oss.capability.model.ClaimRequest
import io.github.nuke.oss.capability.model.Element
import io.github.nuke.oss.capability.model.Friend
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.capability.spec.contact.ListFriends
import io.github.nuke.oss.capability.spec.message.SendMessage
import io.github.nuke.oss.capability.spec.pet.FeedPet
import io.github.nuke.oss.capability.spec.pet.GetPet
import io.github.nuke.oss.capability.spec.reward.ClaimSparks
import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.common.DayBook
import io.github.nuke.oss.feature.common.Today
import io.github.nuke.oss.feature.common.repeatedly
import io.github.nuke.oss.host.storage.RecordBook
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.MessageQueries
import io.github.nuke.oss.query.defs.StreakQueries
import java.io.File
import java.io.IOException
import java.lang.reflect.Modifier
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** The fakes for the emoji have the shapes of Douyin's classes. */
@Suppress("unused", "UNUSED_PARAMETER")
class AutomationTest {
    private val scope = FakeScope()
    private var account: String? = "1"
    private var time = 0L

    /** Sets the phone's clock to a day of March 2030, a second after the full minute. */
    private fun at(day: Int, hour: Int, minute: Int = 0) {
        time = LocalDateTime.of(2030, 3, day, hour, minute, 1).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun shown() = RecordBook(scope.folder).all().map { "${it.title} ${it.outcome} ${it.detail}".trim() }
    private fun error(code: ErrorCode) = CapResult.Err(CapError(code, code.name.lowercase()))

    /** Answers questions about accounts and friends; the rest goes to [other]. */
    private fun answers(other: (Any) -> CapResult<Any>) {
        scope.answer = { capability, request ->
            when (capability) {
                GetAccount -> account?.let { CapResult.Ok(GetAccount.Response(it, null, null)) } ?: error(ErrorCode.NOT_READY)
                ListFriends -> CapResult.Ok(ListFriends.Response(listOf(Friend(Peer(PeerType.FRIEND, "0:1:1:2"), "2", "Alice", "a", null, 3)), 1))
                else -> other(request)
            }
        }
    }

    @Test fun workGoesOnAfterAFailure() {
        val waits = ArrayDeque(listOf(5L, 90_000L, 30_000L))
        scope.repeatedly(100) { waits.removeFirstOrNull() ?: throw IOException("x") }
        val delays = List(4) {
            scope.posted.single().first.also { if (waits.isEmpty()) assertThrows(IOException::class.java) { scope.runPosted() } else scope.runPosted() }
        }
        assertEquals(listOf(1_000L, 1_000L, 60_000L, 30_000L), delays)
        assertEquals(60_000L, scope.posted.single().first)
    }

    @Test fun theTimeOfADay() {
        val zone = ZoneId.of("Asia/Shanghai")
        fun today(now: String) = Today(Instant.parse(now).toEpochMilli(), 19, 30, zone)
        assertEquals(listOf(false, true), listOf("2030-03-01T11:29:59Z", "2030-03-01T11:30:00Z").map { today(it).isReached })
        assertEquals("a new day in that zone", 1L, today("2030-03-01T16:00:00Z").day - today("2030-03-01T15:59:59Z").day)
    }

    @Test fun daysAreRemembered() {
        val file = File(scope.folder, "days.json")
        fun book() = DayBook(file) { 9 }
        assertEquals(false, book().isDone("a", 5))
        book().mark("a", 5)
        book().mark("b", 6)
        assertEquals(listOf(true, false, true), listOf(book().isDone("b", 6), book().isDone("a", 6), book().isDone("b", 5)))
        assertEquals("""{"b":6}""", file.readText())
        book().forget("b")
        assertEquals(false, book().isDone("b", 6))
        file.writeText("{")
        assertEquals(listOf(true, false), listOf(book().isDone("c", 9), book().isDone("c", 10)))
    }

    // Streaks

    private val sent = ArrayList<String>()
    private var result: CapResult<Any> = CapResult.Ok(SendMessage.Response("1", listOf("0")))
    private var sentence: () -> String = { " a sentence\n" }
    private var fetched = 0

    /** What happens while a message is being sent. */
    private var meanwhile = {}

    private fun streaks(): StreakRun {
        answers {
            val request = it as SendMessage.Request
            sent += "${request.peer.id.substringAfterLast(':')} ${(request.content as Element.Text).text}"
            meanwhile()
            result
        }
        return StreakRun(scope, { time }, {}, { fetched++; sentence() })
    }

    private fun friends(vararg ids: String) {
        scope.values[AutoStreak.friends] = ids.map { "0:1:1:$it" }
        scope.values[AutoStreak.text] = "hi"
    }

    @Test fun eachFriendGetsOneMessageADay() {
        friends("2", "3")
        at(1, 18, 59)
        val run = streaks()
        run.round()
        assertEquals(0, sent.size)
        at(1, 19)
        repeat(2) { run.round() }
        assertEquals(listOf("2 hi", "3 hi"), sent)
        assertEquals(listOf("3 DONE", "Alice DONE"), shown())
        streaks().round()
        assertEquals("after a restart", 2, sent.size)
        at(3, 23)
        streaks().round()
        assertEquals("later on the same day, and only once for two days", 4, sent.size)
    }

    @Test fun newOptionsCountFromTheNextDay() {
        friends("2")
        at(1, 20)
        val run = streaks()
        run.round()
        assertEquals("the time was over before", 0, sent.size)
        at(2, 19)
        run.round()
        assertEquals(1, sent.size)
        friends("2", "3")
        run.round()
        assertEquals(1, sent.size)
        at(3, 19)
        run.round()
        assertEquals(listOf("2 hi", "2 hi", "3 hi"), sent)
    }

    /** With friends 2 and 3 when it is time; [change] happens while the first message is sent. */
    private fun interrupted(change: () -> Unit): List<String> {
        friends("2", "3")
        at(1, 18)
        val run = streaks()
        run.round()
        at(1, 19)
        meanwhile = change
        run.round()
        return sent
    }

    @Test fun anotherAccountStopsIt() = assertEquals(listOf("2 hi"), interrupted { account = "3" })
    @Test fun turningItOffStopsIt() = assertEquals(listOf("2 hi"), interrupted { scope.isClosed = true })
    @Test fun otherOptionsStopIt() = assertEquals(listOf("2 hi"), interrupted { friends("2", "3", "4") })
    @Test fun midnightStopsIt() = assertEquals(listOf("2 hi"), interrupted { at(2, 0) })
    @Test fun soDoesAnotherDay() = assertEquals(listOf("2 hi"), interrupted { at(2, 20) })

    @Test fun friendsOfAnotherAccountGetNothing() {
        account = "9"
        assertEquals(emptyList<String>(), interrupted {})
        assertEquals("nobody is asked for", 0, scope.asked.count { it is ListFriends.Request })
    }

    @Test fun onlyWhatWasCertainlyNotSentIsSentAgain() {
        friends("2")
        at(1, 18)
        val run = streaks()
        run.round()
        at(1, 19)
        result = error(ErrorCode.NOT_READY)
        assertEquals(600_000L, run.round())
        run.round()
        assertEquals(2, sent.size)
        assertEquals("once, however often it failed", listOf("Alice FAILED not_ready"), shown())
        result = error(ErrorCode.TIMEOUT)
        repeat(2) { run.round() }
        assertEquals(3, sent.size)
        at(2, 19)
        result = error(ErrorCode.HOST_REJECTED)
        repeat(2) { run.round() }
        assertEquals(4, sent.size)
        assertEquals(listOf("Alice FAILED host_rejected", "Alice UNKNOWN timeout", "Alice FAILED not_ready"), shown())
        at(3, 19)
        result = CapResult.Ok(SendMessage.Response(null, listOf("0", "17")))
        run.round()
        assertEquals("Alice DONE 17", shown().first())
    }

    @Test fun theSentenceOfTheDay() {
        scope.values[AutoStreak.message] = AutoStreak.Message.SENTENCE
        assertEquals(listOf("2 a sentence", "3 a sentence"), interrupted {})
        assertEquals("once for all", 1, fetched)
        at(2, 19)
        val run = streaks()
        result = error(ErrorCode.NOT_READY)
        run.round()
        result = CapResult.Ok(SendMessage.Response("1", emptyList()))
        run.round()
        assertEquals("the same when it is sent later", 2, fetched)
        sent.subList(2, sent.size).clear()
        sentence = { throw IOException("offline") }
        at(3, 19)
        streaks().round()
        assertEquals(listOf("2 hi", "3 hi"), sent.drop(2))
        assertEquals(true, shown().first().matches(Regex("3 DONE #\\d+ offline")))
        sentence = { "x".repeat(501) }
        at(4, 19)
        streaks().round()
        assertEquals("2 hi", sent[4])
        scope.values[AutoStreak.text] = " "
        streaks().round()
        at(5, 19)
        assertEquals(600_000L, streaks().round())
        assertEquals("without a text nobody counts as done", 6, sent.size)
    }

    @Test fun withoutTheEmojiNobodyCountsAsDone() {
        scope.values[AutoStreak.message] = AutoStreak.Message.EMOJI
        assertEquals(emptyList<String>(), interrupted {})
        assertEquals(1, shown().size)
        assertEquals(false, File(scope.folder, "sent.json").exists())
    }

    private class Entry { fun getName() = "conf" }
    private class Conf(@JvmField val b: Int, @JvmField val e: String)
    private class Service {
        fun entry(name: String, a: String?, b: String?, c: Boolean): Entry? = Entry().takeIf { name == "highlight_streak" }
        companion object { @JvmStatic private val single = Service() }
    }
    private class Helper {
        companion object {
            @JvmStatic private val single = Helper()
            var kind = 5
            @JvmStatic fun conf(helper: Helper, name: String, a: Boolean, b: String?, c: Int): Conf? = Conf(kind, "fire").takeIf { name == "conf" }
        }
    }
    private class Resource(private val name: String, private val hidden: Boolean = false) { fun getDisplayName() = name; fun getHide() = hidden }
    private class Loader {
        fun loaded(): List<Any?> = all
        companion object { var all = listOf<Any?>(); @JvmStatic fun emoji(resource: Resource, a: Boolean): String = "emoji ${resource.getDisplayName()}" }
    }
    private class Owner { companion object { @JvmStatic private val other = "x"; @JvmStatic private val loader = Loader(); @JvmStatic fun pair(): Pair<Any, Any>? = null } }
    private class Content(@JvmField val emoji: String) {
        @JvmField var type = 507
        @JvmField var stickerType = 0
        @JvmField var emojiType: String? = null
        @JvmField var emojiFrom: String? = null
        companion object { @JvmStatic fun of(emoji: String) = Content(emoji) }
    }

    @Test fun theEmojiOfDouyinsShortcut() {
        fun method(type: Class<*>, name: String) = type.declaredMethods.first { it.name == name && (Modifier.isStatic(it.modifiers) || name in listOf("entry", "loaded")) }
        val task = Sender::class.java.getDeclaredField("task")
        val some = method(Content::class.java, "of")
        val found = mapOf<Query, Any>(
            StreakQueries.Interaction to method(Service::class.java, "entry"), StreakQueries.Settings to method(Helper::class.java, "conf"),
            StreakQueries.ToEmoji to method(Loader::class.java, "emoji"), StreakQueries.Resources to method(Loader::class.java, "loaded"),
            StreakQueries.LoaderOwner to method(Owner::class.java, "pair"), StreakQueries.NewContent to some, MessageQueries.NewSender to some,
            MessageQueries.SetContent to some, MessageQueries.SetUser to some, MessageQueries.Send to some, MessageQueries.SenderTask to task, MessageQueries.TaskConversation to task,
        )
        assertNull(StreakEmoji.of(FakeScope(found - StreakQueries.ToEmoji)))
        val emoji = StreakEmoji.of(FakeScope(found))!!
        fun fails() = assertThrows(IllegalStateException::class.java) { emoji.create() }
        fails()
        Loader.all = listOf(null, Resource("other"), Resource("fire"))
        val content = emoji.create() as Content
        assertEquals(listOf("emoji fire", 507, 12, "lite_emoji", "lite"), with(content) { listOf(this.emoji, type, stickerType, emojiType, emojiFrom) })
        Loader.all = listOf(Resource("fire", hidden = true))
        fails()
        Loader.all = listOf(Resource("fire"))
        Helper.kind = 4
        fails()
    }

    private class Sender(@JvmField val task: String)

    // Sparks

    private fun report(scanned: Int, vararg details: String) = CapResult.Ok(ClaimReport(9, null, scanned, 2, 1, 1, 1, 1, details.toList()))

    @Test fun sparksAreClaimedOnceADay() {
        var claim: CapResult<Any> = error(ErrorCode.NOT_READY)
        val requests = ArrayList<String?>()
        answers { requests += (it as ClaimRequest).peer?.id; claim }
        fun round() = with(AutoSparks) { scope.round { time } }
        at(1, 20)
        round()
        assertEquals(0, requests.size)
        at(1, 21)
        assertEquals(600_000L, round())
        claim = report(0, "no answer")
        assertEquals(600_000L, round())
        claim = report(1, "a", "b")
        repeat(2) { assertEquals(60_000L, round()) }
        assertEquals(listOf(null, null, null), requests)
        assertEquals(listOf("DONE", "FAILED", "FAILED"), RecordBook(scope.folder).all().map { it.outcome.name })
        assertEquals(true, shown().first().endsWith("2, 1, 3\na"))
        account = "3"
        round()
        assertEquals("each account has its own day", 4, requests.size)
        at(2, 21)
        requests.clear()
        scope.values[AutoSparks.friends] = listOf("0:1:1:2", "0:1:3:4", "0:1:3:5")
        round()
        assertEquals("only those of this account", listOf("0:1:3:4", "0:1:3:5"), requests)
        account = "7"
        round()
        assertEquals("not all when none is of this account", 2, requests.size)
    }

    @Test fun oneFriendDoesNotKeepSparksFromTheOthers() {
        val asked = ArrayList<String>()
        var broken = setOf("0:1:1:2", "0:1:1:3", "0:1:1:5")
        answers { request -> (request as ClaimRequest).peer!!.id.let { asked += it; if (it in broken) error(ErrorCode.NOT_READY) else report(1) } }
        fun round() = with(AutoSparks) { scope.round { time } }
        scope.values[AutoSparks.friends] = (2..6).map { "0:1:1:$it" }
        at(1, 21)
        repeat(2) { assertEquals(60_000L, round()) }
        assertEquals((2..6).map { "0:1:1:$it" }, asked)
        assertEquals("DONE", RecordBook(scope.folder).all().single().outcome.name)
        assertEquals("those without an answer are counted", true, shown().first().contains("4, 2, 9"))
        at(2, 21)
        asked.clear()
        broken = (3..6).mapTo(HashSet()) { "0:1:1:$it" }
        assertEquals("nothing gets through any more", 600_000L, round())
        assertEquals((2..5).map { "0:1:1:$it" }, asked)
        broken = emptySet()
        assertEquals(60_000L, round())
        assertEquals("later all of them are asked", 4 + 5, asked.size)
        // Of all friends it is enough that some could be read.
        scope.values.clear()
        at(3, 21)
        answers { request -> if ((request as ClaimRequest).skip == 0) CapResult.Ok(ClaimReport(9, 4, 1, 2, 1, 1, 1, 1, emptyList())) else error(ErrorCode.NOT_READY) }
        assertEquals(60_000L, round())
    }

    // Pets

    private val apple = GetPet.Food("5", "apple", 0)
    private val cake = GetPet.Food("6", "cake", 20)
    private var pet: CapResult<Any> = pet(null)
    private var fed: CapResult<Any> = CapResult.Ok(FeedPet.Response(false, null))
    private val feedings = ArrayList<String>()

    private fun pet(fedUntil: Long?, serverTime: Long = 1_000, vararg foods: GetPet.Food = arrayOf(cake, apple)) =
        CapResult.Ok(GetPet.Response("cycle $fedUntil", fedUntil, serverTime, null, foods.toList()))

    private fun pets(): PetRun {
        scope.values[AutoPetFeed.friends] = listOf("0:1:1:2", "0:1:8:9")
        answers {
            when (it) {
                is GetPet.Request -> pet
                is FeedPet.Request -> fed.also { _ -> feedings += "${it.peer.id} ${it.cycle} ${it.foodId} ${it.maxPrice}" }
                else -> error("unexpected $it")
            }
        }
        return PetRun(scope) { time }
    }

    /** What the next look does; an interval passes before. */
    private fun PetRun.look(state: CapResult<Any>): Int {
        time += 15 * 60_000
        pet = state
        val before = feedings.size
        round()
        return feedings.size - before
    }

    @Test fun theLastFeedingDecides() {
        val run = pets()
        assertEquals("still fed", 0, run.look(pet(2_000)))
        assertEquals("fed until this very moment", 0, run.look(pet(1_000)))
        fed = CapResult.Ok(FeedPet.Response(true, 5_000))
        assertEquals(1, run.look(pet(900)))
        assertEquals(listOf("0:1:1:2 cycle 900 null 0"), feedings)
        assertEquals("the old food again", 0, run.look(pet(900, 6_000)))
        assertEquals("gone before its end", 0, run.look(pet(null, 5_000)))
        fed = CapResult.Ok(FeedPet.Response(false, null))
        assertEquals("over", 1, run.look(pet(5_000, 5_001)))
        assertEquals("uncertain", listOf(0, 0), listOf(run.look(pet(5_000, 6_000)), run.look(pet(null, 9_000))))
        assertEquals("after a restart", 0, pets().look(pet(5_000, 6_000)))
        assertEquals("a newer food", 1, run.look(pet(7_000, 7_001)))
        assertEquals("shown while it lasts", 0, run.look(pet(8_000, 7_500)))
        assertEquals("and gone later", 1, run.look(pet(null, 8_001)))
        assertEquals(listOf("Alice UNKNOWN apple", "Alice UNKNOWN apple", "Alice UNKNOWN apple", "Alice DONE apple"), shown())
    }

    @Test fun whatWasRefusedMayBeTriedAgain() {
        val run = pets()
        fed = error(ErrorCode.HOST_REJECTED)
        assertEquals(listOf(1, 1), List(2) { run.look(pet(900)) })
        fed = error(ErrorCode.TIMEOUT)
        assertEquals(listOf(1, 0), List(2) { run.look(pet(900)) })
        assertEquals(listOf("Alice UNKNOWN timeout", "Alice FAILED host_rejected"), shown())
    }

    @Test fun paidFoodNeedsPermission() {
        val run = pets()
        assertEquals("no free food", 0, run.look(pet(null, 1_000, cake)))
        scope.values[AutoPetFeed.maxPrice] = 20
        scope.values[AutoPetFeed.allowPaid] = true
        assertEquals("none was chosen", 0, run.look(pet(null, 1_000, cake)))
        fed = error(ErrorCode.HOST_REJECTED)
        assertEquals(1, run.look(pet(null)))
        assertEquals("a limit without a food would be refused", "0:1:1:2 cycle null null 0", feedings.single())
        feedings.clear()
        scope.values[AutoPetFeed.foodId] = "6"
        scope.values[AutoPetFeed.allowPaid] = false
        assertEquals(0, run.look(pet(null)))
        scope.values[AutoPetFeed.allowPaid] = true
        scope.values[AutoPetFeed.maxPrice] = 19
        assertEquals(0, run.look(pet(null)))
        assertEquals("the chosen one is not there", 0, run.look(pet(null, 1_000, apple)))
        scope.values[AutoPetFeed.maxPrice] = 20
        assertEquals(1, run.look(pet(null)))
        assertEquals("0:1:1:2 cycle null 6 20", feedings.single())
        assertEquals(false, File(scope.folder, "fed.json").readText().contains("8:9"))
    }

    @Test fun petsAreLookedAfterInIntervals() {
        val run = pets()
        fun looks() = scope.asked.count { it is GetPet.Request }
        pet = error(ErrorCode.NOT_READY)
        time = 1_000_000
        assertEquals("the pet's page was not open yet", 60_000L, run.round())
        time += 60_000
        pet = error(ErrorCode.NOT_FOUND)
        assertEquals(900_000L, run.round())
        assertEquals("a friend without a pet is no failure", listOf("Alice FAILED not_ready"), shown())
        time += 1
        assertEquals(899_999L, run.round())
        assertEquals(2, looks())
        time -= 5_000_000
        run.round()
        assertEquals("the clock went back", 3, looks())
        account = "8"
        run.round()
        assertEquals("another account has other pets", 4, looks())
        scope.isClosed = true
        time += 900_000
        run.round()
        assertEquals(4, looks())
    }

    @Test fun afterDamageEveryPetMayHaveBeenFed() {
        File(scope.folder, "fed.json").writeText("{")
        time = 100_000_000
        val run = pets()
        assertEquals(0, run.look(pet(900)))
        assertEquals(0, run.look(pet(time - 1, time)))
        assertEquals(1, run.look(pet(time + 20 * 60_000, time + 30 * 60_000)))
    }
}
