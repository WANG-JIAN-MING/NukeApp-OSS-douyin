package io.github.nuke.oss.feature.other

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.skip
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Douyin does not look for a new version of itself. */
@Feature(id = "other.disable_update_checks", category = Category.OTHER, hotToggle = true)
@Requires(queries = [AppQueries.CheckUpdate::class])
object DisableUpdateChecks : FeatureEntry {
    override fun FeatureScope.install() {
        skip(AppQueries.CheckUpdate)
    }
}
