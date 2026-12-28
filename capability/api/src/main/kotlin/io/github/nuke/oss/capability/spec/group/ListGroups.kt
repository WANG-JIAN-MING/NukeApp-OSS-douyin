package io.github.nuke.oss.capability.spec.group

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Range
import io.github.nuke.oss.capability.Risk
import io.github.nuke.oss.capability.Size
import io.github.nuke.oss.capability.model.Group

@CapabilitySpec(id = "group.list", risk = Risk.READ, summary = "List the group chats that the user is in.")
object ListGroups : Capability<ListGroups.Request, ListGroups.Response> {
    @Model
    data class Request(
        @Doc("Only groups with this in their name; case does not matter.") @Size(max = 64) val name: String = "",
        @Range(min = 0) val offset: Int = 0,
        @Range(min = 1, max = 500) val limit: Int = 200,
    )

    @Model
    data class Response(
        val groups: List<Group>,
        @Doc("Number of all groups that match.") val total: Int,
    )
}
