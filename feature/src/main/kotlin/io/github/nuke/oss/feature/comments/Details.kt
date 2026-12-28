package io.github.nuke.oss.feature.comments

import android.app.Activity
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.common.ObjectSearch
import io.github.nuke.oss.feature.common.SHARE_ACTION
import io.github.nuke.oss.feature.common.addShareAction
import io.github.nuke.oss.feature.common.ask
import io.github.nuke.oss.feature.common.choose
import io.github.nuke.oss.feature.common.copyText
import io.github.nuke.oss.feature.common.dateText
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.feature.common.retry
import io.github.nuke.oss.feature.common.tree
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.query.defs.ShareQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import java.io.File
import java.io.IOException
import java.lang.ref.WeakReference
import kotlin.math.abs

/** Adds buttons to the menu of a comment: one shows all about it, one keeps it to find it again. */
@Feature(id = "comments.details", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.Menu::class, CommentQueries.MenuView::class, CommentQueries.Comment::class])
@Optional(queries = [
    ShareQueries.ShowPanel::class, ShareQueries.StartAction::class, ShareQueries.ActionLabel::class, ShareQueries.TapAction::class,
    ShareQueries.ShareTool::class, ShareQueries.SharedThing::class,
])
object Details : FeatureEntry {

    val bookmarks = boolOption(true)

    private const val TAG = "nuke:comment_details"

    /** The menu of a video has the same view, so a menu belongs to a comment only when both came at about the same time. */
    private const val TOGETHER_MS = 3000L

    override fun FeatureScope.install() {
        val list = CommentList(File(folder, "bookmarks.json"))
        val comments = ObjectSearch(queries.clazz(CommentQueries.Comment))
        // Main thread. Which of the two comes first is not known.
        var comment: Pair<Any, Long>? = null
        var menu: Pair<WeakReference<View>, Long>? = null
        fun join() {
            val (asked, askedAt) = comment ?: return
            val (made, madeAt) = menu ?: return
            if (abs(askedAt - madeAt) > TOGETHER_MS) return
            comment = null
            menu = null
            addButtons(made, CommentFacts(asked), list)
        }
        after(CommentQueries.Menu) {
            val found = (0 until args.size).firstNotNullOfOrNull { comments.find(args[it]) } ?: return@after
            post {
                comment = found to SystemClock.uptimeMillis()
                join()
            }
        }
        val made = queries.clazz(CommentQueries.MenuView).declaredConstructors.single { it.parameterCount == 3 && it.parameterTypes[2] == Int::class.javaPrimitiveType }
        after(made) {
            val view = receiver as? View ?: return@after
            post {
                menu = WeakReference(view) to SystemClock.uptimeMillis()
                join()
            }
        }
        if (SHARE_ACTION.all(::isAvailable)) {
            addShareAction(R.string.notice_bookmarks, android.R.drawable.btn_star, { config[bookmarks] }) { activity, _ -> show(list, activity) }
        }
    }

    /** Below the first part of the menu, once it is there. */
    private fun FeatureScope.addButtons(menu: WeakReference<View>, comment: CommentFacts, list: CommentList) = retry(attempts = 20, delayMs = 50) {
        val root = menu.get() ?: return@retry true
        // Entries are of classes of their own.
        val place = root.tree().firstOrNull { it.javaClass == FrameLayout::class.java && it.parent is LinearLayout }?.parent as? LinearLayout ?: return@retry false
        if (place.findViewWithTag<View>(TAG) != null) return@retry true
        val row = LinearLayout(place.context).apply { tag = TAG }
        fun button(name: Int, action: () -> Unit) = row.addView(
            TextView(place.context).apply {
                text = Strings.get(name)
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                val gap = context.dp(14f).toInt()
                setPadding(gap, gap, gap, gap)
                setOnClickListener { post(action = action) }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        button(R.string.notice_comment_details) { describe(comment) }
        if (config[bookmarks] && comment.id.isNotEmpty() && comment.videoId.isNotEmpty()) button(R.string.notice_bookmark) { keep(comment, list) }
        place.addView(row, 1, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        true
    }

    private fun FeatureScope.describe(comment: CommentFacts) {
        val time = if (comment.createdAt > 0) dateText(comment.createdAt * 1000, "yyyy-MM-dd HH:mm:ss") else ""
        val facts = Strings.get(
            R.string.notice_comment_facts, comment.author, comment.authorId, time, comment.likes, comment.replies, comment.place, comment.status, comment.id,
            comment.videoId, comment.text,
        )
        ask(R.string.notice_comment_details, facts, R.string.notice_copy_text) {
            ui.toast(if (ui.activity?.copyText(comment.text) == true) R.string.notice_copied else R.string.notice_copy_failed)
        }
    }

    private fun FeatureScope.keep(comment: CommentFacts, list: CommentList) = background {
        val done = try {
            list.add(CommentList.Entry(comment.videoId, comment.id, comment.text, comment.createdAt))
            R.string.notice_bookmarked
        } catch (_: IOException) {
            R.string.notice_bookmark_failed
        }
        ui.toast(done)
    }

    private fun FeatureScope.show(list: CommentList, activity: Activity) = background {
        val entries = try {
            list.read()
        } catch (_: IOException) {
            return@background ui.toast(R.string.notice_bookmark_failed)
        }
        if (entries.isEmpty()) return@background ui.toast(R.string.notice_bookmarks_none)
        val lines = listOf(Strings.get(R.string.notice_bookmarks_clear)) + entries.map { entry -> entry.text.take(40).ifBlank { entry.id } }
        post {
            choose(R.string.notice_bookmarks, lines) { at ->
                if (at > 0) return@choose openComment(activity, entries[at - 1].videoId, entries[at - 1].id)
                ask(R.string.notice_bookmarks, Strings.get(R.string.notice_bookmarks_clear_ask), R.string.notice_bookmarks_clear) { background { list.clear() } }
            }
        }
    }
}
