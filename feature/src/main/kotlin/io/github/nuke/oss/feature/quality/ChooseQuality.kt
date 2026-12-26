package io.github.nuke.oss.feature.quality

import io.github.nuke.oss.feature.api.FeatureConfig
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumOption
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.common.ObjectSearch
import io.github.nuke.oss.feature.common.Rendition
import io.github.nuke.oss.feature.common.VideoFacts
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.Modifier

/** Plays videos in the quality that the user wants: every address of a video leads to the same file then. */
@Feature(id = "quality.video_quality", category = Category.QUALITY, hotToggle = true)
@Requires(queries = [FeedQueries.VideoPage::class, FeedQueries.SetVideos::class, FeedQueries.VideosChanged::class, FeedQueries.VideosLoaded::class])
object ChooseQuality : FeatureEntry {

    enum class Level { HIGHEST, MEDIUM, LOWEST }

    val level = enumOption(Level.HIGHEST)

    // Zero is no limit.
    val maxSeconds = intOption(default = 0, range = 0..86_400)
    val maxMegabytes = intOption(default = 0, range = 0..10_240)

    override fun FeatureScope.install() {
        val pages = ObjectSearch(queries.clazz(FeedQueries.VideoPage), depth = 4)
        before(FeedQueries.SetVideos) { changeAll(args[0], config) }
        after(FeedQueries.VideosChanged) { changeAll(receiver?.let { Members.callOrNull(it, "getItems") }, config) }
        val step = queries.method(FeedQueries.VideosLoaded)
        val loaded = step.declaringClass.declaredMethods.filter { it.name == step.name && it.parameterCount > 0 && !it.isSynthetic }
        after(*loaded.toTypedArray()) {
            val page = pages.find(args[0]) ?: return@after
            for (field in page.javaClass.fields) {
                if (field.type != List::class.java || Modifier.isStatic(field.modifiers)) continue
                // The class itself may not be public.
                field.isAccessible = true
                changeAll(field.get(page), config)
            }
        }
    }

    private fun changeAll(videos: Any?, config: FeatureConfig) {
        // A copy, since the list may change on another thread.
        for (video in (videos as? List<*>)?.toTypedArray().orEmpty()) if (video != null) change(video, config)
    }

    private fun change(video: Any, config: FeatureConfig) {
        val seconds = (VideoFacts(video).durationMs ?: 0) / 1000
        if (config[maxSeconds].let { it > 0 && seconds > it }) return
        val all = Rendition.allOf(Members.callOrNull(video, "getVideo") ?: return)
        val sizes = Rendition.bySize(all)
        val chosen = when (config[level]) {
            Level.HIGHEST -> sizes.lastOrNull()
            Level.MEDIUM -> sizes.getOrNull(sizes.size / 2)
            Level.LOWEST -> sizes.firstOrNull()
        } ?: return
        if (config[maxMegabytes].let { it > 0 && chosen.size > it * 1024L * 1024 }) return
        all.forEach { it.become(chosen) }
    }
}
