package io.github.nuke.oss.feature.common

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.model.Friend
import io.github.nuke.oss.capability.model.Group
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.capability.spec.contact.ListFriends
import io.github.nuke.oss.capability.spec.group.ListGroups
import io.github.nuke.oss.feature.api.FeatureScope

private const val PAGE = 500

/** All friends, on the main thread; needs [ListFriends]. */
internal fun FeatureScope.allFriends(onResult: (CapResult<List<Friend>>) -> Unit) = background {
    val friends = friendsNow()
    post { onResult(friends) }
}

/** All group chats, on the main thread; needs [ListGroups]. */
internal fun FeatureScope.allGroups(onResult: (CapResult<List<Group>>) -> Unit) = background {
    val groups = allPages(ListGroups, { ListGroups.Request(offset = it, limit = PAGE) }) { it.groups }
    post { onResult(groups) }
}

/** Not on the main thread. */
internal fun FeatureScope.friendsNow(): CapResult<List<Friend>> = allPages(ListFriends, { ListFriends.Request(offset = it, limit = PAGE) }) { it.friends }

private fun <Q : Any, R : Any, T> FeatureScope.allPages(capability: Capability<Q, R>, page: (Int) -> Q, itemsOf: (R) -> List<T>): CapResult<List<T>> {
    val found = ArrayList<T>()
    while (true) {
        val items = when (val result = caps.newCall(capability, page(found.size)).execute()) {
            is CapResult.Ok -> itemsOf(result.value)
            is CapResult.Err -> return result
        }
        found += items
        if (items.size < PAGE) return CapResult.Ok(found)
    }
}

/** The user id of who is logged in, or null; needs [GetAccount]. Not on the main thread. */
internal fun FeatureScope.accountNow(): String? = (caps.newCall(GetAccount, Unit).execute() as? CapResult.Ok)?.value?.uid

/** The user id of the friend in the private conversation [id]; null when it is not one of [account]. */
internal fun friendOf(id: String, account: String): String? = id.split(':').takeIf { it.size == 4 }?.drop(2)?.singleOrNull { it != account }

/** The names of friends by the id of the conversation, for what the user reads. Not on the main thread. */
internal fun FeatureScope.friendNames(): Map<String, String> = (friendsNow() as? CapResult.Ok)?.value.orEmpty().associate { it.peer.id to it.name }
