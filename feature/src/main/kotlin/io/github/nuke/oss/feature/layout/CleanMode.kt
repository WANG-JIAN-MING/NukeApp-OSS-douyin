package io.github.nuke.oss.feature.layout

import android.view.Window
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.common.Looks
import io.github.nuke.oss.feature.common.ScreenRules
import io.github.nuke.oss.feature.common.onCloseUi
import io.github.nuke.oss.feature.common.screen
import io.github.nuke.oss.feature.common.showStatusBar
import io.github.nuke.oss.feature.common.watchPlaying
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.ref.WeakReference

/** Leaves only the video on the screen while it plays. */
@Feature(id = "layout.clean_mode", category = Category.LAYOUT, hotToggle = true)
@Requires(queries = [PlayerQueries.Engine::class])
object CleanMode : FeatureEntry {

    val keepProgress = boolOption()
    val hideDanmaku = boolOption()
    val keepInfo = boolOption()
    val hideStatusBar = boolOption()

    /** What is hidden can still be touched. */
    val keepClickable = boolOption()

    /** Others, such as the results of a search, need what lies over their videos. */
    private val SCREENS = setOf("MainActivity", "DetailActivity", "UltraDetailActivity")

    override fun FeatureScope.install() {
        val looks = Looks(this)
        var window = WeakReference<Window>(null)
        fun showBar() {
            window.get()?.showStatusBar(true)
            window.clear()
        }
        onCloseUi(::showBar)
        watchPlaying { isPlaying ->
            val activity = ui.activity
            if (!isPlaying) {
                looks.restore()
                showBar()
            } else if (activity != null && activity.javaClass.simpleName in SCREENS) {
                looks.restore()
                val plan = ScreenRules.clean(screen() ?: return@watchPlaying, ScreenRules.Clean(config[keepProgress], config[hideDanmaku], config[keepInfo]))
                if (config[keepClickable]) looks.fade(plan.covers, 0f) else looks.hide(plan.covers)
                looks.hide(plan.bars)
                if (config[hideStatusBar]) window = WeakReference(activity.window.apply { showStatusBar(false) })
            }
        }
    }
}
