package io.github.nuke.oss.feature.comments

import android.app.Activity
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.feature.api.mapResult
import io.github.nuke.oss.feature.common.MediaSaver
import io.github.nuke.oss.feature.common.VvicPictures
import io.github.nuke.oss.feature.common.mediaUrls
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.query.defs.DownloadQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome
import org.json.JSONException
import org.json.JSONObject

/** Saves spoken comments and stickers: the entry that Douyin has for pictures appears for them too. */
@Feature(id = "comments.save_media", category = Category.COMMENTS, hotToggle = true)
@Requires(
    queries = [
        CommentQueries.CanSave::class, CommentQueries.Save::class, CommentQueries.AllowedEntries::class, CommentQueries.SaveSubject::class,
        CommentQueries.SubjectComment::class, CommentQueries.VoiceAddresses::class,
    ],
)
@Optional(queries = [DownloadQueries.DecodeVvic::class])
object SaveMedia : FeatureEntry {
    enum class Media { VOICE, STICKER }

    val kinds = enumSetOption(Media.VOICE, Media.STICKER)

    private class Found(val urls: List<String>, val isAudio: Boolean)

    override fun FeatureScope.install() {
        val vvic = if (isAvailable(DownloadQueries.DecodeVvic)) VvicPictures(queries.method(DownloadQueries.DecodeVvic)) else null
        val saver = MediaSaver(this, "comment", vvic)
        val subject = queries.field(CommentQueries.SaveSubject)
        val commentOf = queries.field(CommentQueries.SubjectComment)
        val voiceAddresses = queries.field(CommentQueries.VoiceAddresses)
        fun mediaIn(subject: Any?): Found? {
            val comment = subject?.let(commentOf::get) ?: return null
            val kinds = config[kinds]
            val voice = if (Media.VOICE in kinds) Members.fieldOrNull(comment, "commentAudio")?.let { voiceUrls(voiceAddresses.get(it)) }.orEmpty() else emptyList()
            if (voice.isNotEmpty()) return Found(voice, isAudio = true)
            val sticker = if (Media.STICKER in kinds) Members.fieldOrNull(comment, "emoji")?.let(::stickerUrls).orEmpty() else emptyList()
            return if (sticker.isEmpty()) null else Found(sticker, isAudio = false)
        }

        mapResult<Boolean>(CommentQueries.CanSave) { it || mediaIn(subject.get(receiver)) != null }
        after(CommentQueries.AllowedEntries) {
            val allowed = (outcome as? Outcome.Returned)?.value as? Set<*> ?: return@after
            if (mediaIn(args[0]) != null) outcome = Outcome.Returned(LinkedHashSet(allowed).apply { add("save_image") })
        }
        before(CommentQueries.Save) {
            val media = mediaIn(subject.get(receiver)) ?: return@before
            val activity = Members.callOrNull(checkNotNull(receiver), "getActivity") as? Activity ?: ui.activity ?: return@before
            returnEarly(null)
            saver.save(activity, media.urls, media.isAudio)
        }
    }

    private fun voiceUrls(json: Any?): List<String> = try {
        val first = JSONObject(json as? String ?: "{}").optJSONArray("video_list")?.optJSONObject(0)
        mediaUrls(listOf(first?.opt("main_url"), first?.opt("backup_url")))
    } catch (_: JSONException) {
        emptyList()
    }

    /** The one that moves is better. */
    private fun stickerUrls(sticker: Any): List<String> = listOf("animateUrl", "staticUrl").map { name ->
        mediaUrls(Members.fieldOrNull(sticker, name)?.let { Members.callOrNull(it, "getUrlList") as? List<*> }.orEmpty())
    }.firstOrNull { it.isNotEmpty() }.orEmpty()
}
