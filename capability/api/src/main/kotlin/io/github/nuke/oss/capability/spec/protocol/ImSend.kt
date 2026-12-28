package io.github.nuke.oss.capability.spec.protocol

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Range
import io.github.nuke.oss.capability.Risk

@CapabilitySpec(
    id = "protocol.im_send", risk = Risk.DESTRUCTIVE, timeoutMs = 30_000,
    summary = "Send a request to Douyin's message servers as the current account. After a TIMEOUT the servers may have acted.",
)
object ImSend : Capability<ImSend.Request, ImSend.Response> {
    @Model
    data class Request(
        @Doc("Number of the command.") @Range(min = 1) val cmd: Int,
        @Doc("The protobuf message RequestBody, or only its part for the command if bodyTag is given; up to 4 MiB.") val body: ByteArray,
        @Doc("Field number of the command in RequestBody.") @Range(min = 1, max = 0x1FFFFFFF) val bodyTag: Int? = null,
        @Doc("Kind of the inbox; 1 holds the usual conversations.") @Range(min = 0) val inboxType: Int = 1,
    )

    @Model
    data class Response(
        @Doc("The servers' status, 0 for success; null when the answer has none.") val status: Int?,
        @Doc("The servers' words about a failure.") val error: String?,
        @Doc("The protobuf message Response.") val body: ByteArray,
    )
}
