package io.github.nuke.oss.feature.video

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.DownloadQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Saves the video that is played, which has no watermark. */
@Feature(id = "video.download_original", category = Category.VIDEO, hotToggle = true)
@Requires(queries = [DownloadQueries.SaveAddress::class, DownloadQueries.PlayAddress::class])
object DownloadOriginal : FeatureEntry {

    override fun FeatureScope.install() {
        val playAddress = queries.method(DownloadQueries.PlayAddress).apply { isAccessible = true }
        before(DownloadQueries.SaveAddress) {
            val video = args[0]?.let { Members.callOrNull(it, "getVideo") } ?: return@before
            playAddress.invoke(video)?.let(::returnEarly)
        }
    }
}
