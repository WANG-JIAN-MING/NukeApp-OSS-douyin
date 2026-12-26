package io.github.nuke.oss.capability.impl.contact

import io.github.nuke.oss.capability.impl.FakeContext
import io.github.nuke.oss.capability.impl.FakeHost
import io.github.nuke.oss.capability.impl.FakeQueries
import io.github.nuke.oss.capability.impl.RecordingReply
import io.github.nuke.oss.capability.impl.group.ListGroupsHandler
import io.github.nuke.oss.capability.impl.methodOf
import io.github.nuke.oss.capability.model.Friend
import io.github.nuke.oss.capability.model.Group
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.contact.ListFriends
import io.github.nuke.oss.capability.spec.group.ListGroups
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.ContactQueries
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@Suppress("unused", "PropertyName", "UNUSED_PARAMETER") // Read by name.
class ContactHandlersTest {
    class UrlModel(private val urls: List<String?>) {
        fun getUrlList() = urls
    }

    class User(private val uid: String?, private val remark: String?, private val display: String?, private val nickname: String?) {
        @JvmField var _avatarThumb: UrlModel? = null
        @JvmField var _avatarStr: String? = null
        fun getUid() = uid
        fun getRemarkName() = remark
        fun getDisplayName() = display
        fun getNickname() = nickname
    }

    class ContactService {
        fun getAllFriends(scene: String): List<User?>? = users
    }

    interface OldIm {
        fun getContactService(): Any
    }

    class Im : OldIm {
        override fun getContactService(): Any = "a stand-in"
    }

    class NewIm {
        fun getContactService() = ContactService()
    }

    class Streak {
        fun days(conversation: String) = if (conversation == "0:1:5:7") 12 else -1

        companion object {
            @JvmField val INSTANCE = Streak()
        }
    }

    class Core(private val name: String?, private val icon: String?) {
        fun getName() = name
        fun getIcon() = icon
    }

    class Conversation(
        private val id: String, private val core: Core?, private val group: Boolean = true, private val member: Boolean = true,
        private val dissolved: Boolean = false, private val deleted: Int = 0,
    ) {
        fun getConversationId() = id
        fun isGroupChat() = group
        fun isMember() = member
        fun isDissolved() = dissolved
        fun getDeleted() = deleted
        fun getCoreInfo() = core
    }

    class Model(private val uid: Long, private val stored: List<Conversation?>?, private val loaded: List<Conversation?>) {
        fun getUid() = uid
        fun getGroupConversationList(a: Long, b: Long, c: Long, d: Int, e: Int, f: Boolean) = stored
        fun getAllConversationSync() = loaded
    }

    object Host {
        @JvmStatic fun im() = im
        @JvmStatic fun model() = model
        @JvmStatic fun conversation(uid: String) = if (uid == "9") null else "0:1:5:$uid"
    }

    private val host = FakeHost()
    private val all: Map<out Query, Any> = mapOf(
        ContactQueries.ImService to methodOf(Host::class.java, "im"),
        ContactQueries.ConversationModel to methodOf(Host::class.java, "model"),
        ContactQueries.Friends to methodOf(ContactService::class.java, "getAllFriends"),
        ContactQueries.SingleConversationId to methodOf(Host::class.java, "conversation"),
        ContactQueries.StreakDays to methodOf(Streak::class.java, "days"),
    )

    private fun friends(request: ListFriends.Request = ListFriends.Request(), queries: Map<out Query, Any> = all) =
        RecordingReply<ListFriends.Response>().also { ListFriendsHandler(host, FakeQueries(queries)).handle(FakeContext(), request, it) }

    private fun groups(request: ListGroups.Request = ListGroups.Request()) =
        RecordingReply<ListGroups.Response>().also { ListGroupsHandler(host, FakeQueries(all)).handle(FakeContext(), request, it) }

    @Before fun reset() {
        im = NewIm()
        model = null
        users = listOf(User("7", "Mum", "Mother", "m"), User("8", " ", null, "Ben"), null, User("7", "again", null, null), User("9", "x", null, null), User("bad", "y", null, null))
    }

    private fun friend(uid: String, name: String, nickname: String, avatar: String? = null, days: Int? = null) = Friend(Peer(PeerType.FRIEND, "0:1:5:$uid"), uid, name, nickname, avatar, days)

    @Test fun friendsOnceEachWithTheUsersOwnNames() {
        users!![0]!!._avatarThumb = UrlModel(listOf("key", null, "//cdn/a"))
        users!![1]!!._avatarStr = """{"url_list":["https:\/\/cdn\/b"]}"""
        assertEquals(listOf(friend("7", "Mum", "m", "https://cdn/a", 12), friend("8", "Ben", "Ben", "https://cdn/b")), friends().value!!.friends)
    }

    @Test fun friendsByNameInPages() {
        assertEquals(listOf("8"), friends(ListFriends.Request(name = "bE")).value!!.friends.map { it.uid })
        assertEquals("nickname", listOf("7"), friends(ListFriends.Request(name = "M")).value!!.friends.map { it.uid })
        val page = friends(ListFriends.Request(offset = 1, limit = 1)).value!!
        assertEquals(listOf("8") to 2, page.friends.map { it.uid } to page.total)
        assertEquals(emptyList<Friend>() to 2, friends(ListFriends.Request(offset = 5)).value!!.let { it.friends to it.total })
    }

    @Test fun daysAreOptional() = assertEquals(listOf(null, null), friends(queries = all - ContactQueries.StreakDays).value!!.friends.map { it.streakDays })

    @Test fun friendsThatAreNotLoadedYet() {
        val later = listOf("NOT_READY true")
        im = Im()
        assertEquals("only a stand-in", later, friends().log)
        im = null
        assertEquals(later, friends().log)
        im = NewIm()
        users = null
        assertEquals(later, friends().log)
        host.im = null
        assertEquals(later, friends().log)
        assertEquals(later, groups().log)
    }

    @Test fun groupsThatTheUserIsStillIn() {
        val name = Core("Group", "//cdn/g")
        model = Model(
            5, listOf(Conversation("a", name), Conversation("left", name), Conversation("gone", name, dissolved = true), Conversation("cut", name, deleted = 1), null),
            listOf(Conversation("left", name, member = false), Conversation("friend", null, group = false), Conversation("b", Core(" ", null))),
        )
        val found = groups().value!!
        assertEquals(listOf(Group(Peer(PeerType.GROUP, "a"), "Group", "https://cdn/g"), Group(Peer(PeerType.GROUP, "b"), "b", null)), found.groups)
        assertEquals(1, groups(ListGroups.Request(name = "gro")).value!!.total)
    }

    @Test fun groupsOfAnotherAccountAreNotShown() {
        model = Model(6, emptyList(), emptyList())
        assertEquals(listOf("NOT_READY true"), groups().log)
        model = Model(5, null, emptyList())
        assertEquals(listOf("NOT_READY true"), groups().log)
    }

    companion object {
        private var im: Any? = null
        private var model: Any? = null
        private var users: List<User?>? = null
    }
}
