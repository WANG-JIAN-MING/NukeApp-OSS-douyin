package io.github.nuke.oss.feature.video

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.DownloadQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome

/** Videos can be saved whatever their authors allow: the action is there, and neither the app nor the server is asked. */
@Feature(id = "video.allow_downloads", category = Category.VIDEO, hotToggle = true)
@Requires(
    queries = [
        DownloadQueries.Permission::class, DownloadQueries.PermissionState::class, DownloadQueries.PermissionAction::class, DownloadQueries.SaveToAlbum::class,
        DownloadQueries.DownloadState::class, DownloadQueries.AskServer::class, DownloadQueries.NewAnswer::class, DownloadQueries.AnswerStatus::class,
        DownloadQueries.AnswerMessage::class, DownloadQueries.JustOne::class,
    ],
)
object AllowDownloads : FeatureEntry {

    override fun FeatureScope.install() {
        val state = queries.field(DownloadQueries.PermissionState)
        val allowed = state.type.enumConstants.single { (it as Enum<*>).name == "NORMAL" }
        val action = queries.method(DownloadQueries.PermissionAction).apply { isAccessible = true }
        after(DownloadQueries.Permission) {
            val answer = (outcome as? Outcome.Returned)?.value ?: return@after
            if ((action.invoke(receiver) as? Enum<*>)?.name == "DOWNLOAD") state.set(answer, allowed)
        }

        val downloadState = queries.field(DownloadQueries.DownloadState)
        before(DownloadQueries.SaveToAlbum) {
            args[0]?.let { Members.fieldOrNull(it, "status") }?.let { downloadState.setInt(it, 0) }
        }

        val newAnswer = queries.constructor(DownloadQueries.NewAnswer).apply { isAccessible = true }
        val status = queries.field(DownloadQueries.AnswerStatus)
        val message = queries.field(DownloadQueries.AnswerMessage)
        val just = queries.method(DownloadQueries.JustOne)
        before(DownloadQueries.AskServer) {
            val answer = newAnswer.newInstance()
            status.set(answer, 0)
            message.set(answer, "")
            returnEarly(just.invoke(null, answer))
        }
    }
}
