package io.github.nuke.oss.feature.feed

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.hook.arg

/** Shows whole numbers where Douyin rounds them. */
@Feature(id = "feed.precise_counts", category = Category.FEED, hotToggle = true)
@Optional(queries = [AppQueries.RoundCount::class, AppQueries.ShowRoomViewers::class, AppQueries.ShowViewers::class])
object PreciseCounts : FeatureEntry {

    val counts = boolOption(true)
    val viewers = boolOption(true)

    override fun FeatureScope.install() {
        check(listOf(AppQueries.RoundCount, AppQueries.ShowRoomViewers, AppQueries.ShowViewers).any(::isAvailable)) { "None of the numbers can be found" }
        if (isAvailable(AppQueries.RoundCount)) before(*queries.methods(AppQueries.RoundCount).toTypedArray()) { if (config[counts]) returnEarly(arg<Long>(0).toString()) }
        if (isAvailable(AppQueries.ShowRoomViewers)) before(AppQueries.ShowRoomViewers) { if (config[viewers]) args[0]?.let(::correct) }
        if (isAvailable(AppQueries.ShowViewers)) {
            before(AppQueries.ShowViewers) {
                val count = arg<Long>(0)
                if (!config[viewers] || count == 0L) return@before
                args[1] = count.toString()
                args[2] = exactCount(args[2] as? String, count)
                // Also where the host hides it.
                args[3] = false
            }
        }
    }

    /** The room knows the number itself next to the texts for it. */
    private fun correct(room: Any) {
        val count = Members.fieldOrNull(room, "user_count") as? Long ?: return
        val texts = Members.fieldOrNull(room, "room_view_stats") ?: return
        (Members.fieldOrNull(texts, "display_long") as? String)?.let { Members.set(texts, "display_long", exactCount(it, count)) }
        for (name in listOf("display_middle", "display_short")) if (Members.fieldOrNull(texts, name) is String) Members.set(texts, name, count.toString())
    }

    // A Latin letter counts as a unit only when no other letter follows, so that "12 watching" keeps its "w".
    private val ROUNDED = Regex("^[0-9][0-9.,]*(?:\\s*[万亿]|[wWkKmMbB](?![A-Za-z]))?") // i18n-ignore: the host's own text

    /** [text] with [count] in place of the number that it starts with; as it is when it starts with none. */
    internal fun exactCount(text: String?, count: Long): String? = text?.let { ROUNDED.replaceFirst(it, count.toString()) }
}
