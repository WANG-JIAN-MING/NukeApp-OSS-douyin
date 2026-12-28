package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.MessageQueries
import io.github.nuke.oss.query.defs.StreakQueries
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/** Makes the emoji that Douyin's own shortcut for streaks sends. Douyin loads what it needs once a chat or the panel with emojis was open. */
internal class StreakEmoji private constructor(
    private val interaction: Method,
    private val settings: Method,
    private val toEmoji: Method,
    private val resources: Method,
    private val loaderOwner: Method,
    private val newContent: Method,
) {
    /** Throws when Douyin has nothing to make it from yet, or something else than expected. */
    fun create(): Any {
        val service = instance(interaction.declaringClass, interaction.declaringClass)
        val entry = ready(call(interaction, service, "highlight_streak", null, null, false))
        val name = ready(Members.callOrNull(entry, "getName") as? String)
        val conf = ready(call(settings, null, instance(settings.declaringClass, settings.declaringClass), name, false, null, 6))
        // b is the kind of the message, e the name of the resource.
        check(Members.fieldOrNull(conf, "b") == INTERACTIVE) { "Douyin's message for streaks is no interactive emoji" }
        val wanted = ready(Members.fieldOrNull(conf, "e") as? String)
        val loaded = ready(call(resources, instance(loaderOwner.declaringClass, resources.declaringClass)) as? List<*>)
        val resource = ready(loaded.filterNotNull().singleOrNull { Members.callOrNull(it, "getDisplayName") == wanted })
        check(Members.callOrNull(resource, "getHide") != true) { "Douyin hides the emoji for streaks" }
        val content = checkNotNull(call(newContent, null, checkNotNull(call(toEmoji, null, resource, false)) { "Douyin made no emoji" })) { "Douyin made no content" }
        check(Members.fieldOrNull(content, "type") == INTERACTIVE_MESSAGE) { "Douyin made another kind of emoji" }
        // The shortcut fills these in after it made the content.
        Members.set(content, "stickerType", 12)
        Members.set(content, "emojiType", "lite_emoji")
        Members.set(content, "emojiFrom", "lite")
        return content
    }

    private fun <T : Any> ready(value: T?): T = checkNotNull(value) { Strings.get(R.string.notice_streak_emoji_not_ready) }

    /** The only object of [type], which a static field of [owner] holds. */
    private fun instance(owner: Class<*>, type: Class<*>): Any =
        ready(owner.declaredFields.firstOrNull { Modifier.isStatic(it.modifiers) && it.type == type }?.apply { isAccessible = true }?.get(null))

    private fun call(method: Method, owner: Any?, vararg arguments: Any?): Any? = try {
        method.apply { isAccessible = true }.invoke(owner, *arguments)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }

    companion object {
        private const val INTERACTIVE = 5
        private const val INTERACTIVE_MESSAGE = 507
        private val NEEDS = listOf(
            StreakQueries.Interaction, StreakQueries.Settings, StreakQueries.ToEmoji, StreakQueries.Resources, StreakQueries.LoaderOwner, StreakQueries.NewContent,
            MessageQueries.NewSender, MessageQueries.SetContent, MessageQueries.SetUser, MessageQueries.Send, MessageQueries.SenderTask, MessageQueries.TaskConversation,
        )

        /** Null when this Douyin does not have what it takes. */
        fun of(scope: FeatureScope): StreakEmoji? = with(scope.queries) {
            if (!NEEDS.all(scope::isAvailable)) return null
            StreakEmoji(
                method(StreakQueries.Interaction), method(StreakQueries.Settings), method(StreakQueries.ToEmoji), method(StreakQueries.Resources),
                method(StreakQueries.LoaderOwner), method(StreakQueries.NewContent),
            )
        }
    }
}
