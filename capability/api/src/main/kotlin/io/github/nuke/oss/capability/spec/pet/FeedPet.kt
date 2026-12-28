package io.github.nuke.oss.capability.spec.pet

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Pattern
import io.github.nuke.oss.capability.Range
import io.github.nuke.oss.capability.Risk
import io.github.nuke.oss.capability.model.Peer

@CapabilitySpec(
    id = "pet.feed", risk = Risk.WRITE, timeoutMs = 60_000,
    summary = "Feed the pet shared with a friend once the user's own food is over. After a TIMEOUT the pet may have been fed; read it before feeding again.",
)
object FeedPet : Capability<FeedPet.Request, FeedPet.Response> {
    @Model
    data class Request(
        @Doc("The conversation with the friend.") val peer: Peer,
        @Doc("From pet.get. Nothing is fed when it has changed since.") val cycle: String,
        @Doc("Any free food when left out.") @Pattern("^[1-9][0-9]{0,18}\$") val foodId: String? = null,
        @Doc("What the food may cost at most; needs a foodId.") @Range(min = 0) val maxPrice: Long = 0,
    )

    @Model
    data class Response(
        @Doc("Whether Douyin shows the new food; if not, it took the request but the outcome is not certain.") val confirmed: Boolean,
        @Doc("End of the user's own food in milliseconds since the epoch.") val fedUntil: Long?,
    )
}
