package io.github.nuke.oss.assembly

import android.content.Context
import android.content.res.AssetManager
import io.github.nuke.oss.BuildConfig
import io.github.nuke.oss.host.resources.ModuleResources
import io.github.nuke.oss.host.resources.ModuleResourcesResult
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.runtime.config.UiLanguage
import io.github.nuke.oss.runtime.diagnostics.FailurePhase
import io.github.nuke.oss.runtime.diagnostics.FailureRecorder
import io.github.nuke.oss.runtime.diagnostics.OwnerType
import io.github.nuke.oss.runtime.loader.ModuleArtifact
import io.github.nuke.oss.runtime.log.Log

/** The module's resources in the configured language, installed into [Strings]. Main thread, except [assets]. */
internal class LocalizedResources(private val artifact: ModuleArtifact, private val recorder: FailureRecorder) {
    /** Null until the resources were opened. */
    @Volatile
    var assets: AssetManager? = null
        private set
    private var language: UiLanguage? = null

    /** True when the strings changed. A failure is recorded and keeps the strings of the previous language. */
    fun setLanguage(context: Context, language: UiLanguage): Boolean {
        if (language == this.language) return false
        this.language = language
        val error = when (val result = ModuleResources.open(context, BuildConfig.APPLICATION_ID, artifact, language)) {
            is ModuleResourcesResult.Ready -> {
                assets = result.resources.assets
                Strings.install(result.resources)
                Log.i("module_resources ready language=${language.key}")
                return true
            }
            is ModuleResourcesResult.Mismatch ->
                IllegalStateException("build id mismatch expected=${result.expected} found=${result.found}")
            is ModuleResourcesResult.Failed -> result.error
        }
        recorder.record(OwnerType.SYSTEM, "module_resources", FailurePhase.STARTUP, error)
        Log.e("module_resources failed", error)
        return false
    }
}
