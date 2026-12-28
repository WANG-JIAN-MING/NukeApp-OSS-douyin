package io.github.nuke.oss.capability.spec.message

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Risk
import io.github.nuke.oss.capability.model.Element
import io.github.nuke.oss.capability.model.Peer

/** The time is for uploading a picture; a text takes a moment. */
@CapabilitySpec(
    id = "message.send", risk = Risk.WRITE, timeoutMs = 60_000,
    summary = "Send a text or a picture to a friend or a group. After a TIMEOUT the message may have been sent; look before sending it again.",
)
object SendMessage : Capability<SendMessage.Request, SendMessage.Response> {
    @Model
    data class Request(
        @Doc("Target conversation.") val peer: Peer,
        val content: Element,
    )

    @Model
    data class Response(
        @Doc("Message id assigned by Douyin; null when it did not tell.") val msgId: String?,
        @Doc("The server's codes for the message. Others than 0 mean that it was taken but may not reach everybody.") val codes: List<String>,
    )
}
