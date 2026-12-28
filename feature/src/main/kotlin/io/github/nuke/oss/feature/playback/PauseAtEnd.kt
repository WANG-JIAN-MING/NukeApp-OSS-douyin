package io.github.nuke.oss.feature.playback

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** A video stops at its end and does not start again. */
@Feature(id = "playback.pause_at_end", category = Category.PLAYBACK, hotToggle = true)
@Requires(queries = [PlayerQueries.PlayerEvent::class, PlayerQueries.Pause::class])
object PauseAtEnd : FeatureEntry {
    private const val COMPLETED = 7

    override fun FeatureScope.install() {
        val pause = queries.method(PlayerQueries.Pause).apply { isAccessible = true }
        after(PlayerQueries.PlayerEvent) {
            if (args[0]?.let { Members.callOrNull(it, "getStatus") } == COMPLETED) pause.invoke(receiver, true)
        }
    }
}
