package io.github.nuke.oss.capability.spec.contact

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Range
import io.github.nuke.oss.capability.Risk
import io.github.nuke.oss.capability.Size
import io.github.nuke.oss.capability.model.Friend

@CapabilitySpec(id = "contact.list_friends", risk = Risk.READ, summary = "List the user's friends: people who follow the user and are followed back.")
object ListFriends : Capability<ListFriends.Request, ListFriends.Response> {
    @Model
    data class Request(
        @Doc("Only friends with this in their name or nickname; case does not matter.") @Size(max = 64) val name: String = "",
        @Range(min = 0) val offset: Int = 0,
        @Range(min = 1, max = 500) val limit: Int = 200,
    )

    @Model
    data class Response(
        val friends: List<Friend>,
        @Doc("Number of all friends that match.") val total: Int,
    )
}
