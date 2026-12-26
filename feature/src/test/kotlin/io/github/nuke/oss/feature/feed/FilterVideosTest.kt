package io.github.nuke.oss.feature.feed

import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.api.Option
import io.github.nuke.oss.feature.feed.FilterVideos.Kind
import io.github.nuke.oss.query.defs.FeedQueries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.util.Collections

@Suppress("unused", "UNUSED_PARAMETER", "PropertyName")
class FilterVideosTest {
    private class Host { fun refreshed(videos: List<*>?) = Unit; fun more(videos: List<*>?, last: Boolean) = Unit }
    private object Kinds { @JvmStatic private fun name(video: Any?): String = (video as Video).kind ?: error("half loaded") }

    private class Author(@JvmField val is_ad_fake: Boolean = false)
    private class Counts(@JvmField val digg_count: Long, @JvmField val comment_count: Long = 5, @JvmField val collect_count: Long = 5, @JvmField val share_count: Long = 5)
    private class File(@JvmField val duration: Int = 9_000, @JvmField val format: String = "")
    private class Risk(@JvmField val content: String)
    private open class Video(
        val name: String, @JvmField val aweme_type: Int = 0, @JvmField val desc: String? = null, @JvmField val create_time: Long = 0, private val counts: Counts? = null,
        private val file: File? = null, @JvmField val author: Author? = Author(), val kind: String? = null, @JvmField val is_live_photo: Int = 0, @JvmField val risk_infos: Risk? = null,
        @JvmField val story_interactive_label: String? = null, @JvmField val article_info: Any? = null, @JvmField val external_video_type: Int = 0,
    ) {
        fun getStatistics() = counts
        fun getVideo() = file
        open fun getAwemeRawAd(): Any? = null
    }

    private val refreshed = Host::class.java.getDeclaredMethod("refreshed", List::class.java)
    private val more = Host::class.java.declaredMethods.single { it.name == "more" }
    private val name = Kinds::class.java.declaredMethods.single { it.name == "name" }
    private val scope = FakeScope(mapOf(FeedQueries.ShowRefreshed to refreshed, FeedQueries.ShowMore to more, FeedQueries.KindOfPost to name)).install(FilterVideos)
    private val plain = Video("plain")

    /** The names of what is left next to a video that no rule but one of those for plain videos can match. */
    private fun left(vararg videos: Video): List<String> {
        var shown: List<*>? = null
        scope.call(more, Collections.unmodifiableList(listOf(*videos, Video("last", 77))), false) { shown = it[0] as List<*>; null }
        return shown!!.map { (it as Video).name } - "last"
    }

    private fun <T : Any> only(vararg options: Pair<Option<T>, T>) {
        scope.values.clear()
        scope.values[FilterVideos.kinds] = emptySet<Kind>()
        for ((option, value) in options) scope.values[option] = value
    }

    @Test fun adsGoByDefault() {
        val raw = object : Video("raw") { override fun getAwemeRawAd(): Any = 1 }
        val broken = object : Video("broken") { override fun getAwemeRawAd(): Any? = error("half loaded") }
        assertEquals(listOf("plain", "broken"), left(plain, raw, broken, Video("no author", author = null), Video("fake", author = Author(true)), Video("type", 9001)))
    }

    @Test fun everyKind() {
        val videos = arrayOf(
            Video("generated", 1, risk_infos = Risk("作品含 AI 生成内容")), Video("live", 101), plain, Video("images", 2, kind = "图文"), Video("note", 68, kind = "笔记"),
            Video("moving", 2, is_live_photo = 1, kind = "图文"), Video("music", 117), Video("round", 135, file = File(format = "vr")), Video("xigua", 1, external_video_type = 1),
            Video("daily", 1, story_interactive_label = "日常"), Video("article", 1, article_info = 1), Video("text", 2, kind = "文字"), Video("unknown", 2),
        )
        val gone = mapOf(
            Kind.ADS to emptyList(), Kind.GENERATED to listOf("generated"), Kind.LIVE to listOf("live"), Kind.PLAIN to listOf("plain"), Kind.IMAGES to listOf("images", "unknown"),
            Kind.LIVE_PHOTOS to listOf("moving"), Kind.MUSIC_PROMOTION to listOf("music"), Kind.PANORAMA to listOf("round"), Kind.XIGUA to listOf("xigua"),
            Kind.STORY to listOf("daily"), Kind.ARTICLES to listOf("article"), Kind.TEXT to listOf("text"),
        )
        for (kind in Kind.entries) {
            only(FilterVideos.kinds to setOf(kind))
            assertEquals("$kind", gone.getValue(kind), videos.map { it.name } - left(*videos).toSet())
        }
    }

    @Test fun numbers() {
        fun video(likes: Long) = Video("$likes", counts = Counts(likes), file = File())
        val videos = arrayOf(video(1), video(10), video(100), Video("no numbers"))
        only(FilterVideos.minLikes to 10, FilterVideos.maxLikes to 99)
        assertEquals(listOf("10", "no numbers"), left(*videos))
        only(FilterVideos.minSeconds to 9)
        assertEquals(4, left(*videos).size)
        only(FilterVideos.minSeconds to 10)
        assertEquals(listOf("no numbers"), left(*videos))
        for (option in listOf(FilterVideos.maxComments, FilterVideos.maxCollects, FilterVideos.maxShares)) {
            only(option to 4)
            assertEquals(listOf("no numbers"), left(*videos))
        }
    }

    @Test fun titles() {
        val videos = arrayOf(Video("a", desc = "one\ntwo"), Video("b", desc = "two"), Video("c"))
        only(FilterVideos.titleHas to listOf("onetwo", "x"))
        assertEquals(listOf("b", "c"), left(*videos))
        only(FilterVideos.titleLacks to listOf("two"))
        assertEquals(listOf("a", "b"), left(*videos))
    }

    @Test fun ages() {
        fun video(days: Int) = Video("$days", create_time = System.currentTimeMillis() / 1000 - days * 86_400L - 60)
        val videos = arrayOf(video(1), video(10), Video("unknown"))
        only(FilterVideos.olderThanDays to 5)
        assertEquals(listOf("1", "unknown"), left(*videos))
        only(FilterVideos.newerThanDays to 5)
        assertEquals(listOf("10", "unknown"), left(*videos))
    }

    @Test fun oneVideoStays() {
        only(FilterVideos.kinds to setOf(Kind.PLAIN))
        var shown: Any? = null
        val videos = listOf(plain, Video("other"))
        scope.call(refreshed, videos) { shown = it[0]; null }
        assertEquals(listOf(videos[1]), shown)
        val kept = listOf(Video("live", 101))
        scope.call(refreshed, kept) { shown = it[0]; null }
        assertSame("the host's own list when nothing goes", kept, shown)
        scope.call(refreshed, null) { shown = it[0]; null }
        assertEquals(null, shown)
    }
}
