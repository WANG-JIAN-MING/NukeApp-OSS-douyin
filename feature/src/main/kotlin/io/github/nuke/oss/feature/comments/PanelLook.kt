package io.github.nuke.oss.feature.comments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.api.stringOption
import io.github.nuke.oss.feature.common.SHARE_ACTION
import io.github.nuke.oss.feature.common.addShareAction
import io.github.nuke.oss.feature.common.choose
import io.github.nuke.oss.feature.common.colorOf
import io.github.nuke.oss.feature.common.onCloseUi
import io.github.nuke.oss.host.ui.FilePicker
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.query.defs.ShareQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome
import java.io.File
import java.util.Collections
import java.util.WeakHashMap

/** Lets the video show through the comments, or a picture of the user's, and gives their text another colour. */
@Feature(id = "comments.panel_look", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.ListPage::class])
@Optional(queries = [
    ShareQueries.ShowPanel::class, ShareQueries.StartAction::class, ShareQueries.ActionLabel::class, ShareQueries.TapAction::class,
    ShareQueries.ShareTool::class, ShareQueries.SharedThing::class,
])
object PanelLook : FeatureEntry {

    val transparent = boolOption(true)
    val textColor = stringOption(maxLength = 9)
    val background = boolOption()

    private const val MAX_PICTURE = 20L shl 20

    override fun FeatureScope.install() {
        val picture = File(folder, "background")
        val make = queries.clazz(CommentQueries.ListPage).declaredMethods.single {
            it.name == "onCreateView" && !it.isSynthetic && it.parameterTypes.contentEquals(arrayOf(LayoutInflater::class.java, ViewGroup::class.java, Bundle::class.java))
        }
        val shown = PictureFile(picture)
        val styles = Collections.newSetFromMap(WeakHashMap<CommentStyle, Boolean>())
        onCloseUi { styles.forEach(CommentStyle::stop) }
        after(make) {
            val page = (outcome as? Outcome.Returned)?.value as? View ?: return@after
            val behind = if (config[background]) shown.get(page.resources.displayMetrics) else null
            CommentStyle(page, config[transparent], colorOf(config[textColor]), behind).also(styles::add).keepUp()
        }
        if (SHARE_ACTION.all(::isAvailable)) {
            val picker = FilePicker(hooks, File(folder, "picked"), ::background)
            addShareAction(R.string.notice_comment_background, android.R.drawable.ic_menu_gallery, { config[background] }) { activity, _ ->
                choose(R.string.notice_comment_background, listOf(Strings.get(R.string.notice_background_choose), Strings.get(R.string.notice_background_remove))) { at ->
                    if (at == 0) {
                        picker.pick(activity, "image/*", MAX_PICTURE) { keep(it, picture) }
                    } else {
                        picture.delete()
                        ui.toast(R.string.notice_background_removed)
                    }
                }
            }
        }
    }

    private fun FeatureScope.keep(result: FilePicker.Result, picture: File) {
        when (result) {
            is FilePicker.Result.Cancelled -> Unit
            is FilePicker.Result.Failed -> ui.toast(R.string.notice_background_failed, result.reason)
            // Both are in the same folder, so this is one step.
            is FilePicker.Result.Picked -> if (result.file.renameTo(picture)) ui.toast(R.string.notice_background_set) else ui.toast(R.string.notice_background_failed, "")
        }
    }
}
