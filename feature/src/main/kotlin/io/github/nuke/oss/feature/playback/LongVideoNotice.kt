package io.github.nuke.oss.feature.playback

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.common.VideoFacts
import io.github.nuke.oss.feature.common.clockText
import io.github.nuke.oss.feature.common.watchFeed
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.util.concurrent.atomic.AtomicBoolean

/** Tells the user of a long video when they come to it. */
@Feature(id = "playback.long_video_notice", category = Category.PLAYBACK, hotToggle = true)
@Requires(queries = [FeedQueries.VideoChanged::class, FeedQueries.PageSelected::class])
object LongVideoNotice : FeatureEntry {

    val minutes = intOption(default = 10, range = 1..600)

    override fun FeatureScope.install() {
        // Nobody chose the first one.
        val first = AtomicBoolean(true)
        watchFeed { video, _ ->
            val length = VideoFacts(video).durationMs ?: 0
            if (!first.getAndSet(false) && length >= config[minutes] * 60_000L) ui.toast(R.string.notice_long_video, clockText(length))
        }
    }
}
