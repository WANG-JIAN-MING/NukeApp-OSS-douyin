package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.PeerNumbersOption
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.peerNumbersOption
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Shows another number of days for a streak. Only the user sees it. */
@Feature(id = "chat.custom_streak_days", category = Category.CHAT, hotToggle = true)
@Requires(queries = [ChatQueries.ShowStreak::class])
object CustomStreakDays : FeatureEntry {

    val days = peerNumbersOption(0..99_999)

    override fun FeatureScope.install() {
        before(ChatQueries.ShowStreak) {
            val all = config[days]
            val id = args[1]?.let { Members.callOrNull(it, "getId") }
            val count = all[id] ?: all[PeerNumbersOption.EVERY] ?: return@before
            args[2]?.let { show(it, count) }
        }
    }

    /** The number itself, and the two texts for it; the obfuscator names them. */
    private fun show(state: Any, count: Int) {
        if (Members.fieldOrNull(state, "LIZLLL") is Int) Members.set(state, "LIZLLL", count)
        for (name in listOf("LJ", "LJFF")) if (Members.typeOrNull(state, name) == String::class.java) Members.set(state, name, count.toString())
    }
}
