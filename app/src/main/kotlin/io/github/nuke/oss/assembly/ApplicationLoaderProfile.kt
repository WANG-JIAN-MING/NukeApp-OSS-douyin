package io.github.nuke.oss.assembly

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import io.github.nuke.oss.BuildConfig
import io.github.nuke.oss.feature.api.runtime.FeatureManager
import io.github.nuke.oss.generated.app.ModuleCatalog
import io.github.nuke.oss.host.lifecycle.HostLifecycle
import io.github.nuke.oss.host.service.DouyinHostServices
import io.github.nuke.oss.host.storage.AtomicFile
import io.github.nuke.oss.host.storage.BootCompletion
import io.github.nuke.oss.host.storage.BootDecision
import io.github.nuke.oss.host.storage.BootGuard
import io.github.nuke.oss.host.storage.ConfigStore
import io.github.nuke.oss.host.storage.ConfigWatcher
import io.github.nuke.oss.host.storage.FailureStore
import io.github.nuke.oss.host.storage.RecordBook
import io.github.nuke.oss.i18n.StringTable
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.loader.SignatureGuard
import io.github.nuke.oss.mcp.McpStore
import io.github.nuke.oss.query.QuerySession
import io.github.nuke.oss.query.ScanState
import io.github.nuke.oss.query.cache.HostCode
import io.github.nuke.oss.query.cache.HostIdentity
import io.github.nuke.oss.query.cache.QueryCache
import io.github.nuke.oss.query.scan.DexKitScanner
import io.github.nuke.oss.runtime.annotation.ProcessKind
import io.github.nuke.oss.runtime.annotation.Stage
import io.github.nuke.oss.runtime.config.UiLanguage
import io.github.nuke.oss.runtime.diagnostics.FailureContext
import io.github.nuke.oss.runtime.diagnostics.FailurePhase
import io.github.nuke.oss.runtime.diagnostics.FailureRecorder
import io.github.nuke.oss.runtime.diagnostics.OwnerType
import io.github.nuke.oss.runtime.hook.HookDispatcher
import io.github.nuke.oss.runtime.loader.HostScope
import io.github.nuke.oss.runtime.loader.LoaderEnv
import io.github.nuke.oss.runtime.loader.LoaderKind
import io.github.nuke.oss.runtime.loader.LoaderProfile
import io.github.nuke.oss.runtime.log.Log
import io.github.nuke.oss.runtime.startup.StartupPhase
import io.github.nuke.oss.runtime.startup.StartupTimeline
import io.github.nuke.oss.ui.UiEnvironment
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/**
 * Loaded by name from the entries (LoaderProfiles.APPLICATION_PROFILE). Runs the startup order of docs/01 section 5:
 * failure records and Hook dispatch, then storage and module resources at ATTACH, and the boot marker
 * cleared after the first frame in the main process.
 */
class ApplicationLoaderProfile : LoaderProfile {
    override val moduleId: String = BuildConfig.APPLICATION_ID
    override val hostScope: HostScope = HOST_SCOPE
    override val buildId: String = BUILD_ID

    override fun onLoaderReady(env: LoaderEnv) {
        Log.sink = AndroidLogSink
        // The Zygisk library has checked the files before it loaded this code.
        if (!BuildConfig.DEBUG && env.kind != LoaderKind.ZYGISK) {
            SignatureGuard.problem(env.artifact.apkPath)?.let {
                Log.e("signature_refused reason=$it")
                return
            }
        }
        val process = env.processName
        val kind = hostScope.kindOf(process)
        val main = kind == ProcessKind.MAIN
        Log.i(
            "loader_ready kind=${env.kind} framework=${env.frameworkName} api=${env.frameworkApi} " +
                "process=$process build=${env.artifact.buildId} features=${ModuleCatalog.features.size}",
        )
        // Douyin has many child processes; where no feature runs, nothing is worth its time and memory.
        if (!main && ModuleCatalog.features.none { kind in it.processes }) return

        val recorder = FailureRecorder(FailureContext("unknown", "pending", env.kind, buildId, process))
        val features = AtomicReference<FeatureManager?>()
        val capabilities = AtomicReference<CapabilityHost?>()
        val dispatcher = HookDispatcher(env.hooks) { f ->
            features.get()?.callbackFailed(f.owner)
            capabilities.get()?.callbackFailed(f.owner)
            recorder.record(capabilities.get()?.ownerType(f.owner) ?: HookFailures.ownerType(f.owner), f.owner, HookFailures.phase(f.phase), f.error)
            Log.e("hook_failed owner=${f.owner} phase=${f.phase} target=${f.target}", f.error)
        }
        val timeline = StartupTimeline { phase, owner, error ->
            recorder.record(OwnerType.SYSTEM, owner, FailurePhase.STARTUP, error)
            Log.e("startup_failed stage=$phase owner=$owner", error)
        }
        val lifecycle = HostLifecycle(dispatcher.serviceFor("system.lifecycle"), timeline, trackFirstFrame = main)

        var config: ConfigStore? = null
        var bootGuard: BootGuard? = null
        var startup: StartupScan? = null
        var mcp: McpHost? = null
        val clearBootMarker: () -> Unit = {
            try {
                bootGuard?.let {
                    it.finish()
                    Log.i("boot_marker cleared")
                }
            } catch (e: Exception) {
                recorder.record(OwnerType.SYSTEM, "system.boot_marker", FailurePhase.STARTUP, e)
                Log.e("boot_marker not cleared", e)
            }
        }
        val mainThread = MainThread()
        val resources = LocalizedResources(env.artifact, recorder)

        timeline.on(StartupPhase.ATTACH, "system.storage") {
            val app = checkNotNull(lifecycle.application)
            recorder.context = recorder.context.copy(hostVersion = hostVersion(app))
            val dir = File(app.noBackupFilesDir, DATA_DIR)
            val failures = FailureStore(AtomicFile(File(dir, "diagnostics/failures.json")))
            recorder.attach(failures::append)
            val store = ConfigStore(AtomicFile(File(dir, "config.json")), writable = main)
            config = store
            if (!main) ConfigWatcher(store).start()
            val guard = BootGuard(AtomicFile(File(dir, "boot.json")))
            val safeMode = if (main) {
                bootGuard = guard
                val decision = recorder.contained("system.boot_marker", BootDecision(false, false, 0)) { guard.begin() }
                if (decision.enteredNow) {
                    recorder.record(
                        OwnerType.SYSTEM, "startup_crash_loop", FailurePhase.STARTUP,
                        IllegalStateException("crashed starts: ${decision.crashedStarts}"),
                    )
                }
                decision.safeMode
            } else {
                recorder.contained("system.boot_marker", false) { guard.peek().safeMode }
            }
            Log.i("storage_ready process=$process generation=${store.current.generation} safe_mode=$safeMode")

            // A hot patch may have replaced the class loader the framework reported; Hooks on that one's classes would never run.
            val hostLoader = app.classLoader ?: env.hostClassLoader
            if (hostLoader !== env.hostClassLoader) Log.i("host_classloader replaced")
            val queries = QuerySession(
                ModuleCatalog.queries, hostLoader, { QueryCache(AtomicFile(File(dir, "query/cache.json"))) },
                { hostIdentity(app, hostLoader) },
            )
            // Without results the features that need them stay PENDING.
            val pending = recorder.contained("system.queries", ModuleCatalog.queries.isNotEmpty()) { queries.load() }
            if (pending) Log.i("queries_pending process=$process identified=${queries.identity != null}")
            queries.identity?.let { recorder.context = recorder.context.copy(hostIdentity = it) }

            var backend: AppBridgeBackend? = null
            val mcpFile = AtomicFile(File(dir, "mcp.json"))
            val mcpStore = McpStore({ if (main) mcpFile.read() else null }, { text -> mcpFile.update { text } }, System::currentTimeMillis)
            // Capabilities act for the account, which only the main process has.
            val services = DouyinHostServices(File(dir, "files"), hostLoader)
            val contracts = CapabilityHost(
                ModuleCatalog.capabilities, ModuleCatalog.events, if (main) ModuleCatalog.handlers else emptyList(),
                if (main) ModuleCatalog.sources else emptyList(), safeMode, queries.store, services,
                dispatcher::serviceFor,
                CapabilityThreads({ Looper.myLooper() == Looper.getMainLooper() }, mainThread::post),
                McpHost.policy(mcpStore) { services.im()?.uid },
                { type, id, phase, error ->
                    recorder.record(type, id, phase, error)
                    Log.e("capability_failed owner=$id phase=$phase", error)
                },
            ) {
                mainThread.post {
                    features.get()?.dependenciesChanged()
                    backend?.emit("queries.changed")
                }
            }
            val records = recorder.contained("system.failures", emptyList()) { failures.all() }
            contracts.lock(CapabilityHost.lockedByRecords(records, recorder.context.hostIdentity))
            capabilities.set(contracts)

            val manager = FeatureManager(
                ModuleCatalog.features, kind, safeMode, dispatcher::serviceFor, { store.current }, queries.store,
                contracts, HostSurroundings(app, File(dir, "features")),
            ) { id, phase, error ->
                recorder.record(HookFailures.ownerType(id), id, phase, error)
                Log.e("feature_failed id=$id phase=$phase", error)
            }
            manager.lock(records.filter { it.ownerType == OwnerType.FEATURE && it.phase.locks }.map { it.ownerId }.toSet())
            features.set(manager)

            if (main) {
                val restart: (Activity) -> Unit = {
                    // Leaving on purpose is not a crashed start.
                    recorder.contained("system.boot_marker", Unit) { guard.finish() }
                    recorder.contained("system.restart", Unit) { HostRestart.restart(it) }
                }
                val dialog = ScanDialog(restart, { UiEnvironment.current?.open }) {
                    recorder.record(OwnerType.SYSTEM, "system.init", FailurePhase.STARTUP, it)
                    Log.e("scan_notice_failed", it)
                }
                if (pending) app.registerActivityLifecycleCallbacks(dialog)
                val scan = QueryScan(
                    queries, { DexKitScanner(hostLoader, env.artifact.nativeDir) }, ::inBackground, {
                        mainThread.runAndWait {
                            contracts.queriesChanged()
                            manager.dependenciesChanged()
                        }
                        // The scan announced its end before the features followed.
                        backend?.emit("queries.changed")
                    },
                    {
                        recorder.record(OwnerType.SYSTEM, "system.queries", FailurePhase.QUERY, it)
                        Log.e("query_scan_failed", it)
                    },
                ) { mainThread.post { startup?.ended(queries.state as? ScanState.Finished) } }
                startup = StartupScan(
                    pending, safeMode, queries.identity != null, scan::start,
                    { result ->
                        val restart = manager.descriptors.any { manager.state(it.id).restartRequired }
                        dialog.finished(ScanNotice.Content(result.ok, result.failed, restart))
                    },
                    clearBootMarker,
                )
                val info = moduleInfo(env, recorder.context.hostVersion) +
                    if (env.kind == LoaderKind.ZYGISK) mapOf("zygiskRecord" to zygiskRecord(app)) else emptyMap()
                lateinit var endpoints: ManagementEndpoints
                val server = McpHost(
                    mcpStore, contracts, safeMode, BuildConfig.VERSION_NAME,
                    { id -> "cap_${id.replace('.', '_')}_title".takeIf { it in StringTable.keys }?.let { Strings.byName(it) } },
                    { services.im()?.uid },
                ) { token -> ModuleTools(endpoints.endpoints).tools(token) }
                mcp = server
                endpoints = ManagementEndpoints(manager, store, failures, recorder, guard, safeMode, info, mainThread::runAndWait, queries, contracts, server, { AccountCard.read { mainThread.runAndWait(services::account) } }, PeerBook(contracts.dynamic)::read, { RecordBook(File(dir, "features/$it")) }, scan::rescan, UiSettings(store, File(dir, "background")) { mainThread.runAndWait {} }, mapOf(DeviceCheck.endpoint(env.artifact), linkEndpoint(app::openLink)) + Templates.endpoints(store) { mainThread.runAndWait {} })
                queries.listen { backend?.emit("queries.changed") }
                backend = AppBridgeBackend(
                    endpoints::list, endpoints::call, info, { store.current.language.key },
                    { StringTable.keys.associateWith { Strings.byName(it) } },
                )
                UiEnvironment.current = UiEnvironment(backend, { resources.resources }, { store.current.theme.night }, BuildConfig.DEBUG, restart) {
                    recorder.record(OwnerType.SYSTEM, "system.settings_entry", FailurePhase.STARTUP, it)
                    Log.e("settings_failed", it)
                }
            }
            store.addListener { changed ->
                mainThread.post {
                    if (resources.setLanguage(app, changed.language)) backend?.emit("i18n.changed")
                    manager.configChanged()
                    backend?.emit("config.changed")
                }
            }
        }

        timeline.on(StartupPhase.ATTACH, "system.resources") {
            val app = checkNotNull(lifecycle.application)
            resources.setLanguage(app, config?.current?.language ?: UiLanguage.SYSTEM)
        }

        for (stage in listOf(StartupPhase.CRITICAL, StartupPhase.EARLY, StartupPhase.DEFERRED)) {
            timeline.on(stage, "system.stage_log") { Log.i("startup_stage stage=$stage process=$process") }
            // Before the features, which use them.
            timeline.on(stage, "system.capabilities") { capabilities.get()?.bootstrap(Stage.valueOf(stage.name)) }
            timeline.on(stage, "system.features") {
                features.get()?.install(Stage.valueOf(stage.name))
                // Only the main process has a first frame to wait for.
                if (!main && stage == StartupPhase.EARLY) features.get()?.install(Stage.DEFERRED)
            }
        }
        if (main) {
            timeline.on(StartupPhase.DEFERRED, "system.queries") { startup?.begin() }
            timeline.on(StartupPhase.DEFERRED, "system.mcp") {
                thread(name = "nuke-mcp") {
                    try {
                        mcp?.apply()
                    } catch (e: Exception) {
                        recorder.record(OwnerType.SYSTEM, "system.mcp", FailurePhase.STARTUP, e)
                        Log.e("mcp_failed", e)
                    }
                }
            }
            val handler = Handler(Looper.getMainLooper())
            val completion = BootCompletion(
                schedule = { delay, action -> handler.postDelayed(action, delay) },
                activityResumed = { lifecycle.activityResumed },
                finish = { startup?.bootReady() ?: clearBootMarker() },
            )
            timeline.on(StartupPhase.EARLY, "system.boot_marker") { completion.onEarly() }
            timeline.on(StartupPhase.DEFERRED, "system.boot_marker") { completion.onDeferred() }
        }

        lifecycle.install()
    }

    private fun inBackground(work: () -> Unit) {
        thread(name = "nuke-scan") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            work()
        }
    }

    private fun moduleInfo(env: LoaderEnv, hostVersion: String): Map<String, Any?> = mapOf(
        "version" to BuildConfig.VERSION_NAME,
        "buildId" to buildId,
        "buildType" to BuildConfig.BUILD_TYPE,
        "loader" to env.kind.name,
        "framework" to env.frameworkName,
        "frameworkApi" to env.frameworkApi,
        "hostVersion" to hostVersion,
        "process" to env.processName,
        "android" to Build.VERSION.RELEASE,
        "sdk" to Build.VERSION.SDK_INT,
        "abi" to Build.SUPPORTED_ABIS.firstOrNull(),
        "device" to deviceInfo(),
    )

    /** What tells one phone model from another, and nothing that tells one phone from another. */
    private fun deviceInfo(): Map<String, Any?> = mapOf(
        "brand" to Build.BRAND,
        "manufacturer" to Build.MANUFACTURER,
        "model" to Build.MODEL,
        "device" to Build.DEVICE,
        "soc" to if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE,
        "abis" to Build.SUPPORTED_ABIS.toList(),
        "securityPatch" to Build.VERSION.SECURITY_PATCH,
        "build" to Build.DISPLAY,
        "buildType" to "${Build.TYPE}/${Build.TAGS}",
        "kernel" to System.getProperty("os.version"),
    )

    /** What native/zygisk/src/record.rs wrote when this process started. Its last line comes after the entry returned, thus before this. */
    private fun zygiskRecord(app: Application): String? = try {
        File(app.cacheDir, "nuke-zygisk.txt").readText().trim()
    } catch (_: IOException) {
        null
    }

    private fun hostIdentity(app: Application, loader: ClassLoader): String? {
        @Suppress("DEPRECATION") // longVersionCode needs API 28 and the PackageInfoFlags overload API 33; minSdk is 27.
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        @Suppress("DEPRECATION")
        val code = info.versionCode.toLong()
        // A debug build rescans after every change of the module; a release build relies on the queries' versions.
        return HostIdentity(code, info.versionName.orEmpty(), HostCode.read(app.applicationInfo, loader), buildId.takeIf { BuildConfig.DEBUG }).value
    }

    private fun hostVersion(app: Application): String = try {
        @Suppress("DEPRECATION") // The PackageInfoFlags overload needs API 33; minSdk is 27.
        app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: UNKNOWN
    } catch (_: Exception) {
        UNKNOWN
    }

    private companion object {
        const val DATA_DIR = "nuke-oss"
        const val UNKNOWN = "unknown"
    }
}
