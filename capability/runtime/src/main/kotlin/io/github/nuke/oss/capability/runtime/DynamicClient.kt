package io.github.nuke.oss.capability.runtime

import io.github.nuke.oss.capability.Contract
import io.github.nuke.oss.capability.client.Call
import io.github.nuke.oss.capability.client.CallOptions
import io.github.nuke.oss.capability.client.Caller
import io.github.nuke.oss.capability.client.CapError
import io.github.nuke.oss.capability.client.CapabilityException
import io.github.nuke.oss.capability.client.CapabilityInfo
import io.github.nuke.oss.capability.client.DynamicCapabilityClient
import io.github.nuke.oss.capability.client.ErrorCode
import org.json.JSONObject

/** Decodes the input, makes the typed call and encodes its answer (docs/05 section 10). */
internal class DynamicClient(
    private val runtime: CapabilityRuntime,
    private val contracts: Map<String, Contract<*, *>>,
    private val permissions: Permissions,
    private val mcpMayTouch: (Caller.Mcp, Contract<*, *>, JSONObject) -> Boolean,
) : DynamicCapabilityClient {
    // Features and handlers use typed clients. Nothing is declared here, so posing as one leads nowhere.
    private val declared = emptySet<String>()

    override fun describe(caller: Caller): List<CapabilityInfo> = contracts.values.filter { permissions.allows(it, caller, declared) }.map {
        val reasons = runtime.lockReasons(it.id)
        CapabilityInfo(it.id, it.risk, it.audience, it.summary, it.inputSchema, it.outputSchema, reasons.isEmpty(), reasons)
    }

    override fun callJson(id: String, input: JSONObject, caller: Caller, options: CallOptions): Call<JSONObject> {
        val contract = contracts[id] ?: return runtime.failed(caller, options, CapError(ErrorCode.UNAVAILABLE, "There is no such capability"))
        return call(contract, input, caller, options)
    }

    private fun <Q : Any, R : Any> call(contract: Contract<Q, R>, input: JSONObject, caller: Caller, options: CallOptions): Call<JSONObject> =
        runtime.call(contract, caller, declared, options, {
            // Decoded first: the check relies on the shape that the schema describes.
            val request = contract.request.decode(input, "$")
            if (caller is Caller.Mcp && !mcpMayTouch(caller, contract, input)) {
                throw CapabilityException(CapError(ErrorCode.FORBIDDEN, "The token does not reach this conversation"))
            }
            request
        }, { contract.response.encode(it) as JSONObject })
}
