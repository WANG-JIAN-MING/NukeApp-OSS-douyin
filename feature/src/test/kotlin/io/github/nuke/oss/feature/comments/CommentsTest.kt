package io.github.nuke.oss.feature.comments

import android.app.Activity
import io.github.nuke.oss.capability.client.CapError
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.common.colorOf
import io.github.nuke.oss.feature.gestures.DoubleTapComments
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.query.defs.GestureQueries
import io.github.nuke.oss.query.defs.PlayerQueries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.io.IOException
import java.lang.reflect.Method
import java.nio.file.Files
import java.util.Collections
import java.util.TimeZone

/** The fakes have the shapes of Douyin's classes, whose names the queries do not need here. */
@Suppress("unused", "UNUSED_PARAMETER", "PropertyName")
class CommentsTest {
    private class User(@JvmField val gender: Int = 0, @JvmField val uid: String? = null, @JvmField val nickname: String? = null)
    private class Comment(
        @JvmField val text: String? = null, @JvmField var ipLabel: String? = null, @JvmField val commentUser: User? = null, @JvmField val user: User? = null,
        @JvmField val cid: String? = null, @JvmField val awemeId: String? = null, @JvmField val createTime: Int = 0,
    )
    private class Page(@JvmField var items: List<Comment?>?)
    private class Other(@JvmField var items: List<Comment?>?)

    private class Host {
        fun openOld(kind: String?, count: Long) = Unit
        fun openNew(request: Any?, more: Int) = Unit
        fun load(page: Page?, more: Int) = Unit
        fun load(page: Any?) = Unit
        fun load(more: Int) = Unit
        fun load(page: Other?, more: Int) = Unit
        fun show(more: Int, comment: Comment?) = Unit
        fun ago(context: Any?, at: Long, more: Boolean): String = ""
        fun hasTab(page: Any?): Boolean = true
        fun tap(event: Any?) = Unit
        fun panel(event: Dialog?) = Unit
    }
    private class Dialog(private val state: Int, var other: Int = 0)

    private fun method(name: String, vararg types: Class<*>): Method = Host::class.java.declaredMethods.first { it.name == name && (types.isEmpty() || it.parameterTypes.contentEquals(types)) }

    @Test fun theKeyboardStaysDown() {
        val old = method("openOld")
        val new = method("openNew")
        val scope = FakeScope(mapOf(CommentQueries.OpenKeyboardOld to listOf(old), CommentQueries.OpenKeyboardNew to listOf(new)))
        with(NoAutoKeyboard) { scope.install() }
        var opened = 0
        scope.call(old, "", 1L) { opened++ }
        scope.call(old, "", 0L) { opened++ }
        val board = "Request(scene=DEFAULT, enterMethod=zero_enter_comment_board, clickType=zero_enter_comment_board)"
        for (request in listOf(board, board.replace("DEFAULT", "REPLY"), board.replace("clickType=zero_enter_comment_board", "clickType=x"), null)) scope.call(new, request, 1) { opened++ }
        assertEquals(listOf(4, 2), listOf(opened, scope.toasts.size))
    }

    @Test fun commentsWithAWordAreDropped() {
        val typed = method("load", Page::class.java, Int::class.javaPrimitiveType!!)
        val open = method("load", Any::class.java)
        val scope = FakeScope(mapOf(CommentQueries.PagesLoaded to listOf(typed), CommentQueries.Page to Page::class.java)).install(FilterComments)
        fun comments() = listOf(Comment("good one"), Comment("bad one"), null, Comment(null))
        val same = Page(comments())
        scope.call(typed, same, 1)
        assertEquals(4, same.items!!.size)
        scope.values[FilterComments.words] = listOf("bad", " ")
        val pages = listOf(Page(ArrayList(comments())), Page(Collections.unmodifiableList(comments())), Page(null))
        for (page in pages) scope.call(typed, page, 1)
        assertEquals(listOf(3, 3, null), pages.map { it.items?.size })
        val untyped = Page(ArrayList(comments()))
        val other = Other(ArrayList(comments()))
        for (page in listOf(untyped, other, null)) scope.call(open, page)
        assertEquals(listOf(3, 4), listOf(untyped.items!!.size, other.items!!.size))
        scope.call(method("load", Other::class.java, Int::class.javaPrimitiveType!!), other, 1)
        assertEquals("what is declared with comments has them", 3, other.items!!.size)
    }

    @Test fun theMarkBehindThePlace() {
        val show = method("show")
        val scope = FakeScope(mapOf(CommentQueries.PlaceReaders to listOf(show, method("tap")), CommentQueries.Comment to Comment::class.java)).install(ShowGender)
        val man = Comment(ipLabel = "上海", commentUser = User(0), user = User(1))
        val woman = Comment(ipLabel = "北京", commentUser = User(2), user = User(1))
        val others = listOf(Comment(ipLabel = "x", user = User(3)), Comment(ipLabel = "x"), Comment(user = User(1)))
        for (comment in listOf(man, man, woman, null) + others) scope.call(show, 1, comment)
        scope.call(method("tap"), woman)
        assertEquals(listOf("上海(♂)", "北京(♀)", "x", "x", null), (listOf(man, woman) + others).map { it.ipLabel })
    }

    private interface Entry { fun tag(): String }
    private abstract class Base : Entry { open fun name(): String = "" }
    private class Copy(private val held: Any?) : Base() { override fun tag() = "copy"; override fun name() = "name"; fun what(): String = "@A: @B: text"; fun more(x: Int): String = "" }

    @Test fun aCopyHasNoAuthor() {
        val what = Copy::class.java.getDeclaredMethod("what")
        val scope = FakeScope(mapOf(CommentQueries.CopyEntry to Copy::class.java, CommentQueries.Comment to Comment::class.java)).install(CleanCopy)
        assertEquals("own", scope.call(what, receiver = Copy(listOf(1) to Holder(Comment("own")))) { "@A: own" })
        assertEquals("@B: text", scope.call(what, receiver = Copy(Holder(Comment(" ")))) { "@A: @B: text" })
        assertEquals("a@A: b", scope.call(what, receiver = Copy(null)) { "a@A: b" })
        assertNull(scope.call(what, receiver = Copy(null)) { null })
    }
    private class Holder(private val comment: Comment)

    private class Flags(var a: Boolean, var b: Boolean, var c: Boolean, var d: Boolean, var e: Int, var f: Boolean, var g: Boolean, var h: Boolean, var i: Boolean)

    @Test fun buttonsOfTheNewScreen() {
        val made = Flags::class.java.declaredConstructors.single()
        val scope = FakeScope(mapOf(CommentQueries.Buttons to Flags::class.java)).install(HideButtons)
        fun shown(): List<Boolean> = Flags(true, true, true, true, 1, true, true, true, true).also { scope.call(made, true, true, true, true, 1, true, true, true, true, receiver = it) }.run { listOf(a, b, c, d, f, g, h, i) }
        assertEquals(List(8) { true }, shown())
        scope.values[HideButtons.like] = true
        assertEquals(List(8) { it != 4 }, shown())
        scope.values[HideButtons.dislike] = true
        assertEquals(List(8) { it != 4 && it != 6 }, shown())
        assertThrows("neither screen", IllegalStateException::class.java) { FakeScope().install(HideButtons) }
    }

    private class Tab(private val type: Int) { fun getPageType() = type }

    @Test fun tabsGoByTheirNumbers() {
        val ask = method("hasTab")
        val scope = FakeScope(mapOf(CommentQueries.HasTab to ask)).install(HideTabs)
        scope.values[HideTabs.types] = listOf(" 3 ", "x", "12")
        assertEquals(listOf(true, false, true, true), listOf(Tab(1), Tab(3), "", null).map { scope.call(ask, it) { true } })
    }

    private class Item(private val tag: String?) { fun getTag() = tag }

    @Test fun entriesOfTheMenuGoByTheirNames() {
        val entries = arrayListOf(Item("copy"), Item("report"), Item(null), "x", null)
        TrimMenu.trim(entries, emptyList())
        assertEquals(5, entries.size)
        TrimMenu.trim(entries, listOf("report", "none"))
        assertEquals(listOf("copy", null), entries.filterIsInstance<Item>().map { it.getTag() })
        assertEquals(4, entries.size)
    }

    @Test fun timesAreExact() {
        val zone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        try {
            val ago = method("ago")
            val scope = FakeScope(mapOf(CommentQueries.TimeAgo to ago)).install(PreciseTime)
            assertEquals("1970-01-02 00:00:01", scope.call(ago, null, 86_401_000L, true))
            scope.values[PreciseTime.format] = "HH.mm"
            assertEquals("00.00", scope.call(ago, null, 86_401_000L, true))
            scope.values[PreciseTime.format] = "bbb"
            assertEquals("1970-01-02 00:00:01", scope.call(ago, null, 86_401_000L, true))
        } finally {
            TimeZone.setDefault(zone)
        }
    }

    private class Engine { val calls = ArrayList<String>(); fun play() = Unit.also { calls += "play" }; fun play(at: Int) = Unit; fun pause() = Unit.also { calls += "pause" } }

    @Test fun theVideoWaitsForTheComments() {
        val play = Engine::class.java.getDeclaredMethod("play")
        val pause = Engine::class.java.getDeclaredMethod("pause")
        val panel = method("panel")
        val scope = FakeScope(mapOf(PlayerQueries.Engine to pause, CommentQueries.PanelChanged to panel)).install(PauseVideo)
        val engine = Engine()
        // What the feature calls does not go through its own Hooks here.
        fun panel(state: Int): List<String> {
            engine.calls.clear()
            scope.call(panel, Dialog(state))
            scope.runPosted()
            for (name in engine.calls.toList()) scope.call(if (name == "play") play else pause, receiver = engine)
            return engine.calls.toList()
        }
        assertEquals("nothing plays", emptyList<String>(), panel(1) + panel(0))
        scope.call(play, receiver = engine)
        assertEquals(listOf("pause"), panel(1))
        assertEquals(listOf("play"), panel(0))
        assertEquals("only once", emptyList<String>(), panel(0))
        scope.call(pause, receiver = engine)
        assertEquals("the user has stopped it", emptyList<String>(), panel(1) + panel(0))
        scope.call(play, receiver = engine)
        panel(1)
        scope.call(play, receiver = engine)
        assertEquals("the user has started it", emptyList<String>(), panel(0))
        val next = Engine()
        panel(1)
        scope.call(play, receiver = next)
        scope.call(pause, receiver = next)
        assertEquals("another one was the last to play", emptyList<String>(), panel(0) + next.calls)
        scope.call(panel, null)
    }

    private class Aweme
    private class Event(val what: Int, val video: Any?) { constructor(what: Int) : this(what, null) }
    private class Panel { var current: Aweme? = null; val events = ArrayList<Event>(); fun getCurrentAweme(): Aweme? = current; private fun handle(event: Event) = Unit.also { events += event } }

    @Test fun aDoubleTapOpensTheComments() {
        val tap = method("tap")
        val queries = mapOf(
            GestureQueries.DoubleTap to tap, GestureQueries.CurrentVideo to Panel::class.java.getDeclaredMethod("getCurrentAweme"),
            GestureQueries.VideoEvent to Panel::class.java.getDeclaredMethod("handle", Event::class.java),
        )
        val scope = FakeScope(queries).install(DoubleTapComments)
        val panel = Panel()
        scope.call(tap, null, receiver = panel)
        assertEquals(0, panel.events.size)
        panel.current = Aweme()
        scope.call(tap, null, receiver = panel)
        assertEquals(listOf(7 to panel.current), panel.events.map { it.what to it.video })
    }

    private class Mark { @JvmField var type = -1; @JvmField var start = -1; @JvmField var end = -1; @JvmField var userId: String? = null; override fun toString() = "$type $start-$end $userId" }
    private open class Request(var body: CharSequence?, private val marks: List<Any?>?) { private val way: String = ""; var later: List<Any?>? = null; fun marks() = marks }
    private class Voice(@JvmField val file: File, @JvmField val length: Long?, @JvmField val name: String)
    private class Spoken(private val voice: Voice?) : Request("", null)
    private class Sender { val sent = ArrayList<Request>(); private fun send(request: Request, more: Int) = Unit.also { sent += request } }

    private val send = Sender::class.java.getDeclaredMethod("send", Request::class.java, Int::class.javaPrimitiveType)

    @Test fun ownCommentsAreMarked() {
        val scope = FakeScope(mapOf(CommentQueries.Send to send, CommentQueries.TextMark to Mark::class.java)).install(CustomStyle)
        fun sent(request: Request): String { repeat(2) { scope.call(send, request, 1) }; return "${request.body}: ${request.marks()}" }
        assertEquals("text: [1 0-4 null]", sent(Request("text", ArrayList())))
        assertEquals("text: [1 0-4 null, null]", sent(Request("text", arrayListOf(Mark(), null))))
        assertEquals("only what can change", "text: []", sent(Request("text", Collections.emptyList())))
        assertEquals(": []", sent(Request("", ArrayList())))
        scope.values[CustomStyle.style] = CustomStyle.Style.PLACE
        assertEquals("[位置]text: [33 0-8 null]", sent(Request("text", ArrayList())))
        scope.values[CustomStyle.style] = CustomStyle.Style.MENTION
        scope.calls.single().callback(CapResult.Err(CapError(ErrorCode.NOT_READY, "")))
        assertEquals("whose is not known", "text: []", sent(Request("text", ArrayList())))
        for (front in listOf(false, true)) scope.fronts.single()(Activity(), front)
        assertEquals("asked again", 2, scope.calls.size)
        scope.calls.last().callback(CapResult.Ok(GetAccount.Response("7", null, null)))
        assertEquals("text@: [0 0-5 7]", sent(Request("text", ArrayList())))
    }

    @Test fun aRecordingWaitsForTheUser() {
        val scope = FakeScope(mapOf(CommentQueries.Send to send, CommentQueries.Voice to Voice::class.java)).install(ReplaceVoice)
        var passed = 0
        for (request in listOf(Request("text", null), Spoken(null))) scope.call(send, request, 1, receiver = Sender()) { passed++ }
        assertEquals(2, passed)
        assertEquals(0, scope.posted.size)
        val sender = Sender()
        val spoken = Spoken(Voice(File("a"), 1, ""))
        scope.call(send, spoken, 1, receiver = sender) { passed++ }
        assertEquals(listOf(2, 0), listOf(passed, sender.sent.size))
        scope.runPosted()
        assertEquals("nobody can be asked", listOf<Any>(spoken), sender.sent)
    }

    private fun answer(vararg comments: String) = """{"status_code":0,"comments":[${comments.joinToString()}]}"""

    @Test fun whoSeesAComment() {
        fun comment(id: String, status: Int, replies: String = "null") = """{"cid":"$id","status":$status,"reply_comment":$replies}"""
        val results = listOf(1, 7, 0, 4).map { CommentCheck.read(answer(comment("a", 9), comment("b", it)), "b") }
        assertEquals(listOf(CommentCheck.Result.VISIBLE, CommentCheck.Result.IN_REVIEW, CommentCheck.Result.FRIENDS_ONLY, CommentCheck.Result.HIDDEN), results)
        assertEquals(CommentCheck.Result.VISIBLE, CommentCheck.read(answer(comment("a", 9, "[${comment("b", 1)}]")), "b"))
        for (none in listOf(answer(), """{"status_code":0,"comments":null}""")) assertEquals(CommentCheck.Result.NOT_LISTED, CommentCheck.read(none, "b"))
        for (wrong in listOf("", "<html>", """{"status_code":8}""", answer("""{"cid":"b"}"""))) assertThrows(wrong, IOException::class.java) { CommentCheck.read(wrong, "b") }
    }

    @Test fun commentsToFindAgain() {
        val file = File(Files.createTempDirectory("comments").toFile(), "list.json")
        val list = CommentList(file)
        assertEquals(0, list.read().size)
        for (i in 1..201) list.add(CommentList.Entry("v$i", "$i", "\"$i\n", i.toLong()))
        list.add(CommentList.Entry("again", "150", "", 5))
        val all = CommentList(file).read()
        assertEquals(listOf("150", "201", "200"), all.take(3).map { it.id })
        assertEquals(listOf(200, 1), listOf(all.size, all.count { it.id == "150" }))
        assertEquals(listOf("v201", "\"201\n", 201L), all[1].run { listOf(videoId, text, createdAt) })
        list.clear()
        assertEquals(0, list.read().size)
        file.writeText("{")
        assertThrows(IOException::class.java) { list.read() }
        assertThrows("what is there stays", IOException::class.java) { list.add(CommentList.Entry("v", "1", "", 0)) }
        assertEquals("{", file.readText())
        list.clear()
        assertEquals("only the user gives it up", 0, list.read().size)
    }

    private class Answer(@JvmField val comment: Comment?)
    private class Server { fun done(answer: Answer?, more: Int) = Unit }

    @Test fun ownCommentsAreKept() {
        val done = Server::class.java.getDeclaredMethod("done", Answer::class.java, Int::class.javaPrimitiveType)
        val scope = FakeScope(mapOf(CommentQueries.Sent to done)).install(CheckSent)
        val whole = Comment("text", cid = "1", awemeId = "2", createTime = 3)
        for (comment in listOf(whole, Comment("x", cid = "1"), Comment("x", awemeId = "2"), null)) scope.call(done, Answer(comment), 1)
        scope.call(done, null, 1)
        assertEquals(listOf(20_000L), scope.posted.map { it.first })
        scope.values[CheckSent.automatic] = false
        scope.call(done, Answer(Comment("y", cid = "4", awemeId = "2")), 1)
        assertEquals(1, scope.posted.size)
        val kept = CommentList(File(scope.folder, "sent.json")).read()
        assertEquals(listOf("4 2 y", "1 2 text"), kept.map { "${it.id} ${it.videoId} ${it.text}" })
        assertEquals(3L, kept[1].createdAt)
        assertEquals("now", System.currentTimeMillis() / 1000.0, kept[0].createdAt.toDouble(), 60.0)
    }

    @Test fun coloursAreTexts() {
        assertEquals(listOf(0xff102030.toInt(), 0x80aBcDeF.toInt(), 0), listOf(" #102030", "#80aBcDeF", "#00000000").map(::colorOf))
        for (wrong in listOf("", "102030", "#10203", "#1020304", "#10203g")) assertNull(wrong, colorOf(wrong))
    }
}
