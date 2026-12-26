package io.github.nuke.oss.feature.api.runtime

import io.github.nuke.oss.host.ui.Screen
import java.io.File

/** What the process gives every feature beside Hooks, queries and capabilities. */
interface Surroundings {
    val screen: Screen

    /** A folder for the feature [id]; it exists. */
    fun folder(id: String): File

    /** Runs [action] on a thread that may wait. */
    fun background(action: () -> Unit)
}
