package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumOption
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/** Marks the user's own comments as a topic, a name or a place, which everybody sees. */
@Feature(id = "comments.custom_style", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.Send::class, CommentQueries.TextMark::class])
@Optional(capabilities = [GetAccount::class])
object CustomStyle : FeatureEntry {

    /** Douyin shows the first two in blue. The server may drop what it does not like, so there are both. */
    enum class Style(val type: Int) { TOPIC(1), MENTION(0), PLACE(33) }

    val style = enumOption(Style.TOPIC)

    private const val PLACE_NAME = "[位置]" // i18n-ignore: for the readers of the comment

    override fun FeatureScope.install() {
        val request = queries.method(CommentQueries.Send).parameterTypes[0]
        val fields = generateSequence(request) { it.superclass }.flatMap { it.declaredFields.asSequence() }.filter { !Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }.toList()
        val text = fields.pick(CharSequence::class.java) { it.type == CharSequence::class.java }
        val marks = fields.pick(List::class.java) { Modifier.isFinal(it.modifiers) }
        val mark = queries.clazz(CommentQueries.TextMark).getDeclaredConstructor().apply { isAccessible = true }

        // There is no time to ask for the account when a comment is sent, and one that names nobody would be wrong.
        var user: String? = null
        fun askForUser() = caps.newCall(GetAccount, Unit).enqueue { user = (it as? CapResult.Ok)?.value?.uid }
        askForUser()
        ui.onActivity { _, front -> if (front) askForUser() }
        // ReplaceVoice may send the same one again.
        var last = WeakReference<Any>(null)
        before(CommentQueries.Send) {
            val sent = args[0]?.takeIf { it !== last.get() } ?: return@before
            last = WeakReference(sent)
            val chosen = config[style]
            val name = if (chosen == Style.MENTION) user ?: return@before else null
            val own = (text.get(sent) as? CharSequence)?.takeIf { it.isNotEmpty() } ?: return@before
            @Suppress("UNCHECKED_CAST") // Of what the query found.
            val all = marks.get(sent) as? MutableList<Any?> ?: return@before
            val changed = when (chosen) {
                Style.TOPIC -> own
                // Douyin does not send a comment with nothing but a name.
                Style.MENTION -> "$own@"
                Style.PLACE -> PLACE_NAME + own
            }
            if (all.isEmpty()) {
                try {
                    all += mark.newInstance()
                } catch (_: UnsupportedOperationException) {
                    return@before
                }
            }
            if (changed !== own) text.set(sent, changed)
            for (item in all) {
                if (item == null) continue
                Members.set(item, "type", chosen.type)
                Members.set(item, "start", 0)
                Members.set(item, "end", changed.length)
                if (name != null) Members.set(item, "userId", name)
            }
        }
    }

    /** The one field with a [type], or of several the one that [isIt] tells. */
    private fun List<Field>.pick(type: Class<*>, isIt: (Field) -> Boolean): Field = filter { type.isAssignableFrom(it.type) }.let { it.singleOrNull() ?: it.single(isIt) }
}
