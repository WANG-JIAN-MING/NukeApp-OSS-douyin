package io.github.nuke.oss.feature.chat

import android.view.View
import com.bytedance.im.core.model.Conversation
import com.bytedance.im.core.model.IMError
import com.bytedance.im.core.model.Message
import com.ss.android.ugc.aweme.im.sdk.chat.model.AudioContent
import com.ss.android.ugc.aweme.im.sdk.chat.model.BaseContent
import io.github.nuke.oss.capability.client.CapError
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.model.ClaimReport
import io.github.nuke.oss.capability.model.ClaimRequest
import io.github.nuke.oss.capability.model.Group
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.capability.spec.group.ListGroups
import io.github.nuke.oss.capability.spec.reward.ClaimSparks
import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.common.ObjectSearch
import io.github.nuke.oss.feature.common.allGroups
import io.github.nuke.oss.host.im.Address
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.query.defs.ChatScreenQueries
import io.github.nuke.oss.query.defs.MessageQueries
import io.github.nuke.oss.query.defs.RecallQueries
import io.github.nuke.oss.query.defs.VoiceQueries
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Method

/** The fakes have the shapes of Douyin's classes, whose names the queries do not need here. */
@Suppress("unused", "UNUSED_PARAMETER", "PropertyName")
class ChatTest {
    private fun method(type: Class<*>, name: String, vararg types: Class<*>): Method =
        type.declaredMethods.first { it.name == name && !it.isBridge && (types.isEmpty() || it.parameterTypes.contentEquals(types)) }

    private fun message(id: Long = 0, uuid: String? = null, change: Message.() -> Unit = {}) = Message().apply { msgId = id; this.uuid = uuid }.apply(change)

    // Rows

    private class Entry(@JvmField val held: Any?)
    private class Rows(@JvmField val items: List<Any?>?, @JvmField val follower: List<Any?>?)
    private open class Store(@JvmField val rows: Rows, @JvmField val number: Int = 1)
    private class OwnStore(private val all: List<Any?>) { fun getAll(): List<Any?> = all; fun take(count: Int): List<Any?> = emptyList() }

    @Test fun theNewestMessageIsTheFirstRow() {
        val (a, b, c) = List(3) { message(it + 1L) }
        val rows = RowMessages(ObjectSearch(Message::class.java))
        val own = OwnStore(listOf(Entry(a), Entry("date"), Entry(Entry(c))))
        assertEquals(listOf(c, null, a, null), (0..3).map { rows.at(own, it, 3) })
        val behind = listOf(Entry(a), Entry(b))
        val now = behind + Entry(c)
        for (store in listOf(Store(Rows(behind, now)), Store(Rows(now, behind)))) assertSame("the one with as many rows", c, rows.at(store, 0, 3))
        assertSame("the first that has one", b, rows.at(Store(Rows(behind, now)), 0, 9))
        assertSame(c, rows.at(Store(Rows(null, now)), 0, null))
    }

    private open class Source
    private class ListSource(@JvmField val items: List<Any?>) : Source()
    private class WideStore(@JvmField val source: Source) {
        var broken = 0
        fun first(): List<Any?>? = null
    }
    private class BusyStore(private val all: List<Any?>) { fun a(): List<Any?> = all; fun b(): List<Any?> = all.also { asked++ }; var asked = 0 }

    @Test fun listsAreFoundByWhatIsThere() {
        val message = message(1)
        val rows = RowMessages(ObjectSearch(Message::class.java))
        assertSame("the field is declared as something wider", message, rows.at(WideStore(ListSource(listOf(Entry(message)))), 0, 1))
        // Which of the two getters comes first is up to the VM.
        val busy = BusyStore(listOf(Entry(message)))
        repeat(2) { assertSame(message, rows.at(busy, 0, 1)) }
        assertTrue("no more is asked than needed", busy.asked == 0 || busy.asked == 2)
    }

    private class Knot(@JvmField var held: Any? = null) {
        @JvmField val a = this; @JvmField val b = this; @JvmField val c = this; @JvmField val d = this
        @JvmField val e = this; @JvmField val f = this; @JvmField val g = this; @JvmField val h = this
    }

    @Test(timeout = 5_000) fun theSearchForAnObjectHasLimits() {
        val search = ObjectSearch(Message::class.java, depth = 9)
        assertNull(search.find(Knot()))
        val message = message(1)
        val deep = (1..6).fold(message as Any) { inner, _ -> Entry(inner) }
        assertSame("the same object is looked at once", message, search.find(Knot(deep)))
        assertSame("a miss is no answer for the next one", message, search.find(Knot(Entry(message))))
        assertSame(message, ObjectSearch(Message::class.java, depth = 9, limit = 3).find(Entry(Entry(Entry(message)))))
        assertNull(ObjectSearch(Message::class.java, depth = 9, limit = 3).find(Entry(Entry(Entry(Entry(message))))))
    }

    private class Row(@JvmField val itemView: View)
    private class Adapter(private val count: Int) {
        constructor(context: Any?, store: Any?, count: Int) : this(count)
        fun onCreateViewHolder(list: Any?, kind: Int): Row? = null
        fun onBindViewHolder(row: Row?, at: Int, changes: List<Any?>?) = Unit
        fun getItemCount() = count
    }

    private val create = method(Adapter::class.java, "onCreateViewHolder")
    private val bind = method(Adapter::class.java, "onBindViewHolder")
    private val rowQueries: Map<Query, Any> = mapOf(
        ChatScreenQueries.Message to Message::class.java, ChatScreenQueries.Adapter to Adapter::class.java,
        ChatScreenQueries.CreateRow to create, ChatScreenQueries.BindRow to bind,
    )

    /** An adapter with these messages; what is returned shows one of them in a row. */
    private fun FakeScope.adapter(vararg messages: Any?): (Row, Int) -> Unit {
        val adapter = Adapter(messages.size)
        call(Adapter::class.java.declaredConstructors.first { it.parameterCount == 3 }, null, OwnStore(messages.map(::Entry)), messages.size, receiver = adapter)
        return { row, at -> call(bind, row, at, null, receiver = adapter) }
    }

    @Test fun rowsTellOfTheirMessages() {
        val heard = ArrayList<Any?>()
        val scope = FakeScope(rowQueries).apply { watchRows({ list, row -> heard += list; heard += row }) { row, message -> heard += row; heard += message.host } }
        val row = Row(View(null))
        scope.call(create, "list", 1) { row }
        scope.call(create, "list", 1) { null }
        assertEquals(listOf("list", row.itemView), heard)
        heard.clear()
        val (a, b) = List(2) { message(it + 1L) }
        val show = scope.adapter(a, b, "date")
        for (at in 0..2) show(row, at)
        assertEquals(listOf(row.itemView, b, row.itemView, a), heard)
        scope.call(bind, row, 0, null, receiver = Adapter(3))
        assertEquals("an adapter that was there before", 4, heard.size)
    }

    @Test fun aSwipeGoesLeft() {
        fun swipe(x: Float, y: Float) = Swipe().apply { down(500f, 500f) }.up(x, y, 1000)
        assertEquals(listOf(true, false, false, true, false), listOf(swipe(299f, 500f), swipe(300f, 500f), swipe(800f, 500f), swipe(200f, 640f), swipe(200f, 650f)))
        val swipe = Swipe()
        assertEquals(false, swipe.up(0f, 0f, 1000))
        swipe.down(500f, 0f)
        swipe.cancel()
        assertEquals(false, swipe.up(0f, 0f, 1000))
        swipe.down(500f, 0f)
        assertEquals(listOf(true, false), List(2) { swipe.up(0f, 0f, 1000) })
    }

    // Sending

    private interface Listener { fun onSuccess(message: Message?); fun onFailure(error: IMError?) }
    private class Center {
        val sent = ArrayList<Message>()
        lateinit var listener: Listener
        fun send(message: Message, extras: Map<*, *>?, listener: Listener, a: Int, b: Any?) = Unit.also { sent += message; this.listener = listener }
        fun send(message: Message) = Unit.also { sent += message }
        companion object { @JvmField val single = Center() }
    }

    private val send = method(Center::class.java, "send", Message::class.java, Map::class.java, Listener::class.java, Int::class.javaPrimitiveType!!, Any::class.java)
    private val sendQueries: Map<Query, Any> = mapOf(
        ChatScreenQueries.Message to Message::class.java, ChatScreenQueries.SendStep to send, ChatScreenQueries.NewMessage to Message::class.java.getDeclaredConstructor(),
    )

    @Test fun aRepeatedMessageIsANewOne() {
        val center = Center.single.apply { sent.clear() }
        val scope = FakeScope(sendQueries)
        val repeat = with(RepeatMessage) { scope.sender() }
        val first = message(5, "old") { conversationId = "1"; conversationType = 2; msgType = 7; content = "{}"; sender = 3 }
        repeat(2) { repeat(ChatMessage(first)) }
        assertEquals(List(2) { listOf(0L, "1", 2, 7, "{}", 0L) }, center.sent.map { listOf(it.msgId, it.conversationId, it.conversationType, it.msgType, it.content, it.sender) })
        assertEquals(3, (center.sent.map { it.uuid } + "old").toSet().size)
        center.listener.onSuccess(null)
        assertEquals(0, scope.toasts.size)
        center.listener.onFailure(null)
        repeat(ChatMessage(message(5)))
        assertEquals(listOf(2, 2), listOf(scope.toasts.size, center.sent.size))
    }

    private fun game(name: String, pictures: List<String>, type: Int = 507) = JSONObject(
        """{"aweType":$type,"display_name":"$name","url":{"uri":"first"},"potential_static_url_list":[${pictures.joinToString { """{"static_url":{"uri":"$it","width":40},"static_type":"webp"}""" }}]}""",
    ).toString()

    private val hands = game("猜拳", listOf("x/e5b883", "x/e589aae58880", "x/e79fb3e5a4b4")) // i18n-ignore
    private val dice = game("摇骰子", (1..6).map { "p$it" }) // i18n-ignore

    @Test fun theResultOfAGame() {
        fun GameContent?.uri(result: Int) = this!!.withResult(result)?.let { JSONObject(it).getJSONObject("url").getString("uri") }
        assertEquals(listOf("x/e589aae58880", "x/e79fb3e5a4b4", "x/e5b883"), (0..2).map { GameContent.of(hands).uri(it) })
        assertEquals((1..6).map { "p$it" }, (0..5).map { GameContent.of(dice).uri(it) })
        val whole = JSONObject(GameContent.of(dice)!!.withResult(1)!!)
        assertEquals(listOf(40, 100, "webp", 6), listOf(whole.getInt("width"), whole.getInt("height"), whole.getString("image_type"), whole.getJSONArray("potential_static_url_list").length()))
        val short = game("摇骰子", listOf("p1")) // i18n-ignore
        assertNull(GameContent.of(short).uri(0))
        assertNull("nothing for one hand", GameContent.of(game("猜拳", listOf("other"))).uri(0)) // i18n-ignore
        val others = listOf(null, "", "[]", """{"text":"x"}""", game("x", emptyList()), hands.replace("507", "508"))
        assertEquals(others.map { null }, others.map { GameContent.of(it) })
    }

    @Test fun aGameWaitsForItsResult() {
        val center = Center.single.apply { sent.clear() }
        val short = method(Center::class.java, "send", Message::class.java)
        val scope = FakeScope(sendQueries).install(ChooseGameResult)
        var passed = 0
        scope.call(short, message { content = """{"text":"x"}""" }, receiver = center) { passed++ }
        assertEquals(listOf(1, 0), listOf(passed, scope.posted.size))
        val sent = message { content = dice }
        scope.call(short, sent, receiver = center) { passed++ }
        assertEquals(listOf(1, 1, 0), listOf(passed, scope.posted.size, center.sent.size))
        scope.runPosted()
        assertEquals("nobody can be asked", listOf(sent), center.sent)
        scope.call(send, sent, null, null, 0, null, receiver = center) { passed++ }
        assertEquals("asked once", listOf(2, 0), listOf(passed, scope.posted.size))
    }

    // Red packets

    private class Raw(@JvmField val message_type: Int, @JvmField val content: String?)
    private class Incoming { fun convert(a: Any?, b: Any?, raw: Any?): Message? = null }
    private class Request { fun subscribe() = Unit.also { subscribed++ }; companion object { var subscribed = 0 } }
    private class Api {
        fun openRedPacket(order: String, kind: String, id: Long, a: Int, b: Int, version: String) = Request().also { opened += "$order $kind $id $a $b $version" }
        companion object { val opened = ArrayList<String>() }
    }
    private class ApiHolder { fun check() = Unit; companion object { private val api = Api(); @JvmStatic fun LIZ(): Any = api } }

    @Test fun redPacketsAreOpened() {
        val convert = method(Incoming::class.java, "convert")
        val scope = FakeScope(mapOf(MessageQueries.Incoming to convert, ChatQueries.RedPacketApi to method(ApiHolder::class.java, "check"))).install(OpenRedPackets)
        var next = 0L
        fun arrives(chat: String = "1", type: Int = 74, content: String? = """{"order_no":"o","open_command":"good luck"}""", id: Long = ++next): List<String> {
            Api.opened.clear()
            scope.call(convert, null, null, Raw(type, content)) { message(id) { conversationId = chat } }
            scope.runPosted()
            return Api.opened.toList()
        }
        Request.subscribed = 0
        assertEquals(listOf("o 0 1 0 0 8.0.6"), arrives())
        assertEquals(1, Request.subscribed)
        val not = listOf(arrives(id = 1), arrives(type = 7), arrives(content = null), arrives(content = "x"), arrives(content = """{"order_no":""}"""), arrives(id = 0))
        assertEquals("fetched again, no packet, no order", List(6) { emptyList<String>() }, not)
        scope.values[OpenRedPackets.skippedChats] = listOf("1")
        scope.values[OpenRedPackets.allowedChats] = listOf("3")
        assertEquals(listOf(0, 1, 1), listOf("1", "2", "3").map { arrives(it).size })
        scope.values[OpenRedPackets.mode] = OpenRedPackets.Mode.LISTED
        assertEquals(listOf(0, 0, 1), listOf("1", "2", "3").map { arrives(it).size })
        scope.values[OpenRedPackets.skippedWords] = listOf(" ", "luck")
        assertEquals(0, arrives("3").size)
        scope.values[OpenRedPackets.skippedWords] = listOf("", "bad")
        assertEquals(1, arrives("3").size)
        scope.values[OpenRedPackets.delayMs] = 900
        scope.call(convert, null, null, Raw(74, """{"order_no":"o"}""")) { message(99) { conversationId = "3" } }
        assertEquals(listOf(900L), scope.posted.map { it.first })
        scope.call(convert, null, null, null) { null }
    }

    @Test fun idsOfMessages() {
        val ids = MessageIds(3, listOf("1"))
        fun has(vararg wanted: Message) = wanted.map { ChatMessage(it) in ids }
        assertEquals(listOf(true, false, false), has(message(1), message(2), message(0, "")))
        assertEquals(listOf(true, false), listOf(message(2, "b"), message(2)).map { ids.add(ChatMessage(it)) })
        assertEquals("known by both", listOf(true, true, true), has(message(2), message(0, "b"), message(9, "b")))
        ids.add(ChatMessage(message(3)))
        assertEquals("the oldest goes", listOf("2", "b", "3"), ids.toList())
    }

    // Pictures

    private class MediaModel { var original = false; fun set(on: Boolean) = Unit.also { original = on } }
    private class Album { val model = MediaModel(); fun init() = Unit; fun model(): MediaModel = model }
    private class CheckBox : View(null) { var isOn = false; fun setChecked(on: Boolean) = Unit.also { isOn = on } }
    private class ShopPage { fun row(parent: Any?): Any? = null }

    @Test fun originalsAreChecked() {
        val new = MediaModel::class.java.getDeclaredConstructor()
        val init = method(Album::class.java, "init")
        val row = method(ShopPage::class.java, "row")
        val scope = FakeScope(
            mapOf(
                ChatScreenQueries.NewMediaModel to new, ChatScreenQueries.SetOriginal to method(MediaModel::class.java, "set"), ChatScreenQueries.InitAlbum to init,
                ChatScreenQueries.AlbumModel to method(Album::class.java, "model"), ChatScreenQueries.ShopPicker to ShopPage::class.java,
                ChatScreenQueries.ShopPickerOriginal to row, ChatScreenQueries.SetChecked to method(CheckBox::class.java, "setChecked"),
            ),
        ).install(SendOriginals)
        val model = MediaModel()
        scope.call(new, receiver = model)
        val album = Album()
        scope.call(init, receiver = album) { album.model.original = false }
        assertEquals(listOf(true, true), listOf(model.original, album.model.original))
        val box = CheckBox()
        for (view in listOf(box, null)) assertSame(view, scope.call(row, null) { view })
        assertEquals("on another page", false, box.isOn)
    }

    // Recalled messages

    @Test fun recalledMessagesStay() {
        val isRecalled = method(Message::class.java, "isRecalled")
        val scope = FakeScope(mapOf(RecallQueries.IsRecalled to isRecalled)).install(KeepRecalled)
        fun ask(message: Message, answer: Boolean = true) = scope.call(isRecalled, receiver = message) { answer }
        val other = message(1)
        val own = message(2) { isSelf = true }
        assertEquals(listOf(false, false, false), listOf(ask(other), ask(own), ask(other, false)))
        scope.values[KeepRecalled.own] = false
        assertEquals(listOf(false, true, false), listOf(ask(other), ask(own), ask(own, false)))
    }

    private class Body(@JvmField val message_type: Int?, @JvmField val ext: Map<String, String>?, @JvmField val conversation_id: String? = "c", @JvmField val server_message_id: Long? = 90, @JvmField val security_conversation_id: String? = null)

    private fun recall(uuid: String? = "u", id: String? = "5", own: String? = "command") =
        listOfNotNull(uuid?.let { "s:target_client_message_id" to it }, id?.let { "s:target_server_message_id" to it }, own?.let { "s:client_message_id" to it }).toMap()

    private fun others(change: Message.() -> Unit = {}) = message(5, "u") { conversationId = "c"; sender = 8 }.apply(change)

    @Test fun commandsThatTakeBack() {
        fun read(type: Int?, ext: Map<String, String>?) = RecallCommand.of(Body(type, ext))?.let { "${it.uuid} ${it.messageId}" }
        assertEquals(listOf("u 5", "null 5", "u null"), listOf(read(40001, recall()), read(40001, recall(uuid = " ")), read(40001, recall(id = "0"))))
        val change = mapOf("s:client_message_id" to "u", "s:server_message_id" to "5")
        assertEquals(listOf("u 5", "u 5"), listOf("s:is_recalled", "s:recalled").map { read(50002, change + (it to "true")) })
        val none = listOf(read(50002, change), read(50002, change + ("s:is_recalled" to "false")), read(7, recall()), read(null, recall()), read(40001, null), read(40001, emptyMap()))
        assertEquals(none.map { null }, none)
    }

    @Test fun onlyMessagesOfOthersAreKept() {
        fun may(message: Message, body: Body = Body(40001, recall()), account: Long = 7) = RecallCommand.of(body)!!.mayTake(ChatMessage(message), account)
        assertEquals(true, may(others()))
        assertEquals(true, may(others(), Body(40001, recall(), "other", security_conversation_id = "c")))
        val not = listOf(
            may(others { uuid = "x" }), may(others { msgId = 6 }), may(others { isSelf = true }), may(others { isDeleted = true }), may(others { isRecalled = true }),
            may(others { sender = 0 }), may(others { sender = 7 }), may(others(), account = 0), may(others { conversationId = "d" }), may(others { conversationId = "" }, Body(40001, recall(), "")),
        )
        assertEquals(not.map { false }, not)
        fun own(body: Body) = RecallCommand.of(body)!!.ownUuid(ChatMessage(others()))
        assertEquals("command", own(Body(40001, recall())))
        val changes = recall() + mapOf("s:is_recalled" to "true", "s:server_message_id" to "5")
        val none = listOf(own(Body(40001, recall(own = null))), own(Body(40001, recall(own = "u"))), own(Body(40001, recall(), server_message_id = 5)), own(Body(40001, recall(), server_message_id = null)), own(Body(50002, changes)))
        assertEquals(none.map { null }, none)
    }

    private class Result(val worked: Boolean)
    private class Answer { var result: Result? = null; fun finish(result: Result) = Unit.also { this.result = result } }
    private class Database(private val message: Message?) { fun byUuid(uuid: String) = message?.takeIf { it.uuid == uuid }; fun byId(id: Long) = message?.takeIf { it.msgId == id } }
    private class Handler(private val message: Message?) {
        val log = ArrayList<String>()
        fun getUid() = 7L
        fun getIMMsgDaoDelegate() = Database(message)
        fun recall(source: Int, command: Any?, body: Body?): Answer? = null
        fun change(source: Int, command: Any?, body: Body?): Answer? = null
        fun keep(body: Body, uuid: String) = Unit.also { log += "keep $uuid" }
        fun recallAll(batch: Any?, body: Body?, command: Any?): Any? = null
        fun changeAll(batch: Any?, body: Body?, command: Any?): Any? = null
        fun byUuid(conversation: String, uuid: String) = message?.takeIf { it.uuid == uuid && it.conversationId == conversation }
        fun byId(id: Long, conversation: String) = message?.takeIf { it.msgId == id && it.conversationId == conversation }
        fun keepAll(batch: Any, uuid: String, body: Body) = Unit.also { log += "keep $uuid in $batch" }
        fun finishAll(worked: Boolean) = Unit.also { log += "finish $worked" }
    }

    private fun handler(name: String) = method(Handler::class.java, name)
    private val recallQueries: Map<Query, Any> = mapOf(
        RecallQueries.Recall to handler("recall"), RecallQueries.ChangeExtras to handler("change"), RecallQueries.ByUuid to method(Database::class.java, "byUuid"),
        RecallQueries.ById to method(Database::class.java, "byId"), RecallQueries.KeepCommand to handler("keep"), RecallQueries.Finish to method(Answer::class.java, "finish"),
        RecallQueries.BatchRecall to handler("recallAll"), RecallQueries.BatchChangeExtras to handler("changeAll"), RecallQueries.BatchByUuid to handler("byUuid"),
        RecallQueries.BatchById to handler("byId"), RecallQueries.BatchKeepCommand to handler("keepAll"), RecallQueries.BatchFinish to handler("finishAll"),
    )

    @Test fun recallsAreAnsweredAndNotCarriedOut() {
        val scope = FakeScope(recallQueries).install(BlockRecall)
        val done = "carried out"
        val first = Handler(others())
        val answer = scope.call(handler("recall"), 1, null, Body(40001, recall()), receiver = first) { done } as Answer
        assertEquals(listOf(true, listOf("keep command")), listOf(answer.result!!.worked, first.log))
        val extras = mapOf("s:server_message_id" to "5", "s:recalled" to "true")
        assertNotEquals(done, scope.call(handler("change"), 1, null, Body(50002, extras), receiver = Handler(others())) { done })
        val batch = Handler(others { msgId = 6; uuid = "v" })
        assertEquals("batch", scope.call(handler("recallAll"), "batch", Body(40001, recall("v", null)), null, receiver = batch) { done })
        assertEquals(listOf("keep command in batch", "finish true"), batch.log)
        assertEquals("batch", scope.call(handler("changeAll"), "batch", Body(50002, extras), null, receiver = Handler(others())) { done })
        assertEquals("""["5","u","6","v"]""", File(scope.folder, "kept.json").readText())

        val left = listOf(null, others { isSelf = true })
        for (message in left) {
            val handler = Handler(message)
            assertEquals(done, scope.call(handler("recall"), 1, null, Body(40001, recall()), receiver = handler) { done })
            assertEquals(done, scope.call(handler("recallAll"), "batch", Body(40001, recall()), null, receiver = handler) { done })
            assertEquals(0, handler.log.size)
        }
        for (body in listOf(null, Body(7, recall()))) {
            assertEquals(done, scope.call(handler("recall"), 1, null, body, receiver = first) { done })
            assertEquals(done, scope.call(handler("recallAll"), "batch", body, null, receiver = first) { done })
        }
        assertEquals(done, scope.call(handler("recallAll"), "batch", Body(40001, recall(), conversation_id = null), null, receiver = first) { done })
    }

    @Test fun aDamagedListOfRecallsIsEmpty() {
        val scope = FakeScope(recallQueries)
        File(scope.folder, "kept.json").writeText("{")
        scope.install(BlockRecall)
        scope.call(handler("recall"), 1, null, Body(40001, recall()), receiver = Handler(others()))
        assertEquals("""["5","u"]""", File(scope.folder, "kept.json").readText())
    }

    // Rewards and contacts

    private fun report(next: Int?, claimed: Int, scanned: Int = 1, details: List<String> = emptyList()) = ClaimReport(9, next, scanned, claimed, 1, 1, 1, 1, details)

    @Test fun claimsGoOnToTheEnd() {
        val scope = FakeScope()
        val ends = ArrayList<CapResult<ClaimReport>>()
        fun claim(vararg answers: CapResult<ClaimReport>): CapResult<ClaimReport> {
            scope.asked.clear()
            scope.answer = { _, _ -> answers[scope.asked.size - 1] }
            scope.claimAll(ClaimSparks) { ends += it }
            scope.runPosted()
            return ends.last()
        }
        val busy = CapResult.Err(CapError(ErrorCode.NOT_READY, "busy"))
        val all = claim(CapResult.Ok(report(4, 2, details = listOf("a"))), CapResult.Ok(report(8, 3, details = listOf("b"))), CapResult.Ok(report(8, 1)))
        assertEquals("no way ahead ends it", listOf(0, 4, 8), scope.asked.map { (it as ClaimRequest).skip })
        assertEquals(listOf(6, 3, 3, 3, 3, 3), with((all as CapResult.Ok).value) { listOf(claimed, scanned, already, failed, unknown, unavailable) })
        scope.tellClaimed("x", all)
        assertEquals("x, 6, 3, 9, \na", scope.toasts.last())
        scope.tellClaimed("x", CapResult.Ok(ClaimReport(0, null, 0, 0, 0, 0, 0, 0, emptyList())))
        assertEquals("x", scope.toasts.last())
        scope.tellClaimed("x", claim(busy))
        assertEquals("x, busy", scope.toasts.last())
        val part = (claim(CapResult.Ok(report(4, 2)), busy) as CapResult.Ok).value
        assertEquals("what was claimed before an error counts", listOf(2, listOf("busy")), listOf(part.claimed, part.details))
        assertEquals("the rest is still to be done", 4, part.next)
    }

    @Test fun contactsComeInPages() {
        val scope = FakeScope()
        val results = ArrayList<CapResult<List<Group>>>()
        fun groups(count: Int) = CapResult.Ok(ListGroups.Response(List(count) { Group(Peer(PeerType.GROUP, "$it"), "g", null) }, 507))
        scope.answer = { _, request -> groups(if ((request as ListGroups.Request).offset == 0) 500 else 7) }
        scope.allGroups { results += it }
        assertEquals("on the main thread", 0, results.size)
        scope.runPosted()
        assertEquals(listOf(0, 500), scope.asked.map { (it as ListGroups.Request).offset })
        assertEquals(507, (results.single() as CapResult.Ok).value.size)
        scope.answer = { _, _ -> CapResult.Err(CapError(ErrorCode.NOT_READY, "")) }
        scope.allGroups { results += it }
        scope.runPosted()
        assertEquals(true, results.last() is CapResult.Err)
    }

    // Voice messages

    private object Gson {
        @JvmStatic private val made = ArrayList<Any>()
        fun toJson(value: Any): String = "${made.size}".also { made += value }
        fun fromJson(json: String, type: Class<*>): Any = type.cast(made[json.toInt()])!!
    }
    private interface Allowed { fun forward(): Boolean; fun other(x: Int): Int; fun fail() }
    private class NotAllowed : Allowed { override fun forward() = false; override fun other(x: Int) = x + 1; override fun fail(): Unit = throw UnsupportedOperationException("x") }
    private class Menu { fun make(context: Any?, session: Any?, message: Message?, content: BaseContent?, allowed: Allowed?): Allowed? = null }
    private class Tap(@JvmField val content: BaseContent?, @JvmField val message: Message?) { fun forward(view: Any?) = Unit; fun forwardInThread(view: Any?) = Unit }

    private interface SendListener { fun sent(conversation: Conversation?, message: Message?); fun failed(conversation: Conversation?, message: Message?, error: IMError?) }
    private class Task { @JvmField var conversation: String? = null }
    private class Sender {
        @JvmField val task = Task()
        var content: Any? = null
        var user: String? = null
        lateinit var listener: SendListener
        fun content(value: Any) = apply { content = value }
        fun user(value: String) = apply { user = value }
        fun send(listener: SendListener) = Unit.also { this.listener = listener; all += this }
        companion object { val all = ArrayList<Sender>(); @JvmStatic fun create(options: Map<*, *>?) = Sender() }
    }

    private val menu = method(Menu::class.java, "make")
    private val forward = method(Tap::class.java, "forward")
    private val voiceQueries: Map<Query, Any> = mapOf(
        ChatScreenQueries.Message to Message::class.java, VoiceQueries.Content to BaseContent::class.java, VoiceQueries.NewMenu to menu,
        VoiceQueries.MayForward to method(Allowed::class.java, "forward"), VoiceQueries.Forward to forward, VoiceQueries.ForwardInThread to method(Tap::class.java, "forwardInThread"),
        VoiceQueries.ToJson to method(Gson::class.java, "toJson"), VoiceQueries.FromJson to method(Gson::class.java, "fromJson"),
        MessageQueries.NewSender to method(Sender::class.java, "create"), MessageQueries.SetContent to method(Sender::class.java, "content"),
        MessageQueries.SetUser to method(Sender::class.java, "user"), MessageQueries.Send to method(Sender::class.java, "send"),
        MessageQueries.SenderTask to Sender::class.java.getDeclaredField("task"), MessageQueries.TaskConversation to Task::class.java.getDeclaredField("conversation"),
    )

    private fun voice() = AudioContent().apply { duration = 3; url = "u"; answered = "secret" }
    private fun whole(change: Message.() -> Unit = {}) = message(1) { msgStatus = 5 }.apply(change)

    @Test fun voiceMessagesMayBeForwarded() {
        val scope = FakeScope(voiceQueries).install(ForwardVoice)
        fun offered(message: Message?, content: BaseContent?): Allowed? {
            var got: Allowed? = null
            scope.call(menu, null, null, message, content, NotAllowed()) { got = it[4] as Allowed?; null }
            return got
        }
        val allowed = offered(whole(), voice())!!
        assertEquals(listOf(true, 3), listOf(allowed.forward(), allowed.other(2)))
        assertEquals("x", try { allowed.fail(); null } catch (e: UnsupportedOperationException) { e.message })
        val not = listOf(offered(whole(), BaseContent()), offered(whole { msgStatus = 1 }, voice()), offered(whole { isRecalled = true }, voice()), offered(null, voice()), offered(whole(), null))
        assertEquals(not.map { false }, not.map { it!!.forward() })
    }

    @Test fun aTapOnForwardAsksForFriends() {
        val scope = FakeScope(voiceQueries).install(ForwardVoice)
        var passed = 0
        scope.answer = { _, _ -> CapResult.Err(CapError(ErrorCode.NOT_READY, "")) }
        scope.call(forward, null, receiver = Tap(BaseContent(), whole())) { passed++ }
        assertEquals(listOf(1, 0), listOf(passed, scope.asked.size))
        scope.call(forward, null, receiver = Tap(voice(), whole())) { passed++ }
        // The account comes first: a list of friends belongs to one.
        assertEquals(listOf(GetAccount), scope.calls.map { it.capability })
        assertEquals(listOf(1, 0, 0), listOf(passed, scope.asked.size, scope.toasts.size))
        scope.calls.single().callback(CapResult.Ok(GetAccount.Response("7", null, null)))
        assertEquals(listOf(1, 1, 0), listOf(passed, scope.asked.size, scope.toasts.size))
        for (tap in listOf(Tap(voice(), null), Tap(voice(), whole { msgStatus = 1 }), Tap(voice().apply { duration = 0 }, whole()), Tap(voice().apply { url = null }, whole()))) scope.call(forward, null, receiver = tap) { passed++ }
        assertEquals(listOf(1, 1, 4), listOf(passed, scope.asked.size, scope.toasts.size))
    }

    /** Sends to these; the ends are in [Forwarding.ends]. */
    private inner class Forwarding(vararg to: Address) {
        val scope = FakeScope(voiceQueries)
        var ends = 0

        init {
            Sender.all.clear()
            with(ForwardVoice) { scope.sendAll(VoiceContent.of(scope, voice())!!, to.map { ForwardVoice.Receiver("", it) }, "7") { ends++ } }
        }

        fun account(uid: String?) = apply { scope.calls.last().callback(uid?.let { CapResult.Ok(GetAccount.Response(it, null, null)) } ?: CapResult.Err(CapError(ErrorCode.NOT_READY, ""))) }

        /** What was posted without a delay. */
        fun now() = apply { scope.posted.filter { it.first == 0L }.toList().forEach { scope.posted -= it; it.second() } }
        val state get() = listOf(Sender.all.size, ends, scope.toasts.lastOrNull())
    }

    @Test fun oneReceiverAfterTheOther() {
        val run = Forwarding(Address.User("8"), Address.Conversation("9")).account("7")
        val first = Sender.all.single()
        assertEquals(listOf("8", null), listOf(first.user, first.task.conversation))
        val copy = first.content as AudioContent
        assertEquals(listOf(3L, "u", null, null), listOf(copy.duration, copy.url, copy.md5, copy.answered))
        assertEquals(listOf(30_000L), run.scope.posted.map { it.first })
        first.listener.sent(null, null)
        run.now().account("7")
        val second = Sender.all[1]
        assertEquals(listOf(null, "9"), listOf(second.user, second.task.conversation))
        second.listener.sent(null, null)
        run.now()
        assertEquals(listOf(2, 1, "2"), run.state)
        assertEquals("no timeout is left", 0, run.scope.posted.size)
    }

    @Test fun whateverGoesWrongEndsForwarding() {
        val two = arrayOf(Address.User("8"), Address.User("9"))
        assertEquals(listOf(0, 1, "0, 2"), Forwarding(*two).account(null).state)
        assertEquals("another account", listOf(0, 1, "0, 2"), Forwarding(*two).account("6").state)
        val refused = Forwarding(*two).account("7")
        Sender.all[0].listener.failed(null, null, IMError("no"))
        assertEquals(listOf(1, 1, "0, 2, no"), refused.now().state)
        val silent = Forwarding(*two).account("7")
        silent.scope.runPosted()
        assertEquals(listOf(1, 1, "0, 2"), silent.state)
        Sender.all[0].listener.sent(null, null)
        assertEquals("too late", listOf(1, 1, "0, 2"), silent.now().state)
        assertEquals("nobody asks for the account again", 1, silent.scope.calls.size)
    }
}
