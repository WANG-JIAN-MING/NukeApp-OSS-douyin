package io.github.nuke.oss.feature.video

import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.DownloadQueries
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** The fakes have the shapes of Douyin's classes. */
@Suppress("unused", "UNUSED_PARAMETER")
class DownloadsTest {
    enum class State { NORMAL, GRAYED, HIDDEN }
    enum class Action { DOWNLOAD, DUET }
    class Permission(@JvmField var state: State)
    class Checker(private val action: Action) {
        fun check(video: Any?): Permission? = null
        fun action() = action
    }

    class Status(@JvmField var download: Int)
    class Answer {
        @JvmField var code: Int = 7
        @JvmField var text: String? = null
    }
    class Observable(val value: Any?)
    object Server {
        @JvmStatic fun ask(id: String): Observable? = null
        @JvmStatic fun just(value: Any?): Observable = Observable(value)
        @JvmStatic fun decode(bytes: ByteArray, vararg rest: Any?): Any? = null
    }

    class Address(val name: String)
    class Clip(private val play: Address?) {
        @JvmField var download: Address? = Address("marked")
        @JvmField var marked = true
        @JvmField var endLogo = true
        fun play() = play
    }

    class Picture(@JvmField var urlList: List<String>?, @JvmField var video: Clip? = null) {
        @JvmField var downloadUrlList: List<String>? = listOf("marked")
    }

    class Post(private val video: Clip? = null, @JvmField var images: List<Picture?>? = null, private val many: Boolean = true) {
        @JvmField var status: Status? = Status(3)
        fun getVideo() = video
        fun isMultiImage() = many
    }

    class Saver(@JvmField var post: Post?) {
        fun toAlbum(post: Post?, from: String) = Unit
        fun address(post: Post?): Address? = null
        fun pictures(thing: Any?) = Unit
        fun finish(task: Task?) = true
        fun finishLive(task: Task?) = true
        fun story(activity: Any?, owner: Any?, paths: List<*>) = Unit
        fun longStory(activity: Any?, owner: Any?, paths: List<*>) = Unit
        fun marks() = true
        fun marksLive() = true
    }

    class Task(private val paths: List<String>) {
        fun files() = paths
    }

    private inline fun <reified T> method(name: String) = T::class.java.declaredMethods.single { it.name == name }
    private inline fun <reified T> field(name: String) = T::class.java.getDeclaredField(name)

    private val results = mapOf<Query, Any>(
        DownloadQueries.Permission to method<Checker>("check"),
        DownloadQueries.PermissionAction to method<Checker>("action"),
        DownloadQueries.PermissionState to field<Permission>("state"),
        DownloadQueries.SaveToAlbum to method<Saver>("toAlbum"),
        DownloadQueries.DownloadState to field<Status>("download"),
        DownloadQueries.AskServer to method<Server>("ask"),
        DownloadQueries.NewAnswer to Answer::class.java.getDeclaredConstructor(),
        DownloadQueries.AnswerStatus to field<Answer>("code"),
        DownloadQueries.AnswerMessage to field<Answer>("text"),
        DownloadQueries.JustOne to method<Server>("just"),
        DownloadQueries.SaveAddress to method<Saver>("address"),
        DownloadQueries.PlayAddress to method<Clip>("play"),
        DownloadQueries.DownloadAddress to field<Clip>("download"),
        DownloadQueries.HasWatermark to field<Clip>("marked"),
        DownloadQueries.HasEndLogo to field<Clip>("endLogo"),
        DownloadQueries.SavePictures to method<Saver>("pictures"),
        DownloadQueries.SavedPost to field<Saver>("post"),
        DownloadQueries.FinishPictures to method<Saver>("finish"),
        DownloadQueries.FinishLivePhotos to method<Saver>("finishLive"),
        DownloadQueries.TaskFiles to method<Task>("files"),
        DownloadQueries.MakeStory to method<Saver>("story"),
        DownloadQueries.MakeLongStory to method<Saver>("longStory"),
        DownloadQueries.MarksPictures to method<Saver>("marks"),
        DownloadQueries.MarksLivePhotos to method<Saver>("marksLive"),
        DownloadQueries.DecodeVvic to method<Server>("decode"),
    )

    @Test fun onlyTheRightToSaveIsGiven() {
        val scope = FakeScope(results).install(AllowDownloads)
        fun state(action: Action) = (scope.call(method<Checker>("check"), null, receiver = Checker(action)) { Permission(State.HIDDEN) } as Permission).state
        assertEquals(State.NORMAL, state(Action.DOWNLOAD))
        assertEquals(State.HIDDEN, state(Action.DUET))
        assertEquals("no answer stays none", null, scope.call(method<Checker>("check"), null, receiver = Checker(Action.DOWNLOAD)))
    }

    @Test fun neitherTheVideoNorTheServerRefuses() {
        val scope = FakeScope(results).install(AllowDownloads)
        val post = Post()
        var seen = -1
        scope.call(method<Saver>("toAlbum"), post, "", receiver = Saver(null)) { seen = post.status!!.download; null }
        assertEquals(0, seen)
        val answer = (scope.call(method<Server>("ask"), "1") { throw AssertionError("The server was asked") } as Observable).value as Answer
        assertEquals(0 to "", answer.code to answer.text)
    }

    @Test fun theVideoThatIsPlayedIsSaved() {
        val scope = FakeScope(results).install(DownloadOriginal)
        val play = Address("play")
        val marked = Address("marked")
        fun address(post: Post?) = scope.call(method<Saver>("address"), post, receiver = Saver(null)) { marked }
        assertSame(play, address(Post(Clip(play))))
        for (other in listOf(null, Post(null), Post(Clip(null)))) assertSame(marked, address(other))
    }

    @Test fun picturesHaveNoWatermark() {
        val scope = FakeScope(results).install(OriginalPictures)
        val play = Address("play")
        fun save(post: Post?) = scope.call(method<Saver>("pictures"), null, receiver = Saver(post))
        val moving = Picture(listOf("b"), Clip(play))
        val broken = Picture(emptyList(), Clip(null))
        save(Post(images = listOf(Picture(listOf("a")), null, moving, broken)))
        assertEquals(listOf("b"), moving.downloadUrlList)
        assertEquals(listOf(play, false, false), moving.video!!.run { listOf(download, marked, endLogo) })
        assertEquals("nothing better is known", listOf("marked"), broken.downloadUrlList)
        assertEquals(listOf("marked", true), broken.video!!.run { listOf(download!!.name, marked) })
        val single = Picture(listOf("a"))
        save(Post(images = listOf(single), many = false))
        assertEquals(listOf("marked"), single.downloadUrlList)
        save(null)
        for (name in listOf("marks", "marksLive")) assertEquals(false, scope.call(method<Saver>(name), receiver = Saver(null)) { true })
    }

    @Test fun filesOfAllPlacesAreConverted() {
        val scope = FakeScope(results).install(OriginalPictures)
        val vvic = File(scope.folder, "a").apply { writeBytes("1234ftypvvic".toByteArray()) }
        // The decoder of the fake cannot decode: the file stays, and Douyin goes on.
        for (name in listOf("finish", "finishLive")) assertEquals(true, scope.call(method<Saver>(name), Task(listOf(vvic.path, "/none")), receiver = Saver(null)) { true })
        for (name in listOf("story", "longStory")) scope.call(method<Saver>(name), null, null, listOf(listOf(vvic.path)), receiver = Saver(null))
        assertEquals("1234ftypvvic", vvic.readText())
        assertEquals(listOf("a", "b", "c"), OriginalPictures.pathsIn(listOf("a", listOf("b", null, listOf("c", "a")), 5)))
        assertEquals(emptyList<String>(), OriginalPictures.pathsIn(null))
    }
}
