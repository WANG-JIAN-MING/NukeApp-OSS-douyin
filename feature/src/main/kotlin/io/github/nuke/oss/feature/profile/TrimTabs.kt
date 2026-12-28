package io.github.nuke.oss.feature.profile

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.feature.common.without
import io.github.nuke.oss.query.defs.ProfileQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Takes the chosen tabs out of the user's own page. */
@Feature(id = "profile.trim_tabs", category = Category.PROFILE)
@Requires(queries = [ProfileQueries.ShowTabs::class])
object TrimTabs : FeatureEntry {

    /** [number] is how Douyin names a tab. */
    enum class Tab(val number: Int) {
        WORKS(0), LIKES(2), MUSIC(3), EFFECTS(4), BUSINESS(5), SHOPS(7), PEOPLE(8), HUB(9), PRIVATE(10), ALBUM(13), SHOWS(14),
        SOUNDS(15), FAVORITES(16), DRAMAS(17), NUMBER_18(18), NUMBER_19(19), TEMPLATES(20), VISITS(22), COLLECTIONS(23),
        CLOSE_FRIENDS(24), SAVED(25), SERVICES(29), LONG_VIDEOS(30), LIVE(32), RECOMMENDED(33), DAILY(38), ENTERTAINMENT(39),
        REVIEWS(45), MERGED_LIKES(100), GUIDE(101), TEST(9999), SERVER(-1),
    }

    val hidden = enumSetOption<Tab>()

    override fun FeatureScope.install() {
        before(ProfileQueries.ShowTabs) {
            val numbers = config[hidden].mapTo(HashSet()) { it.number.toString() }
            (args[1] as? List<*>)?.without { it.toString() in numbers }?.let { args[1] = it }
        }
    }
}
