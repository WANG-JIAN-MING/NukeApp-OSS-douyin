package io.github.nuke.oss.host.classloader

import java.lang.reflect.Field

/**
 * Parent of the module class loader (docs/12 section 3): host-prefixed names go to the host class loader only, every
 * other name to the original parent, so the module keeps its own Kotlin runtime.
 */
class HybridClassLoader(
    @Volatile internal var host: ClassLoader,
    parent: ClassLoader?,
    private val prefixes: List<String> = HOST_PREFIXES,
) : ClassLoader(parent) {
    override fun loadClass(name: String, resolve: Boolean): Class<*> =
        if (prefixes.any(name::startsWith)) host.loadClass(name) else super.loadClass(name, resolve)
}

sealed interface InstallResult {
    data object Installed : InstallResult
    data object AlreadyInstalled : InstallResult
    data class Failed(val error: Throwable) : InstallResult
}

object HybridClassLoaders {
    /** Sends host names to [host] from now on; false when no [HybridClassLoader] is installed. Classes found before stay as they are. */
    fun retarget(
        module: ClassLoader,
        host: ClassLoader,
        parentField: () -> Field = { ClassLoader::class.java.getDeclaredField("parent") },
    ): Boolean = try {
        val hybrid = parentField().apply { isAccessible = true }.get(module) as? HybridClassLoader
        hybrid?.host = host
        hybrid != null
    } catch (t: Throwable) {
        if (t is VirtualMachineError) throw t
        false
    }

    /**
     * Replaces the module class loader's parent with a [HybridClassLoader]; never throws. [parentField] is injected
     * because the JDK hides ClassLoader's fields from reflection, while ART exposes ClassLoader.parent.
     */
    fun install(
        module: ClassLoader,
        host: ClassLoader,
        parentField: () -> Field = { ClassLoader::class.java.getDeclaredField("parent") },
    ): InstallResult = try {
        val field = parentField().apply { isAccessible = true }
        synchronized(module) {
            val parent = field.get(module) as ClassLoader?
            if (parent is HybridClassLoader) {
                InstallResult.AlreadyInstalled
            } else {
                field.set(module, HybridClassLoader(host, parent))
                InstallResult.Installed
            }
        }
    } catch (t: Throwable) {
        if (t is VirtualMachineError) throw t
        InstallResult.Failed(t)
    }
}
