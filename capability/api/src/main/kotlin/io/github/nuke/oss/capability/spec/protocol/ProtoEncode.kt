package io.github.nuke.oss.capability.spec.protocol

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Risk
import org.json.JSONObject

@CapabilitySpec(id = "protocol.proto_encode", risk = Risk.READ, summary = "Encode a JSON object with field numbers as keys to protobuf.")
object ProtoEncode : Capability<ProtoEncode.Request, ProtoEncode.Response> {
    @Model
    data class Request(@Doc(ProtoText.MESSAGE) val message: JSONObject)

    @Model
    data class Response(val bytes: ByteArray)
}
