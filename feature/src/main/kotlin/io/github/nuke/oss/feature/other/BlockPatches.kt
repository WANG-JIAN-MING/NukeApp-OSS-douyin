package io.github.nuke.oss.feature.other

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.skip
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.ProcessKind
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.annotation.Stage

/** Douyin does not replace its own code by patches from the server. Every process loads them by itself. */
@Feature(id = "other.block_patches", category = Category.OTHER, stage = Stage.CRITICAL, process = [ProcessKind.MAIN, ProcessKind.MINI_APP, ProcessKind.OTHER])
@Requires(queries = [AppQueries.StartPatches::class, AppQueries.FetchPatches::class])
object BlockPatches : FeatureEntry {
    override fun FeatureScope.install() {
        skip(AppQueries.StartPatches, AppQueries.FetchPatches)
    }
}
