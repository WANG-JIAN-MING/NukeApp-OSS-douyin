package io.github.nuke.oss.feature.layout

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.common.clearNavigationBar
import io.github.nuke.oss.feature.common.watchFeed
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Lets a video show through the navigation bar of Android. */
@Feature(id = "layout.transparent_navigation_bar", category = Category.LAYOUT)
@Requires(queries = [FeedQueries.VideoChanged::class, FeedQueries.PageSelected::class])
object TransparentNavigationBar : FeatureEntry {

    override fun FeatureScope.install() {
        // Each time, since Douyin sets its own colour now and then.
        watchFeed { _, _ -> post { ui.activity?.window?.clearNavigationBar() } }
    }
}
