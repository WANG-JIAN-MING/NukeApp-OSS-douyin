package io.github.nuke.oss.feature.gestures

import android.view.HapticFeedbackConstants
import android.view.View
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.feature.common.copyText
import io.github.nuke.oss.feature.common.onCloseUi
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.query.defs.ProfileQueries
import io.github.nuke.oss.query.defs.VideoQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.hook.Outcome
import java.util.WeakHashMap

/** A long press copies the text it is on. Each of the three places works without the others. */
@Feature(id = "gestures.hold_to_copy", category = Category.GESTURES, hotToggle = true)
@Optional(
    queries = [
        CommentQueries.MakeCopyEntry::class, CommentQueries.TextToCopy::class, CommentQueries.CanCopy::class, ProfileQueries.ShowAbout::class, ProfileQueries.About::class,
        VideoQueries.HoldCaption::class, VideoQueries.CaptionPage::class, VideoQueries.PageVideo::class, VideoQueries.CaptionListener::class,
        VideoQueries.HeldCaption::class, VideoQueries.ShownCaption::class, VideoQueries.CaptionHeld::class,
    ],
)
object HoldToCopy : FeatureEntry {
    enum class Place { COMMENT, ABOUT, CAPTION }

    val places = enumSetOption(Place.COMMENT, Place.ABOUT, Place.CAPTION)

    private val COMMENT = listOf(CommentQueries.MakeCopyEntry, CommentQueries.TextToCopy, CommentQueries.CanCopy)
    private val ABOUT = listOf(ProfileQueries.ShowAbout, ProfileQueries.About)
    private val CAPTION = listOf(
        VideoQueries.HoldCaption, VideoQueries.CaptionPage, VideoQueries.PageVideo, VideoQueries.CaptionListener, VideoQueries.HeldCaption, VideoQueries.ShownCaption,
        VideoQueries.CaptionHeld,
    )

    override fun FeatureScope.install() {
        val found = listOf(COMMENT, ABOUT, CAPTION).map { it.all(::isAvailable) }
        check(found.any { it }) { "Douyin has none of the places" }
        if (found[0]) copyComments()
        if (found[1]) copyAbout()
        if (found[2]) copyCaptions()
    }

    /** A long press opens the menu, which makes its entry to copy the text; that text is copied then. */
    private fun FeatureScope.copyComments() {
        val text = queries.method(CommentQueries.TextToCopy).apply { isAccessible = true }
        val isThere = queries.method(CommentQueries.CanCopy).apply { isAccessible = true }
        after(CommentQueries.MakeCopyEntry) {
            val entry = (outcome as? Outcome.Returned)?.value ?: return@after
            if (Place.COMMENT in config[places] && isThere.invoke(entry) == true) copy(text.invoke(entry))
        }
    }

    private fun FeatureScope.copyAbout() {
        val text = queries.method(ProfileQueries.About).apply { isAccessible = true }
        val before = WeakHashMap<View, Boolean>()
        after(ProfileQueries.ShowAbout) {
            val view = receiver as? View ?: return@after
            before.getOrPut(view, view::isLongClickable)
            view.isLongClickable = true
        }
        onCloseUi { before.forEach { (view, was) -> view.isLongClickable = was } }
        // The view inherits it, so that it comes here for every other view as well.
        before(View::class.java.getMethod("performLongClick")) {
            val view = receiver as View
            if (text.declaringClass.isInstance(view) && Place.ABOUT in config[places] && copy(text.invoke(view))) returnEarly(true)
        }
    }

    private fun FeatureScope.copyCaptions() {
        val listenerOf = queries.method(VideoQueries.CaptionListener).apply { isAccessible = true }
        val page = queries.field(VideoQueries.CaptionPage)
        val videoOf = queries.method(VideoQueries.PageVideo).apply { isAccessible = true }
        val held = queries.field(VideoQueries.HeldCaption)
        val shown = queries.field(VideoQueries.ShownCaption)
        val isHeld = queries.field(VideoQueries.CaptionHeld)
        before(VideoQueries.HoldCaption) {
            val view = receiver as? View ?: return@before
            if (Place.CAPTION !in config[places] || held.get(view) != shown.get(view)) return@before
            val listener = listenerOf.invoke(view)?.takeIf(page.declaringClass::isInstance) ?: return@before
            val video = page.get(listener)?.let { videoOf.invoke(it) } ?: return@before
            if (!copy(Members.fieldOrNull(video, "desc"))) return@before
            isHeld.set(view, true)
            view.parent?.requestDisallowInterceptTouchEvent(true)
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            returnEarly(null)
        }
    }

    private fun FeatureScope.copy(text: Any?): Boolean {
        if ((text as? CharSequence).isNullOrBlank() || ui.activity?.copyText(text.toString()) != true) return false
        ui.toast(R.string.notice_copied)
        return true
    }
}
