package io.github.nuke.oss.feature.playback

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.mapResult
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** The mode to only listen takes every video. The server may still refuse one. */
@Feature(id = "playback.listen_to_all", category = Category.PLAYBACK, hotToggle = true)
@Requires(queries = [PlayerQueries.MayListen::class])
object ListenToAll : FeatureEntry {
    override fun FeatureScope.install() {
        mapResult<Boolean>(PlayerQueries.MayListen) { true }
    }
}
