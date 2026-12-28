package io.github.nuke.oss.feature.layout

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.Pending
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.feature.common.Looks
import io.github.nuke.oss.feature.common.ScreenRules
import io.github.nuke.oss.feature.common.authorOfPart
import io.github.nuke.oss.feature.common.screen
import io.github.nuke.oss.feature.common.watchFeed
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.query.defs.VideoQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires

/** Takes single controls off the videos. */
@Feature(id = "layout.hide_video_controls", category = Category.LAYOUT, hotToggle = true)
@Requires(queries = [FeedQueries.VideoChanged::class, FeedQueries.PageSelected::class])
@Optional(queries = [VideoQueries.ShowQuickShare::class, VideoQueries.SetUpAvatar::class, VideoQueries.PartPresenter::class])
object HideVideoControls : FeatureEntry {

    /** The first ones are those of [ScreenRules.Control]. FOLLOW is the button at the picture of the author. */
    enum class Control { FEEDBACK, SEARCH, MENU, DANMAKU, FULL_SCREEN, QUICK_SHARE, FOLLOW }

    val hidden = enumSetOption<Control>()

    private const val FOLLOWED = 1

    /** They come some time after the video. */
    private val AGAIN_MS = listOf(500L, 900L, 1500L)

    override fun FeatureScope.install() {
        val looks = Looks(this)
        val next = ArrayList<Pending>()
        fun hide() {
            looks.restore()
            val names = config[hidden].mapTo(HashSet()) { it.name }
            val wanted = ScreenRules.Control.entries.filterTo(HashSet()) { it.name in names }
            if (wanted.isNotEmpty()) looks.hide(ScreenRules.controls(screen() ?: return, wanted))
        }
        watchFeed { _, _ ->
            post {
                next.forEach(Pending::cancel)
                next.clear()
                AGAIN_MS.mapTo(next) { post(it, ::hide) }
            }
        }
        if (isAvailable(VideoQueries.ShowQuickShare)) {
            val show = queries.method(VideoQueries.ShowQuickShare)
            for (form in show.declaringClass.declaredMethods) {
                if (form.name == show.name && form.returnType == Void.TYPE) before(form) { if (Control.QUICK_SHARE in config[hidden]) returnEarly(null) }
            }
        }
        if (isAvailable(VideoQueries.SetUpAvatar) && isAvailable(VideoQueries.PartPresenter)) {
            val authorOf = authorOfPart()
            before(VideoQueries.SetUpAvatar) { if (Control.FOLLOW in config[hidden]) receiver?.let(authorOf)?.let(::follow) }
        }
    }

    /** Only on this screen; the server hears nothing of it. */
    private fun follow(author: Any) {
        if (Members.fieldOrNull(author, "follow_status").let { it is Int && it != FOLLOWED }) Members.set(author, "follow_status", FOLLOWED)
    }
}
