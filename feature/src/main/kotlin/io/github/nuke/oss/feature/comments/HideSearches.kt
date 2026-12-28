package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.skip
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Leaves out what others searched for. */
@Feature(id = "comments.hide_searches", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.ShowSearches::class])
object HideSearches : FeatureEntry {
    override fun FeatureScope.install() {
        skip(CommentQueries.ShowSearches)
    }
}
