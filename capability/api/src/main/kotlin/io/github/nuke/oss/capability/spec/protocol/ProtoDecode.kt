package io.github.nuke.oss.capability.spec.protocol

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Risk
import org.json.JSONObject

@CapabilitySpec(id = "protocol.proto_decode", risk = Risk.READ, summary = "Decode protobuf bytes without a schema; field numbers are the keys.")
object ProtoDecode : Capability<ProtoDecode.Request, ProtoDecode.Response> {
    /** STRICT leaves strings and nested messages as bytes; LENIENT guesses them. */
    enum class Mode { STRICT, LENIENT }

    @Model
    data class Request(
        @Doc("The message.") val bytes: ByteArray,
        @Doc("STRICT keeps strings and nested messages as bytes, so that encoding gives the same values; LENIENT guesses them.") val mode: Mode = Mode.LENIENT,
    )

    @Model
    data class Response(@Doc("The message by field number.") val message: JSONObject)
}
