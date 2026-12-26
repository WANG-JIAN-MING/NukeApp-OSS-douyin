package io.github.nuke.oss.capability.impl.contact

import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.host.service.ImageUrls
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.ContactQueries
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/** Reads friends and conversations from Douyin's memory and database. Any thread but the main one. */
internal class ContactReader(private val queries: QueryResults) {
    class HostFriend(val uid: String, val conversationId: String, val name: String, val nickname: String, val avatarUrl: String?, val streakDays: Int?)
    class HostGroup(val conversationId: String, val name: String, val avatarUrl: String?)

    /** Null while the contacts are not loaded. */
    fun friends(): List<HostFriend>? {
        val find = queries.method(ContactQueries.Friends)
        val im = invoke(queries.method(ContactQueries.ImService)) ?: return null
        // Declared twice with different types; one of the two is a stand-in that knows no friends.
        val service = im.javaClass.methods.filter { it.name == "getContactService" && it.parameterCount == 0 }
            .firstNotNullOfOrNull { method -> invoke(method, im)?.takeIf(find.declaringClass::isInstance) } ?: return null
        val users = invoke(find, service, "nuke") as? List<*> ?: return null
        val streak = streakReader()
        return copy(users).mapNotNull { user ->
            val uid = user?.let { Members.call(it, "getUid") as? String }?.takeIf { (it.toLongOrNull() ?: 0) > 0 } ?: return@mapNotNull null
            val conversation = (invoke(queries.method(ContactQueries.SingleConversationId), null, uid) as? String)?.ifBlank { null } ?: return@mapNotNull null
            val names = NAMES.mapNotNull { (Members.callOrNull(user, it) as? String)?.ifBlank { null } }
            val nickname = (Members.callOrNull(user, "getNickname") as? String).orEmpty()
            HostFriend(uid, conversation, names.firstOrNull() ?: uid, nickname, Avatars.of(user), streak(conversation)?.takeIf { it >= 0 })
        }.distinctBy { it.uid }
    }

    /** Null while the conversations are not loaded. */
    fun groups(account: String): List<HostGroup>? {
        val model = model(account) ?: return null
        // No bounds and no limit give every group in the database.
        val stored = Members.call(model, "getGroupConversationList", 0L, 0L, 0L, 0, 0, false) as? List<*> ?: return null
        val byId = LinkedHashMap<String, Any>()
        // What is loaded is newer than its row in the database, so it wins.
        for (conversation in copy(stored) + (loaded(model) ?: return null)) {
            val id = conversation?.let { Members.call(it, "getConversationId") as? String }?.ifBlank { null } ?: continue
            byId[id] = conversation
        }
        return byId.filterValues(::isMine).map { (id, conversation) ->
            val core = Members.call(conversation, "getCoreInfo")
            HostGroup(id, core?.let { Members.call(it, "getName") as? String }?.ifBlank { null } ?: id, core?.let { ImageUrls.downloadable(Members.call(it, "getIcon")) })
        }
    }

    /** Douyin's list of conversations; null while there is none for [account]. */
    fun model(account: String): Any? =
        invoke(queries.method(ContactQueries.ConversationModel))?.takeIf { model -> Members.callOrNull(model, "getUid")?.let { it.toString() == account } != false }

    /** The conversations that Douyin has in memory. */
    fun loaded(model: Any): List<Any?>? = (Members.call(model, "getAllConversationSync") as? List<*>)?.let(::copy)

    /** Douyin may change its list on another thread; toArray takes it as it is at one moment. */
    private fun copy(list: List<Any?>): List<Any?> = list.toTypedArray().asList()

    private fun isMine(conversation: Any): Boolean = Members.call(conversation, "isGroupChat") == true && Members.call(conversation, "isMember") == true &&
        Members.call(conversation, "isDissolved") == false && Members.call(conversation, "getDeleted") == 0

    /** Friends are worth having without their days. */
    private fun streakReader(): (conversationId: String) -> Int? {
        if (!queries.isAvailable(ContactQueries.StreakDays)) return { null }
        val days = queries.method(ContactQueries.StreakDays)
        val holder = days.declaringClass.declaredFields.singleOrNull { Modifier.isStatic(it.modifiers) && it.type == days.declaringClass }
            ?: return { null }
        val service = holder.apply { isAccessible = true }.get(null) ?: return { null }
        return { invoke(days, service, it) as? Int }
    }

    private fun invoke(method: Method, owner: Any? = null, vararg arguments: Any?): Any? = try {
        method.apply { isAccessible = true }.invoke(owner, *arguments)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }

    private companion object {
        /** The user's own name for the friend comes first. */
        val NAMES = listOf("getRemarkName", "getDisplayName", "getNickname")
    }
}
