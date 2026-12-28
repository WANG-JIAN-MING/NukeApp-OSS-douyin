package io.github.nuke.oss.feature.layout

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.common.authorOfPart
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.VideoQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional

/** Hides the rings around the author's picture next to a video. */
@Feature(id = "layout.hide_avatar_rings", category = Category.LAYOUT, hotToggle = true)
@Optional(queries = [VideoQueries.DrawDailyRing::class, VideoQueries.SetUpAvatar::class, VideoQueries.PartPresenter::class])
object HideAvatarRings : FeatureEntry {
    val daily = boolOption(true)
    val live = boolOption(true)

    override fun FeatureScope.install() {
        val hasLive = isAvailable(VideoQueries.SetUpAvatar) && isAvailable(VideoQueries.PartPresenter)
        check(hasLive || isAvailable(VideoQueries.DrawDailyRing)) { "Neither ring can be found" }
        if (isAvailable(VideoQueries.DrawDailyRing)) {
            val draw = queries.method(VideoQueries.DrawDailyRing)
            // With each of its forms.
            val all = draw.declaringClass.declaredMethods.filter { it.name == draw.name && it.returnType == Void.TYPE }
            before(*all.toTypedArray()) { if (config[daily]) returnEarly(null) }
        }
        if (hasLive) {
            val authorOf = authorOfPart()
            before(VideoQueries.SetUpAvatar) { if (config[live]) receiver?.let(authorOf)?.let(::leaveRoom) }
        }
    }

    /** An author without a room is not live. */
    private fun leaveRoom(author: Any) {
        if ((Members.fieldOrNull(author, "room_id") as? Long ?: 0) != 0L) Members.set(author, "room_id", 0L)
    }
}
