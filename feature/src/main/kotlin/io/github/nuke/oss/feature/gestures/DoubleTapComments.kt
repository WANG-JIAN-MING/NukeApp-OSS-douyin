package io.github.nuke.oss.feature.gestures

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.query.defs.GestureQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Opens the comments with a double tap on a video. */
@Feature(id = "gestures.double_tap_comments", category = Category.GESTURES, hotToggle = true)
@Requires(queries = [GestureQueries.DoubleTap::class, GestureQueries.CurrentVideo::class, GestureQueries.VideoEvent::class])
object DoubleTapComments : FeatureEntry {

    /** Douyin's number for that. */
    private const val OPEN = 7

    override fun FeatureScope.install() {
        val current = queries.method(GestureQueries.CurrentVideo).apply { isAccessible = true }
        val send = queries.method(GestureQueries.VideoEvent).apply { isAccessible = true }
        val event = send.parameterTypes.single().declaredConstructors.single {
            it.parameterCount == 2 && it.parameterTypes[0] == Int::class.javaPrimitiveType && it.parameterTypes[1].isAssignableFrom(current.returnType)
        }.apply { isAccessible = true }
        after(GestureQueries.DoubleTap) {
            val video = current.invoke(receiver) ?: return@after
            send.invoke(receiver, event.newInstance(OPEN, video))
        }
    }
}
