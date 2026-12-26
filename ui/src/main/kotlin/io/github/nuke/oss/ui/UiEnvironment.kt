package io.github.nuke.oss.ui

import android.content.res.AssetManager
import io.github.nuke.oss.ui.bridge.BridgeBackend

/** What :app hands to this module before the settings entry installs. */
class UiEnvironment(
    val backend: BridgeBackend,
    /** The module's own assets; null when its resources could not be opened. */
    val assets: () -> AssetManager?,
    val debuggable: Boolean,
    /** Records that the settings could not be opened or closed. */
    val onFailure: (Throwable) -> Unit,
) {
    companion object {
        @Volatile
        var current: UiEnvironment? = null
    }
}
