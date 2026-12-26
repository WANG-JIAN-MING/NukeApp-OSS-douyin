package io.github.nuke.oss.feature.quality

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.mapResult
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Keeps the player from changing to its mode that saves data. */
@Feature(id = "quality.force_high", category = Category.QUALITY, hotToggle = true)
@Requires(queries = [PlayerQueries.SetBitrateQuality::class, PlayerQueries.GetBitrateQuality::class])
object ForceHighQuality : FeatureEntry {
    private const val HIGH = 1

    override fun FeatureScope.install() {
        val set = queries.method(PlayerQueries.SetBitrateQuality)
        check(set.parameterTypes.firstOrNull() == Int::class.javaPrimitiveType) { "The quality is no longer the first argument of $set" }
        before(set) { args[0] = HIGH }
        mapResult<Int>(PlayerQueries.GetBitrateQuality) { HIGH }
    }
}
