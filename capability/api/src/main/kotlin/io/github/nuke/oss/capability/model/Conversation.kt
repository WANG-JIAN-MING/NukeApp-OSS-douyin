package io.github.nuke.oss.capability.model

import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Size
import io.github.nuke.oss.capability.Variant

@Model
data class Peer(
    @Doc("Conversation type.") val type: PeerType,
    @Doc("Douyin's conversation id, as the lists of friends and groups give it.") @Size(min = 1, max = 128) val id: String,
)

enum class PeerType { FRIEND, GROUP }

/** What a message has in it; a message of Douyin has one thing. */
@Model
sealed interface Element {
    @Variant("text")
    data class Text(@Size(min = 1, max = 10_000) val text: String) : Element

    @Variant("image")
    data class Image(
        @Doc("Path of a JPEG or PNG file in shared storage. Give either this or data.") val path: String? = null,
        @Doc("The JPEG or PNG file itself, up to 5 MB.") val data: ByteArray? = null,
        @Doc("Send the file as it is instead of making it smaller.") val original: Boolean = false,
    ) : Element

    /** So that a receiver knows there was something. */
    @Variant("other")
    data class Other(@Doc("Douyin's number of the kind. Received only.") val kind: Int) : Element
}
