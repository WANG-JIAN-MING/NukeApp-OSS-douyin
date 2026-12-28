package io.github.nuke.oss.loader.xposed82

import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.callbacks.XC_LoadPackage
import io.github.nuke.oss.backend.xposed82.Xposed82Backend
import io.github.nuke.oss.loader.RecordingProfile
import io.github.nuke.oss.loader.allocate
import io.github.nuke.oss.runtime.hook.BackendBinding
import io.github.nuke.oss.runtime.hook.HookBackend
import io.github.nuke.oss.runtime.loader.EntryArbiter
import io.github.nuke.oss.runtime.loader.LoaderKind
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Executable
import java.util.Properties

class Xposed82EntryTest {
    private val props = Properties()
    private val reported = mutableListOf<String>()
    private val profile = RecordingProfile()
    private val backend: HookBackend = Xposed82Backend(object : io.github.nuke.oss.backend.xposed82.Xposed82Driver {
        override val canDeoptimize = false
        override fun hook(target: Executable, callbacks: io.github.nuke.oss.backend.xposed82.Xposed82Callbacks): BackendBinding =
            throw UnsupportedOperationException()
        override fun invokeOriginal(target: Executable, receiver: Any?, args: Array<Any?>): Any? = null
        override fun deoptimize(target: Executable) = false
    })
    private val entry = Xposed82Entry(
        profile = { profile },
        pid = { 7 },
        arbiter = { EntryArbiter(LoaderKind.XPOSED82, it, props) },
        backend = { backend },
        framework = { "LSPosed" to 82 },
        report = { app, framework ->
            if (app !== javaClass.classLoader) throw ClassNotFoundException()
            reported += framework
        },
    )

    @Before fun zygote() {
        val startup = allocate(IXposedHookZygoteInit.StartupParam::class.java)
        startup.modulePath = "/data/app/nuke/base.apk"
        entry.initZygote(startup)
    }

    private fun param(packageName: String, processName: String, first: Boolean): XC_LoadPackage.LoadPackageParam =
        allocate(XC_LoadPackage.LoadPackageParam::class.java).also {
            it.packageName = packageName
            it.processName = processName
            it.isFirstApplication = first
            it.classLoader = javaClass.classLoader
        }

    @Test fun loadsProfileOnlyForTheFirstApplicationOfAnInjectedProcess() {
        entry.handleLoadPackage(param("com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme:sandboxed_process0", first = true))
        entry.handleLoadPackage(param("com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme", first = false))
        assertEquals(0, profile.ready.size)
        entry.handleLoadPackage(param("com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme:push", first = true))
        val env = profile.ready.single()
        assertEquals(LoaderKind.XPOSED82, env.kind)
        assertEquals("/data/app/nuke/base.apk", env.artifact.apkPath)
        assertEquals("test+1", env.artifact.buildId)
        assertEquals(82, env.frameworkApi)
        assertEquals("LSPosed", env.frameworkName)
        assertEquals("com.ss.android.ugc.aweme:push", env.processName)
    }

    @Test fun theModulesOwnAppHearsOfTheFrameworkAndIsNoHost() {
        entry.handleLoadPackage(param("io.github.nuke.oss", "io.github.nuke.oss", first = true))
        assertEquals(listOf("LSPosed"), reported)
        assertEquals(0, profile.ready.size)
        // An app of another build may lack the class; that is no reason to fail there.
        entry.handleLoadPackage(param("io.github.nuke.oss", "io.github.nuke.oss", first = true).also { it.classLoader = ClassLoader.getSystemClassLoader().parent })
        assertEquals(1, reported.size)
    }

    @Test fun triesOnlyOnce() {
        repeat(2) { entry.handleLoadPackage(param("com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme", first = true)) }
        assertEquals(1, profile.ready.size)
    }

    @Test fun claimedProcessIsLeftAlone() {
        EntryArbiter(LoaderKind.LIBXPOSED102, 7, props).claim()
        entry.handleLoadPackage(param("com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme", first = true))
        assertEquals(0, profile.ready.size)
    }
}
