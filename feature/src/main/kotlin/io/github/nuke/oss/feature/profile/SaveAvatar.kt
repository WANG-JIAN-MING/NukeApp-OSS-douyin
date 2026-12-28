package io.github.nuke.oss.feature.profile

import android.app.Activity
import android.graphics.Rect
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.common.MediaSaver
import io.github.nuke.oss.feature.common.VvicPictures
import io.github.nuke.oss.feature.common.activity
import io.github.nuke.oss.feature.common.ask
import io.github.nuke.oss.feature.common.mediaUrls
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.DownloadQueries
import io.github.nuke.oss.query.defs.ProfileQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Saves somebody's picture after a long press on its large view. Zooming and dragging it work as before. */
@Feature(id = "profile.save_avatar", category = Category.PROFILE, hotToggle = true)
@Requires(queries = [ProfileQueries.ShowAvatar::class, ProfileQueries.TouchAvatar::class])
@Optional(queries = [DownloadQueries.DecodeVvic::class])
object SaveAvatar : FeatureEntry {

    /** Weak, since it is kept with the Activity as its key. */
    private class Page(activity: Activity, picture: View, val urls: List<String>) {
        private val activity = WeakReference(activity)
        private val picture = WeakReference(picture)
        var presses: GestureDetector? = null

        fun has(touch: MotionEvent): Boolean {
            val bounds = Rect()
            return picture.get()?.getGlobalVisibleRect(bounds) == true && bounds.contains(touch.rawX.toInt(), touch.rawY.toInt())
        }

        fun activity(): Activity? = activity.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
    }

    override fun FeatureScope.install() {
        val vvic = if (isAvailable(DownloadQueries.DecodeVvic)) VvicPictures(queries.method(DownloadQueries.DecodeVvic)) else null
        val saver = MediaSaver(this, "avatar", vvic)
        // Main thread.
        val pages = WeakHashMap<Activity, Page>()
        after(ProfileQueries.ShowAvatar) {
            val activity = receiver as? Activity ?: return@after
            pages -= activity
            val urls = mediaUrls((args[3] as? Array<*>).orEmpty().asList())
            val picture = args[0] as? View
            if (outcome is Outcome.Returned && picture != null && args[2] != null && urls.isNotEmpty()) pages[activity] = Page(activity, picture, urls)
        }
        // Only looks at the touch.
        before(ProfileQueries.TouchAvatar) {
            val activity = (args[0] as? View)?.context?.activity() ?: return@before
            val page = pages[activity] ?: return@before
            val presses = page.presses ?: GestureDetector(activity.applicationContext, longPress(page, saver)).also { page.presses = it }
            // A second finger zooms: the detector drops the press then.
            presses.onTouchEvent(args[1] as? MotionEvent ?: return@before)
        }
    }

    private fun FeatureScope.longPress(page: Page, saver: MediaSaver) = object : GestureDetector.SimpleOnGestureListener() {
        // Comes from a timer, outside of any Hook.
        override fun onLongPress(e: MotionEvent) {
            post {
                if (page.activity() == null || !page.has(e)) return@post
                ask(R.string.notice_save_avatar, Strings.get(R.string.notice_save_avatar_ask), R.string.notice_save) {
                    page.activity()?.let { saver.save(it, page.urls, isAudio = false) }
                }
            }
        }
    }
}
