package io.github.nuke.oss.feature.feed

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.forceResult
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** The feed keeps its videos when the user comes back to it. */
@Feature(id = "feed.keep_on_return", category = Category.FEED, hotToggle = true)
@Requires(queries = [FeedQueries.ResumeGate::class])
object KeepOnReturn : FeatureEntry {
    override fun FeatureScope.install() {
        forceResult(FeedQueries.ResumeGate, true)
    }
}
