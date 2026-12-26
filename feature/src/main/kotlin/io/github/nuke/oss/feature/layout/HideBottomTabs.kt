package io.github.nuke.oss.feature.layout

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.feature.common.BOTTOM_TABS
import io.github.nuke.oss.feature.common.hideTabs
import io.github.nuke.oss.query.defs.HomeQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Takes the chosen tabs out of the bar at the bottom. */
@Feature(id = "layout.hide_bottom_tabs", category = Category.LAYOUT)
@Requires(queries = [HomeQueries.ListTabs::class])
object HideBottomTabs : FeatureEntry {
    /** Douyin's own names of its tabs, in upper case and without "homepage_". */
    enum class Tab {
        HOME, FAMILIAR, PUBLISH, NOTIFICATION, PROFILE, LUCKY_BAG,
        AI_SEARCH, DUOSHAN_DISCOVERY, MALL, THEATER, FOLLOW, NEARBY,
    }

    val hidden = enumSetOption<Tab>()

    override fun FeatureScope.install() = hideTabs(BOTTOM_TABS) { config[hidden].mapTo(HashSet()) { "homepage_${it.name.lowercase()}" } }
}
