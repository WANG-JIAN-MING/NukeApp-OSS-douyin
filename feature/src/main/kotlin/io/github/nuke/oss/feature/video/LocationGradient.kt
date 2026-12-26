package io.github.nuke.oss.feature.video

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ReplacementSpan
import android.view.View
import android.widget.TextView
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.common.VideoFacts
import io.github.nuke.oss.feature.common.onCloseUi
import io.github.nuke.oss.feature.common.tree
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.VideoQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.ceil
import kotlin.random.Random

/** Gives the place below a video two colours by chance, which each video keeps until Douyin ends. */
@Feature(id = "video.location_gradient", category = Category.VIDEO, hotToggle = true)
@Requires(queries = [VideoQueries.BindTime::class, VideoQueries.PartModel::class])
object LocationGradient : FeatureEntry {

    private const val TIME = "发布时间：" // i18n-ignore: the host's own text
    private val COLORS = listOf(
        0xFFFF9FBC to 0xFFFFD58E, 0xFF82E9FF to 0xFFC7AEFF, 0xFFFFE28A to 0xFFA5F1AE, 0xFFD2AAFF to 0xFFFF9FDC, 0xFF8BF0D3 to 0xFF8FCBFF,
        0xFFFFBE91 to 0xFFFF95A6,
    ).map { (start, end) -> start.toInt() to end.toInt() }

    override fun FeatureScope.install() {
        val seed = Random.nextInt()
        val model = queries.clazz(VideoQueries.PartModel)
        val colored = Collections.newSetFromMap(WeakHashMap<TextView, Boolean>())
        onCloseUi { colored.forEach(::clear) }
        // Before that, since Douyin leaves the label alone when a video has no time.
        before(VideoQueries.BindTime) { labels(receiver).forEach(::clear) }
        after(VideoQueries.BindTime) {
            val video = args[0]?.takeIf(model::isInstance)?.let { Members.callOrNull(it, "getAweme") } ?: return@after
            val place = VideoFacts(video).place
            // What Douyin wrote there itself tells the label.
            val label = labels(receiver).singleOrNull { it.contentDescription?.toString() == TIME + it.text } ?: return@after
            val start = startOf(place, label.text) ?: return@after
            val (from, to) = colorsOf(Members.callOrNull(video, "getAid") as? String ?: place, seed)
            colored += label
            label.text = SpannableString(label.text).apply { setSpan(Gradient(from, to), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
    }

    private fun labels(part: Any?): Sequence<TextView> =
        (part?.let { Members.callOrNull(it, "getView") } as? View)?.tree().orEmpty().filterIsInstance<TextView>()

    /** Where [place] starts in [text]: at its end, after the time and two spaces. */
    internal fun startOf(place: String, text: CharSequence): Int? {
        val start = text.length - place.length
        return start.takeIf { place.isNotBlank() && text.endsWith(place) && text.substring(0, it).substringBefore("  ", "").isNotBlank() }
    }

    internal fun colorsOf(video: String, seed: Int): Pair<Int, Int> = COLORS[(31 * video.hashCode() + seed).mod(COLORS.size)]

    private fun clear(label: TextView) {
        val text = label.text as? Spanned ?: return
        val spans = text.getSpans(0, text.length, Gradient::class.java)
        if (spans.isNotEmpty()) label.text = SpannableString(text).apply { spans.forEach(::removeSpan) }
    }

    /** A shader for a part of the text only. */
    private class Gradient(private val from: Int, private val to: Int) : ReplacementSpan() {
        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, metrics: Paint.FontMetricsInt?): Int {
            metrics?.let(paint::getFontMetricsInt)
            return ceil(paint.measureText(text, start, end)).toInt()
        }

        override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
            val own = paint.shader
            paint.shader = LinearGradient(x, 0f, x + paint.measureText(text, start, end).coerceAtLeast(1f), 0f, from, to, Shader.TileMode.CLAMP)
            canvas.drawText(text, start, end, x, y.toFloat(), paint)
            paint.shader = own
        }
    }
}
