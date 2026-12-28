package io.github.nuke.oss.feature

import io.github.nuke.oss.feature.ads.SkipDrama
import io.github.nuke.oss.feature.feed.HideRelated
import io.github.nuke.oss.feature.layout.HideAvatarFollow
import io.github.nuke.oss.feature.other.BlockPluginUpdates
import io.github.nuke.oss.feature.other.OpenLinksDirectly
import io.github.nuke.oss.feature.playback.NoResume
import io.github.nuke.oss.feature.playback.PauseAtEnd
import io.github.nuke.oss.feature.privacy.HideRead
import io.github.nuke.oss.feature.quality.OfflineCacheCount
import io.github.nuke.oss.query.defs.AdQueries
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.query.defs.VideoQueries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Method
import java.util.Collections

/** Features that change one call of Douyin by what it is about. */
class SmallHooksTest {
    @Suppress("unused", "UNUSED_PARAMETER")
    private class Host {
        val paused = ArrayList<Boolean>()
        fun open(context: Any?, view: Any?, place: String?, from: String?): Any? = null
        fun event(value: Any?) = Unit
        private fun pause(by: Boolean) = Unit.also { paused += by }
        fun episodes(items: List<*>?, more: Boolean) = Unit
        fun plugin(flag: Int, name: String): Boolean = true
        fun load(url: String?) = Unit
        fun limit(): Int = 0
        fun follow(state: Int, animate: Boolean) = Unit
        fun read(item: Any?) = Unit
        fun sendRead(item: Any?, other: Any?) = Unit
    }

    private open class Event { @JvmField protected var type = 0; fun with(value: Int) = apply { type = value } }
    private class ChildEvent : Event()
    @Suppress("unused") private class Status(private val value: Int) { fun getStatus() = value }
    @Suppress("unused") private class Episode(@JvmField val is_ads: Boolean)
    private class Conversation(private val id: String) { @Suppress("unused") fun getConversationId() = id }
    @Suppress("unused") private class Wrapper(@JvmField val a: Any?)

    private val host = Host()
    private fun method(name: String): Method = Host::class.java.declaredMethods.first { it.name == name }

    /** Whether Douyin's own code runs. */
    private fun FakeScope.runs(target: Method, vararg args: Any?): Boolean {
        var ran = false
        call(target, *args, receiver = host) { ran = true; if (target.returnType == Boolean::class.javaPrimitiveType) true else null }
        return ran
    }

    @Test fun aTapOnTheCaptionOpensNoRelatedVideos() {
        val open = method("open")
        val scope = FakeScope(mapOf(FeedQueries.OpenRelated to open)).install(HideRelated)
        assertEquals(listOf(false, false, false, true, true), listOf("click_caption", "click_btn", "click_blank", "other", null).map { scope.runs(open, null, null, it, null) })
    }

    @Test fun onlyTheEventThatResumesIsDropped() {
        val event = method("event")
        val scope = FakeScope(mapOf(PlayerQueries.VideoEvent to event)).install(NoResume)
        assertEquals(listOf(false, true, true, true), listOf(ChildEvent(), ChildEvent().with(1), Any(), null).map { scope.runs(event, it) })
    }

    @Test fun theEndOfAVideoPausesIt() {
        val event = method("event")
        val scope = FakeScope(mapOf(PlayerQueries.PlayerEvent to event, PlayerQueries.Pause to method("pause"))).install(PauseAtEnd)
        listOf(Status(3), null, Status(7)).forEach { scope.runs(event, it) }
        assertEquals(listOf(true), host.paused)
    }

    @Test fun adsLeaveTheEpisodes() {
        val episodes = method("episodes")
        val scope = FakeScope(mapOf(AdQueries.DramaEpisodes to listOf(episodes))).install(SkipDrama)
        val items = mutableListOf(Episode(false), Episode(true), null, "x")
        scope.runs(episodes, items, true)
        assertEquals(3, items.size)
        var shown: Any? = null
        scope.call(episodes, Collections.unmodifiableList(listOf(Episode(true), null)), true) { shown = it[0]; null }
        assertEquals("a fixed list is replaced", listOf(null), shown)
        val (x, y) = List(2) { Episode(false) }
        scope.call(episodes, java.util.Arrays.asList(Episode(true), x, y), true) { shown = it[0]; null }
        assertEquals("also one of a fixed length", listOf(x, y), shown)
        scope.runs(episodes, null, true)
    }

    @Test fun namedPluginsAreNotLoaded() {
        val plugin = method("plugin")
        val scope = FakeScope(mapOf(AppQueries.LoadPlugin to plugin)).apply { values[BlockPluginUpdates.blocked] = listOf("a.b") }.install(BlockPluginUpdates)
        assertEquals(listOf(false, true), listOf("a.b", "a.c").map { scope.call(plugin, 0, it) { true } })
    }

    @Test fun theWarningGivesWayToItsLink() {
        val load = method("load")
        val scope = FakeScope(mapOf(AppQueries.LoadUrl to load)).install(OpenLinksDirectly)
        fun loaded(url: String?): Any? {
            var seen: Any? = null
            scope.call(load, url) { seen = it[0]; null }
            return seen
        }
        assertEquals("https://example.com/a", loaded("https://seclink.bytedance.com?app_version=1&target=https%3A%2F%2Fexample.com%2Fa%3Fb%3D1&x=2"))
        for (own in listOf("https://example.com?target=https://other.com", "https://seclink.bytedance.com?app_version=1", "%", null)) assertEquals(own, loaded(own))
        assertNull(OpenLinksDirectly.targetOf("https://seclink.bytedance.com?app_version=1&target=?a"))
    }

    @Test fun zeroLeavesTheCacheToDouyin() {
        val limit = method("limit")
        val scope = FakeScope(mapOf(AppQueries.CacheLimit to limit)).install(OfflineCacheCount)
        assertEquals(20, scope.call(limit) { 20 })
        scope.values[OfflineCacheCount.count] = 300
        assertEquals(300, scope.call(limit) { 20 })
    }

    @Test fun everyAuthorLooksFollowed() {
        val follow = method("follow")
        val scope = FakeScope(mapOf(VideoQueries.ShowFollow to follow)).install(HideAvatarFollow)
        val seen = ArrayList<Any?>()
        for (state in 0..2) scope.call(follow, state, false) { seen += it[0]; null }
        assertEquals(listOf<Any?>(1, 1, 2), seen)
    }

    @Test fun readingIsHiddenWhereTheUserWants() {
        val read = method("read")
        val send = method("sendRead")
        val scope = FakeScope(mapOf(ChatQueries.MarkRead to read, ChatQueries.SendRead to send, ChatQueries.Conversation to Conversation::class.java)).install(HideRead)
        scope.values[HideRead.chats] = listOf("7")
        fun runs(mode: HideRead.Mode) = scope.apply { values[HideRead.mode] = mode }.let {
            listOf(it.runs(read, Conversation("7")), it.runs(send, "x", Wrapper(Wrapper(Conversation("7")))), it.runs(read, Conversation("8")), it.runs(send, null, Any()))
        }
        assertEquals(listOf(false, false, false, false), runs(HideRead.Mode.ALL))
        assertEquals(listOf(false, false, true, true), runs(HideRead.Mode.LISTED))
        assertEquals(listOf(true, true, false, false), runs(HideRead.Mode.UNLISTED))
    }
}
