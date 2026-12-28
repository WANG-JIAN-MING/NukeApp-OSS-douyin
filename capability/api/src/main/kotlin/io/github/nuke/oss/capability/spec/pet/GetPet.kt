package io.github.nuke.oss.capability.spec.pet

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Risk
import io.github.nuke.oss.capability.model.Peer

@CapabilitySpec(id = "pet.get", risk = Risk.READ, timeoutMs = 40_000, summary = "Tell what the pet shared with a friend has to eat, and which foods there are.")
object GetPet : Capability<GetPet.Request, GetPet.Response> {
    @Model
    data class Request(@Doc("The conversation with the friend.") val peer: Peer)

    @Model
    data class Food(
        val id: String,
        val name: String,
        @Doc("0 for free food.") val price: Long,
    )

    @Model
    data class Response(
        @Doc("Names the time since the user's last feeding; pass it to pet.feed.") val cycle: String,
        @Doc("End of the user's own food in milliseconds since the epoch, also when it is over; null when there is none.") val fedUntil: Long?,
        @Doc("The server's time in milliseconds since the epoch.") val serverTime: Long,
        @Doc("The user's own food; null when there is none.") val foodId: String?,
        val foods: List<Food>,
    )
}
