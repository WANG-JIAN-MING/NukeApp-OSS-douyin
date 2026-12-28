package io.github.nuke.oss.feature.layout

import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.FrameLayout
import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.common.Looks
import io.github.nuke.oss.feature.common.ScreenNode
import io.github.nuke.oss.feature.common.VideoFacts
import io.github.nuke.oss.feature.common.watchPlaying
import io.github.nuke.oss.feature.feed.DislikeButton
import io.github.nuke.oss.feature.profile.AuthorRow
import io.github.nuke.oss.feature.video.BottomInfo
import io.github.nuke.oss.feature.video.LocationGradient
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.query.defs.HomeQueries
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.query.defs.VideoQueries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Method

/** What the features over a video do besides changing views, which only a device can show. */
@Suppress("unused", "UNUSED_PARAMETER", "PropertyName")
class ScreenFeaturesTest {
    private class Engine { fun play() = Unit; fun play(at: Int) = Unit; fun pause() = Unit }
    private class User(@JvmField var follow_status: Int = 0, @JvmField val uid: String? = null, @JvmField val nickname: String? = null, @JvmField val avatar_thumb: Picture? = null)
    private class Picture(@JvmField val url_list: List<String>)
    private class Aweme(@JvmField val author: User? = null)
    private open class Presenter { @JvmField var video: Aweme? = null; fun setUp() = Unit }
    private class Share { fun a(more: String?) = Unit; fun a() = Unit; fun a(x: Int): Int = x; fun b() = Unit }

    private fun method(type: Class<*>, name: String, vararg types: Class<*>): Method = type.getDeclaredMethod(name, *types)

    @Test fun aStopIsOneThatLasts() {
        val play = method(Engine::class.java, "play")
        val pause = method(Engine::class.java, "pause")
        val heard = ArrayList<Boolean>()
        val scope = FakeScope(mapOf(PlayerQueries.Engine to pause)).apply { watchPlaying { heard += it } }
        fun FakeScope.now() = posted.filter { it.first == 0L }.toList().forEach { posted -= it; it.second() }
        fun FakeScope.later() = posted.toList().forEach { if (it in posted) { posted -= it; it.second() } }

        scope.call(play)
        scope.now()
        scope.call(pause)
        scope.now()
        scope.later()
        assertEquals("the one before stops after the next has started", listOf(true), heard)
        scope.call(pause)
        scope.now()
        assertEquals("not yet", listOf(true), heard)
        scope.call(play)
        scope.now()
        scope.later()
        assertEquals("it went on", listOf(true, true), heard)
        scope.call(pause)
        scope.now()
        scope.later()
        assertEquals(listOf(true, true, false), heard)
    }

    @Test fun authorsLookFollowed() {
        val setUp = method(Presenter::class.java, "setUp")
        val quick = method(Share::class.java, "a")
        val queries = mapOf(
            FeedQueries.VideoChanged to method(Host::class.java, "changed", Aweme::class.java), FeedQueries.PageSelected to method(Host::class.java, "page", Int::class.javaPrimitiveType!!),
            VideoQueries.SetUpAvatar to setUp, VideoQueries.PartPresenter to Presenter::class.java, VideoQueries.ShowQuickShare to quick,
        )
        val scope = FakeScope(queries).install(HideVideoControls)
        val presenter = Presenter()
        scope.call(setUp, receiver = presenter)
        presenter.video = Aweme(User(follow_status = 0))
        scope.call(setUp, receiver = presenter)
        assertEquals(0, presenter.video!!.author!!.follow_status)
        var shown = 0
        fun showAll() = Share::class.java.declaredMethods.forEach { form ->
            scope.call(form, *Array<Any?>(form.parameterCount) { if (form.returnType == Void.TYPE) null else 1 }) { shown++; if (form.returnType == Void.TYPE) null else 1 }
        }
        showAll()
        scope.values[HideVideoControls.hidden] = setOf(HideVideoControls.Control.FOLLOW, HideVideoControls.Control.QUICK_SHARE)
        scope.call(setUp, receiver = presenter)
        assertEquals(1, presenter.video!!.author!!.follow_status)
        showAll()
        assertEquals("all, then the one with a result and the one with another name", 4 + 2, shown)
    }

    private class Host { fun changed(video: Aweme?) = Unit; fun page(item: Int) = Unit }

    private class Part(private val name: String) { override fun toString() = name }
    private open class State(@JvmField val parts: Set<Part>, @JvmField val other: List<Part> = parts.toList())
    private class Heir(parts: Set<Part>) : State(parts)
    private class Action(parts: Set<Part>, more: Int) { @JvmField val held: Set<Part> = parts }
    private class Life { fun step(state: State?, event: Any?) = Unit }
    private class Bar(context: Any?)

    @Test fun componentsLeaveEverySet() {
        val step = method(Life::class.java, "step", State::class.java, Any::class.java)
        val scope = FakeScope(mapOf(FeedQueries.UseParts to step, FeedQueries.ButtonBar to Bar::class.java, FeedQueries.CreateParts to Action::class.java)).install(HideComponents)
        val parts = listOf("digg", "comment", "music").map(::Part)
        scope.call(step, State(parts.toSet()), null)
        scope.values[HideComponents.names] = listOf("digg", "comment", "nothing")
        val open = State(LinkedHashSet(parts))
        val closed = State(java.util.Collections.unmodifiableSet(LinkedHashSet(parts)))
        for (state in listOf(open, closed)) {
            scope.call(step, state, null)
            assertEquals(listOf("comment", "music"), state.parts.map { "$it" })
            assertEquals(3, state.other.size)
        }
        val heir = Heir(java.util.Collections.unmodifiableSet(LinkedHashSet(parts)))
        scope.call(step, heir, null)
        assertEquals("also those of the class above", 2, heir.parts.size)
        val given = LinkedHashSet(parts)
        val made = Action(java.util.Collections.unmodifiableSet(LinkedHashSet(parts)), 0)
        scope.call(Action::class.java.declaredConstructors.single(), given, 0, receiver = made)
        assertEquals(listOf(2, 2), listOf(given.size, made.held.size))
        scope.call(step, null, null)
    }

    @Test fun buttonsAreHiddenOnlyWhenWanted() {
        val scope = FakeScope(mapOf(FeedQueries.UseParts to method(Life::class.java, "step", State::class.java, Any::class.java), FeedQueries.ButtonBar to Bar::class.java)).install(HideComponents)
        val made = Bar::class.java.declaredConstructors.single()
        scope.call(made, null, receiver = Bar(null))
        assertEquals(0, scope.posted.size)
        scope.values[HideComponents.hideShare] = true
        scope.call(made, null, receiver = Bar(null))
        assertEquals(listOf(300L, 800L, 1500L, 3000L), scope.posted.map { it.first })
        scope.runPosted()
    }

    private class Shown : View(null) {
        private var opacity = 1f
        private var state = VISIBLE
        override fun getAlpha() = opacity
        override fun setAlpha(alpha: Float) = Unit.also { opacity = alpha }
        override fun getVisibility() = state
        override fun setVisibility(visibility: Int) = Unit.also { state = visibility }
    }

    @Test fun featuresChangeTheSameViewTogether() {
        val view = Shown()
        val nodes = listOf(ScreenNode("x", view = view))
        val (faded, hidden) = List(2) { Looks(FakeScope()) }
        fun state() = view.alpha to view.visibility
        faded.fade(nodes, .5f)
        view.visibility = View.GONE
        faded.restore()
        assertEquals("Douyin has hidden it", 1f to View.GONE, state())
        view.visibility = View.VISIBLE
        faded.fade(nodes, .5f)
        hidden.hide(nodes)
        hidden.fade(nodes, 0f)
        assertEquals(0f to View.GONE, state())
        faded.restore()
        faded.fade(nodes, .5f)
        assertEquals("what the other one did stays", 0f to View.GONE, state())
        hidden.restore()
        assertEquals(.5f to View.VISIBLE, state())
        faded.fade(nodes, .25f)
        assertEquals("not on top of each other", .25f to View.VISIBLE, state())
        view.alpha = .8f
        faded.restore()
        assertEquals("Douyin has set it again", .8f to View.VISIBLE, state())
        hidden.hide(nodes)
        view.visibility = View.INVISIBLE
        hidden.restore()
        assertEquals(.8f to View.INVISIBLE, state())
    }

    private class TabBar(context: Context?) : View(context) { override fun setBackground(background: Drawable?) = Unit }
    private class Space(context: Context?) : View(context) {
        var state = -1
        fun show(visibility: Int, from: String?) = Unit
        override fun setVisibility(visibility: Int) = Unit.also { state = visibility }
    }

    @Test fun theBottomBarLosesItsGround() {
        val show = method(Space::class.java, "show", Int::class.javaPrimitiveType!!, String::class.java)
        val scope = FakeScope(mapOf(HomeQueries.TabBar to TabBar::class.java, HomeQueries.ShowBottomSpace to show)).install(TransparentBottomBar)
        var ran = 0
        scope.call(method(TabBar::class.java, "setBackground", Drawable::class.java), null, receiver = TabBar(null)) { ran++ }
        val space = Space(null)
        scope.call(show, View.GONE, "", receiver = space) { ran++ }
        assertEquals("Douyin may hide it itself", listOf(1, -1), listOf(ran, space.state))
        scope.call(show, View.VISIBLE, "", receiver = space) { ran++ }
        assertEquals(listOf(1, View.GONE), listOf(ran, space.state))
    }

    @Test fun sizesFollowTheDensity() = assertEquals(listOf(720, 0, 206), listOf(CustomDpi.scaled(360, 2f), CustomDpi.scaled(0, 2f), CustomDpi.scaled(411, .5f)))

    private class Video(@JvmField val create_time: Long, @JvmField val duration: Int, @JvmField val ip_attribution: String?, @JvmField val statistics: Any? = null)
    private class Printed(private val text: String) { override fun toString() = text }

    private class Intro(context: Context) : FrameLayout(context) { constructor(context: Context, more: Int) : this(context) }

    @Test fun oneLineForEachLayout() {
        val queries = mapOf(
            VideoQueries.Intro to Intro::class.java, PlayerQueries.Progress to method(Engine::class.java, "play", Int::class.javaPrimitiveType!!),
            FeedQueries.VideoChanged to method(Host::class.java, "changed", Aweme::class.java), FeedQueries.PageSelected to method(Host::class.java, "page", Int::class.javaPrimitiveType!!),
        )
        val scope = FakeScope(queries).install(BottomInfo)
        // One constructor calls the other.
        val intros = List(2) { Intro(ContextWrapper(null)) }
        for (intro in intros) for (made in Intro::class.java.declaredConstructors) scope.call(made, *arrayOfNulls<Any?>(made.parameterCount), receiver = intro)
        assertEquals(intros.size, scope.posted.size)
    }

    @Test fun theLineBelowAVideo() {
        val zone = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
        try {
            val video = VideoFacts(Video(86_400, 65_000, "IP属地：上海"))
            fun line(template: String, format: String = "yyyy-MM-dd", played: Long = 5_000) = BottomInfo.render(video, played, template, format)
            assertEquals("1970-01-02 IP属地：上海 1:05 0:05 1:00", line("{published} {location} {duration} {played} {remaining}"))
            assertEquals("others stay", "{x} 1970 {", line("{x} {published} {", "yyyy"))
            assertEquals("a wrong format", "1970-01-02 00:00:00", line("{published}", "bbb qqq"))
            assertEquals("1970-01-02 1:05|1:10", line(" ", played = 70_000))
            assertEquals("no longer than it is", "0:00", line("{remaining}", played = 70_000))
            assertEquals("-", BottomInfo.render(VideoFacts(Video(0, 0, null)), 0, "{published}-{location}", "yyyy"))
        } finally {
            java.util.TimeZone.setDefault(zone)
        }
    }

    @Test fun countsOfAnObfuscatedModel() {
        val video = VideoFacts(Video(0, 0, null, Printed("Statistics{commentCount=7, diggCount=12, shareCount=, xcollectCount=3}")))
        assertEquals(listOf(12L, 7L, null, null), listOf(video.likes, video.comments, video.shares, video.collects))
    }

    @Test fun thePlaceInALabel() {
        assertEquals(11, LocationGradient.startOf("上海", "1234  IP属地：上海"))
        assertEquals(6, LocationGradient.startOf("上海", "1234  上海"))
        for ((place, text) in listOf("上海" to "上海", "上海" to "1234 上海", "上海" to "  上海", "上海" to "\t  上海", "上海" to "1234  上海x", "" to "1234  ", "上海" to "x")) assertNull(text, LocationGradient.startOf(place, text))
    }

    @Test fun colorsStayWithAVideo() {
        assertEquals(LocationGradient.colorsOf("a", 5), LocationGradient.colorsOf("a", 5))
        assertNotEquals(LocationGradient.colorsOf("a", 5), LocationGradient.colorsOf("a", 6))
        assertEquals(6, (-3..2).map { LocationGradient.colorsOf("abc", it) }.distinct().size)
    }

    @Test fun placesForTheDislikeButton() {
        val names = listOf(listOf("头像"), listOf("x", "未点赞，喜欢12，按钮"), listOf("评论3，按钮"), listOf("收藏"), listOf("收藏4，按钮"), listOf("分享，按钮"))
        assertEquals(
            mapOf(DislikeButton.Place.SHARE to -1, DislikeButton.Place.FAVORITE to 5, DislikeButton.Place.COMMENT to 3, DislikeButton.Place.LIKE to 2, DislikeButton.Place.AVATAR to 1),
            DislikeButton.Place.entries.associateWith { DislikeButton.slot(it, names) },
        )
        assertEquals("at the end", -1, DislikeButton.slot(DislikeButton.Place.LIKE, names.takeLast(1)))
    }

    private class NewAction private constructor(val video: Aweme, val at: Int, val page: String) { constructor(at: Int, video: Aweme, page: String) : this(video, at, page) }

    @Test fun objectsAreMadeByWhatFits() {
        val video = Aweme()
        assertEquals(1, (DislikeButton.make(NewAction::class.java, 1, video, "a") as NewAction).at)
        assertEquals(2, (DislikeButton.make(NewAction::class.java, video, 2, "a") as NewAction).at)
        assertNull(DislikeButton.make(NewAction::class.java, video, 2))
        assertNull(DislikeButton.make(NewAction::class.java, video, "a", 2))
    }

    @Test fun whatIsCopiedOfAnAuthor() {
        assertEquals("UID: 7\nName: N\nSignature: \nAvatar: https://a", AuthorRow.summary(User(uid = "7", nickname = "N", avatar_thumb = Picture(listOf("https://a", "b")))))
        assertEquals("UID: \nName: \nSignature: \nAvatar: ", AuthorRow.summary(User()))
    }
}
