package io.github.nuke.oss.feature.ads

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.AdQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.arg

/** Takes the ads out of the episodes of short dramas. */
@Feature(id = "ads.skip_drama", category = Category.ADS, hotToggle = true)
@Requires(queries = [AdQueries.DramaEpisodes::class])
object SkipDrama : FeatureEntry {
    override fun FeatureScope.install() {
        before(*queries.methods(AdQueries.DramaEpisodes).toTypedArray()) {
            val episodes = arg<MutableList<Any?>?>(0) ?: return@before
            // First, since a list of a fixed length may be in disorder once it has refused.
            val wanted = episodes.filterNotTo(ArrayList(), ::isAd)
            try {
                // The host keeps the list, so its own one changes.
                if (wanted.size < episodes.size) episodes.removeAll(::isAd)
            } catch (_: UnsupportedOperationException) {
                args[0] = wanted
            }
        }
    }

    private fun isAd(episode: Any?): Boolean = episode != null && Members.fieldOrNull(episode, "is_ads") == true
}
