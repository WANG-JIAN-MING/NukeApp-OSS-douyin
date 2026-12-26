package io.github.nuke.oss.feature.layout

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.query.defs.VideoQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Hides the button to follow below the author'\''s picture. */
@Feature(id = "layout.hide_avatar_follow", category = Category.LAYOUT, hotToggle = true)
@Requires(queries = [VideoQueries.ShowFollow::class])
object HideAvatarFollow : FeatureEntry {
    private const val NOT_FOLLOWED = 0
    private const val FOLLOWED = 1

    override fun FeatureScope.install() {
        before(VideoQueries.ShowFollow) { if (args[0] == NOT_FOLLOWED) args[0] = FOLLOWED }
    }
}
