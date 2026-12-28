package io.github.nuke.oss.feature.gestures

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.feature.common.ask
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.defs.ConfirmQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.hook.Arguments
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/** Asks before the chosen taps do their work: Douyin's method is held back, and called again when the user agrees. */
@Feature(id = "gestures.confirm_taps", category = Category.GESTURES, hotToggle = true)
@Optional(
    queries = [
        ConfirmQueries.Follow::class, ConfirmQueries.Like::class, ConfirmQueries.OpenDaily::class, ConfirmQueries.OpenLiveFromAvatar::class,
        ConfirmQueries.OpenLiveFromCover::class, ConfirmQueries.OpenFullScreen::class, ConfirmQueries.OpenTopic::class, ConfirmQueries.OpenSearch::class,
        ConfirmQueries.LikeComment::class, ConfirmQueries.LikeCommentInOldList::class, ConfirmQueries.LikeCommentInOldestList::class, ConfirmQueries.Collect::class,
    ],
)
object ConfirmTaps : FeatureEntry {
    enum class Tap { FOLLOW, LIKE, DAILY, LIVE, FULL_SCREEN, TOPIC, LIVE_COVER, SEARCH, COMMENT_LIKE, COLLECT }

    val taps = enumSetOption<Tap>()

    /**
     * How [tap] is held back. The first of [queries] that found something counts; [overloads] are its other forms. [answer] is
     * what Douyin gets instead of a boolean.
     */
    private class Rule(
        val tap: Tap,
        val text: Int,
        val action: Int,
        vararg val queries: MethodQuery,
        val overloads: Boolean = true,
        val answer: Boolean? = null,
        val applies: (Arguments) -> Boolean = { true },
    )

    private val RULES = listOf(
        Rule(Tap.FOLLOW, R.string.notice_confirm_follow, R.string.notice_do_follow, ConfirmQueries.Follow, overloads = false, answer = false),
        Rule(Tap.LIKE, R.string.notice_confirm_like, R.string.notice_do_like, ConfirmQueries.Like, overloads = false),
        Rule(Tap.DAILY, R.string.notice_confirm_daily, R.string.notice_open, ConfirmQueries.OpenDaily),
        Rule(Tap.LIVE, R.string.notice_confirm_live, R.string.notice_do_enter, ConfirmQueries.OpenLiveFromAvatar, answer = true, applies = ::isAuthorLive),
        Rule(Tap.FULL_SCREEN, R.string.notice_confirm_full_screen, R.string.notice_do_enter, ConfirmQueries.OpenFullScreen),
        Rule(Tap.TOPIC, R.string.notice_confirm_topic, R.string.notice_open, ConfirmQueries.OpenTopic),
        Rule(Tap.LIVE_COVER, R.string.notice_confirm_live, R.string.notice_do_enter, ConfirmQueries.OpenLiveFromCover),
        Rule(Tap.SEARCH, R.string.notice_confirm_search, R.string.notice_open, ConfirmQueries.OpenSearch),
        Rule(
            Tap.COMMENT_LIKE, R.string.notice_confirm_comment_like, R.string.notice_do_like,
            ConfirmQueries.LikeComment, ConfirmQueries.LikeCommentInOldList, ConfirmQueries.LikeCommentInOldestList,
        ),
        Rule(Tap.COLLECT, R.string.notice_confirm_collect, R.string.notice_do_collect, ConfirmQueries.Collect, overloads = false),
    )

    /** The tap that goes on in this thread because the user agreed. */
    private val agreed = ThreadLocal<Tap?>()

    override fun FeatureScope.install() = hold { rule, onAction -> ask(R.string.notice_confirm_title, Strings.get(rule.text), rule.action, onAction) }

    /** For tests. */
    internal fun FeatureScope.installWith(ask: (tap: Tap, onAction: () -> Unit) -> Boolean) = hold { rule, onAction -> ask(rule.tap, onAction) }

    private fun FeatureScope.hold(ask: (Rule, () -> Unit) -> Boolean) {
        val found = RULES.mapNotNull { rule ->
            val query = rule.queries.firstOrNull(::isAvailable) ?: return@mapNotNull null
            rule to formsOf(queries.method(query), rule).ifEmpty { return@mapNotNull null }
        }
        check(found.isNotEmpty()) { "Douyin has none of the taps" }
        for ((rule, methods) in found) {
            before(*methods.toTypedArray()) {
                if (rule.tap !in config[taps] || agreed.get() == rule.tap || !rule.applies(args)) return@before
                val method = target as Method
                val owner = receiver
                val arguments = Array(args.size) { args[it] }
                // Where no dialog can be shown, the tap is not lost.
                if (ask(rule) { goOn(rule.tap, method, owner, arguments) }) returnEarly(if (method.returnType == Void.TYPE) null else rule.answer)
            }
        }
    }

    /** Only what can be held back: a call whose result nobody knows goes on. */
    private fun formsOf(found: Method, rule: Rule): List<Method> {
        val all = if (rule.overloads) found.declaringClass.declaredMethods.filter { it.name == found.name && !it.isSynthetic } else listOf(found)
        return all.filter { it.returnType == Void.TYPE || rule.answer != null && it.returnType == Boolean::class.javaPrimitiveType }.onEach { it.isAccessible = true }
    }

    /** The call as it was. Others may still hook it, and it may pass through further forms of the same tap. */
    private fun goOn(tap: Tap, method: Method, owner: Any?, arguments: Array<Any?>) {
        agreed.set(tap)
        try {
            method.invoke(owner, *arguments)
        } catch (e: InvocationTargetException) {
            throw e.targetException
        } finally {
            agreed.remove()
        }
    }

    private fun isAuthorLive(arguments: Arguments): Boolean {
        val author = (if (arguments.size > 2) arguments[2] else null)?.let { Members.fieldOrNull(it, "author") } ?: return false
        return (Members.fieldOrNull(author, "live_status") as? Number)?.toInt() == 1
    }
}
