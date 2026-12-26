package io.github.nuke.oss.feature.layout

import android.view.Window
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.common.onCloseUi
import io.github.nuke.oss.feature.common.showStatusBar
import io.github.nuke.oss.feature.common.watchPlaying
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.util.Collections
import java.util.WeakHashMap

/** Hides the status bar once a video plays. */
@Feature(id = "layout.hide_status_bar", category = Category.LAYOUT, hotToggle = true)
@Requires(queries = [PlayerQueries.Engine::class])
object HideStatusBar : FeatureEntry {

    val onlyWhilePlaying = boolOption()

    override fun FeatureScope.install() {
        val windows = Collections.newSetFromMap(WeakHashMap<Window, Boolean>())
        fun showBars() {
            windows.forEach { it.showStatusBar(true) }
            windows.clear()
        }
        onCloseUi(::showBars)
        watchPlaying { isPlaying ->
            if (isPlaying) ui.activity?.window?.let { windows += it.apply { showStatusBar(false) } } else if (config[onlyWhilePlaying]) showBars()
        }
    }
}
