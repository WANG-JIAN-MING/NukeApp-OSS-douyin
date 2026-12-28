package io.github.nuke.oss.feature.privacy

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumOption
import io.github.nuke.oss.feature.api.peerListOption
import io.github.nuke.oss.feature.common.ObjectSearch
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Others do not see that the user has read their messages, in every chat or in some. */
@Feature(id = "privacy.hide_read", category = Category.PRIVACY, hotToggle = true)
@Requires(queries = [ChatQueries.MarkRead::class, ChatQueries.SendRead::class, ChatQueries.Conversation::class])
object HideRead : FeatureEntry {
    enum class Mode { ALL, LISTED, UNLISTED }

    val mode = enumOption(Mode.ALL)
    val chats = peerListOption()

    override fun FeatureScope.install() {
        val conversations = ObjectSearch(queries.clazz(ChatQueries.Conversation))
        before(ChatQueries.MarkRead, ChatQueries.SendRead) {
            val listed by lazy(LazyThreadSafetyMode.NONE) {
                val conversation = (0 until args.size).firstNotNullOfOrNull { conversations.find(args[it]) }
                // A conversation that cannot be found counts as one that is not in the list.
                conversation != null && Members.callOrNull(conversation, "getConversationId") in config[chats]
            }
            val hide = when (config[mode]) {
                Mode.ALL -> true
                Mode.LISTED -> listed
                Mode.UNLISTED -> !listed
            }
            if (hide) returnEarly(null)
        }
    }
}
