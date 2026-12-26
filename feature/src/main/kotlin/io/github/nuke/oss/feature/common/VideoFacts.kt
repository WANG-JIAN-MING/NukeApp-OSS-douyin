package io.github.nuke.oss.feature.common

import io.github.nuke.oss.host.reflect.Members

/**
 * What Douyin's model says about one video. Names are those of the server's JSON; whatever the model does not have, or
 * refuses to tell, is null.
 */
internal class VideoFacts(private val video: Any) {
    private val author by part { field(video, "author") }
    private val status by part { field(video, "status") }
    private val file by part { call(video, "getVideo") }
    private val counts by part { call(video, "getStatistics") ?: field(video, "statistics") }

    val type: Int? get() = number(video, "aweme_type")?.toInt()
    val text: String get() = field(video, "desc") as? String ?: ""

    /** Seconds since the epoch. */
    val createdAt: Long? get() = (number(video, "create_time") ?: number(video, "createTime"))?.takeIf { it > 0 }
    val durationMs: Long? get() = number(file, "duration") ?: number(video, "duration")
    val likes: Long? get() = count("digg")
    val comments: Long? get() = count("comment")
    val collects: Long? get() = count("collect")
    val shares: Long? get() = count("share")

    /** Where the server thinks that the author is. */
    val place: String get() = (field(video, "ip_attribution") ?: field(video, "ipAttribution")) as? String ?: ""

    val isAd: Boolean
        get() = type == 9001 || field(video, "is_ads") == true || call(video, "getAd") == true || call(video, "getAwemeRawAd") != null ||
            field(status, "with_fusion_goods") == true || field(status, "with_goods") == true || field(field(video, "commerce_info"), "is_ad") == true ||
            author == null || field(author, "is_ad_fake") == true
    val isLivePhoto: Boolean get() = number(video, "is_live_photo") == 1L
    val isPanorama: Boolean get() = type == 135 && field(file, "format") == "vr"
    val isFromXigua: Boolean get() = type == 107 || number(video, "external_video_type") == 1L
    val isArticle: Boolean get() = field(video, "article_info") != null
    val isStory: Boolean get() = field(video, "story_interactive_label") in STORY_LABELS
    val isGenerated: Boolean get() = field(field(video, "risk_infos"), "content") in GENERATED_LABELS

    /** Some versions of the model have obfuscated names, but still print the real ones. */
    private fun count(what: String): Long? =
        number(counts, "${what}_count") ?: counts?.let { Regex("""\b${what}Count=?(-?\d+)""").find(it.toString())?.groupValues?.get(1)?.toLongOrNull() }

    private fun <T> part(read: () -> T): Lazy<T> = lazy(LazyThreadSafetyMode.NONE, read)
    private fun number(owner: Any?, name: String): Long? = (field(owner, name) as? Number)?.toLong()
    private fun field(owner: Any?, name: String): Any? = owner?.let { quietly { Members.serializedOrNull(it, name) } }
    private fun call(owner: Any?, name: String): Any? = owner?.let { quietly { Members.callOrNull(it, name) } }

    /** Some of the host's getters throw for a video that was only half loaded. */
    private inline fun quietly(read: () -> Any?): Any? = try {
        read()
    } catch (_: Exception) {
        null
    }

    private companion object {
        val STORY_LABELS = setOf("限时日常", "日常") // i18n-ignore: the host's own text
        val GENERATED_LABELS = setOf(
            "作者声明：内容由 AI 生成", // i18n-ignore: the host's own text
            "疑似使用了 AI 生成技术，请谨慎甄别", // i18n-ignore: the host's own text
            "作品含 AI 生成内容", // i18n-ignore: the host's own text
        )
    }
}
