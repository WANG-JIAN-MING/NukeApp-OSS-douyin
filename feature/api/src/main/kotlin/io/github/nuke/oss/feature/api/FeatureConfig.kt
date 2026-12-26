package io.github.nuke.oss.feature.api

/** The options of one installed feature (docs/07 section 4). */
interface FeatureConfig {
    /** The current value of [option], which must belong to this feature; the default when nothing valid is stored. */
    operator fun <T> get(option: Option<T>): T

    /** Runs on the main thread after the module configuration changed, until the feature's scope closes. */
    fun onChange(action: () -> Unit)
}
