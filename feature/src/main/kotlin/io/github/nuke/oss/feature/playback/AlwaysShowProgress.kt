package io.github.nuke.oss.feature.playback

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.forceResult
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Short videos have a progress bar too. */
@Feature(id = "playback.always_show_progress", category = Category.PLAYBACK, hotToggle = true)
@Requires(queries = [PlayerQueries.ProgressHidden::class])
object AlwaysShowProgress : FeatureEntry {
    override fun FeatureScope.install() {
        forceResult(PlayerQueries.ProgressHidden, false)
    }
}
