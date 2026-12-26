package io.github.nuke.oss.feature.layout

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.Pending
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.common.Looks
import io.github.nuke.oss.feature.common.ScreenRules
import io.github.nuke.oss.feature.common.screen
import io.github.nuke.oss.feature.common.watchFeed
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Lets a video show through what lies over it. */
@Feature(id = "layout.control_opacity", category = Category.LAYOUT, hotToggle = true)
@Requires(queries = [FeedQueries.VideoChanged::class, FeedQueries.PageSelected::class])
object ControlOpacity : FeatureEntry {

    val bottom = percent()
    val top = percent()
    val right = percent()

    private fun percent() = intOption(default = 100, range = 1..100)

    /** Douyin itself sets some of them again after a new video has started. */
    private val AGAIN_MS = listOf(0L, 300L, 800L, 1500L)

    override fun FeatureScope.install() {
        val looks = Looks(this)
        val next = ArrayList<Pending>()
        fun apply() {
            looks.restore()
            val parts = listOf(bottom, top, right).map { config[it] }
            if (parts.all { it == 100 }) return
            val regions = ScreenRules.regions(screen() ?: return)
            for ((views, part) in listOf(regions.bottom, regions.top, regions.right).zip(parts)) if (part < 100) looks.fade(views, part / 100f)
        }
        watchFeed { _, _ ->
            post {
                next.forEach(Pending::cancel)
                next.clear()
                AGAIN_MS.mapTo(next) { post(it, ::apply) }
            }
        }
    }
}
