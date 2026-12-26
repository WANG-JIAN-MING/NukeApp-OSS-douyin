package io.github.nuke.oss.host.classloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLClassLoader

class HybridClassLoaderTest {
    /** Records requests; returns String for every name it is asked for. */
    private class RecordingHost : ClassLoader(null) {
        val asked = mutableListOf<String>()
        override fun loadClass(name: String): Class<*> {
            asked += name
            return String::class.java
        }
    }

    private val host = RecordingHost()
    private val hybrid = HybridClassLoader(host, javaClass.classLoader, listOf("com.ss.", "com.bytedance."))

    @Test fun hostPrefixesGoToTheHost() {
        assertSame(String::class.java, hybrid.loadClass("com.ss.android.ugc.aweme.app.AwemeApplication"))
        assertEquals(listOf("com.ss.android.ugc.aweme.app.AwemeApplication"), host.asked)
    }

    @Test fun othersStayWithTheModule() {
        assertSame(Unit::class.java, hybrid.loadClass("kotlin.Unit"))
        assertEquals(emptyList<String>(), host.asked)
    }

    @Test fun missingHostClassDoesNotFallBack() {
        val empty = HybridClassLoader(object : ClassLoader(null) {}, javaClass.classLoader, listOf("kotlin."))
        assertThrows(ClassNotFoundException::class.java) { empty.loadClass("kotlin.Unit") }
    }

    /** Stands in for ART's ClassLoader.parent, which the JDK hides from reflection. */
    private class ModuleLoader(@JvmField var parentRef: ClassLoader?) : ClassLoader(null)

    private val parentRef = { ModuleLoader::class.java.getDeclaredField("parentRef") }

    @Test fun installReplacesTheParentOnce() {
        val original = javaClass.classLoader
        val module = ModuleLoader(original)
        assertEquals(InstallResult.Installed, HybridClassLoaders.install(module, host, parentRef))
        val hybrid = module.parentRef as HybridClassLoader
        assertSame(original, hybrid.parent)
        assertEquals(InstallResult.AlreadyInstalled, HybridClassLoaders.install(module, host, parentRef))
    }

    /** Tinker gives a patched Douyin another class loader after the module was loaded. */
    @Test fun aReplacedHostIsAskedFromThenOn() {
        val module = ModuleLoader(javaClass.classLoader)
        HybridClassLoaders.install(module, host, parentRef)
        val patched = RecordingHost()
        assertTrue(HybridClassLoaders.retarget(module, patched, parentRef))
        module.parentRef!!.loadClass("com.bytedance.app.Application")
        assertEquals(listOf("com.bytedance.app.Application"), patched.asked)
        assertEquals(emptyList<String>(), host.asked)
    }

    @Test fun retargetNeedsAnInstalledLoader() {
        assertFalse(HybridClassLoaders.retarget(ModuleLoader(javaClass.classLoader), host, parentRef))
        assertFalse(HybridClassLoaders.retarget(ModuleLoader(javaClass.classLoader), host) { error("no field") })
    }

    @Test fun installFailureIsReportedNotThrown() {
        val result = HybridClassLoaders.install(URLClassLoader(arrayOf(), javaClass.classLoader), host) { error("no field") }
        assertTrue(result is InstallResult.Failed)
    }
}
