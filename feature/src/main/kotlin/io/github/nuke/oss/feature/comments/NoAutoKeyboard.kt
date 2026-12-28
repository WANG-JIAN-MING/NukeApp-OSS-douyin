package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.hook.BeforeFrame
import java.lang.reflect.Method

/** Keeps the keyboard down when a video has no comments; a tap still opens it. */
@Feature(id = "comments.no_auto_keyboard", category = Category.COMMENTS, hotToggle = true)
@Optional(queries = [CommentQueries.OpenKeyboardOld::class, CommentQueries.OpenKeyboardNew::class])
object NoAutoKeyboard : FeatureEntry {

    private const val BOARD = "zero_enter_comment_board"

    override fun FeatureScope.install() {
        val old = found(CommentQueries.OpenKeyboardOld).filter { Long::class.javaPrimitiveType in it.parameterTypes }
        val new = found(CommentQueries.OpenKeyboardNew).filter { it.parameterTypes.any { type -> !type.isPrimitive } }
        check(old.isNotEmpty() || new.isNotEmpty()) { "Nothing tells why the keyboard opens" }
        for (open in old) {
            val count = open.parameterTypes.indexOf(Long::class.javaPrimitiveType)
            before(open) { if (args[count] == 0L) keepDown(this@install) }
        }
        for (open in new) before(open) { if ((0 until args.size).any { isAutomatic(args[it]?.toString().orEmpty()) }) keepDown(this@install) }
    }

    private fun FeatureScope.found(query: MethodsQuery): List<Method> = if (isAvailable(query)) queries.methods(query) else emptyList()

    private fun BeforeFrame.keepDown(scope: FeatureScope) {
        returnEarly(null)
        scope.ui.toast(R.string.notice_keyboard_kept)
    }

    /** A request prints where it comes from. */
    internal fun isAutomatic(request: String): Boolean {
        fun value(name: String) = Regex("""\b$name=([^,)\s]+)""").find(request)?.groupValues?.get(1)
        return value("scene") == "DEFAULT" && value("enterMethod") == BOARD && value("clickType") == BOARD
    }
}
