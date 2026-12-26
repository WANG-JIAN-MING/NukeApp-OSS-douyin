package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.stringOption
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome

/** Shows the user's own messages in another bubble, if they have one at all. */
@Feature(id = "chat.custom_bubble", category = Category.CHAT, hotToggle = true)
@Requires(queries = [ChatQueries.MessageExtras::class, ChatQueries.MessageIsOwn::class])
object CustomBubble : FeatureEntry {

    val bubble = stringOption(maxLength = 24)

    private const val KEY = "a:chat_bubble"

    override fun FeatureScope.install() {
        val isOwn = queries.method(ChatQueries.MessageIsOwn).apply { isAccessible = true }
        after(ChatQueries.MessageExtras) {
            val id = config[bubble].trim()
            if (id.isEmpty() || !id.all { it in '0'..'9' }) return@after
            @Suppress("UNCHECKED_CAST") // Texts by texts, as the signature in Douyin says.
            val extras = (outcome as? Outcome.Returned)?.value as? MutableMap<String, String> ?: return@after
            val wanted = """{"bubble_id":"$id","bubble_source":"0"}"""
            if (extras[KEY].let { it == null || it == wanted } || isOwn.invoke(receiver) != true) return@after
            try {
                extras[KEY] = wanted
            } catch (_: UnsupportedOperationException) {
                // This one is not meant to change.
            }
        }
    }
}
