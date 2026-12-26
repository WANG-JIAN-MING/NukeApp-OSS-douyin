package io.github.nuke.oss.capability.model

import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Size

@Model
data class Peer(
    @Doc("Conversation type.") val type: PeerType,
    @Doc("The friend's user id, or the group's conversation id.") @Size(min = 1, max = 128) val id: String,
)

enum class PeerType { FRIEND, GROUP }
