package io.github.nuke.oss.feature.ads

import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.ads.SkipChapterAds.Ad
import io.github.nuke.oss.feature.ads.SkipChapterAds.adAt
import io.github.nuke.oss.query.defs.PlayerQueries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@Suppress("unused", "UNUSED_PARAMETER")
class SkipChapterAdsTest {
    private class Chapter(@JvmField val timestamp: Int)
    private class Data(@JvmField val adChapterIndexList: List<Int>?)
    private class Video(@JvmField val duration: Int)
    private class Aweme(@JvmField val aweme_id: String, ads: List<Int>?, private vararg val starts: Int) {
        @JvmField val chapterData = Data(ads)
        fun getVideo() = Video(100_000)
        fun getMoreChapterList() = starts.map(::Chapter)
    }
    private open class Player { val seeks = ArrayList<Float>(); fun seek(percent: Float) = Unit.also { seeks += percent } }
    private class OwnPlayer : Player()
    private class Host { fun progress(video: Any?, position: Long, a: Any?, b: Any?, c: Any?, d: Int, player: OwnPlayer?) = Unit }

    @Test fun aChapterEndsWhereTheNextOneStarts() {
        assertEquals(Ad(1, 10, 20), adAt(listOf(5, 10, 20), setOf(1), 90, 12, 0))
        assertEquals("the last one ends with the video", Ad(2, 20, 90), adAt(listOf(5, 10, 20), setOf(2), 90, 50, 0))
        assertEquals("two that start together", Ad(1, 10, 90), adAt(listOf(5, 10, 10), setOf(1), 90, 50, 0))
        assertNull(adAt(listOf(5, 10, 20), setOf(1), 90, 25, 0))
        assertNull("before the first", adAt(listOf(5, 10), setOf(0, 1), 90, 2, 0))
        assertEquals(Ad(1, 5, 10), adAt(listOf(5, 10), setOf(1), 90, 7, 1))
    }

    @Test fun eachAdIsSkippedOnce() {
        val progress = Host::class.java.declaredMethods.first { it.name == "progress" }
        val scope = FakeScope(mapOf(PlayerQueries.ChapterProgress to progress)).install(SkipChapterAds)
        val player = OwnPlayer()
        val video = Aweme("7", listOf(2), 0, 10_000, 50_000)
        fun at(position: Long, of: Aweme = video) = scope.call(progress, of, position, null, null, null, 0, player)
        at(5_000)
        assertEquals(emptyList<Float>(), player.seeks)
        // Outside the page of one video the chapter at 0 counts: number 2 is the one from 50 s.
        at(60_000)
        at(61_000)
        assertEquals(listOf(100f), player.seeks)
        at(60_000, Aweme("8", listOf(2), 0, 10_000, 50_000))
        at(60_000, Aweme("9", null, 10_000))
        assertEquals(listOf(100f, 100f), player.seeks)
        assertEquals(List(2) { "0:50, 1:40" }, scope.toasts)
    }
}
