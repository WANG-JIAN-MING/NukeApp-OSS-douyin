package io.github.nuke.oss.feature.video

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.forceResult
import io.github.nuke.oss.query.defs.VideoQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** The text of a post with pictures can be copied, whatever its author allows. */
@Feature(id = "video.allow_caption_copy", category = Category.VIDEO, hotToggle = true)
@Requires(queries = [VideoQueries.CanCopyCaption::class])
object AllowCaptionCopy : FeatureEntry {
    override fun FeatureScope.install() {
        forceResult(VideoQueries.CanCopyCaption, true)
    }
}
