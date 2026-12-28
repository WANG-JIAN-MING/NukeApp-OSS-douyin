package io.github.nuke.oss.assembly

import io.github.nuke.oss.capability.Audience
import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.Contract
import io.github.nuke.oss.capability.Event
import io.github.nuke.oss.capability.EventContract
import io.github.nuke.oss.capability.HandlerThread
import io.github.nuke.oss.capability.Risk
import io.github.nuke.oss.capability.codec.Codecs
import io.github.nuke.oss.capability.impl.HandlerDescriptor
import io.github.nuke.oss.capability.impl.Needs
import io.github.nuke.oss.feature.api.FeatureDescriptor
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.Option
import io.github.nuke.oss.feature.api.OptionKind
import io.github.nuke.oss.feature.api.OptionSpec
import io.github.nuke.oss.feature.api.PeerGroup
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.api.peerGroupsOption
import io.github.nuke.oss.feature.api.runtime.FeatureManager
import io.github.nuke.oss.feature.api.runtime.NoContracts
import io.github.nuke.oss.feature.api.runtime.NoSurroundings
import io.github.nuke.oss.feature.api.runtime.OptionValues
import io.github.nuke.oss.host.service.HostServices
import io.github.nuke.oss.host.storage.AtomicFile
import io.github.nuke.oss.host.storage.BootGuard
import io.github.nuke.oss.host.storage.ConfigCodec
import io.github.nuke.oss.host.storage.ConfigStore
import io.github.nuke.oss.host.storage.FailureStore
import io.github.nuke.oss.host.storage.RecordBook
import io.github.nuke.oss.mcp.McpPolicy
import io.github.nuke.oss.mcp.McpStore
import io.github.nuke.oss.mcp.TokenSpec
import io.github.nuke.oss.query.ClassQuery
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.QueryEntry
import io.github.nuke.oss.query.QueryNode
import io.github.nuke.oss.query.QuerySession
import io.github.nuke.oss.query.QueryStatus
import io.github.nuke.oss.query.cache.QueryCache
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.ProcessKind
import io.github.nuke.oss.runtime.annotation.Stage
import io.github.nuke.oss.runtime.config.FeatureSettings
import io.github.nuke.oss.runtime.config.ModuleConfig
import io.github.nuke.oss.runtime.diagnostics.FailureContext
import io.github.nuke.oss.runtime.diagnostics.FailurePhase
import io.github.nuke.oss.runtime.diagnostics.FailureRecorder
import io.github.nuke.oss.runtime.diagnostics.OwnerType
import io.github.nuke.oss.runtime.hook.HookService
import io.github.nuke.oss.runtime.loader.LoaderKind
import io.github.nuke.oss.ui.bridge.BridgeError
import java.io.File
import java.lang.reflect.Proxy
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagementEndpointsTest {
    @get:Rule val tmp = TemporaryFolder()

    private class Entry : FeatureEntry {
        val count = intOption(3, 1..10)
        val groups = peerGroupsOption()
        override fun FeatureScope.install() = Unit
    }

    private fun descriptor(id: String, requires: List<String> = emptyList(), on: Boolean = false) = FeatureDescriptor(
        id, Category.OTHER, Stage.EARLY, listOf(ProcessKind.MAIN), true, listOf(OptionSpec("count", OptionKind.INT, emptyList()), OptionSpec("groups", OptionKind.PEER_GROUPS, emptyList())),
        { Entry() }, { (it as Entry).run { listOf<Option<*>>(count, groups) } }, requires, defaultEnabled = on,
    )

    private object Found : ClassQuery(1, {})
    private object Lost : ClassQuery(1, {})
    private object Below : MethodQuery(1, {})
    private object Unscanned : ClassQuery(1, {})

    private val queries by lazy {
        QuerySession(
            listOf(
                QueryNode("q.Found", Found, emptyList()), QueryNode("q.Lost", Lost, emptyList()),
                QueryNode("q.Below", Below, listOf("q.Lost")), QueryNode("q.Unscanned", Unscanned, emptyList()),
            ),
            javaClass.classLoader!!, { QueryCache(AtomicFile(File(tmp.root, "query.json"))) }, { "id" },
        ).apply {
            store.publish(
                mapOf(
                    "q.Found" to QueryEntry(1, QueryStatus.OK, listOf("Ljava/lang/String;")), "q.Lost" to QueryEntry(1, QueryStatus.AMBIGUOUS, count = 3),
                    "q.Below" to QueryEntry(1, QueryStatus.DEPENDENCY_FAILED, cause = "q.Lost"),
                ),
            )
        }
    }
    private var rescans = 0
    private lateinit var config: ConfigStore
    private lateinit var failures: FailureStore
    private lateinit var boot: BootGuard
    private lateinit var recorder: FailureRecorder
    private lateinit var features: FeatureManager
    private lateinit var endpoints: ManagementEndpoints

    private object Send : Capability<String, String>
    private object Read : Capability<String, String>
    private object Got : Event<String>

    private fun contract(c: Capability<String, String>, id: String, risk: Risk) =
        Contract(c, id, risk, Audience.PUBLIC, "S.", 1000, Codecs.STRING, Codecs.STRING, "{}", "{}")

    private fun handler(id: String) = HandlerDescriptor(id, HandlerThread.WORKER, Stage.EARLY, Needs(emptyList(), emptyList(), emptyList(), emptyList())) { error("unused") }

    private val capabilities by lazy {
        CapabilityHost(
            listOf(contract(Read, "a.read", Risk.READ), contract(Send, "a.send", Risk.WRITE)),
            listOf(EventContract(Got, "a.got", Risk.READ, "S.", Codecs.STRING, "{}")),
            listOf(handler("a.read"), handler("a.send")), emptyList(), false, queries.store,
            Proxy.newProxyInstance(javaClass.classLoader, arrayOf(HostServices::class.java)) { _, _, _ -> null } as HostServices,
            { error("unused") }, CapabilityThreads({ false }, { it() }), McpPolicy({ null }, { false }), { _, _, _, _ -> }, {},
        )
    }

    private val mcpStore = McpStore({ null }, {}, { 0 })
    private val mcp by lazy { McpHost(mcpStore, capabilities, false, "1", { null }, { "5" }, { emptyList() }) }

    private val settings by lazy { UiSettings(config, File(tmp.root, "background")) {} }

    private fun records(id: String) = RecordBook(File(tmp.root, "features/$id")) { 5 }

    @Test fun clearingTheDataRevokesTokens() {
        val made = mcpStore.create(TokenSpec("a"))
        call("module.data.clear")
        assertEquals(null, mcpStore.authenticate(made.secret))
    }

    @Test fun tokensGoEvenIfTheRestFails() {
        val made = mcpStore.create(TokenSpec("a"))
        // A folder in place of the file cannot be replaced.
        File(tmp.root, "config.json").apply { delete() }.resolve("x").mkdirs()
        assertThrows(BridgeError::class.java) { call("module.data.clear") }
        assertEquals(null, mcpStore.authenticate(made.secret))
        assertEquals(0, call("module.diagnostics.report").getJSONObject("mcp").getInt("tokens"))
    }

    @Test fun toolsHaveSchemasAndSummaries() {
        val exported = endpoints.endpoints.filterValues { it.audience != Audience.UI_ONLY }
        assertFalse(exported.keys.any { it.startsWith("module.mcp.") || it == "module.data.clear" })
        for ((id, e) in exported) assertTrue(id, e.summary.isNotEmpty() && JSONObject(e.input).getString("type") == "object")
    }

    private fun available() = call("module.capabilities.list").getJSONArray("capabilities")
        .let { a -> (0 until a.length()).map(a::getJSONObject).filter { it.getBoolean("available") }.map { it.getString("id") } }

    @Test fun capabilitiesAreListedWithTheirState() {
        capabilities.lock(setOf("a.send"))
        val all = call("module.capabilities.list").getJSONArray("capabilities")
        assertEquals(listOf("a.got", "a.read", "a.send"), (0 until all.length()).map { all.getJSONObject(it).getString("id") })
        assertEquals(listOf("a.read"), available())
        val send = all.getJSONObject(2)
        assertEquals(listOf("CAPABILITY", "WRITE", false), listOf("kind", "risk", "pending").map(send::get))
        assertEquals("FAILURE", send.getJSONArray("reasons").getJSONObject(0).getString("kind"))
        assertEquals("EVENT", all.getJSONObject(0).getString("kind"))
        val report = call("module.diagnostics.report").getJSONArray("capabilities")
        assertEquals(listOf("a.got", "a.send"), (0 until report.length()).map { report.getJSONObject(it).getString("id") })
    }

    @Test fun clearingRecordsUnlocksCapabilities() {
        capabilities.lock(setOf("a.send", "a.read"))
        call("module.failures.clear", "ownerType" to "CAPABILITY", "ownerId" to "a.send")
        assertEquals(listOf("a.send"), available())
        call("module.failures.clear", "ownerType" to "FEATURE", "ownerId" to "a.read")
        assertEquals(listOf("a.send"), available())
        call("module.failures.clear")
        assertEquals(listOf("a.read", "a.send"), available())
        capabilities.lock(setOf("a.read"))
        call("module.data.clear")
        assertEquals(listOf("a.read", "a.send"), available())
    }

    @Before fun setUp() {
        config = ConfigStore(AtomicFile(File(tmp.root, "config.json")), writable = true)
        failures = FailureStore(AtomicFile(File(tmp.root, "failures.json")))
        boot = BootGuard(AtomicFile(File(tmp.root, "boot.json")))
        recorder = FailureRecorder(FailureContext("9.2", "pending", LoaderKind.XPOSED82, "b1", "host"), executor = Runnable::run)
        recorder.attach(failures::append)
        val hooks = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(HookService::class.java)) { _, _, _ -> null } as HookService
        features = FeatureManager(
            listOf(descriptor("misc.x"), descriptor("system.y")), ProcessKind.MAIN, false, { hooks }, { config.current },
            queries.store, NoContracts, NoSurroundings, { _, _, _ -> },
        )
        features.install(Stage.EARLY)
        config.addListener { features.configChanged() }
        endpoints = ManagementEndpoints(
            features, config, failures, recorder, boot, safeMode = false, info = mapOf("buildId" to "b1", "loader" to "XPOSED82"),
            onMain = { it() }, queries = queries, capabilities = capabilities, mcp = mcp,
            account = { mapOf("uid" to "10001", "nick" to null, "avatar" to null) }, peers = { listOf(mapOf("id" to "7", "name" to "Family", "group" to true)) }, records = ::records, rescan = { rescans++ }, settings = settings,
            device = { DeviceCheck.report("check\troot\tinfo\tsu found") },
        )
    }

    private fun call(id: String, vararg input: Pair<String, Any?>): JSONObject =
        endpoints.call(id, JSONObject().also { o -> input.forEach { (k, v) -> o.put(k, v ?: JSONObject.NULL) } })

    private fun code(id: String, vararg input: Pair<String, Any?>): String =
        assertThrows(BridgeError::class.java) { call(id, *input) }.code

    @Test fun listHidesSystemFeatures() {
        val f = call("module.features.list").getJSONArray("features")
        assertEquals(1, f.length())
        val x = f.getJSONObject(0)
        assertEquals("misc.x", x.getString("id"))
        assertEquals("other", x.getString("category"))
        assertEquals("DISABLED", x.getString("status"))
        val option = x.getJSONArray("options").getJSONObject(0)
        assertEquals(3, option.getInt("value"))
        assertEquals(10, option.getInt("max"))
    }

    @Test fun whatAFeatureDidIsShownAndCleared() {
        fun hasRecords() = call("module.features.list").getJSONArray("features").getJSONObject(0).getBoolean("hasRecords")
        assertFalse(hasRecords())
        records("misc.x").add("Alice", RecordBook.Outcome.DONE, "hello")
        assertTrue(hasRecords())
        assertEquals("""[{"id":1,"time":5,"title":"Alice","outcome":"DONE","detail":"hello"}]""", call("module.features.records", "id" to "misc.x").getJSONArray("records").toString().let(::sorted))
        assertEquals("NOT_FOUND", code("module.features.records", "id" to "misc.none"))
        call("module.data.clear")
        assertFalse(hasRecords())
    }

    /** The order of the keys is not fixed. */
    private fun sorted(array: String): String = JSONArray(array).getJSONObject(0).let { o ->
        listOf("id", "time", "title", "outcome", "detail").joinToString(",", "[{", "}]") { "\"$it\":" + if (o.get(it) is String) "\"${o.get(it)}\"" else o.get(it) }
    }

    @Test fun thePageMayCallCapabilities() {
        // The capability itself refuses an input that is no string.
        assertEquals("INVALID_ARGUMENT", code("a.read"))
        assertEquals("NOT_FOUND", code("a.none"))
    }

    @Test fun setFeaturePersists() {
        val r = call("module.features.set", "id" to "misc.x", "enabled" to true)
        assertTrue(r.getBoolean("installed"))
        val stored = ConfigCodec.decode(File(tmp.root, "config.json").readText())
        assertEquals(true, stored.features.getValue("misc.x").enabled)
        call("module.options.set", "id" to "misc.x", "key" to "count", "value" to 7)
        assertEquals(FeatureSettings(true, mapOf("count" to 7L)), ConfigCodec.decode(File(tmp.root, "config.json").readText()).features["misc.x"])
    }

    @Test fun groupsAreStoredAsTheyWereSent() {
        val sent = JSONArray("""[{"name":"Climbing","peers":["0:1:1:3","0:1:1:2"],"picture":"data:image/png,x"}]""")
        val shown = call("module.options.set", "id" to "misc.x", "key" to "groups", "value" to sent).getJSONArray("options").getJSONObject(1).getJSONArray("value").getJSONObject(0)
        assertEquals(listOf("Climbing", "[\"0:1:1:3\",\"0:1:1:2\"]", "data:image/png,x"), listOf("name", "peers", "picture").map { shown.get(it).toString() })
        val stored = ConfigCodec.decode(File(tmp.root, "config.json").readText()).features.getValue("misc.x").options
        assertEquals(listOf(PeerGroup("Climbing", listOf("0:1:1:3", "0:1:1:2"), "data:image/png,x")), OptionValues.parse(peerGroupsOption(), stored["groups"]))
        assertEquals("INVALID_ARGUMENT", code("module.options.set", "id" to "misc.x", "key" to "groups", "value" to JSONArray("""[{"name":"Climbing"}]""")))
    }

    @Test fun anOptionLeavesTheDefaultSwitchAlone() {
        features = FeatureManager(
            listOf(descriptor("misc.on", on = true)), ProcessKind.MAIN, false, { error("unused") }, { config.current }, queries.store, NoContracts, NoSurroundings, { _, _, _ -> },
        )
        endpoints = ManagementEndpoints(features, config, failures, recorder, boot, false, emptyMap(), { it() }, queries, capabilities, mcp, { emptyMap() }, { emptyList() }, ::records, {}, settings) { emptyMap() }
        assertTrue(call("module.options.set", "id" to "misc.on", "key" to "count", "value" to 7).getBoolean("enabled"))
        assertEquals("[\"misc.on\"]", call("module.diagnostics.report").getJSONArray("enabledFeatures").toString())
        val stored = ConfigCodec.decode(File(tmp.root, "config.json").readText())
        assertEquals(FeatureSettings(null, mapOf("count" to 7L)), stored.features["misc.on"])
        assertFalse(call("module.features.set", "id" to "misc.on", "enabled" to false).getBoolean("enabled"))
    }

    @Test fun systemFeatureCannotBeSet() {
        assertEquals("FORBIDDEN", code("module.features.set", "id" to "system.y", "enabled" to false))
    }

    @Test fun unknownIdsAreNotFound() {
        assertEquals("NOT_FOUND", code("module.features.set", "id" to "misc.z", "enabled" to true))
        assertEquals("NOT_FOUND", code("module.options.set", "id" to "misc.x", "key" to "nope", "value" to 1))
        assertEquals("NOT_FOUND", code("module.nope"))
    }

    @Test fun badInputIsInvalidArgument() {
        assertEquals("INVALID_ARGUMENT", code("module.features.set", "id" to "misc.x"))
        assertEquals("INVALID_ARGUMENT", code("module.features.set", "id" to "misc.x", "enabled" to "true"))
        assertEquals("INVALID_ARGUMENT", code("module.options.set", "id" to "misc.x", "key" to "count", "value" to 11))
        assertEquals("INVALID_ARGUMENT", code("module.settings.set", "language" to "fr"))
        assertEquals("INVALID_ARGUMENT", code("module.failures.clear", "ownerType" to "NOPE"))
        assertFalse(File(tmp.root, "config.json").exists())
    }

    @Test fun theAccountIsForThePageOnly() {
        assertEquals("10001", call("module.account.get").getString("uid"))
        assertEquals(Audience.UI_ONLY, endpoints.endpoints.getValue("module.account.get").audience)
    }

    @Test fun exportOmitsMcpKeys() {
        config.update { it.copy(global = mapOf("mcp.tokens" to listOf("t"), "ui.language" to "zh-Hant")) }
        val text = call("module.config.export").getString("text")
        assertFalse(text.contains("mcp"))
        assertEquals("zh-Hant", ConfigCodec.decode(text).global["ui.language"])
    }

    @Test fun importIsAllOrNothing() {
        val good = FeatureSettings(true, mapOf("count" to 5L))
        val bad = ModuleConfig(9, mapOf("ui.language" to "zh-Hans"), mapOf("misc.x" to FeatureSettings(true, mapOf("count" to 99L)), "misc.a" to good))
        val before = config.current
        assertEquals("INVALID_ARGUMENT", code("module.config.import", "text" to ConfigCodec.encode(bad)))
        assertEquals("INVALID_ARGUMENT", code("module.config.import", "text" to "{"))
        assertEquals("INVALID_ARGUMENT", code("module.config.import", "text" to ConfigCodec.encode(ModuleConfig(1, mapOf("ui.language" to 5L), emptyMap()))))
        assertEquals(before, config.current)
    }

    @Test fun importKeepsUnknownFeaturesAndLocalMcp() {
        config.update { it.copy(global = mapOf("mcp.port" to 1L)) }
        val imported = ModuleConfig(1, mapOf("mcp.port" to 2L, "ui.language" to "zh-Hant"), mapOf("new.feature" to FeatureSettings(true, mapOf("k" to 1L))))
        call("module.config.import", "text" to ConfigCodec.encode(imported))
        assertEquals(mapOf("mcp.port" to 1L, "ui.language" to "zh-Hant"), config.current.global)
        assertEquals(imported.features, config.current.features)
        assertEquals(2L, config.current.generation)
    }

    @Test fun clearUnlocksTheFeature() {
        call("module.features.set", "id" to "misc.x", "enabled" to true)
        fun fail() {
            recorder.record(OwnerType.FEATURE, "misc.x", FailurePhase.INSTALL, RuntimeException("boom"))
            features.callbackFailed("misc.x")
        }
        fail()
        assertEquals("boom", call("module.diagnostics.get").getJSONArray("failures").getJSONObject(0).getString("message"))
        call("module.failures.clear", "ownerType" to "FEATURE", "ownerId" to "misc.x")
        assertTrue(features.state("misc.x").installed)
        assertEquals(0, failures.all().size)
        fail()
        assertEquals(1, failures.all().size)
        call("module.failures.clear")
        assertTrue(features.state("misc.x").installed)
    }

    @Test fun clearingTheDataForgetsEverything() {
        call("module.features.set", "id" to "misc.x", "enabled" to true)
        call("module.settings.set", "language" to "zh-Hant")
        recorder.record(OwnerType.SYSTEM, "s", FailurePhase.STARTUP, RuntimeException())
        boot.setSafeMode(true)
        val old = File(tmp.root, "config.json.corrupt-1").apply { writeText("x") }
        val background = File(tmp.root, "background").apply { writeText("x") }
        call("module.data.clear")
        assertEquals(emptyMap<String, Any?>(), config.current.global)
        assertFalse(features.state("misc.x").installed)
        assertEquals(0, failures.all().size)
        assertFalse(boot.peek().safeMode)
        assertFalse(old.exists() || background.exists())
        assertEquals(1, rescans)
    }

    @Test fun safeModeTakesEffectAfterRestart() {
        assertTrue(call("module.safe_mode.set", "on" to true).getBoolean("restartRequired"))
        assertTrue(boot.peek().safeMode)
        val d = call("module.diagnostics.get")
        assertFalse(d.getBoolean("safeMode"))
        assertTrue(d.getBoolean("safeModeNextStart"))
        assertFalse(call("module.safe_mode.set", "on" to false).getBoolean("restartRequired"))
    }

    @Test fun queriesAreCountedAndExplained() {
        val r = call("module.queries.get")
        assertEquals(listOf(4, 1, 1), listOf("total", "ok", "pending").map(r::getInt))
        val failed = r.getJSONArray("failed")
        assertEquals(listOf("q.Lost", "q.Below"), (0 until failed.length()).map { failed.getJSONObject(it).getString("id") })
        val chain = failed.getJSONObject(1).getJSONArray("reasons")
        assertEquals("q.Lost", chain.getJSONObject(1).getString("subjectId"))
        assertEquals("AMBIGUOUS: 3 matches", chain.getJSONObject(1).getString("detail"))
        assertEquals("IDLE", r.getJSONObject("scan").getString("state"))
        call("module.queries.rescan")
        assertEquals(1, rescans)
    }

    @Test fun aLockedFeatureTellsWhy() {
        features = FeatureManager(
            listOf(descriptor("misc.x", listOf("q.Below"))), ProcessKind.MAIN, false, { error("unused") }, { config.current }, queries.store, NoContracts, NoSurroundings, { _, _, _ -> },
        )
        endpoints = ManagementEndpoints(features, config, failures, recorder, boot, false, emptyMap(), { it() }, queries, capabilities, mcp, { emptyMap() }, { emptyList() }, ::records, {}, settings) { emptyMap() }
        val x = call("module.features.list").getJSONArray("features").getJSONObject(0)
        assertEquals("LOCKED_QUERY", x.getString("status"))
        assertEquals(2, x.getJSONArray("reasons").length())
    }

    @Test fun reportListsFailedQueries() {
        val q = call("module.diagnostics.report").getJSONObject("queries")
        assertEquals("[{\"id\":\"q.Lost\",\"status\":\"AMBIGUOUS\"},{\"id\":\"q.Below\",\"status\":\"DEPENDENCY_FAILED\"}]", q.getJSONArray("failed").toString())
    }

    @Test fun reportHasNoPaths() {
        val error = UnsatisfiedLinkError("dlopen failed: \"/data/app/~~x1==/com.a-y==/lib/arm64/libdexkit.so\" not found")
        assertThrows(UnsatisfiedLinkError::class.java) { queries.scan { throw error } }
        recorder.record(OwnerType.SYSTEM, "system.queries", FailurePhase.QUERY, error)
        val report = call("module.diagnostics.report")
        assertFalse(report.toString(), report.toString().contains("com.a-y") || report.toString().contains("data/app"))
        assertTrue(report.toString().contains("dlopen failed"))
        assertEquals("java.lang.UnsatisfiedLinkError", report.getJSONObject("queries").getJSONObject("scan").getString("error"))
        assertTrue("the page itself shows all", call("module.queries.get").getJSONObject("scan").getString("error").contains("/data/app"))
    }

    @Test fun reportTellsWhyAFeatureIsLocked() {
        features = FeatureManager(
            listOf(descriptor("misc.x", listOf("q.Below"))), ProcessKind.MAIN, false, { error("unused") }, { config.current }, queries.store, NoContracts, NoSurroundings, { _, _, _ -> },
        )
        endpoints = ManagementEndpoints(features, config, failures, recorder, boot, false, emptyMap(), { it() }, queries, capabilities, mcp, { emptyMap() }, { emptyList() }, ::records, {}, settings) { emptyMap() }
        assertEquals("[\"q.Below\",\"q.Lost\"]", call("module.diagnostics.report").getJSONArray("features").getJSONObject(0).getJSONArray("reasons").toString())
    }

    @Test fun reportHasNoOptionValues() {
        config.update { it.copy(features = mapOf("misc.x" to FeatureSettings(true, mapOf("secret_key" to "secret-value")), "misc.off" to FeatureSettings())) }
        val r = call("module.diagnostics.report")
        assertFalse(r.toString().contains("secret"))
        assertEquals("[\"misc.x\"]", r.getJSONArray("enabledFeatures").toString())
        assertEquals("b1", r.getJSONObject("info").getString("buildId"))
    }

    @Test fun reportMasksNumbersAndDropsMessages() {
        val cause = IllegalStateException("hello from\n123456789")
        recorder.record(OwnerType.FEATURE, "misc.x", FailurePhase.INSTALL, RuntimeException("no contact 123456789", cause))
        recorder.record(OwnerType.SYSTEM, "s", FailurePhase.STARTUP, RuntimeException("disk 123456789 full"))
        val text = call("module.diagnostics.report").toString()
        assertFalse(text, text.contains("3456") || text.contains("contact") || text.contains("hello"))
        assertTrue(text, text.contains("Caused by: java.lang.IllegalStateException") && text.contains("disk 12*****89 full"))
        assertTrue(call("module.diagnostics.get").toString().contains("no contact 123456789"))
    }

    @Test fun theCheckOfTheDeviceIsForThePageOnly() {
        assertEquals("TRUSTED", call("module.device.check").getString("verdict"))
        assertEquals(Audience.UI_ONLY, endpoints.endpoints.getValue("module.device.check").audience)
    }

    @Test fun everyListedEndpointHasAnEffect() {
        val list = endpoints.list()
        val effects = (0 until list.length()).associate { list.getJSONObject(it).getString("id") to list.getJSONObject(it).getString("effect") }
        assertEquals("READ", effects["module.features.list"])
        assertEquals("WRITE", effects["module.config.import"])
        assertEquals("READ", effects["module.account.get"])
        assertEquals("READ", effects["module.peers.list"])
        assertEquals("READ", effects["module.device.check"])
        assertEquals(29, effects.size)
    }
}

private fun McpStore.create(spec: TokenSpec) = create(spec, "5")
