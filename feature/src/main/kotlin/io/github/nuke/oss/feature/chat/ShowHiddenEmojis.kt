package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.mapResult
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Shows the emojis of the chat that the server marks as hidden. */
@Feature(id = "chat.show_hidden_emojis", category = Category.CHAT, hotToggle = true)
@Requires(queries = [ChatQueries.Emoji::class, ChatQueries.EmojiList::class])
object ShowHiddenEmojis : FeatureEntry {

    override fun FeatureScope.install() {
        val emoji = queries.method(ChatQueries.Emoji).declaringClass
        val lists = queries.method(ChatQueries.EmojiList).declaringClass.declaredMethods
            .filter { it.parameterCount == 0 && it.returnType == List::class.java && !it.isSynthetic }
        check(lists.isNotEmpty()) { "The list of emojis cannot be read" }
        mapResult<List<*>?>(*lists.toTypedArray()) { all ->
            all?.also { for (item in it) if (emoji.isInstance(item) && Members.fieldOrNull(item!!, "hide") is Int) Members.set(item, "hide", 0) }
        }
    }
}
