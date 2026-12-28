package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.common.choose
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.ChatScreenQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicReference

/** Asks for the result of dice and of rock, paper, scissors before the message is sent. */
@Feature(id = "chat.choose_game_result", category = Category.CHAT, hotToggle = true)
@Requires(queries = [ChatScreenQueries.Message::class, ChatScreenQueries.SendStep::class])
object ChooseGameResult : FeatureEntry {

    override fun FeatureScope.install() {
        val message = queries.clazz(ChatScreenQueries.Message)
        val step = queries.method(ChatScreenQueries.SendStep)
        val steps = step.declaringClass.declaredMethods.filter { it.name == step.name && it.parameterTypes.firstOrNull() == message }.onEach { it.isAccessible = true }
        check(steps.all { it.returnType == Void.TYPE }) { "The answer of ${step.name} is needed at once" }

        // One form of the step calls another; the user is asked only once.
        val decided = AtomicReference<WeakReference<Any>>()
        for (form in steps) before(form) {
            val sent = args[0]?.takeIf { it !== decided.get()?.get() } ?: return@before
            val game = GameContent.of(ChatMessage(sent).content) ?: return@before
            decided.set(WeakReference(sent))
            val owner = receiver
            val arguments = Array(args.size) { args[it] }
            returnEarly(null)
            post {
                // The one after the results leaves the choice to Douyin. Whoever closes the dialog sends nothing.
                val isShown = choose(R.string.notice_game_title, results(game.kind) + Strings.get(R.string.notice_game_random)) { at ->
                    if (at < results(game.kind).size) {
                        game.withResult(at)?.let { Members.call(sent, "setContent", it) } ?: ui.toast(R.string.notice_game_failed)
                    }
                    form.invoke(owner, *arguments)
                }
                if (!isShown) form.invoke(owner, *arguments)
            }
        }
    }

    private fun results(kind: GameContent.Kind): List<String> = when (kind) {
        GameContent.Kind.HANDS -> listOf(R.string.notice_game_scissors, R.string.notice_game_rock, R.string.notice_game_paper).map { Strings.get(it) }
        GameContent.Kind.DICE -> (1..6).map { it.toString() }
    }
}
