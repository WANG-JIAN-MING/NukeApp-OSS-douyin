package io.github.nuke.oss.feature.gestures

import android.app.Activity
import android.content.ClipboardManager
import android.view.View
import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.gestures.HoldToCopy.Place
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.query.defs.ProfileQueries
import io.github.nuke.oss.query.defs.VideoQueries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The fakes have the shapes of Douyin's classes. */
@Suppress("unused", "UNUSED_PARAMETER")
class HoldToCopyTest {
    /** Only Android can make one; this one takes everything. What was copied is told by the message after it. */
    private val clipboard = Class.forName("sun.misc.Unsafe").run {
        val unsafe = getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        getMethod("allocateInstance", Class::class.java).invoke(unsafe, ClipboardManager::class.java)
    }

    private inner class Page : Activity() {
        override fun getSystemService(name: String): Any = clipboard
    }

    private val page = Page()
    private fun scope(results: Map<Query, Any>) = FakeScope(results).apply { front = page }.install(HoldToCopy)

    class Entry(private val text: String?, private val isThere: Boolean = true) {
        fun text() = text
        fun canCopy() = isThere
    }

    object Register {
        @JvmStatic fun make(menu: Any?): Entry? = null
    }

    open class Label(private val about: String?) : View(null) {
        var canBeHeld = false
        override fun isLongClickable() = canBeHeld
        override fun setLongClickable(value: Boolean) {
            canBeHeld = value
        }
        fun show(text: String?, marks: List<Any?>?) = Unit
        fun getSignature() = about
    }

    class Video(@JvmField val desc: String?)
    class VideoPage(private val video: Video?) {
        fun video() = video
    }

    class Listener(@JvmField val page: VideoPage?)
    class Caption(private val listener: Any?) : View(null) {
        @JvmField var tempIdentifier: String? = "1"
        @JvmField var uniqueIdentifier: String? = "1"
        @JvmField var performedLongPress = false
        fun getLongPressListener() = listener
        fun hold() = Unit
    }

    private fun method(type: Class<*>, name: String) = type.declaredMethods.single { it.name == name && !it.isSynthetic }
    private val make = method(Register::class.java, "make")
    private val hold = method(Caption::class.java, "hold")
    private val show = method(Label::class.java, "show")
    private val press = View::class.java.getMethod("performLongClick")
    private val comment = mapOf<Query, Any>(
        CommentQueries.MakeCopyEntry to make, CommentQueries.TextToCopy to method(Entry::class.java, "text"), CommentQueries.CanCopy to method(Entry::class.java, "canCopy"),
    )
    private val about = mapOf<Query, Any>(ProfileQueries.ShowAbout to show, ProfileQueries.About to method(Label::class.java, "getSignature"))
    private val caption = mapOf<Query, Any>(
        VideoQueries.HoldCaption to hold, VideoQueries.CaptionPage to Listener::class.java.getDeclaredField("page"), VideoQueries.PageVideo to method(VideoPage::class.java, "video"),
        VideoQueries.CaptionListener to method(Caption::class.java, "getLongPressListener"),
        VideoQueries.HeldCaption to Caption::class.java.getDeclaredField("tempIdentifier"), VideoQueries.ShownCaption to Caption::class.java.getDeclaredField("uniqueIdentifier"),
        VideoQueries.CaptionHeld to Caption::class.java.getDeclaredField("performedLongPress"),
    )

    @Test fun aCommentIsCopiedWhenItsMenuOpens() {
        val scope = scope(comment)
        scope.front = null
        scope.call(make, null) { Entry("Hi") }
        assertEquals("nothing in front", 0, scope.toasts.size)
        scope.front = page
        scope.call(make, null) { Entry("Hi") }
        assertEquals(1, scope.toasts.size)
        for (entry in listOf(null, Entry("Hi", isThere = false), Entry(" "), Entry(null))) scope.call(make, null) { entry }
        scope.values[HoldToCopy.places] = setOf(Place.ABOUT)
        scope.call(make, null) { Entry("Hi") }
        assertEquals(1, scope.toasts.size)
    }

    @Test fun aProfileCanBePressed() {
        val scope = scope(about)
        val label = Label("About me")
        scope.call(show, "", null, receiver = label)
        assertEquals(true, label.canBeHeld)
        assertEquals(true, scope.call(press, receiver = label) { throw AssertionError("Douyin's own press as well") })
        assertEquals(1, scope.toasts.size)
        for (other in listOf(Label(""), Caption(null))) assertEquals(false, scope.call(press, receiver = other) { false })
        scope.values[HoldToCopy.places] = setOf(Place.COMMENT)
        assertEquals(false, scope.call(press, receiver = label) { false })
        assertEquals(1, scope.toasts.size)
    }

    @Test fun aCaptionIsCopiedInsteadOfTheMenu() {
        val scope = scope(caption)
        fun held(view: Caption): Boolean {
            var douyin = false
            scope.call(hold, receiver = view) { douyin = true; null }
            assertEquals("the end of the touch is no tap", !douyin, view.performedLongPress)
            return !douyin
        }
        val listener = Listener(VideoPage(Video("Text")))
        assertEquals(true, held(Caption(listener)))
        assertEquals("another video by now", false, held(Caption(listener).apply { uniqueIdentifier = "2" }))
        for (other in listOf(null, "listener", Listener(null), Listener(VideoPage(null)), Listener(VideoPage(Video(null))))) assertEquals(false, held(Caption(other)))
        assertEquals(1, scope.toasts.size)
        scope.values[HoldToCopy.places] = setOf(Place.COMMENT)
        assertEquals(false, held(Caption(listener)))
    }

    @Test fun oneOfThePlacesIsNeeded() {
        assertThrows(IllegalStateException::class.java) { FakeScope(caption - VideoQueries.CaptionHeld).install(HoldToCopy) }
    }
}
