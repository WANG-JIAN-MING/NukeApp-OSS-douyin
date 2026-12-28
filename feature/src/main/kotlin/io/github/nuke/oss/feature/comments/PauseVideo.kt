package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.ref.WeakReference
import java.lang.reflect.Modifier

/** Pauses the video while its comments are open, unless the user has done so. */
@Feature(id = "comments.pause_video", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [PlayerQueries.Engine::class, CommentQueries.PanelChanged::class])
object PauseVideo : FeatureEntry {

    private const val OPENED = 1

    override fun FeatureScope.install() {
        val engine = queries.method(PlayerQueries.Engine).declaringClass
        fun plain(name: String) = engine.declaredMethods.single { it.name == name && it.parameterCount == 0 && !it.isSynthetic }.apply { isAccessible = true }
        val play = plain("play")
        val pause = plain("pause")
        val state = queries.method(CommentQueries.PanelChanged).parameterTypes[0].declaredFields
            .single { it.type == Int::class.javaPrimitiveType && Modifier.isFinal(it.modifiers) && !Modifier.isStatic(it.modifiers) }.apply { isAccessible = true }

        val lock = Any()
        var playing = WeakReference<Any>(null)
        var last = WeakReference<Any>(null)
        var paused = WeakReference<Any>(null)
        after(play) { synchronized(lock) { playing = WeakReference<Any>(receiver).also { last = it } } }
        after(pause) { synchronized(lock) { if (playing.get() === receiver) playing = WeakReference(null) } }
        after(CommentQueries.PanelChanged) {
            val event = args[0] ?: return@after
            if (state.getInt(event) == OPENED) {
                val player = synchronized(lock) { playing.get()?.also { paused = WeakReference(it) } } ?: return@after
                post { pause.invoke(player) }
            } else {
                val player = synchronized(lock) { paused.get().also { paused = WeakReference(null) }?.takeIf { playing.get() == null && last.get() === it } } ?: return@after
                post { play.invoke(player) }
            }
        }
    }
}
