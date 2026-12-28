package io.github.nuke.oss.feature.gestures

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.skip
import io.github.nuke.oss.query.defs.GestureQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** A double tap on a video does nothing. */
@Feature(id = "gestures.disable_double_tap_like", category = Category.GESTURES, hotToggle = true, defaultEnabled = true)
@Requires(queries = [GestureQueries.DoubleTapLike::class])
object DisableDoubleTapLike : FeatureEntry {
    override fun FeatureScope.install() {
        skip(GestureQueries.DoubleTapLike)
    }
}
