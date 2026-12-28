package io.github.nuke.oss.feature.comments

import android.app.Activity
import com.sun.net.httpserver.HttpServer
import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.comments.SaveMedia.Media
import io.github.nuke.oss.query.defs.CommentQueries
import java.net.InetAddress
import java.net.InetSocketAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** The fakes have the shapes of Douyin's classes. */
@Suppress("unused", "UNUSED_PARAMETER")
class SaveMediaTest {
    class Urls(private val list: List<String>?) {
        fun getUrlList() = list
    }

    class Voice(@JvmField val content: String?)
    class Sticker(@JvmField val animateUrl: Urls?, @JvmField val staticUrl: Urls?)
    class Comment(@JvmField val commentAudio: Voice? = null, @JvmField val emoji: Sticker? = null)
    class Subject(@JvmField val comment: Comment?)
    class Entry(@JvmField val subject: Subject?, private val activity: Activity? = null) {
        fun getActivity() = activity
        fun canSave() = false
        fun save(from: Int) = Unit
    }

    class Picture(@JvmField val original: Any?) {
        fun toSave(): Any? = null
    }

    object Menu {
        @JvmStatic fun allowed(subject: Subject?): Set<String>? = null
    }

    private fun method(type: Class<*>, name: String) = type.declaredMethods.single { it.name == name }
    private val canSave = method(Entry::class.java, "canSave")
    private val save = method(Entry::class.java, "save")
    private val allowed = method(Menu::class.java, "allowed")
    private val scope = FakeScope(
        mapOf(
            CommentQueries.CanSave to canSave, CommentQueries.Save to save, CommentQueries.AllowedEntries to allowed,
            CommentQueries.SaveSubject to Entry::class.java.getDeclaredField("subject"), CommentQueries.SubjectComment to Subject::class.java.getDeclaredField("comment"),
            CommentQueries.VoiceAddresses to Voice::class.java.getDeclaredField("content"),
        ),
    )

    // Nothing answers there.
    private val voice = Comment(Voice("""{"video_list":[{"main_url":"http://localhost:1/a","backup_url":"b"}]}"""))
    private val sticker = Comment(emoji = Sticker(Urls(listOf("?")), Urls(listOf("http://localhost:1/s"))))
    private val nothing = listOf(
        null, Comment(), Comment(Voice(null)), Comment(Voice("no json")), Comment(Voice("{}")), Comment(Voice("""{"video_list":[{}]}""")), Comment(emoji = Sticker(null, Urls(null))),
    )

    private fun isThere(comment: Comment?) = scope.call(canSave, receiver = Entry(Subject(comment))) { false }

    @Test fun theEntryIsThereForWhatCanBeSaved() {
        scope.install(SaveMedia)
        assertEquals(listOf(true, true), listOf(voice, sticker).map(::isThere))
        assertEquals(nothing.map { false }, nothing.map(::isThere))
        assertEquals("Douyin's own pictures", true, scope.call(canSave, receiver = Entry(null)) { true })
        assertEquals(setOf("copy", "save_image"), scope.call(allowed, Subject(voice)) { setOf("copy") })
        val others = setOf("copy")
        assertSame(others, scope.call(allowed, Subject(Comment())) { others })
        assertEquals(null, scope.call(allowed, Subject(voice)))
    }

    @Test fun onlyTheChosenKinds() {
        scope.install(SaveMedia)
        scope.values[SaveMedia.kinds] = setOf(Media.STICKER)
        assertEquals(listOf(false, true), listOf(voice, sticker).map(::isThere))
        scope.values[SaveMedia.kinds] = setOf(Media.VOICE)
        assertEquals(listOf(true, false), listOf(voice, sticker).map(::isThere))
    }

    @Test fun aTapSavesInsteadOfDouyin() {
        scope.install(SaveMedia)
        fun tap(comment: Comment?, activity: Activity? = Activity()): Boolean {
            var douyin = false
            scope.call(save, 0, receiver = Entry(Subject(comment), activity)) { douyin = true; null }
            return douyin
        }
        assertEquals(false, tap(voice))
        assertEquals("the start and the end of saving", 2, scope.toasts.size)
        assertEquals(true, tap(Comment()))
        assertEquals("no page to save for", true, tap(sticker, activity = null))
        assertEquals(2, scope.toasts.size)
    }

    @Test fun aVoiceIsSavedAsSound() {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            createContext("/") { exchange ->
                exchange.sendResponseHeaders(200, 0)
                exchange.responseBody.write("#!AMR\n1".toByteArray())
                exchange.close()
            }
            start()
        }
        try {
            scope.install(SaveMedia)
            val url = "http://localhost:${server.address.port}/"
            val activity = object : Activity() {
                override fun getApplicationContext() = this
                override fun getCacheDir() = scope.folder
            }
            fun message(comment: Comment): String {
                scope.call(save, 0, receiver = Entry(Subject(comment), activity))
                return scope.toasts.last()
            }
            // The fake of Android stores nothing, but the file got that far.
            assertNotEquals("The format is unknown", message(Comment(Voice("""{"video_list":[{"main_url":"$url"}]}"""))))
            assertEquals("The format is unknown", message(Comment(emoji = Sticker(Urls(listOf(url)), null))))
        } finally {
            server.stop(0)
        }
    }

    @Test fun picturesComeFromTheOriginal() {
        val toSave = method(Picture::class.java, "toSave")
        val scope = FakeScope(mapOf(CommentQueries.PictureToSave to toSave, CommentQueries.OriginalPicture to Picture::class.java.getDeclaredField("original"))).install(OriginalPictures)
        assertEquals("original", scope.call(toSave, receiver = Picture("original")) { "marked" })
        assertEquals("marked", scope.call(toSave, receiver = Picture(null)) { "marked" })
    }
}
