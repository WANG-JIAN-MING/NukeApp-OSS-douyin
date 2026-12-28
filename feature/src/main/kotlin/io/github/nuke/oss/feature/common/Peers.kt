package io.github.nuke.oss.feature.common

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.client.CallOptions
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.model.Friend
import io.github.nuke.oss.capability.model.Group
import io.github.nuke.oss.capability.spec.contact.ListFriends
import io.github.nuke.oss.capability.spec.group.ListGroups
import io.github.nuke.oss.feature.api.FeatureScope

private const val PAGE = 500

/** All friends, on the main thread; needs [ListFriends]. */
internal fun FeatureScope.allFriends(onResult: (CapResult<List<Friend>>) -> Unit) =
    allPages(ListFriends, { ListFriends.Request(offset = it, limit = PAGE) }, { it.friends }, onResult)

/** All group chats, on the main thread; needs [ListGroups]. */
internal fun FeatureScope.allGroups(onResult: (CapResult<List<Group>>) -> Unit) =
    allPages(ListGroups, { ListGroups.Request(offset = it, limit = PAGE) }, { it.groups }, onResult)

private fun <Q : Any, R : Any, T> FeatureScope.allPages(capability: Capability<Q, R>, page: (Int) -> Q, itemsOf: (R) -> List<T>, onResult: (CapResult<List<T>>) -> Unit) {
    fun go(found: List<T>) {
        caps.newCall(capability, page(found.size), CallOptions(callbackOnMain = true)).enqueue { result ->
            if (result !is CapResult.Ok) return@enqueue onResult(result as CapResult.Err)
            val items = itemsOf(result.value)
            if (items.size == PAGE) go(found + items) else onResult(CapResult.Ok(found + items))
        }
    }
    go(emptyList())
}
