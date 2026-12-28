package io.github.nuke.oss.feature.api.runtime

import android.app.Activity
import io.github.nuke.oss.host.ui.Screen
import java.io.File

/** For tests whose features need nothing: there is no screen, and work is dropped. */
object NoSurroundings : Surroundings {
    override val screen: Screen = object : Screen {
        override val activity: Activity? = null
        override fun toast(text: String) = Unit
        override fun post(delayMs: Long, action: () -> Unit): () -> Unit = {}
        override fun listen(change: (Activity, Boolean) -> Unit): () -> Unit = {}
    }

    override fun folder(id: String): File = throw UnsupportedOperationException()
    override fun background(action: () -> Unit) = Unit
}
