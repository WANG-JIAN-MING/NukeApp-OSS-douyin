package io.github.nuke.oss.capability.spec.message

import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Event
import io.github.nuke.oss.capability.EventSpec
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Risk
import io.github.nuke.oss.capability.model.Element
import io.github.nuke.oss.capability.model.Peer

@EventSpec(id = "message.received", risk = Risk.READ, summary = "A new message arrived that is not older than ten minutes.")
object MessageReceived : Event<MessageReceived.Payload> {
    @Model
    data class Payload(
        val peer: Peer,
        val senderUid: String,
        val msgId: String,
        @Doc("Seconds since the epoch.") val time: Long,
        val content: Element,
    )
}
