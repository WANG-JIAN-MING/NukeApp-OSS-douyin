package io.github.nuke.oss.feature.profile

import android.icu.text.CompactDecimalFormat
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.feature.common.AddedViews
import io.github.nuke.oss.feature.common.Looks
import io.github.nuke.oss.feature.common.VideoFacts
import io.github.nuke.oss.feature.common.dateText
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.feature.common.onCloseUi
import io.github.nuke.oss.feature.common.retry
import io.github.nuke.oss.feature.common.tree
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.ProfileQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.util.Locale
import java.util.WeakHashMap

/** Shows more about a video on its cover on somebody's page. */
@Feature(id = "profile.cover_info", category = Category.PROFILE, hotToggle = true)
@Requires(queries = [ProfileQueries.LabelCover::class])
object CoverInfo : FeatureEntry {

    enum class Item { TIME, LIKES, SHARES, COLLECTS, COMMENTS }

    val items = enumSetOption<Item>()
    val hideLikes = boolOption()

    private const val TIME_TAG = "nuke:cover_time"
    private const val COUNTS_TAG = "nuke:cover_counts"
    private const val LIKES = "点赞" // i18n-ignore: the host's own text

    override fun FeatureScope.install() {
        val holder = queries.methods(ProfileQueries.LabelCover).map { it.declaringClass }.distinct().single()
        val bind = holder.declaredMethods.filter { it.returnType == Void.TYPE && it.parameterCount == 1 && it.parameterTypes[0].simpleName == "Aweme" && !it.isSynthetic }
        check(bind.isNotEmpty()) { "Nothing in $holder takes a video" }
        val added = AddedViews(this)
        val looks = Looks(this)
        val turned = WeakHashMap<LinearLayout, Int>()
        onCloseUi { for ((place, orientation) in turned) place.orientation = orientation }
        // The number of the last video that a cover got, since the search for its place takes time.
        val versions = WeakHashMap<View, Int>()
        after(*bind.toTypedArray()) {
            val cover = receiver?.let { Members.fieldOrNull(it, "itemView") } as? View ?: return@after
            val video = VideoFacts(args[0] ?: return@after)
            val time = video.createdAt?.takeIf { Item.TIME in config[items] }?.let { dateText(it * 1000, "yyyy-MM-dd HH:mm:ss") }
            val counts = countsOf(video, config[items]).joinToString(" ") { (name, count) -> Strings.get(name, shortCount(count)) }
            post {
                val version = (versions[cover] ?: 0) + 1
                versions[cover] = version
                // The parts of the cover come later.
                retry(attempts = 50, delayMs = 20) {
                    if (versions[cover] != version) return@retry true
                    val likes = cover.tree().firstOrNull { it is TextView && it.contentDescription?.contains(LIKES) == true && it.parent is LinearLayout } ?: return@retry false
                    val place = likes.parent as LinearLayout
                    if (time != null || counts.isNotEmpty()) {
                        turned.getOrPut(place) { place.orientation }
                        place.orientation = LinearLayout.VERTICAL
                    }
                    if (config[hideLikes]) looks.hide(likes) else looks.restore(likes)
                    write(place, TIME_TAG, time.orEmpty(), added)
                    write(place, COUNTS_TAG, counts, added)
                    true
                }
            }
        }
    }

    private fun countsOf(video: VideoFacts, items: Set<Item>): List<Pair<Int, Long>> = items.sorted().mapNotNull { item ->
        when (item) {
            Item.TIME -> null
            Item.LIKES -> video.likes?.let { R.string.notice_cover_likes to it }
            Item.SHARES -> video.shares?.let { R.string.notice_cover_shares to it }
            Item.COLLECTS -> video.collects?.let { R.string.notice_cover_collects to it }
            Item.COMMENTS -> video.comments?.let { R.string.notice_cover_comments to it }
        }
    }

    /** Such as 1.2 with the word for ten thousand, or 12K. */
    private fun shortCount(count: Long): String = CompactDecimalFormat.getInstance(Locale.getDefault(), CompactDecimalFormat.CompactStyle.SHORT).format(count)

    /** A cover is used for one video after the other, so an old line must go. */
    private fun write(place: LinearLayout, name: String, text: String, added: AddedViews) {
        val line = place.findViewWithTag(name) ?: TextView(place.context).apply {
            if (text.isEmpty()) return
            tag = name
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTextColor(-1)
            setSingleLine()
            ellipsize = TextUtils.TruncateAt.END
            setPadding(context.dp(3f).toInt(), 0, 0, 0)
            added.add(this, place)
        }
        line.text = text
        line.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }
}
