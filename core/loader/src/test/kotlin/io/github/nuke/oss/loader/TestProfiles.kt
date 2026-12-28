package io.github.nuke.oss.loader

import io.github.nuke.oss.runtime.loader.HostScope
import io.github.nuke.oss.runtime.loader.LoaderEnv
import io.github.nuke.oss.runtime.loader.LoaderProfile

class RecordingProfile : LoaderProfile {
    override val moduleId = "io.github.nuke.oss"
    override val hostScope = HostScope("com.ss.android.ugc.aweme", setOf("sandboxed_process"))
    override val buildId = "test+1"
    val ready = mutableListOf<LoaderEnv>()
    override fun onLoaderReady(env: LoaderEnv) {
        ready += env
    }
}

/** Framework parameter classes in the API jars have stub constructors that throw; tests skip them. */
@Suppress("UNCHECKED_CAST")
fun <T> allocate(type: Class<T>): T {
    val unsafeClass = Class.forName("sun.misc.Unsafe")
    val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
    return unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, type) as T
}
