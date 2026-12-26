package io.github.nuke.oss.feature.video

import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.api.mapResult
import io.github.nuke.oss.feature.api.stringOption
import io.github.nuke.oss.feature.common.AddedViews
import io.github.nuke.oss.feature.common.VideoFacts
import io.github.nuke.oss.feature.common.clockText
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.feature.common.retry
import io.github.nuke.oss.feature.common.watchFeed
import io.github.nuke.oss.feature.common.watchProgress
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.query.defs.VideoQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.WeakHashMap

/** Adds a line below the text of a video, or shows Douyin's own one with the time and the place where that is hidden. */
@Feature(id = "video.bottom_info", category = Category.VIDEO, hotToggle = true)
@Requires(queries = [VideoQueries.Intro::class, FeedQueries.VideoChanged::class, FeedQueries.PageSelected::class, PlayerQueries.Progress::class])
@Optional(queries = [VideoQueries.TimeVisibility::class, VideoQueries.PlaceMode::class, VideoQueries.PartModel::class])
object BottomInfo : FeatureEntry {

    private const val TEMPLATE = "{published} {duration}|{played}"
    private const val FORMAT = "yyyy-MM-dd HH:mm:ss"
    private const val TAG = "nuke:bottom_info"
    private const val COLOR = 0xCCFFFFFF.toInt()

    val line = boolOption(true)

    /** Only without [line], which can say the same. */
    val hostLabel = boolOption()
    val template = stringOption(default = TEMPLATE, maxLength = 128)
    val timeFormat = stringOption(default = FORMAT, maxLength = 40)

    override fun FeatureScope.install() {
        addLines()
        if (listOf(VideoQueries.TimeVisibility, VideoQueries.PlaceMode, VideoQueries.PartModel).all(::isAvailable)) showOwnLabel()
    }

    private fun FeatureScope.addLines() {
        val added = AddedViews(this)
        // Main thread.
        val lines = Collections.newSetFromMap(WeakHashMap<TextView, Boolean>())
        var last = ""
        fun fill(view: TextView) {
            val wanted = if (last.isBlank()) View.GONE else View.VISIBLE
            if (view.visibility != wanted) view.visibility = wanted
            if (view.text.toString() != last) view.text = last
        }
        after(*queries.clazz(VideoQueries.Intro).declaredConstructors.filter { !it.isSynthetic }.toTypedArray()) {
            val intro = receiver as? ViewGroup ?: return@after
            // The line goes below the text, which comes later.
            retry(attempts = 20, delayMs = 100) {
                val text = intro.resources.getIdentifier("desc", "id", intro.context.packageName)
                if (text != 0 && intro.findViewById<View>(text) == null) return@retry false
                val view = TextView(intro.context).apply {
                    tag = TAG
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(COLOR)
                    setPadding(context.dp(11f).toInt(), 0, 0, 0)
                }
                added.add(view, intro)
                lines += view
                fill(view)
                true
            }
        }
        var current = WeakReference<Any>(null)
        fun show(played: Long) {
            val text = current.get()?.takeIf { config[line] }?.let { render(VideoFacts(it), played, config[template], config[timeFormat]) }.orEmpty()
            post {
                if (text == last) return@post
                last = text
                lines.filter { (it.parent as? View)?.isShown == true }.forEach(::fill)
            }
        }
        watchFeed { video, _ ->
            current = WeakReference(video)
            show(0)
        }
        watchProgress { _, position, _ -> show(position) }
    }

    internal fun render(video: VideoFacts, played: Long, template: String, format: String): String {
        val length = video.durationMs ?: 0
        val published = video.createdAt?.let { Date(it * 1000) }?.let { date ->
            try {
                SimpleDateFormat(format, Locale.getDefault()).format(date)
            } catch (_: IllegalArgumentException) {
                SimpleDateFormat(FORMAT, Locale.getDefault()).format(date)
            }
        }
        val values = mapOf(
            "published" to published.orEmpty(), "location" to video.place, "duration" to clockText(length), "played" to clockText(played),
            "remaining" to clockText((length - played).coerceAtLeast(0)),
        )
        return PLACEHOLDER.replace(template.ifBlank { TEMPLATE }) { values[it.groupValues[1]] ?: it.value }
    }

    private val PLACEHOLDER = Regex("\\{([a-z]+)\\}")

    private fun FeatureScope.showOwnLabel() {
        fun isWanted() = config[hostLabel] && !config[line]
        val model = queries.clazz(VideoQueries.PartModel)
        before(VideoQueries.PlaceMode) { if (isWanted()) returnEarly(1) }
        mapResult<Int>(VideoQueries.TimeVisibility) { own ->
            val video = args[0]?.takeIf { own == View.GONE && isWanted() && model.isInstance(it) }?.let { Members.callOrNull(it, "getAweme") }
            // Without a time the label would keep that of another video.
            val hasTime = video != null && VideoFacts(video).createdAt != null
            if (hasTime && Members.callOrNull(video, "isLive") != true && Members.callOrNull(video, "getAd") != true) View.VISIBLE else own
        }
    }
}
