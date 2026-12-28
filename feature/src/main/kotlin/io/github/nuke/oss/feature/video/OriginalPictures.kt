package io.github.nuke.oss.feature.video

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.forceResult
import io.github.nuke.oss.feature.common.VvicPictures
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.DownloadQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.log.Log
import java.io.File

/** Saves the pictures of a post, those that move included, without a watermark and in a format that other apps know. */
@Feature(id = "video.original_pictures", category = Category.VIDEO, hotToggle = true)
@Requires(
    queries = [
        DownloadQueries.SavePictures::class, DownloadQueries.SavedPost::class, DownloadQueries.PlayAddress::class, DownloadQueries.DownloadAddress::class,
        DownloadQueries.HasWatermark::class, DownloadQueries.HasEndLogo::class, DownloadQueries.FinishPictures::class, DownloadQueries.FinishLivePhotos::class,
        DownloadQueries.TaskFiles::class, DownloadQueries.MakeStory::class, DownloadQueries.MakeLongStory::class, DownloadQueries.MarksPictures::class,
        DownloadQueries.MarksLivePhotos::class,
    ],
)
@Optional(queries = [DownloadQueries.DecodeVvic::class])
object OriginalPictures : FeatureEntry {

    override fun FeatureScope.install() {
        forceResult(DownloadQueries.MarksPictures, DownloadQueries.MarksLivePhotos, value = false)

        val post = queries.field(DownloadQueries.SavedPost)
        val playAddress = queries.method(DownloadQueries.PlayAddress).apply { isAccessible = true }
        val downloadAddress = queries.field(DownloadQueries.DownloadAddress)
        val marks = listOf(queries.field(DownloadQueries.HasWatermark), queries.field(DownloadQueries.HasEndLogo))
        before(DownloadQueries.SavePictures) {
            val saved = post.get(receiver) ?: return@before
            if (Members.callOrNull(saved, "isMultiImage") != true) return@before
            for (picture in (Members.fieldOrNull(saved, "images") as? List<*>).orEmpty().filterNotNull()) {
                val plain = Members.fieldOrNull(picture, "urlList") as? List<*>
                if (!plain.isNullOrEmpty()) Members.set(picture, "downloadUrlList", plain)
                val motion = Members.fieldOrNull(picture, "video") ?: continue
                downloadAddress.set(motion, playAddress.invoke(motion) ?: continue)
                for (mark in marks) mark.setBoolean(motion, false)
            }
        }

        if (!isAvailable(DownloadQueries.DecodeVvic)) return
        val vvic = VvicPictures(queries.method(DownloadQueries.DecodeVvic))
        val files = queries.method(DownloadQueries.TaskFiles).apply { isAccessible = true }
        before(DownloadQueries.FinishPictures, DownloadQueries.FinishLivePhotos) { args[0]?.let { convert(vvic, files.invoke(it)) } }
        before(DownloadQueries.MakeStory, DownloadQueries.MakeLongStory) { if (args.size > 2) convert(vvic, args[2]) }
    }

    /** A picture that cannot be converted is saved as it is. */
    private fun convert(vvic: VvicPictures, paths: Any?) {
        for (path in pathsIn(paths)) {
            try {
                vvic.toPng(File(path))
            } catch (e: Exception) {
                Log.w("picture_not_converted", e)
            }
        }
    }

    /** One path, or lists of them in each other. */
    internal fun pathsIn(value: Any?, depth: Int = 0): List<String> = when {
        value is String -> listOf(value)
        value is List<*> && depth < 8 -> value.flatMap { pathsIn(it, depth + 1) }.distinct()
        else -> emptyList()
    }
}
