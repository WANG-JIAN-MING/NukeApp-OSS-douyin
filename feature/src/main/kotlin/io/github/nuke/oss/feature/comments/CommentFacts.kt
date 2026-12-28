package io.github.nuke.oss.feature.comments

import android.app.Activity
import android.content.Intent
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.runtime.log.Log

/** Reads what Douyin knows of a comment. Its fields have their JSON names or, in newer versions, those with capital letters. */
internal class CommentFacts(private val comment: Any) {
    private val user get() = read(comment, "user", "user")

    val id: String get() = text(comment, "cid", "cid")
    val videoId: String get() = text(comment, "aweme_id", "awemeId")
    val text: String get() = text(comment, "text", "text")

    /** Seconds since the epoch; 0 when unknown. */
    val createdAt: Long get() = number(comment, "create_time", "createTime") ?: 0
    val likes: Long get() = number(comment, "digg_count", "diggCount") ?: 0
    val replies: Long get() = number(comment, "reply_comment_total", "replyCommentTotal") ?: 0
    val place: String get() = text(comment, "ip_label", "ipLabel")
    val status: Long get() = number(comment, "status", "status") ?: 0
    val author: String get() = text(user, "nickname", "nickname")
    val authorId: String get() = text(user, "uid", "uid")

    /** 1 is a man, 2 a woman; who wrote it comes in one of two fields. */
    val gender: Int?
        get() = sequenceOf(read(comment, "comment_user", "commentUser"), user).firstNotNullOfOrNull { number(it, "gender", "gender")?.toInt()?.takeIf { value -> value in 1..2 } }

    private fun text(owner: Any?, name: String, other: String) = read(owner, name, other) as? String ?: ""
    private fun number(owner: Any?, name: String, other: String) = (read(owner, name, other) as? Number)?.toLong()
    private fun read(owner: Any?, name: String, other: String): Any? = owner?.let { Members.serializedOrNull(it, name) ?: Members.fieldOrNull(it, other) }
}

/** Main thread. Opens a video with its comments at one of them. */
internal fun FeatureScope.openComment(activity: Activity, videoId: String, id: String) {
    val intent = Intent().setClassName(activity.packageName, "com.ss.android.ugc.aweme.detail.ui.DetailActivity")
        .putExtra("comment_list_tab", 1).putExtra("id", videoId).putExtra("cid", id)
        .putExtra("eventType", "click").putExtra("from", "hook").putExtra("enterFrom", "hook")
    try {
        activity.startActivity(intent)
    } catch (e: RuntimeException) {
        Log.w("open_comment_failed", e)
    }
}
