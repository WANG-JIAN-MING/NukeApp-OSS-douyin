package io.github.nuke.oss.feature.playback

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.forceResult
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Every video may play in the background, whatever its copyright. */
@Feature(id = "playback.allow_background", category = Category.PLAYBACK, hotToggle = true)
@Requires(queries = [PlayerQueries.BackgroundBlocked::class])
object AllowBackground : FeatureEntry {
    override fun FeatureScope.install() {
        forceResult(PlayerQueries.BackgroundBlocked, false)
    }
}
