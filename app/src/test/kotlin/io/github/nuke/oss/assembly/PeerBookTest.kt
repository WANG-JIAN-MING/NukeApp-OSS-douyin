package io.github.nuke.oss.assembly

import io.github.nuke.oss.capability.client.Call
import io.github.nuke.oss.capability.client.CallOptions
import io.github.nuke.oss.capability.client.CapError
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.client.Caller
import io.github.nuke.oss.capability.client.CapabilityInfo
import io.github.nuke.oss.capability.client.DynamicCapabilityClient
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.ui.bridge.BridgeError
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PeerBookTest {
    private val answers = ArrayDeque<CapResult<JSONObject>>()
    private val asked = ArrayList<String>()
    private val book = PeerBook(object : DynamicCapabilityClient {
        override fun describe(caller: Caller): List<CapabilityInfo> = emptyList()
        override fun callJson(id: String, input: JSONObject, caller: Caller, options: CallOptions) = object : Call<JSONObject> {
            override fun execute(): CapResult<JSONObject> {
                asked += "$id ${input.getInt("offset")} ${caller == Caller.WebUi}"
                return answers.removeFirst()
            }
            override fun enqueue(callback: (CapResult<JSONObject>) -> Unit) = Unit
            override fun cancel() = Unit
        }
    })

    private fun page(field: String, total: Int, vararg ids: String) = CapResult.Ok(
        JSONObject().put("total", total).put(field, JSONArray(ids.map { JSONObject().put("peer", JSONObject().put("id", it)).put("name", "n$it").apply { if (it == "a") put("streakDays", 9) } })),
    )

    @Test fun readsEveryPageOfFriendsAndGroups() {
        answers += listOf(page("friends", 3, "a", "b"), page("friends", 3, "c"), page("groups", 1, "g"))
        assertEquals(
            listOf("a", "b", "c").map { mapOf("id" to it, "name" to "n$it", "group" to false, "streakDays" to if (it == "a") 9 else 0) } +
                mapOf("id" to "g", "name" to "ng", "group" to true, "streakDays" to 0),
            book.read(),
        )
        assertEquals(listOf("contact.list_friends 0 true", "contact.list_friends 2 true", "group.list 0 true"), asked)
    }

    @Test fun anEmptyPageEndsTheList() {
        answers += listOf(page("friends", 5), page("groups", 0))
        assertEquals(emptyList<Any>(), book.read())
    }

    @Test fun aRefusalReachesThePage() {
        answers += CapResult.Err(CapError(ErrorCode.NOT_READY, "later"))
        assertEquals("NOT_READY", assertThrows(BridgeError::class.java) { book.read() }.code)
    }
}
