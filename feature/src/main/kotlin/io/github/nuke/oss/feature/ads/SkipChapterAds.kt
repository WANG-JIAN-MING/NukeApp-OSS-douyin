package io.github.nuke.oss.feature.ads

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.common.clockText
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.arg
import java.lang.reflect.Method

/** Jumps over the chapters of long videos that are ads, each once. */
@Feature(id = "ads.skip_chapters", category = Category.ADS, hotToggle = true)
@Requires(queries = [PlayerQueries.ChapterProgress::class])
object SkipChapterAds : FeatureEntry {
    /** A chapter with an ad, from [start] to [end] in ms. */
    internal data class Ad(val index: Int, val start: Int, val end: Int)

    private const val DETAIL = "com.ss.android.ugc.aweme.detail.ui.DetailActivity"
    private const val MAX_VIDEOS = 64

    override fun FeatureScope.install() {
        val progress = queries.method(PlayerQueries.ChapterProgress)
        val seek = checkNotNull(findSeek(progress.parameterTypes[6])) { "${progress.parameterTypes[6]} has no seek(float)" }
        // Chapters that were jumped over: the user may go back to one.
        val skipped = object : LinkedHashMap<String, MutableSet<Int>>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MutableSet<Int>>) = size > MAX_VIDEOS
        }
        before(progress) {
            val video = args[0] ?: return@before
            val player = args[6] ?: return@before
            val length = Members.callOrNull(video, "getVideo")?.let { Members.fieldOrNull(it, "duration") } as? Int ?: return@before
            val ad = adAt(video, length, arg<Long>(1)) { ui.activity?.javaClass?.name == DETAIL } ?: return@before
            val id = Members.serializedOrNull(video, "aweme_id") as? String ?: return@before
            if (!synchronized(skipped) { skipped.getOrPut(id, ::HashSet).add(ad.index) }) return@before
            seek.invoke(player, (ad.end * 100.0 / length).toFloat())
            ui.toast(R.string.notice_chapter_ad, clockText(ad.start.toLong()), clockText(ad.end.toLong()))
        }
    }

    /** Takes a percentage of the video. */
    private fun findSeek(player: Class<*>): Method? = (player.methods.asSequence() + generateSequence(player) { it.superclass }.flatMap { it.declaredMethods.asSequence() })
        .firstOrNull { it.name == "seek" && it.parameterTypes.contentEquals(arrayOf(Float::class.javaPrimitiveType)) }?.apply { isAccessible = true }

    private fun adAt(video: Any, length: Int, position: Long, inDetail: () -> Boolean): Ad? {
        if (length <= 0) return null
        val data = Members.fieldOrNull(video, "chapterData") ?: return null
        val ads = (Members.fieldOrNull(data, "adChapterIndexList") as? List<*>)?.filterIsInstance<Int>()?.toSet() ?: return null
        val chapters = Members.callOrNull(video, "getMoreChapterList") as? List<*> ?: return null
        val starts = chapters.mapNotNull { chapter -> chapter?.let { Members.fieldOrNull(it, "timestamp") } as? Int }
        // Outside the page of one video Douyin counts a first chapter at 0 that is not in its own numbers.
        val kept = starts.filter { it != 0 }
        return adAt(kept, ads, length, position, shift = if (kept.size != starts.size && !inDetail()) 1 else 0)
    }

    /** A chapter ends where the next one starts, the last one with the video. [shift] is how far the numbers of the [ads] are ahead. */
    internal fun adAt(starts: List<Int>, ads: Set<Int>, length: Int, position: Long, shift: Int): Ad? {
        for ((i, start) in starts.withIndex()) {
            val end = starts.getOrNull(i + 1)?.takeIf { it != start } ?: length
            if (position in start..end) return if (i + shift in ads) Ad(i + shift, start, end) else null
        }
        return null
    }
}
