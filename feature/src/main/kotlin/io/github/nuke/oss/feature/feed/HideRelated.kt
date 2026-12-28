package io.github.nuke.oss.feature.feed

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** A tap on the text of a video opens the whole text only. */
@Feature(id = "feed.hide_related", category = Category.FEED, hotToggle = true)
@Requires(queries = [FeedQueries.OpenRelated::class])
object HideRelated : FeatureEntry {
    private val PLACES = setOf("click_caption", "click_btn", "click_blank")

    override fun FeatureScope.install() {
        before(FeedQueries.OpenRelated) {
            // With null Douyin goes on to the next handler, which opens the text.
            if (args[2] in PLACES) returnEarly(null)
        }
    }
}
