package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.forceResult
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Every message can be forwarded. */
@Feature(id = "chat.allow_any_forward", category = Category.CHAT, hotToggle = true)
@Requires(queries = [ChatQueries.CanForward::class])
object AllowAnyForward : FeatureEntry {
    override fun FeatureScope.install() {
        val checks = queries.methods(ChatQueries.CanForward).filterNot { it.isBridge || it.isSynthetic }
        // Another name would be another question about the message.
        check(checks.distinctBy { it.name }.size == 1) { "The action has several checks: $checks" }
        forceResult(*checks.toTypedArray(), value = true)
    }
}
