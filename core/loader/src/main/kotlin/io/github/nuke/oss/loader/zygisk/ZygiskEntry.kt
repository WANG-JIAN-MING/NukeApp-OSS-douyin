package io.github.nuke.oss.loader.zygisk

import android.app.Instrumentation
import android.content.Context
import android.os.Process
import android.util.Log
import io.github.nuke.oss.backend.lsplant.JniLsplantDriver
import io.github.nuke.oss.backend.lsplant.LsplantBackend
import io.github.nuke.oss.loader.EntryEnv
import io.github.nuke.oss.loader.LoaderProfiles
import io.github.nuke.oss.runtime.hook.BackendBinding
import io.github.nuke.oss.runtime.hook.BackendCallbacks
import io.github.nuke.oss.runtime.hook.BackendFrame
import io.github.nuke.oss.runtime.hook.HookBackend
import io.github.nuke.oss.runtime.hook.InvocationToken
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.loader.EntryArbiter
import io.github.nuke.oss.runtime.loader.LoaderKind
import io.github.nuke.oss.runtime.loader.LoaderProfile
import io.github.nuke.oss.runtime.loader.ModuleArtifact
import java.io.File
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/** The module's own log has no output before the profile runs. */
private const val TAG = "NukeApp-OSS/Zygisk"

/** Zygisk entry, called by name from native/zygisk/src/jni.rs after the process was specialized (docs/04 section 6). */
object ZygiskEntry {
    /** [artifactDir] holds module.apk and the native libraries. Returns null or what went wrong, for the start record,
     * which the diagnostics report contains: no paths or messages of others. */
    @JvmStatic
    fun bootstrap(processName: String, artifactDir: String): String? = try {
        val newApplication = Instrumentation::class.java.getDeclaredMethod(
            "newApplication", ClassLoader::class.java, String::class.java, Context::class.java,
        )
        ZygiskBootstrap(
            LoaderProfiles.application(), EntryArbiter(LoaderKind.ZYGISK, Process.myPid()),
            JniLsplantDriver::initialize, { LsplantBackend(JniLsplantDriver).also(::keepFromBeingInlined) }, newApplication,
        ).start(processName, artifactDir)
    } catch (t: Throwable) {
        Log.e(TAG, "The entry failed", t)
        t.javaClass.name
    }

    /** ART may have compiled Instrumentation's short methods into those that call them, where no Hook sees the call. */
    private fun keepFromBeingInlined(backend: HookBackend) = try {
        Class.forName("android.app.LoadedApk").declaredMethods.filter { it.name.startsWith("makeApplication") }.forEach { backend.deoptimize(it) }
    } catch (e: Exception) {
        Log.w(TAG, "The callers of newApplication cannot be deoptimized", e)
    }
}

/** The process has no class loader of the host yet; the first call of [newApplication] brings it. */
internal class ZygiskBootstrap(
    private val profile: LoaderProfile,
    private val arbiter: EntryArbiter,
    private val initialize: () -> String?,
    private val backend: () -> HookBackend,
    private val newApplication: Method,
) {
    fun start(processName: String, artifactDir: String): String? {
        if (!profile.hostScope.accepts(processName)) return "process is out of scope"
        if (!arbiter.claim()) return "process is claimed by another entry"
        initialize()?.let { return it }
        val hooks = backend()
        var binding: BackendBinding? = null
        binding = hooks.attach(newApplication, object : BackendCallbacks {
            override fun around(frame: BackendFrame, proceed: (Array<Any?>) -> Outcome): Outcome {
                // The profile hooks the same method, and a target takes one attachment.
                binding?.retire()
                try {
                    profile.onLoaderReady(env(processName, artifactDir, frame.arguments[0] as ClassLoader, hooks))
                } catch (t: Throwable) {
                    Log.e(TAG, "The module did not start", t)
                }
                // Called anew rather than proceeded with, so that the profile's Hooks see this call.
                return try {
                    Outcome.Returned(newApplication.invoke(frame.receiver, *frame.arguments))
                } catch (e: InvocationTargetException) {
                    Outcome.Thrown(e.targetException)
                } finally {
                    // native/zygisk/src/starts.rs counts the starts that do not get here.
                    File(artifactDir, "starts-$processName").delete()
                }
            }

            override fun enter(frame: BackendFrame): InvocationToken = error("LSPlant has a call chain")
            override fun exit(frame: BackendFrame, token: InvocationToken) = error("LSPlant has a call chain")
        })
        return null
    }

    private fun env(process: String, artifactDir: String, host: ClassLoader, hooks: HookBackend) = EntryEnv(
        kind = LoaderKind.ZYGISK,
        frameworkName = "Zygisk/LSPlant",
        frameworkApi = 0,
        processName = process,
        hostClassLoader = host,
        moduleClassLoader = ZygiskBootstrap::class.java.classLoader!!,
        artifact = ModuleArtifact("$artifactDir/module.apk", profile.buildId, artifactDir),
        hooks = hooks,
    )
}
