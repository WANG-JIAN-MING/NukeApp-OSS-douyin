package io.github.nuke.oss.feature.privacy

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.skip
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Others do not see that the user is typing. */
@Feature(id = "privacy.hide_typing", category = Category.PRIVACY, hotToggle = true)
@Requires(queries = [ChatQueries.SendTyping::class])
object HideTyping : FeatureEntry {
    override fun FeatureScope.install() {
        skip(ChatQueries.SendTyping)
    }
}
