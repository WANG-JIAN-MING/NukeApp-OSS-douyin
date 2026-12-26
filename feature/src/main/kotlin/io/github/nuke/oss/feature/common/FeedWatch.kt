package io.github.nuke.oss.feature.common

import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.Pending
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.hook.arg
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicReference

/**
 * Follows the list of videos. [onVideo] gets each video that the user comes to, once, though both the player and the list
 * tell of it. Needs [FeedQueries.VideoChanged] and [FeedQueries.PageSelected].
 */
internal fun FeatureScope.watchFeed(onVideo: (video: Any, id: String?) -> Unit): Pager {
    val type = queries.method(FeedQueries.VideoChanged).parameterTypes[0]
    val last = AtomicReference<String?>()
    val pager = Pager()
    fun deliver(video: Any?) {
        if (video == null || !type.isInstance(video)) return
        val id = Members.serializedOrNull(video, "aweme_id") as? String
        if (id == null || last.getAndSet(id) != id) onVideo(video, id)
    }
    after(FeedQueries.VideoChanged) { if (outcome is Outcome.Returned) deliver(args[0]) }
    after(FeedQueries.PageSelected) {
        val view = receiver ?: return@after
        pager.seen(view)
        if (outcome is Outcome.Returned) deliver(Members.callOrNull(view, "getAdapter")?.let { Members.callOrNull(it, "getItem", arg<Int>(0)) })
    }
    return pager
}

/** The list of videos that the user saw last. */
internal class Pager {
    @Volatile private var last: WeakReference<Any>? = null

    fun seen(view: Any) {
        if (last?.get() !== view) last = WeakReference(view)
    }

    /** Main thread. Moves on by one video, as smoothly as Douyin itself does; does nothing before the first one. */
    fun next() {
        val view = last?.get() ?: return
        val page = Members.callOrNull(view, "getCurrentItem") as? Int ?: return
        Members.callOrNull(view, "setCurrentItemWithDefaultVelocityOpt", page + 1)
    }
}

/** [listener] gets the id of the video, its position and its length in ms, on any thread. Needs [PlayerQueries.Progress]. */
internal fun FeatureScope.watchProgress(listener: (id: String?, position: Long, length: Long) -> Unit) {
    val idFirst = queries.method(PlayerQueries.Progress).parameterTypes[0] == String::class.java
    before(PlayerQueries.Progress) {
        if (idFirst) listener(args[0] as String?, arg(1), arg(2)) else listener(args[2] as String?, arg(0), arg(1))
    }
}

/** [change] hears on the main thread that the player starts or stops. Needs [PlayerQueries.Engine]. */
internal fun FeatureScope.watchEngine(change: (isPlaying: Boolean) -> Unit) {
    val engine = queries.method(PlayerQueries.Engine).declaringClass
    fun plain(name: String) = engine.declaredMethods.single { it.name == name && it.parameterCount == 0 && !it.isSynthetic }
    before(plain("play")) { post { change(true) } }
    before(plain("pause")) { post { change(false) } }
}

private const val SETTLE_MS = 150L

/**
 * The same for what the user does. From one video to the next the player stops and starts within a moment, in any order;
 * that is no stop.
 */
internal fun FeatureScope.watchPlaying(change: (isPlaying: Boolean) -> Unit) {
    var isFresh = false
    var fresh: Pending? = null
    var stop: Pending? = null
    watchEngine { isPlaying ->
        stop?.cancel()
        if (isPlaying) {
            isFresh = true
            fresh?.cancel()
            fresh = post(SETTLE_MS) { isFresh = false }
            change(true)
        } else if (!isFresh) {
            stop = post(SETTLE_MS) { change(false) }
        }
    }
}
