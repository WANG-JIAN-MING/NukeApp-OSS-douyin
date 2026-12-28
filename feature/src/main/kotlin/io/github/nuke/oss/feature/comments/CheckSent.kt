package io.github.nuke.oss.feature.comments

import android.app.Activity
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.common.SHARE_ACTION
import io.github.nuke.oss.feature.common.addShareAction
import io.github.nuke.oss.feature.common.ask
import io.github.nuke.oss.feature.common.choose
import io.github.nuke.oss.feature.common.dateText
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.query.defs.ShareQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.log.Log
import java.io.File
import java.io.IOException

/** Keeps the user's own comments and asks whether everybody can see them. */
@Feature(id = "comments.check_sent", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.Sent::class, CommentQueries.WebCookie::class])
@Optional(queries = [
    ShareQueries.ShowPanel::class, ShareQueries.StartAction::class, ShareQueries.ActionLabel::class, ShareQueries.TapAction::class,
    ShareQueries.ShareTool::class, ShareQueries.SharedThing::class,
])
object CheckSent : FeatureEntry {

    val automatic = boolOption(true)
    val delaySeconds = intOption(default = 20, range = 5..600)

    override fun FeatureScope.install() {
        val list = CommentList(File(folder, "sent.json"))
        after(CommentQueries.Sent) {
            if (outcome !is Outcome.Returned) return@after
            val comment = args[0]?.let { Members.fieldOrNull(it, "comment") }?.let(::CommentFacts) ?: return@after
            if (comment.id.isEmpty() || comment.videoId.isEmpty()) return@after
            val sent = CommentList.Entry(comment.videoId, comment.id, comment.text, comment.createdAt.takeIf { it > 0 } ?: (System.currentTimeMillis() / 1000))
            background { list.add(sent) }
            if (config[automatic]) post(config[delaySeconds] * 1000L) { background { ui.toast(ask(sent)) } }
        }
        if (SHARE_ACTION.all(::isAvailable)) addShareAction(R.string.notice_my_comments, android.R.drawable.ic_menu_agenda) { activity, _ -> show(list, activity) }
    }

    private fun FeatureScope.show(list: CommentList, activity: Activity) = background {
        val entries = try {
            list.read()
        } catch (_: IOException) {
            return@background ui.toast(R.string.notice_my_comments_unreadable)
        }
        if (entries.isEmpty()) return@background ui.toast(R.string.notice_my_comments_none)
        val lines = entries.map { "${dateText(it.createdAt * 1000, "MM-dd HH:mm")}  ${it.text.take(30)}" }
        post {
            choose(R.string.notice_my_comments, lines) { at ->
                val chosen = entries[at]
                background {
                    val answer = Strings.get(ask(chosen))
                    post { ask(R.string.notice_my_comments, answer, R.string.notice_open) { openComment(activity, chosen.videoId, chosen.id) } }
                }
            }
        }
    }

    /** Waits for the network; the answer is a string for the user. */
    private fun FeatureScope.ask(comment: CommentList.Entry): Int = try {
        val cookie = queries.method(CommentQueries.WebCookie).apply { isAccessible = true }.invoke(null) as? String
        if (cookie.isNullOrBlank()) throw IOException("Douyin is not logged in on the web")
        when (CommentCheck.ask(comment.videoId, comment.id, cookie)) {
            CommentCheck.Result.VISIBLE -> R.string.notice_comment_visible
            CommentCheck.Result.IN_REVIEW -> R.string.notice_comment_in_review
            CommentCheck.Result.FRIENDS_ONLY -> R.string.notice_comment_friends_only
            CommentCheck.Result.HIDDEN -> R.string.notice_comment_hidden
            CommentCheck.Result.NOT_LISTED -> R.string.notice_comment_not_listed
        }
    } catch (e: IOException) {
        Log.w("comment_check_failed", e)
        R.string.notice_comment_check_failed
    }
}
