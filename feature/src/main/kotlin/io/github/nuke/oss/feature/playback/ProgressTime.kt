package io.github.nuke.oss.feature.playback

import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.common.AddedViews
import io.github.nuke.oss.feature.common.clockText
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.feature.common.watchProgress
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.ref.WeakReference

/** Shows the position and the length of a video below its progress bar. */
@Feature(id = "playback.progress_time", category = Category.PLAYBACK, hotToggle = true)
@Requires(queries = [PlayerQueries.Progress::class])
@Optional(queries = [PlayerQueries.SeekBar::class, PlayerQueries.ProSeekBar::class])
object ProgressTime : FeatureEntry {

    private const val TAG = "nuke:progress_time"
    private const val COLOR = 0xFFCBCBCB.toInt()

    override fun FeatureScope.install() {
        val move = listOf(PlayerQueries.SeekBar, PlayerQueries.ProSeekBar).filter(::isAvailable).flatMap { bar ->
            queries.clazz(bar).declaredMethods.filter { it.name == "setProgress" && !it.isSynthetic }
        }
        check(move.isNotEmpty()) { "No progress bar can be found" }
        val added = AddedViews(this)
        var bar = WeakReference<Any>(null)
        var label = WeakReference<TextView>(null)
        after(*move.toTypedArray()) {
            val moved = receiver as? View ?: return@after
            if (bar.get() === moved || Looper.myLooper() != Looper.getMainLooper()) return@after
            label = WeakReference(labelOf(moved, added) ?: return@after)
            bar = WeakReference(moved)
        }
        watchProgress { _, position, length ->
            if (length <= 0) return@watchProgress
            val text = "${clockText(position)}/${clockText(length)}"
            post { label.get()?.let { if (it.text.toString() != text) it.text = text } }
        }
    }

    /** The one next to [bar]; null before the bar has its place. */
    private fun labelOf(bar: View, added: AddedViews): TextView? {
        val parent = bar.parent as? ViewGroup ?: return null
        if (bar.x == 0f && bar.y == 0f) return null
        return parent.findViewWithTag(TAG) ?: TextView(bar.context).apply {
            tag = TAG
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setSingleLine()
            setTextColor(COLOR)
            x = bar.x + context.dp(8f)
            y = bar.y + context.dp(10f)
            added.add(this, parent)
        }
    }
}
