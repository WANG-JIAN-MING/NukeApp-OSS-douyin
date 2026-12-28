package io.github.nuke.oss.feature.quality

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.api.mapResult
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Sets how many videos are kept for times without a network. */
@Feature(id = "quality.offline_cache_count", category = Category.QUALITY, hotToggle = true)
@Requires(queries = [AppQueries.CacheLimit::class])
object OfflineCacheCount : FeatureEntry {
    /** 0 leaves it to Douyin. */
    val count = intOption(default = 0, range = 0..9999)

    override fun FeatureScope.install() {
        mapResult<Int>(AppQueries.CacheLimit) { own -> config[count].takeIf { it > 0 } ?: own }
    }
}
