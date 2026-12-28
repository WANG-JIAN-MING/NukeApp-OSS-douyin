package io.github.nuke.oss.feature.feed

import io.github.nuke.oss.feature.api.FeatureConfig
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.IntOption
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.api.stringListOption
import io.github.nuke.oss.feature.common.VideoFacts
import io.github.nuke.oss.feature.common.without
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.Method

/** Takes videos out of the home page before they are shown. One always stays. */
@Feature(id = "feed.filter", category = Category.FEED, hotToggle = true)
@Requires(queries = [FeedQueries.ShowRefreshed::class, FeedQueries.ShowMore::class])
@Optional(queries = [FeedQueries.KindOfPost::class])
object FilterVideos : FeatureEntry {
    enum class Kind { ADS, GENERATED, LIVE, PLAIN, IMAGES, LIVE_PHOTOS, MUSIC_PROMOTION, PANORAMA, XIGUA, STORY, ARTICLES, TEXT }

    val kinds = enumSetOption(Kind.ADS)

    // Zero is no limit.
    val minLikes = limit()
    val maxLikes = limit()
    val minComments = limit()
    val maxComments = limit()
    val minCollects = limit()
    val maxCollects = limit()
    val minShares = limit()
    val maxShares = limit()
    val minSeconds = limit()
    val maxSeconds = limit()
    val titleHas = stringListOption()
    val titleLacks = stringListOption()
    val olderThanDays = intOption(0, 0..36_500)
    val newerThanDays = intOption(0, 0..36_500)

    private fun limit(): IntOption = intOption(0, 0..2_000_000_000)

    private const val TEXT_KIND = "文字" // i18n-ignore: the host's own text
    private const val NOTE_KIND = "笔记" // i18n-ignore: the host's own text
    private const val DAY_MS = 86_400_000L

    override fun FeatureScope.install() {
        val kindOf = if (isAvailable(FeedQueries.KindOfPost)) queries.method(FeedQueries.KindOfPost).apply { isAccessible = true } else null
        before(FeedQueries.ShowRefreshed, FeedQueries.ShowMore) {
            val videos = args[0] as? List<*> ?: return@before
            videos.without { it != null && isUnwanted(it, config, kindOf) }?.let { args[0] = it }
        }
    }

    private fun isUnwanted(video: Any, config: FeatureConfig, kindOf: Method?): Boolean {
        val facts = VideoFacts(video)
        return isOfKind(facts, config[kinds], video, kindOf) || isOutside(facts, config) || hasTitle(facts, config) || hasAge(facts, config)
    }

    private fun isOfKind(facts: VideoFacts, kinds: Set<Kind>, video: Any, kindOf: Method?): Boolean {
        // Posts with text on a picture count as pictures too, but not for the user.
        val name by lazy(LazyThreadSafetyMode.NONE) { kindOf?.let { nameOf(video, it) } }
        return kinds.any { kind ->
            when (kind) {
                Kind.ADS -> facts.isAd
                Kind.GENERATED -> facts.isGenerated
                Kind.LIVE -> facts.type == 101
                Kind.PLAIN -> facts.type == 0 || facts.type == 4
                Kind.IMAGES -> (facts.type == 2 || facts.type == 68) && !facts.isLivePhoto && name != TEXT_KIND && name != NOTE_KIND
                Kind.LIVE_PHOTOS -> facts.isLivePhoto && name != TEXT_KIND && name != NOTE_KIND
                Kind.MUSIC_PROMOTION -> facts.type == 117 || facts.type == 155
                Kind.PANORAMA -> facts.isPanorama
                Kind.XIGUA -> facts.isFromXigua
                Kind.STORY -> facts.isStory
                Kind.ARTICLES -> facts.isArticle
                Kind.TEXT -> name == TEXT_KIND
            }
        }
    }

    private fun nameOf(video: Any, kindOf: Method): String? = try {
        kindOf.invoke(null, video) as? String
    } catch (_: ReflectiveOperationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** What has no numbers, such as a live stream, has no limits either. */
    private fun isOutside(facts: VideoFacts, config: FeatureConfig): Boolean {
        val likes = facts.likes ?: return false
        val comments = facts.comments ?: return false
        val collects = facts.collects ?: return false
        val shares = facts.shares ?: return false
        val seconds = facts.durationMs?.div(1000) ?: return false
        fun wrong(value: Long, min: IntOption, max: IntOption) = config[min].let { it > 0 && value < it } || config[max].let { it > 0 && value > it }
        return wrong(likes, minLikes, maxLikes) || wrong(comments, minComments, maxComments) || wrong(collects, minCollects, maxCollects) ||
            wrong(shares, minShares, maxShares) || wrong(seconds, minSeconds, maxSeconds)
    }

    private fun hasTitle(facts: VideoFacts, config: FeatureConfig): Boolean {
        val title = facts.text.replace("\n", "")
        return config[titleHas].any { it in title } || config[titleLacks].any { it !in title }
    }

    private fun hasAge(facts: VideoFacts, config: FeatureConfig): Boolean {
        val age = System.currentTimeMillis() - (facts.createdAt ?: return false) * 1000
        return config[olderThanDays].let { it > 0 && age > it * DAY_MS } || config[newerThanDays].let { it > 0 && age < it * DAY_MS }
    }
}
