package io.github.nuke.oss.assembly

import io.github.nuke.oss.capability.Audience
import io.github.nuke.oss.capability.client.Caller
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.feature.api.FeatureDescriptor
import io.github.nuke.oss.feature.api.runtime.FeatureManager
import io.github.nuke.oss.feature.api.runtime.FeatureStatus
import io.github.nuke.oss.feature.api.runtime.OptionValues
import io.github.nuke.oss.host.storage.BootGuard
import io.github.nuke.oss.host.storage.ConfigStore
import io.github.nuke.oss.host.storage.FailureStore
import io.github.nuke.oss.host.storage.RecordBook
import io.github.nuke.oss.query.QuerySession
import io.github.nuke.oss.query.QueryStatus
import io.github.nuke.oss.query.ScanState
import io.github.nuke.oss.runtime.config.FeatureSettings
import io.github.nuke.oss.runtime.config.ModuleConfig
import io.github.nuke.oss.runtime.diagnostics.FailureRecord
import io.github.nuke.oss.runtime.diagnostics.FailureRecorder
import io.github.nuke.oss.runtime.diagnostics.LockReason
import io.github.nuke.oss.runtime.diagnostics.OwnerType
import io.github.nuke.oss.runtime.log.Log
import io.github.nuke.oss.ui.bridge.BridgeError
import org.json.JSONArray
import org.json.JSONObject

/**
 * The module.* management endpoints (docs/05 section 1). Calls block and must not come from the main thread; [onMain]
 * runs its argument there and waits, after the config listeners that were posted before it.
 */
internal class ManagementEndpoints(
    private val features: FeatureManager,
    private val config: ConfigStore,
    private val failures: FailureStore,
    private val recorder: FailureRecorder,
    private val boot: BootGuard,
    private val safeMode: Boolean,
    private val info: Map<String, Any?>,
    private val onMain: (() -> Unit) -> Unit,
    private val queries: QuerySession,
    private val capabilities: CapabilityHost,
    private val mcp: McpHost,
    private val account: () -> Map<String, Any?>,
    private val peers: () -> List<Map<String, Any?>>,
    /** What a feature, by its id, did on its own. */
    private val records: (id: String) -> RecordBook,
    private val rescan: () -> Unit,
) {
    private val import = ConfigImport(features)

    val endpoints: Map<String, Endpoint> = mapOf(
        "module.info.get" to read("Version of the module, Douyin and the framework.") { info + mapOf("safeMode" to safeMode) },
        // Not for MCP clients, whose tokens may not cover who the user is.
        "module.account.get" to own(write = false) { account() },
        "module.peers.list" to own(write = false) { mapOf("peers" to peers()) },
        "module.features.list" to read("Lists the features with their state and options.") { mapOf("features" to features.descriptors.filterNot { it.system }.map(::describe)) },
        // They name friends, so they are not for MCP clients.
        "module.features.records" to own(write = false) { input ->
            mapOf("records" to records(userFeature(input).id).all().map { mapOf("id" to it.id, "time" to it.time, "title" to it.title, "outcome" to it.outcome.name, "detail" to it.detail) })
        },
        "module.features.set" to write("Switches a feature on or off.", """{"type":"object","properties":{"id":{"type":"string"},"enabled":{"type":"boolean"}},"required":["id","enabled"],"additionalProperties":false}""", run = ::setFeature),
        "module.options.set" to write("Sets an option of a feature; module_features_list shows what it takes.", """{"type":"object","properties":{"id":{"type":"string"},"key":{"type":"string"},"value":{}},"required":["id","key","value"],"additionalProperties":false}""", run = ::setOption),
        "module.settings.get" to read("Returns the module's settings.") { settings() },
        "module.settings.set" to write("Changes the module's settings.", """{"type":"object","properties":{"language":{"type":"string"},"developerMode":{"type":"boolean"},"haptics":{"type":"boolean"}},"required":[],"additionalProperties":false}""", run = ::setSettings),
        "module.config.export" to read("Returns the configuration as text.") { mapOf("text" to import.export(config.current)) },
        "module.config.import" to write("Replaces features and settings by an exported configuration.", """{"type":"object","properties":{"text":{"type":"string"}},"required":["text"],"additionalProperties":false}""") { input ->
            val imported = import.parse(input.required<String>("text"))
            config.update { import.merge(it, imported) }
            onMain {}
            emptyMap()
        },
        "module.diagnostics.get" to read("Lists recorded failures with stack traces.") {
            mapOf(
                "failures" to failures.all().map(::describe),
                "safeMode" to safeMode,
                "safeModeNextStart" to boot.peek().safeMode,
            )
        },
        "module.diagnostics.report" to read("Returns a report without personal data.") { report() },
        "module.failures.clear" to write("Clears failure records, which puts what they locked back into service.", """{"type":"object","properties":{"ownerType":{"type":"string","enum":["FEATURE","CAPABILITY","EVENT","QUERY","SYSTEM"]},"ownerId":{"type":"string"}},"required":[],"additionalProperties":false}""", run = ::clearFailures),
        "module.data.clear" to own(write = true) {
            // First, so that no token outlives a failure of the rest.
            mcp.reset()
            config.clear()
            failures.clear()
            features.descriptors.forEach { records(it.id).clear() }
            recorder.forget()
            boot.setSafeMode(false)
            onMain {
                capabilities.unlock(null)
                features.unlock(null)
            }
            rescan()
            emptyMap()
        },
        "module.queries.get" to read("Tells which code of Douyin was found.") { queries() },
        "module.capabilities.list" to read("Lists capabilities and events with the reasons why some do not work.") { mapOf("capabilities" to capabilities()) },
        "module.queries.rescan" to write("Searches Douyin's code again.") {
            rescan()
            emptyMap()
        },
        "module.safe_mode.set" to write("Switches safe mode for the next start of Douyin.", """{"type":"object","properties":{"on":{"type":"boolean"}},"required":["on"],"additionalProperties":false}""") { input ->
            val on = input.required<Boolean>("on")
            boot.setSafeMode(on)
            mapOf("safeModeNextStart" to on, "restartRequired" to (on != safeMode))
        },
    ) + mcp.endpoints

    fun list(): JSONArray = JSONArray().also { array ->
        endpoints.forEach { (id, e) -> array.put(JSONObject().put("id", id).put("effect", if (e.write) "WRITE" else "READ")) }
    }

    /** Blocks. */
    fun call(id: String, input: JSONObject): JSONObject {
        endpoints[id]?.let { return it.call(id, input) }
        if (capabilities.ownerType(id) == null) throw BridgeError("NOT_FOUND", "Unknown endpoint: $id")
        // The page may use what other callers may; docs/10 section 5.
        return when (val result = capabilities.dynamic.callJson(id, input, Caller.WebUi).execute()) {
            is CapResult.Ok -> result.value
            is CapResult.Err -> throw BridgeError(result.error.code.name, result.error.message)
        }
    }

    private fun setFeature(input: JSONObject): Map<String, Any?> {
        val d = userFeature(input)
        val enabled = input.required<Boolean>("enabled")
        updateFeature(d.id) { it.copy(enabled = enabled) }
        return describe(d)
    }

    private fun setOption(input: JSONObject): Map<String, Any?> {
        val d = userFeature(input)
        val key = input.required<String>("key")
        val option = features.options(d.id).firstOrNull { it.first.key == key }?.second
            ?: throw BridgeError("NOT_FOUND", "Unknown option: ${d.id}.$key")
        val value = OptionValues.toJson(option, OptionValues.parse(option, plain(input.opt("value"))))
        // config.json reads integers back as Long.
        updateFeature(d.id) { it.copy(options = it.options + (key to if (value is Int) value.toLong() else value)) }
        return describe(d)
    }

    private fun updateFeature(id: String, change: (FeatureSettings) -> FeatureSettings) {
        config.update { it.copy(features = it.features + (id to change(it.features[id] ?: FeatureSettings()))) }
        onMain {}
    }

    private fun userFeature(input: JSONObject): FeatureDescriptor {
        val id = input.required<String>("id")
        val d = features.descriptors.firstOrNull { it.id == id } ?: throw BridgeError("NOT_FOUND", "Unknown feature: $id")
        if (d.system) throw BridgeError("FORBIDDEN", "System features cannot be changed: $id")
        return d
    }

    private fun settings(): Map<String, Any?> = config.current.let {
        mapOf(
            "language" to it.language.key,
            "developerMode" to (it.global[ConfigImport.DEVELOPER_MODE_KEY] == true),
            "haptics" to (it.global[ConfigImport.HAPTICS_KEY] == true),
        )
    }

    private fun setSettings(input: JSONObject): Map<String, Any?> {
        val changes = buildMap<String, Any?> {
            if (input.has("language")) put(ModuleConfig.LANGUAGE_KEY, ConfigImport.language(input.opt("language")).key)
            if (input.has("developerMode")) put(ConfigImport.DEVELOPER_MODE_KEY, input.required<Boolean>("developerMode"))
            if (input.has("haptics")) put(ConfigImport.HAPTICS_KEY, input.required<Boolean>("haptics"))
        }
        if (changes.isNotEmpty()) {
            config.update { it.copy(global = it.global + changes) }
            onMain {}
        }
        return settings()
    }

    private fun clearFailures(input: JSONObject): Map<String, Any?> {
        val type = if (input.has("ownerType")) {
            val name = input.required<String>("ownerType")
            requireNotNull(OwnerType.entries.firstOrNull { it.name == name }) { "Unknown ownerType: $name" }
        } else {
            null
        }
        val id = if (input.has("ownerId")) input.required<String>("ownerId") else null
        failures.clear(type, id)
        recorder.forget(type, id)
        onMain {
            when (type) {
                null -> {
                    capabilities.unlock(id)
                    features.unlock(id)
                }
                OwnerType.FEATURE -> features.unlock(id)
                OwnerType.CAPABILITY, OwnerType.EVENT -> {
                    capabilities.unlock(id)
                    features.dependenciesChanged()
                }
                OwnerType.QUERY, OwnerType.SYSTEM -> Unit
            }
        }
        return emptyMap()
    }

    /** docs/11 section 6, as far as the layers exist: no option values, message contents or account numbers. */
    private fun report(): Map<String, Any?> = mapOf(
        "info" to info,
        "safeMode" to safeMode,
        "features" to features.descriptors.mapNotNull { d ->
            features.state(d.id).status.takeIf { it != FeatureStatus.AVAILABLE }?.let { mapOf("id" to d.id, "status" to it.name, "reasons" to features.state(d.id).reasons.map { r -> r.subjectId }) }
        },
        "queries" to queries().let { q ->
            val failed = (q["failed"] as List<*>).map { it as Map<*, *> }.map { mapOf("id" to it["id"], "status" to it["status"]) }
            val scan = (q["scan"] as Map<*, *>) + ("error" to (queries.state as? ScanState.Failed)?.error?.substringBefore(':'))
            q + mapOf("failed" to failed, "scan" to scan)
        },
        "capabilities" to capabilities().filter { it["available"] == false }.map { c ->
            mapOf("id" to c["id"], "pending" to c["pending"], "reasons" to (c["reasons"] as List<*>).map { (it as Map<*, *>)["subjectId"] })
        },
        "failures" to failures.all().map { describe(ReportPrivacy.clean(it)) },
        "mcp" to mcp.report(),
        "enabledFeatures" to features.descriptors.filter { !it.system && features.state(it.id).enabled }.map { it.id }.sorted(),
    )

    private fun describe(d: FeatureDescriptor): Map<String, Any?> {
        val stored = config.current.features[d.id]?.options.orEmpty()
        // Options first: a feature that cannot be created is locked by reading them.
        val options = features.options(d.id).map { (spec, option) ->
            OptionValues.schema(spec, option) + ("value" to OptionValues.toJson(option, OptionValues.read(option, stored, spec.key)))
        }
        val state = features.state(d.id)
        return mapOf(
            "id" to d.id,
            "category" to d.category.name.lowercase(),
            "hotToggle" to d.hotToggle,
            "status" to state.status.name,
            "enabled" to state.enabled,
            "installed" to state.installed,
            "restartRequired" to state.restartRequired,
            "options" to options,
            "hasRecords" to !records(d.id).isEmpty,
            "reasons" to state.reasons.map(::describe),
        )
    }

    /** Capabilities and events by id. */
    private fun capabilities(): List<Map<String, Any?>> =
        (capabilities.contracts.map { it.id to it.risk } + capabilities.events.map { it.id to it.risk }).sortedBy { it.first }.map { (id, risk) ->
            val state = capabilities.state(id)
            mapOf(
                "id" to id,
                "kind" to capabilities.ownerType(id)?.name,
                "risk" to risk.name,
                "available" to state.isAvailable,
                "pending" to state.isPending,
                "reasons" to state.reasons.map(::describe),
            )
        }

    private fun queries(): Map<String, Any?> {
        val results = queries.store.snapshot()
        val entries = queries.ids.associateWith { results.entry(it).status }
        val scan = queries.state
        return mapOf(
            "identity" to queries.identity,
            "total" to entries.size,
            "ok" to entries.values.count { it == QueryStatus.OK },
            "pending" to entries.values.count { it == QueryStatus.PENDING },
            "failed" to entries.filterValues { it != QueryStatus.OK && it != QueryStatus.PENDING }.map { (id, status) ->
                mapOf("id" to id, "status" to status.name, "reasons" to results.reasons(id).map(::describe))
            },
            // System features are not in the list, but may gain from a restart as well.
            "restartRequired" to features.descriptors.any { features.state(it.id).restartRequired },
            "scan" to mapOf(
                "state" to when (scan) {
                    ScanState.Idle -> "IDLE"
                    is ScanState.Running -> "RUNNING"
                    is ScanState.Finished -> "FINISHED"
                    is ScanState.Failed -> "FAILED"
                },
                "done" to ((scan as? ScanState.Running)?.done ?: 0),
                "total" to ((scan as? ScanState.Running)?.total ?: 0),
                "error" to (scan as? ScanState.Failed)?.error,
            ),
        )
    }

    private fun describe(r: LockReason): Map<String, Any?> = mapOf("kind" to r.kind.name, "subjectId" to r.subjectId, "detail" to r.detail)

    private fun describe(r: FailureRecord): Map<String, Any?> = mapOf(
        "ownerType" to r.ownerType.name,
        "ownerId" to r.ownerId,
        "phase" to r.phase.name,
        "errorClass" to r.errorClass,
        "message" to r.message,
        "stackTrace" to r.stackTrace,
        "timestamp" to r.timestamp,
        "hostVersion" to r.hostVersion,
        "hostIdentity" to r.hostIdentity,
        "loader" to r.loader.name,
        "moduleBuild" to r.moduleBuild,
        "process" to r.process,
    )

    private fun read(summary: String, run: (JSONObject) -> Map<String, Any?>) = Endpoint(false, Audience.ADMIN, summary, NOTHING, run)

    private fun write(summary: String, input: String = NOTHING, run: (JSONObject) -> Map<String, Any?>) = Endpoint(true, Audience.ADMIN, summary, input, run)

    /** Not for MCP: it would take away the token that asked for it. */
    private fun own(write: Boolean, run: (JSONObject) -> Map<String, Any?>) = Endpoint(write, Audience.UI_ONLY, "", NOTHING, run)

    private fun plain(value: Any?): Any? = when (value) {
        is JSONArray -> (0 until value.length()).map { plain(value.opt(it)) }
        is JSONObject -> value.keys().asSequence().associateWith { plain(value.opt(it)) }
        JSONObject.NULL -> null
        else -> value
    }

    private companion object {
        const val NOTHING = """{"type":"object","additionalProperties":false}"""
    }
}
