package io.github.nuke.oss.feature

import android.content.ContextWrapper
import io.github.nuke.oss.feature.chat.CustomBubble
import io.github.nuke.oss.feature.chat.CustomStreakDays
import io.github.nuke.oss.feature.chat.DisableEffects
import io.github.nuke.oss.feature.chat.HideFriendRow
import io.github.nuke.oss.feature.chat.HideQuickEmojis
import io.github.nuke.oss.feature.chat.KeepViewOnce
import io.github.nuke.oss.feature.chat.ShowHiddenEmojis
import io.github.nuke.oss.feature.feed.PreciseCounts
import io.github.nuke.oss.feature.feed.TrimLongPress
import io.github.nuke.oss.feature.layout.HideAvatarRings
import io.github.nuke.oss.feature.layout.HideBottomTabs
import io.github.nuke.oss.feature.layout.HideTopTabs
import io.github.nuke.oss.feature.profile.KeepFirstTab
import io.github.nuke.oss.feature.profile.TrimTabs
import io.github.nuke.oss.feature.sharing.CleanLink
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.query.defs.HomeQueries
import io.github.nuke.oss.query.defs.ProfileQueries
import io.github.nuke.oss.query.defs.ShareQueries
import io.github.nuke.oss.query.defs.VideoQueries
import java.lang.reflect.Method
import java.util.Collections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

/** Features that take entries out of Douyin's lists, or put other numbers into its models. */
@Suppress("unused", "UNUSED_PARAMETER", "PropertyName")
class ListsAndNumbersTest {
    private class Host {
        fun tabs(): List<String> = emptyList()
        fun showTabs(user: Any?, types: List<*>?) = Unit
        fun open(user: Any?) = Unit
        fun round(count: Long): String = ""
        fun room(room: Any?) = Unit
        fun viewers(count: Long, long: String?, short: String?, hidden: Boolean) = Unit
        fun streak(host: Any?, chat: Any?, state: Any?) = Unit
        fun log() = Unit
        fun copy(config: Any?, context: Any?, link: String?, done: Any?) = Unit
    }

    private fun method(name: String, type: Class<*> = Host::class.java): Method = type.declaredMethods.first { it.name == name }

    /** The arguments that Douyin's own method gets. */
    private fun FakeScope.passed(target: Method, vararg args: Any?, receiver: Any? = null): List<Any?> {
        var passed = emptyList<Any?>()
        call(target, *args, receiver = receiver) { passed = it.toList(); null }
        return passed
    }

    @Test fun tabsOfTheHomePage() {
        val scope = FakeScope(mapOf(HomeQueries.ListTabs to listOf(method("tabs"))))
        scope.values[HideBottomTabs.hidden] = setOf(HideBottomTabs.Tab.MALL, HideBottomTabs.Tab.FOLLOW)
        scope.values[HideTopTabs.hidden] = setOf(HideTopTabs.Tab.FOLLOW)
        scope.install(HideBottomTabs).install(HideTopTabs)
        fun shown(vararg names: String): Any? = Collections.unmodifiableList(names.map { "homepage_$it" }).let { all -> scope.call(method("tabs")) { all } }
        assertEquals(listOf("homepage_home", "homepage_profile"), shown("home", "mall", "profile"))
        assertEquals("the last one stays", listOf("homepage_follow"), shown("mall", "follow"))
        assertEquals("the strip has more", listOf("a", "mall", "b", "c", "d").map { "homepage_$it" }, shown("a", "mall", "b", "c", "follow", "d"))
        assertNull(scope.call(method("tabs")) { null })
    }

    @Test fun tabsOfTheProfile() {
        val scope = FakeScope(mapOf(ProfileQueries.ShowTabs to method("showTabs")))
        scope.values[TrimTabs.hidden] = setOf(TrimTabs.Tab.MUSIC, TrimTabs.Tab.SERVER)
        scope.install(TrimTabs)
        assertEquals(listOf(0, 2), scope.passed(method("showTabs"), null, listOf(0, 3, 2, -1))[1])
        assertNull(scope.passed(method("showTabs"), null, null)[1])
    }

    private class PublishRemindInfo { @JvmField var ban_type = 3 }
    private class TabInfo { @JvmField val a = PublishRemindInfo() }
    private class User(@JvmField val profile_tab_info: TabInfo?, @JvmField val punish_remind_info: PublishRemindInfo?)

    @Test fun noReminderMovesTheProfile() {
        val scope = FakeScope(mapOf(ProfileQueries.OpenPage to method("open"))).install(KeepFirstTab)
        val new = User(TabInfo(), PublishRemindInfo())
        val old = User(null, PublishRemindInfo())
        for (user in listOf(new, old, User(null, null), null)) scope.passed(method("open"), user)
        assertEquals(listOf(0, 3, 0), listOf(new.profile_tab_info!!.a.ban_type, new.punish_remind_info!!.ban_type, old.punish_remind_info!!.ban_type))
    }

    private class Item(@JvmField val itemId: String)
    private class Module(@JvmField val moduleId: String, @JvmField var moduleItems: List<Item>?, @JvmField val seen: List<String> = listOf("x"))
    private class Content(type: Int, @JvmField val modules: List<Module?>, @JvmField val version: String) { fun print() = Unit }

    @Test fun thePanelAfterALongPress() {
        val scope = FakeScope(mapOf(FeedQueries.PanelContent to listOf(method("print", Content::class.java))))
        scope.values[TrimLongPress.groups] = setOf(TrimLongPress.Group.AUTH)
        scope.values[TrimLongPress.actions] = setOf(TrimLongPress.Action.STORY, TrimLongPress.Action.CAST)
        scope.install(TrimLongPress)
        val share = Module("share", Collections.unmodifiableList(listOf(Item("2_story"), Item("duet"))))
        val all = Collections.unmodifiableList(listOf(Module("auth", null), share, null, Module("story", null)))
        val content = Content(1, all, "1")
        scope.call(Content::class.java.declaredConstructors.single(), 1, all, "1", receiver = content)
        assertEquals(listOf("share", null, "story"), content.modules.map { it?.moduleId })
        assertEquals(listOf("duet"), share.moduleItems!!.map { it.itemId })
        assertEquals("other lists stay", listOf("x"), share.seen)
        assertEquals(4, all.size)
    }

    @Test fun numbersAreWhole() {
        val round = method("round")
        val room = method("room")
        val viewers = method("viewers")
        val scope = FakeScope(mapOf(AppQueries.RoundCount to listOf(round), AppQueries.ShowRoomViewers to room, AppQueries.ShowViewers to viewers)).install(PreciseCounts)
        assertEquals("12345", scope.call(round, 12345L) { "1.2w" })
        assertEquals(listOf(12345L, "12345", "12345 watching", false), scope.passed(viewers, 12345L, "1.2w", "1.2w watching", true))
        assertEquals("nobody", listOf(0L, "", null, true), scope.passed(viewers, 0L, "", null, true))
        val stats = Stats()
        scope.passed(room, Room(stats, 45678))
        assertEquals(listOf("45678 here", "45678", null), listOf(stats.display_long, stats.display_middle, stats.display_short))
        scope.values[PreciseCounts.counts] = false
        scope.values[PreciseCounts.viewers] = false
        assertEquals("1.2w", scope.call(round, 12345L) { "1.2w" })
        assertEquals("1.2w", scope.passed(viewers, 12345L, "1.2w", null, true)[1])
        val half = FakeScope(mapOf(AppQueries.ShowViewers to viewers)).install(PreciseCounts)
        assertEquals("12345", half.passed(viewers, 12345L, "1.2w", null, true)[1])
        assertThrows(IllegalStateException::class.java) { FakeScope().install(PreciseCounts) }
    }

    private class Stats { @JvmField var display_long: String? = "4.5w here"; @JvmField var display_middle: String? = "4.5w"; @JvmField var display_short: String? = null }
    private class Room(@JvmField val room_view_stats: Stats, @JvmField val user_count: Long)

    @Test fun whatCountsAsARoundedNumber() {
        for ((text, exact) in listOf("1.2万人" to "9人", "3w" to "9", "12 watching" to "9 watching", "12watching" to "9watching", "1,234 K" to "9 K", "about 5" to "about 5", "" to "", null to null)) {
            assertEquals(text, exact, PreciseCounts.exactCount(text, 9))
        }
    }

    private class Author { @JvmField var room_id = 5L }
    private class Aweme { @JvmField val author: Author? = Author() }
    private open class Presenter { @JvmField var video: Aweme? = null }
    private class AvatarPresenter : Presenter() { fun setUp() = Unit }
    private class Ring { fun draw(a: Int) = Unit; fun draw(a: String) = Unit; fun draw(): Int = 1 }

    @Test fun ringsAroundAvatars() {
        val draw = Ring::class.java.getDeclaredMethod("draw", Int::class.javaPrimitiveType)
        val setUp = method("setUp", AvatarPresenter::class.java)
        val scope = FakeScope(mapOf(VideoQueries.DrawDailyRing to draw, VideoQueries.SetUpAvatar to setUp, VideoQueries.PartPresenter to Presenter::class.java)).install(HideAvatarRings)
        var drawn = 0
        for (form in Ring::class.java.declaredMethods) scope.call(form, *Array<Any?>(form.parameterCount) { if (form.parameterTypes[0] == String::class.java) "" else 1 }) { drawn++; if (form.returnType == Void.TYPE) null else 1 }
        assertEquals("only the one with a result, which is another method", 1, drawn)
        val presenter = AvatarPresenter()
        scope.call(setUp, receiver = presenter)
        presenter.video = Aweme()
        scope.values[HideAvatarRings.live] = false
        scope.call(setUp, receiver = presenter)
        assertEquals(5L, presenter.video!!.author!!.room_id)
        scope.values.clear()
        scope.call(setUp, receiver = presenter)
        assertEquals(0L, presenter.video!!.author!!.room_id)
        presenter.video = Aweme()
        FakeScope(mapOf(VideoQueries.SetUpAvatar to setUp, VideoQueries.PartPresenter to Presenter::class.java)).install(HideAvatarRings).call(setUp, receiver = presenter)
        assertEquals("one ring without the other", 0L, presenter.video!!.author!!.room_id)
        assertThrows(IllegalStateException::class.java) { FakeScope().install(HideAvatarRings) }
    }

    private class NewRow { fun a(items: List<*>?) = Unit; fun a(items: Any?, more: Int): Any? = 1; fun a(size: String) = Unit }
    private class OldRow { fun initAdapter(items: List<*>?) = Unit }

    @Test fun theRowOfEmojisStaysEmpty() {
        val new = NewRow::class.java.getDeclaredMethod("a", String::class.java)
        val old = method("initAdapter", OldRow::class.java)
        for (found in listOf(listOf(old, new), listOf(old))) {
            val scope = FakeScope(mapOf(ChatQueries.FillQuickEmojis to found)).install(HideQuickEmojis)
            val used = if (new in found) NewRow::class.java.getDeclaredMethod("a", List::class.java) else old
            var ran = 0
            val emojis = mutableListOf(1, 2)
            for (items in listOf(emojis, Collections.unmodifiableList(listOf(1)), null)) scope.call(used, items) { ran++; null }
            assertEquals("no list, no row", 1, ran)
            assertEquals(0, emojis.size)
            if (new in found) scope.call(old, null) { ran++; null }
            if (new in found) assertEquals("the older name is another method there", 2, ran)
        }
    }

    private abstract class Adapter { open fun getItemCount(): Int = 3 }
    private class Row : Adapter() { fun log() = Unit }
    private class Other : Adapter()

    @Test fun onlyTheRowOfFriendsIsEmpty() {
        val scope = FakeScope(mapOf(ChatQueries.FriendRow to method("log", Row::class.java))).install(HideFriendRow)
        val count = Adapter::class.java.getDeclaredMethod("getItemCount")
        assertEquals(listOf(0, 3), listOf(Row(), Other()).map { scope.call(count, receiver = it) { 3 } })
    }

    private class Emoji { @JvmField var hide = 1; fun print() = "" }
    private class Emojis { fun print() = ""; fun all(): List<*>? = null }

    @Test fun hiddenEmojisShow() {
        val all = method("all", Emojis::class.java)
        val scope = FakeScope(mapOf(ChatQueries.Emoji to method("print", Emoji::class.java), ChatQueries.EmojiList to method("print", Emojis::class.java))).install(ShowHiddenEmojis)
        val emoji = Emoji()
        val list = listOf(emoji, null, "x")
        assertSame(list, scope.call(all) { list })
        assertEquals(0, emoji.hide)
        assertNull(scope.call(all) { null })
    }

    private class NewEffects { fun log() = Unit; fun onViewCreated(view: Any?) = Unit; fun initHandlers() = Unit }
    private class OldEffects { fun log() = Unit; fun initHandlers() = Unit }

    @Test fun effectsAreNotSetUp() {
        for ((type, skipped) in listOf(NewEffects::class.java to "onViewCreated", OldEffects::class.java to "initHandlers")) {
            val scope = FakeScope(mapOf(ChatQueries.Effects to method("log", type))).install(DisableEffects)
            val ran = type.declaredMethods.filter { m -> var ran = false; scope.call(m, *arrayOfNulls(m.parameterCount)) { ran = true; null }; !ran }.map { it.name }
            assertEquals(listOf(skipped), ran)
        }
    }

    private class State { fun seen(): Boolean = true; fun seen(a: Int): Boolean = true; fun seen(a: String): String = "" }
    private class Marker { fun mark(a: Any?) = Unit; fun mark(): Int = 1 }

    @Test fun messagesToSeeOnceAreNeverSeen() {
        val scope = FakeScope(mapOf(ChatQueries.IsViewedOnce to method("seen", State::class.java), ChatQueries.MarkViewedOnce to method("mark", Marker::class.java))).install(KeepViewOnce)
        assertEquals(false, scope.call(State::class.java.getDeclaredMethod("seen")) { true })
        assertEquals(false, scope.call(State::class.java.getDeclaredMethod("seen", Int::class.javaPrimitiveType), 1) { true })
        assertEquals("x", scope.call(State::class.java.getDeclaredMethod("seen", String::class.java), "") { "x" })
        assertNull(scope.call(Marker::class.java.getDeclaredMethod("mark", Any::class.java), 1) { error("marked") })
    }

    private class Message(private val own: Boolean) { fun getExt(): Map<String, String>? = null; fun isSelf() = own }

    @Test fun ownMessagesInAnotherBubble() {
        val ext = method("getExt", Message::class.java)
        val scope = FakeScope(mapOf(ChatQueries.MessageExtras to ext, ChatQueries.MessageIsOwn to method("isSelf", Message::class.java))).install(CustomBubble)
        fun bubble(own: Boolean, extras: Map<String, String>): String? = @Suppress("UNCHECKED_CAST") (scope.call(ext, receiver = Message(own)) { extras } as Map<String, String>)["a:chat_bubble"]
        assertEquals("nothing chosen", "old", bubble(true, hashMapOf("a:chat_bubble" to "old")))
        scope.values[CustomBubble.bubble] = " 12 "
        assertEquals("""{"bubble_id":"12","bubble_source":"0"}""", bubble(true, hashMapOf("a:chat_bubble" to "old")))
        assertEquals("old", bubble(false, hashMapOf("a:chat_bubble" to "old")))
        assertEquals("old", bubble(true, Collections.unmodifiableMap(hashMapOf("a:chat_bubble" to "old"))))
        assertNull("without a bubble it stays so", bubble(true, hashMapOf()))
        scope.values[CustomBubble.bubble] = "1x"
        assertEquals("old", bubble(true, hashMapOf("a:chat_bubble" to "old")))
        assertNull(scope.call(ext, receiver = Message(true)) { null })
    }

    @Test fun douyinCopiesTheLinkWhenThisCannot() {
        val scope = FakeScope(mapOf(ShareQueries.CopyLink to method("copy"))).install(CleanLink)
        val clipboardMissing = ContextWrapper(null)
        for ((context, link) in listOf(null to "https://v.douyin.com/a", clipboardMissing to "https://v.douyin.com/a", clipboardMissing to " ", clipboardMissing to null)) {
            var ran = false
            scope.call(method("copy"), null, context, link, null) { ran = true; null }
            assertEquals("$context $link", true, ran)
        }
    }

    private class Chat(private val id: String) { fun getId() = id }
    private class Streak { @JvmField var LIZLLL = 3; @JvmField var LJ: String? = "3"; @JvmField var LJFF: String? = null }

    @Test fun daysOfAStreak() {
        val show = method("streak")
        val scope = FakeScope(mapOf(ChatQueries.ShowStreak to show)).install(CustomStreakDays)
        fun shown(id: String) = Streak().also { scope.passed(show, null, Chat(id), it) }.let { listOf(it.LIZLLL, it.LJ, it.LJFF) }
        assertEquals(listOf(3, "3", null), shown("a"))
        scope.values[CustomStreakDays.days] = mapOf("a" to 100)
        assertEquals(listOf(100, "100", "100"), shown("a"))
        assertEquals(listOf(3, "3", null), shown("b"))
        scope.values[CustomStreakDays.days] = mapOf("a" to 100, "*" to 7)
        assertEquals(listOf(7, "7", "7"), shown("b"))
        assertEquals("its own number goes first", listOf(100, "100", "100"), shown("a"))
        scope.passed(show, null, null, null)
    }
}
