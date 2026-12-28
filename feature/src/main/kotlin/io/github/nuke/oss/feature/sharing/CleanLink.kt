package io.github.nuke.oss.feature.sharing

import android.content.Context
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.common.copyText
import io.github.nuke.oss.query.defs.ShareQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Copies nothing but the link when the user copies the link to a video. */
@Feature(id = "sharing.clean_link", category = Category.SHARING, hotToggle = true)
@Requires(queries = [ShareQueries.CopyLink::class])
object CleanLink : FeatureEntry {

    override fun FeatureScope.install() {
        before(ShareQueries.CopyLink) {
            val link = (args[2] as? String)?.trim()
            // Douyin copies its own text when this fails.
            if (!link.isNullOrEmpty() && (args[1] as? Context)?.copyText(link) == true) returnEarly(null)
        }
    }
}
