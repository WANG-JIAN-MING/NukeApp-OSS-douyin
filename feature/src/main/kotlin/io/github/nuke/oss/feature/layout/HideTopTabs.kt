package io.github.nuke.oss.feature.layout

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.feature.common.TOP_TABS
import io.github.nuke.oss.feature.common.hideTabs
import io.github.nuke.oss.query.defs.HomeQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Takes the chosen tabs out of the strip above the videos. */
@Feature(id = "layout.hide_top_tabs", category = Category.LAYOUT)
@Requires(queries = [HomeQueries.ListTabs::class])
object HideTopTabs : FeatureEntry {
    /** Douyin's own names of its tabs, in upper case and without "homepage_". */
    enum class Tab {
        HOT_CONTAINER, MEDIUMVIDEO, HANGOUT, TABLIVE, NEARBY, FOLLOW,
        MALL, GROUPON, PAD_HOT, LEARN, PAD_GAME, PAD_CAMPAIGN,
        PAD_WEB, XTAB, SHOPPING_LITE, PAD_CINEMA, PAD_KIDS_V2, NOVEL_LITE,
        MULTIPLE_CONTENT, VIDEO_HOTSOON, PLAYLET_STREAM,
    }

    val hidden = enumSetOption<Tab>()

    override fun FeatureScope.install() = hideTabs(TOP_TABS) { config[hidden].mapTo(HashSet()) { "homepage_${it.name.lowercase()}" } }
}
