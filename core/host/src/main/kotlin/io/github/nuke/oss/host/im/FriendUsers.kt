package io.github.nuke.oss.host.im

import io.github.nuke.oss.host.reflect.Members
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/** Douyin's own objects for the user's friends. [imService] and [allFriends] are the queries ImService and Friends of ContactQueries. */
class FriendUsers(private val imService: Method, private val allFriends: Method) {
    /** The part of Douyin that knows chats; null while it starts. */
    fun service(): Any? = invoke(imService, null)

    /** Waits for the database. Null while the contacts are not loaded. */
    fun all(): List<Any>? {
        val im = service() ?: return null
        // Declared twice with different types; one of the two is a stand-in that knows no friends.
        val contacts = im.javaClass.methods.filter { it.name == "getContactService" && it.parameterCount == 0 }
            .firstNotNullOfOrNull { method -> invoke(method, im)?.takeIf(allFriends.declaringClass::isInstance) } ?: return null
        // Douyin may change its list on another thread; toArray takes it as it is at one moment.
        return (invoke(allFriends, contacts, "nuke") as? List<*> ?: return null).toTypedArray().filterNotNull()
    }

    private fun invoke(method: Method, owner: Any?, vararg arguments: Any?): Any? = try {
        method.apply { isAccessible = true }.invoke(owner, *arguments)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }

    companion object {
        /** The user id of one of them; null when it has none. */
        fun uidOf(user: Any): String? = (Members.call(user, "getUid") as? String)?.takeIf { (it.toLongOrNull() ?: 0) > 0 }
    }
}
