package io.github.nuke.oss.assembly

import io.github.nuke.oss.capability.client.Caller
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.client.DynamicCapabilityClient
import io.github.nuke.oss.ui.bridge.BridgeError
import org.json.JSONObject

/** The user's friends and groups, for the settings page to choose from. Blocks. */
internal class PeerBook(private val client: DynamicCapabilityClient) {
    fun read(): List<Map<String, Any?>> = all("contact.list_friends", "friends", group = false) + all("group.list", "groups", group = true)

    private fun all(capability: String, field: String, group: Boolean): List<Map<String, Any?>> {
        val found = LinkedHashMap<String, Map<String, Any?>>()
        var offset = 0
        while (true) {
            val answer = when (val result = client.callJson(capability, JSONObject().put("offset", offset).put("limit", PAGE), Caller.WebUi).execute()) {
                is CapResult.Ok -> result.value
                is CapResult.Err -> throw BridgeError(result.error.code.name, result.error.message)
            }
            val page = answer.getJSONArray(field)
            for (index in 0 until page.length()) {
                val entry = page.getJSONObject(index)
                val id = entry.getJSONObject("peer").getString("id")
                found[id] = mapOf("id" to id, "name" to entry.getString("name"), "group" to group, "streakDays" to entry.optInt("streakDays"))
            }
            offset += page.length()
            if (page.length() == 0 || offset >= answer.getInt("total")) return found.values.toList()
        }
    }

    private companion object {
        const val PAGE = 500
    }
}
