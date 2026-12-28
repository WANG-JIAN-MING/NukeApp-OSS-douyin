package io.github.nuke.oss.feature.video

import android.content.Context
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.common.addShareAction
import io.github.nuke.oss.feature.common.saveText
import io.github.nuke.oss.feature.common.showDetails
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.ShareQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.io.IOException

/** Adds an action to the share panel that shows all about a post, to read, copy and save. */
@Feature(id = "video.show_details", category = Category.VIDEO, hotToggle = true)
@Requires(queries = [
    ShareQueries.ShowPanel::class, ShareQueries.StartAction::class, ShareQueries.ActionLabel::class, ShareQueries.TapAction::class,
    ShareQueries.ShareTool::class, ShareQueries.SharedThing::class,
])
object ShowDetails : FeatureEntry {

    override fun FeatureScope.install() = addShareAction(R.string.video_details_title, android.R.drawable.ic_menu_info_details) { activity, video ->
        val details = VideoDetails(video)
        val sections = details.read()
        val note = details.morePictures.takeIf { it > 0 }?.let { Strings.get(R.string.video_details_more_pictures, it) }
        val context = activity.applicationContext
        showDetails(R.string.video_details_title, sections, note) { text -> save(context, details.id, text) }
    }

    private fun FeatureScope.save(context: Context, id: String, text: String) = background {
        try {
            val name = "post_${id.filter(Char::isLetterOrDigit)}_${System.currentTimeMillis()}.txt"
            ui.toast(R.string.notice_saved_to, context.saveText(name, text))
        } catch (e: IOException) {
            ui.toast(R.string.notice_not_saved, e.message ?: e.javaClass.simpleName)
        }
    }
}
