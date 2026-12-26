package io.github.nuke.oss.capability.impl

import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.ContactQueries

/** Friends and private conversations of account 5. A conversation in [stored] is only in the database. */
@Suppress("unused", "UNUSED_PARAMETER") // Read by name.
class FakeChats(vararg val friends: Pair<String, Int>) {
    val loaded = friends.map { (uid, _) -> Conversation("0:1:5:$uid", uid.toLong() * 100) }.toMutableList()
    val stored = mutableListOf<Conversation>()

    /** Ids that the database never answers for. */
    val silent = mutableSetOf<String>()
    var marked = 0
    var uid = 5L

    init {
        current = this
    }

    val queries: Map<out Query, Any> = mapOf(
        ContactQueries.ImService to methodOf(Host::class.java, "im"),
        ContactQueries.ConversationModel to methodOf(Host::class.java, "model"),
        ContactQueries.Friends to methodOf(Contacts::class.java, "getAllFriends"),
        ContactQueries.SingleConversationId to methodOf(Host::class.java, "conversation"),
        ContactQueries.StreakDays to methodOf(Streak::class.java, "days"),
    )

    class Conversation(private val id: String, private val short: Long, private val single: Boolean = true, private val deleted: Int = 0, private val member: Boolean = true) {
        fun getConversationId() = id
        fun getConversationShortId() = short
        fun getConversationType() = 1
        fun isSingleChat() = single
        fun isGroupChat() = !single
        fun isMember() = member
        fun isDissolved() = false
        fun getCoreInfo(): Any? = null
        fun getDeleted() = deleted
    }

    class User(private val uid: String) {
        fun getUid() = uid
        fun getNickname() = "n$uid"
    }

    class Contacts {
        fun getAllFriends(scene: String) = current.friends.map { User(it.first) }
    }

    class Im {
        fun getContactService() = Contacts()
    }

    class Streak {
        fun days(conversation: String) = current.friends.first { conversation.endsWith(":${it.first}") }.second

        companion object {
            @JvmField val INSTANCE = Streak()
        }
    }

    interface Listener {
        fun onSuccess(found: Conversation?)
        fun onFailure(error: Any?)
    }

    class Model {
        fun getUid() = current.uid
        fun getAllConversationSync() = current.loaded
        fun getGroupConversationList(a: Long, b: Long, c: Long, d: Int, e: Int, f: Boolean) = emptyList<Conversation>()
        fun getConversation(id: String) = current.loaded.firstOrNull { it.getConversationId() == id }
        fun getConversationAsync(id: String, listener: Listener) {
            if (id in current.silent) return
            val found = current.stored.firstOrNull { it.getConversationId() == id }
            if (found == null) listener.onFailure(null) else listener.onSuccess(found)
        }

        fun markAllConversationRead() {
            current.marked++
        }
    }

    object Host {
        @JvmStatic fun im() = Im()
        @JvmStatic fun model() = Model()
        @JvmStatic fun conversation(uid: String) = "0:1:5:$uid"
    }

    private companion object {
        lateinit var current: FakeChats
    }
}
