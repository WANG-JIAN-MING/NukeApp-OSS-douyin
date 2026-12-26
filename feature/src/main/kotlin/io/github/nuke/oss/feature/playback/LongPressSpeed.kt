package io.github.nuke.oss.feature.playback

import android.view.MotionEvent
import android.view.View
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.common.watchFeed
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.concurrent.atomic.AtomicReference

/** Changes the speed of a video by a long press at its edge, see [SpeedGesture]. */
@Feature(id = "playback.long_press_speed", category = Category.PLAYBACK, hotToggle = true)
@Requires(queries = [FeedQueries.VideoChanged::class, FeedQueries.PageSelected::class, FeedQueries.TouchVideo::class, PlayerQueries.SimplePlayer::class, PlayerQueries.PrepareSimple::class, PlayerQueries.SetSpeedOrSeek::class, PlayerQueries.Seek::class])
object LongPressSpeed : FeatureEntry {

    val fastAtTop = boolOption()

    private const val MAX_PLAYERS = 8
    private val VIDEO_ID = Regex("""(?:^|[{,\s])id=([^,}\s]+)""")

    override fun FeatureScope.install() {
        val seek = queries.methods(PlayerQueries.Seek).mapTo(HashSet()) { it.name }
        val setSpeed = queries.methods(PlayerQueries.SetSpeedOrSeek).single { it.name !in seek }.apply { isAccessible = true }
        // By the id of the video that each is for.
        val players = Collections.synchronizedMap(object : LinkedHashMap<String, WeakReference<Any>>() {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WeakReference<Any>>) = size > MAX_PLAYERS
        })
        before(*queries.methods(PlayerQueries.PrepareSimple).toTypedArray()) {
            val player = receiver ?: return@before
            val id = VIDEO_ID.find(args[0].toString())?.groupValues?.get(1) ?: return@before
            players.remove(id)
            players[id] = WeakReference(player)
        }
        val current = AtomicReference<String?>()
        watchFeed { _, id -> current.set(id) }
        val gesture = SpeedGesture(::post, { config[fastAtTop] }, object : SpeedGesture.Listener {
            override fun speed(value: Float) {
                players[current.get() ?: return]?.get()?.let { setSpeed.invoke(it, value) }
            }
            override fun locked(value: Float) = ui.toast(R.string.notice_speed_locked, textOf(value))
            override fun kept(value: Float) {
                speed(value)
                ui.toast(R.string.notice_speed_kept, textOf(value))
            }
        })
        before(FeedQueries.TouchVideo) {
            val view = receiver as? View ?: return@before
            val event = args[0] as? MotionEvent ?: return@before
            val wasActive = gesture.isActive
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> gesture.down(event.x, event.y, view.width, view.height)
                MotionEvent.ACTION_MOVE -> gesture.move(event.x, event.y)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> gesture.end()
            }
            if (wasActive && event.actionMasked != MotionEvent.ACTION_DOWN) returnEarly(true)
        }
    }

    private fun textOf(speed: Float): String = speed.toString().removeSuffix(".0")
}
