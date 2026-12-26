package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.forceResult
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** More than 30 messages can be forwarded at once. */
@Feature(id = "chat.lift_forward_limit", category = Category.CHAT, hotToggle = true)
@Requires(queries = [ChatQueries.ForwardLimit::class])
object LiftForwardLimit : FeatureEntry {
    private const val LIMIT = 1000

    override fun FeatureScope.install() {
        forceResult(ChatQueries.ForwardLimit, LIMIT)
    }
}
