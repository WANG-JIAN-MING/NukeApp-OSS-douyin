package io.github.nuke.oss.assembly

import io.github.nuke.oss.capability.Audience
import io.github.nuke.oss.mcp.McpTool
import io.github.nuke.oss.mcp.Scope
import io.github.nuke.oss.mcp.Token
import io.github.nuke.oss.mcp.ToolProvider
import io.github.nuke.oss.mcp.ToolResult
import io.github.nuke.oss.ui.bridge.BridgeError
import org.json.JSONObject

/** The management endpoints as tools, for tokens with the admin scope (docs/09 section 8). */
internal class ModuleTools(private val endpoints: Map<String, Endpoint>) : ToolProvider {
    override fun tools(token: Token): List<McpTool> {
        if (Scope.ADMIN !in token.spec.scopes) return emptyList()
        return endpoints.filter { (id, e) -> e.audience != Audience.UI_ONLY && id !in token.spec.deny }.map { (id, e) ->
            McpTool(id.replace('.', '_'), null, e.summary, JSONObject(e.input), null, !e.write, false) { call(id, e, it) }
        }
    }

    private fun call(id: String, endpoint: Endpoint, input: JSONObject): ToolResult = try {
        ToolResult(endpoint.call(id, input), false)
    } catch (e: BridgeError) {
        ToolResult(JSONObject().put("code", e.code).put("message", e.message).put("retryable", false), true)
    }
}
