package io.github.nuke.oss.feature.playback

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** A video that was paused stays so when its picture is built again. */
@Feature(id = "playback.no_resume", category = Category.PLAYBACK, hotToggle = true)
@Requires(queries = [PlayerQueries.VideoEvent::class])
object NoResume : FeatureEntry {
    private const val RESUME = 0

    override fun FeatureScope.install() {
        before(PlayerQueries.VideoEvent) {
            if (args[0]?.let { Members.fieldOrNull(it, "type") } == RESUME) returnEarly(null)
        }
    }
}
