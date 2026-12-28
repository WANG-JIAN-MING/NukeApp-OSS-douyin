package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Hides the row of emojis above the keyboard of a chat. */
@Feature(id = "chat.hide_quick_emojis", category = Category.CHAT)
@Requires(queries = [ChatQueries.FillQuickEmojis::class])
object HideQuickEmojis : FeatureEntry {

    override fun FeatureScope.install() {
        val found = queries.methods(ChatQueries.FillQuickEmojis)
        // Where both are there, the older name is that of another method.
        val fill = found.filter { it.name != "initAdapter" }.ifEmpty { found }.singleOrNull() ?: error("Two methods fill the row")
        val all = fill.declaringClass.declaredMethods.filter { method ->
            val first = method.parameterTypes.firstOrNull()
            method.name == fill.name && !method.returnType.let { it.isPrimitive && it != Void.TYPE } &&
                first != null && (first == Any::class.java || List::class.java.isAssignableFrom(first))
        }
        check(all.isNotEmpty()) { "${fill.name} takes no list" }
        before(*all.toTypedArray()) {
            val emojis = args[0] as? MutableList<*> ?: return@before
            try {
                emojis.clear()
            } catch (_: UnsupportedOperationException) {
                // The row does not get it anyway.
            }
            returnEarly(null)
        }
    }
}
