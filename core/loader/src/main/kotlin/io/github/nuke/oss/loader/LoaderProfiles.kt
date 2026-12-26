package io.github.nuke.oss.loader

import io.github.nuke.oss.runtime.hook.HookBackend
import io.github.nuke.oss.runtime.loader.LoaderEnv
import io.github.nuke.oss.runtime.loader.LoaderKind
import io.github.nuke.oss.runtime.loader.LoaderProfile
import io.github.nuke.oss.runtime.loader.ModuleArtifact

internal object LoaderProfiles {
    const val APPLICATION_PROFILE = "io.github.nuke.oss.assembly.ApplicationLoaderProfile"

    /** Loads the :app profile by name in the entry's own class loader; :core:loader cannot depend on :app. */
    fun application(): LoaderProfile =
        Class.forName(APPLICATION_PROFILE, true, LoaderProfiles::class.java.classLoader)
            .getDeclaredConstructor()
            .newInstance() as LoaderProfile
}

internal class EntryEnv(
    override val kind: LoaderKind,
    override val frameworkName: String,
    override val frameworkApi: Int,
    override val processName: String,
    override val hostClassLoader: ClassLoader,
    override val moduleClassLoader: ClassLoader,
    override val artifact: ModuleArtifact,
    override val hooks: HookBackend,
) : LoaderEnv
