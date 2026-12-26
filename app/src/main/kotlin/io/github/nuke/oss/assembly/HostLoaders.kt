package io.github.nuke.oss.assembly

internal object HostLoaders {
    /**
     * The class loader the host runs with once attached. A hot patch may have replaced the one the framework reported at
     * load time; hooks on that one's classes would install and never run.
     */
    fun current(reported: ClassLoader, attached: ClassLoader?, onReplaced: (ClassLoader) -> Unit): ClassLoader {
        if (attached == null || attached === reported) return reported
        onReplaced(attached)
        return attached
    }
}
