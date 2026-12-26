package io.github.nuke.oss.feature.privacy

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.forceResult
import io.github.nuke.oss.query.defs.ProfileQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Others do not see that the user looked at their page. */
@Feature(id = "privacy.hide_profile_visits", category = Category.PRIVACY, hotToggle = true)
@Requires(queries = [ProfileQueries.RecordVisit::class])
object HideProfileVisits : FeatureEntry {
    override fun FeatureScope.install() {
        forceResult(ProfileQueries.RecordVisit, null)
    }
}
