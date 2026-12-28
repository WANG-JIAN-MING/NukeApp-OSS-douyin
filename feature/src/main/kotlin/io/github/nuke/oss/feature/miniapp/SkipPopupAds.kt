package io.github.nuke.oss.feature.miniapp

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.skip
import io.github.nuke.oss.query.defs.MiniAppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.ProcessKind
import io.github.nuke.oss.runtime.annotation.Requires

/** Mini apps and games show no ads in a window over them. */
@Feature(id = "ads.skip_mini_app_popups", category = Category.ADS, process = [ProcessKind.MAIN, ProcessKind.MINI_APP], hotToggle = true)
@Requires(queries = [MiniAppQueries.ShowPopupAd::class])
object SkipPopupAds : FeatureEntry {
    override fun FeatureScope.install() {
        skip(MiniAppQueries.ShowPopupAd)
    }
}
