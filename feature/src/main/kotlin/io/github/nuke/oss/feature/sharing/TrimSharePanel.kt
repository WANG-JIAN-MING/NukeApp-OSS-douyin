package io.github.nuke.oss.feature.sharing

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.ShareQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.arg

/** Takes the chosen actions out of a video's share panel. */
@Feature(id = "sharing.trim_panel", category = Category.SHARING, hotToggle = true)
@Requires(queries = [ShareQueries.ShowActions::class])
object TrimSharePanel : FeatureEntry {
    /** Douyin's own names of its actions, in upper case. */
    enum class ShareAction {
        CREATE_GROUP_AND_SHARE, SHARE_TO_DAILY, FAMILIAR_RECOMMEND, CHAT_MERGE, CREATE_GROUP_SHARE, DOU_PLUS, COPY, F2F, DISLIKE,
        DOWNLOAD, DUET, PLAY_REMOTE, QR_CODE, LIVE_PHOTO, AWEME_DESKTOP, REPORT, FEEDBACK, REWARD, DOU_SHOP, AD_LIKE, AD_DISLIKE,
        SHARE_COPY_TOKEN,
    }

    val hidden = enumSetOption<ShareAction>()

    override fun FeatureScope.install() {
        before(*queries.methods(ShareQueries.ShowActions).toTypedArray()) {
            val names = config[hidden].mapTo(HashSet()) { it.name.lowercase() }
            val items = arg<MutableList<Any?>?>(0) ?: return@before
            // The host keeps the list, so its own one changes, and only if it has to.
            if (items.any { nameOf(it) in names }) items.removeAll { nameOf(it) in names }
        }
    }

    /** An item wraps its action, which knows its name; both members are named by the obfuscator. */
    private fun nameOf(item: Any?): String? =
        item?.let { Members.fieldOrNull(it, "LIZ") }?.let { Members.callOrNull(it, "LJIIIZ") } as? String
}
