package io.github.nuke.oss.ui

import android.app.Activity
import android.content.res.Resources
import io.github.nuke.oss.ui.bridge.BridgeBackend

/** What :app hands to this module before the settings entry installs. */
class UiEnvironment(
    val backend: BridgeBackend,
    /** The module's own; null when they could not be opened. */
    val resources: () -> Resources?,
    /** Whether the user wants the page dark; null leaves it to the system. */
    val night: () -> Boolean?,
    val debuggable: Boolean,
    /** Starts Douyin again. Main thread; a failure stays inside. */
    val restart: (Activity) -> Unit,
    /** Records that the settings could not be opened or closed. */
    val onFailure: (Throwable) -> Unit,
) {
    /** Opens the settings page; null until the settings entry is there. Main thread. */
    @Volatile
    var open: ((Activity) -> Unit)? = null

    companion object {
        @Volatile
        var current: UiEnvironment? = null
    }
}
