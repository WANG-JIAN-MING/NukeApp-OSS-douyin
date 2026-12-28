package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.stringListOption
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.log.Log
import java.util.concurrent.ConcurrentHashMap

/** Takes tabs out of the panel, by Douyin's own numbers; the log has those that Douyin uses. */
@Feature(id = "comments.hide_tabs", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.HasTab::class])
object HideTabs : FeatureEntry {

    val types = stringListOption()

    private const val MAX_LOGGED = 32
    private val seen: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    override fun FeatureScope.install() {
        before(CommentQueries.HasTab) {
            val type = args[0]?.let { Members.callOrNull(it, "getPageType") } as? Int ?: return@before
            if (seen.size < MAX_LOGGED && seen.add(type)) Log.i("comment_tab_seen type=$type")
            if (config[types].any { it.trim() == type.toString() }) returnEarly(false)
        }
    }
}
