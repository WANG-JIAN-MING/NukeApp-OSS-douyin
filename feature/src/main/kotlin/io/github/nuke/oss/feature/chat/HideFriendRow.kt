package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Hides the row of friends above the list of chats. */
@Feature(id = "chat.hide_friend_row", category = Category.CHAT)
@Requires(queries = [ChatQueries.FriendRow::class])
object HideFriendRow : FeatureEntry {

    override fun FeatureScope.install() {
        val row = queries.method(ChatQueries.FriendRow).declaringClass
        // It may come from a parent, which other lists have too.
        val count = row.methods.single { it.name == "getItemCount" && it.parameterCount == 0 && !it.isBridge }
        before(count) { if (row.isInstance(receiver)) returnEarly(0) }
    }
}
