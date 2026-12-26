package io.github.nuke.oss.feature.layout

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.VideoQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/** Hides the rings around the author's picture next to a video. */
@Feature(id = "layout.hide_avatar_rings", category = Category.LAYOUT, hotToggle = true)
@Requires(queries = [VideoQueries.DrawDailyRing::class])
@Optional(queries = [VideoQueries.SetUpAvatar::class, VideoQueries.PartPresenter::class])
object HideAvatarRings : FeatureEntry {

    val daily = boolOption(true)
    val live = boolOption(true)

    override fun FeatureScope.install() {
        val draw = queries.method(VideoQueries.DrawDailyRing)
        // With each of its forms.
        val all = draw.declaringClass.declaredMethods.filter { it.name == draw.name && it.returnType == Void.TYPE }
        before(*all.toTypedArray()) { if (config[daily]) returnEarly(null) }
        if (isAvailable(VideoQueries.SetUpAvatar) && isAvailable(VideoQueries.PartPresenter)) {
            val video = videoField(queries.clazz(VideoQueries.PartPresenter))
            before(VideoQueries.SetUpAvatar) { if (config[live]) receiver?.let(video::get)?.let(::leaveRoom) }
        }
    }

    /** The one public field with a video, which may come from a parent. */
    private fun videoField(presenter: Class<*>): Field = generateSequence(presenter) { it.superclass }.flatMap { it.declaredFields.asSequence() }
        .single { it.type.simpleName == "Aweme" && Modifier.isPublic(it.modifiers) && !Modifier.isStatic(it.modifiers) }.apply { isAccessible = true }

    /** An author without a room is not live. */
    private fun leaveRoom(video: Any) {
        val author = Members.fieldOrNull(video, "author") ?: return
        if ((Members.fieldOrNull(author, "room_id") as? Long ?: 0) != 0L) Members.set(author, "room_id", 0L)
    }
}
