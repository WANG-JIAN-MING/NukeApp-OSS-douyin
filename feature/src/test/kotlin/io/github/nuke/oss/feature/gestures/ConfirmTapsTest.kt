package io.github.nuke.oss.feature.gestures

import android.view.View
import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.gestures.ConfirmTaps.Tap
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.ConfirmQueries
import java.lang.reflect.Method
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The fakes have the shapes of Douyin's classes. */
@Suppress("unused", "UNUSED_PARAMETER", "PropertyName")
class ConfirmTapsTest {
    class Author(@JvmField val live_status: Long)
    class Video(@JvmField val author: Author?)

    class Host {
        val done = ArrayList<String>()
        fun follow(uid: String): Boolean = done.add("follow $uid")
        fun onClick(view: View?) = Unit.also { done += "like" }
        fun live(view: View?, from: String, video: Video?): Boolean = done.add("live")

        var inSearch: () -> Unit = {}
        fun search(text: String) {
            inSearch()
            done += "search $text"
        }
        fun search(text: String, from: Int) = Unit.also { done += "search $text $from" }
        fun search(count: Int): Int = count
        fun likeComment(comment: Any?, isLiked: Boolean) = Unit.also { done += "comment" }
        fun likeOldComment(comment: Any?, isLiked: Boolean) = Unit.also { done += "old comment" }
        fun collect(): Int = 1
    }

    private fun method(name: String, count: Int? = null) = Host::class.java.declaredMethods.first { it.name == name && (count == null || it.parameterCount == count) }
    private val all = mapOf<Query, Any>(
        ConfirmQueries.Follow to method("follow"), ConfirmQueries.Like to method("onClick"), ConfirmQueries.OpenLiveFromAvatar to method("live"),
        ConfirmQueries.OpenSearch to method("search", 2), ConfirmQueries.LikeCommentInOldList to method("likeOldComment"),
    )
    private val asked = ArrayList<Pair<Tap, () -> Unit>>()
    private var canAsk = true
    private val host = Host()

    private fun scope(results: Map<Query, Any> = all) = FakeScope(results).also { scope ->
        scope.values[ConfirmTaps.taps] = Tap.entries.toSet()
        with(ConfirmTaps) { scope.installWith { tap, onAction -> canAsk.also { if (it) asked += tap to onAction } } }
    }

    /** Calls [method] as Douyin does; the original one runs where no Hook takes over. */
    private fun FakeScope.tap(method: Method, vararg arguments: Any?): Any? = call(method, *arguments, receiver = host) { method.invoke(host, *arguments) }

    @Test fun aTapWaitsForTheUser() {
        val scope = scope()
        assertEquals("not followed", false, scope.tap(method("follow"), "7"))
        assertEquals("Douyin need not open the profile", true, scope.tap(method("live"), null, "x", Video(Author(1))))
        scope.tap(method("onClick"), null)
        assertEquals(listOf(Tap.FOLLOW, Tap.LIVE, Tap.LIKE), asked.map { it.first })
        assertEquals(emptyList<String>(), host.done)
        asked[0].second()
        assertEquals("the call as it was", listOf("follow 7"), host.done)
        assertEquals(emptyList<Throwable>(), scope.failures)
    }

    @Test fun onlyTheChosenOnes() {
        val scope = scope()
        scope.values[ConfirmTaps.taps] = setOf(Tap.LIKE)
        assertEquals(true, scope.tap(method("follow"), "7"))
        scope.tap(method("onClick"), null)
        assertEquals(listOf(Tap.LIKE), asked.map { it.first })
        assertEquals("by default none", emptySet<Tap>(), ConfirmTaps.taps.default)
    }

    @Test fun anAvatarIsAskedAboutOnlyWhenItsAuthorIsLive() {
        val scope = scope()
        for (video in listOf(null, Video(null), Video(Author(0)))) assertEquals(true, scope.tap(method("live"), null, "x", video))
        assertEquals(0, asked.size)
    }

    @Test fun allFormsOfATapAreOne() {
        val scope = scope()
        val one = Host::class.java.getDeclaredMethod("search", String::class.java)
        val two = method("search", 2)
        val counting = Host::class.java.getDeclaredMethod("search", Int::class.javaPrimitiveType)
        assertEquals("this one gives a number", 5, scope.tap(counting, 5))
        scope.tap(two, "b", 1)
        scope.tap(one, "a")
        assertEquals(listOf(Tap.SEARCH, Tap.SEARCH), asked.map { it.first })
        // What the user agreed to goes through the other form.
        host.inSearch = { scope.tap(two, "a", 1) }
        asked[1].second()
        assertEquals("asked once", 2, asked.size)
        assertEquals(listOf("search a 1", "search a"), host.done)
        scope.tap(two, "a", 1)
        assertEquals("the next tap asks again", 3, asked.size)
    }

    @Test fun withoutADialogTheTapWorks() {
        canAsk = false
        val scope = scope()
        assertEquals(true, scope.tap(method("follow"), "7"))
        assertEquals(listOf("follow 7"), host.done)
    }

    @Test fun theNewestListOfCommentsCounts() {
        fun held(results: Map<Query, Any>): List<Tap> {
            asked.clear()
            scope(results).tap(method("likeOldComment"), null, true)
            return asked.map { it.first }
        }
        assertEquals(listOf(Tap.COMMENT_LIKE), held(all))
        assertEquals(emptyList<Tap>(), held(all + (ConfirmQueries.LikeComment to method("likeComment"))))
    }

    @Test fun oneOfTheTapsIsNeeded() {
        assertThrows(IllegalStateException::class.java) { scope(emptyMap()) }
        assertThrows("nobody knows what to answer", IllegalStateException::class.java) { scope(mapOf(ConfirmQueries.Collect to method("collect"))) }
    }
}
