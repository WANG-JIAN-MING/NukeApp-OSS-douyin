package io.github.nuke.oss.feature.feed

import android.content.Context
import android.widget.LinearLayout
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.api.enumOption
import io.github.nuke.oss.feature.common.AddedViews
import io.github.nuke.oss.feature.common.ask
import io.github.nuke.oss.feature.common.retry
import io.github.nuke.oss.feature.common.tree
import io.github.nuke.oss.feature.common.watchFeed
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.log.Log
import java.lang.ref.WeakReference

/** Adds a button to those beside a video that does what "not interested" in the share panel does. */
@Feature(id = "feed.dislike_button", category = Category.FEED, hotToggle = true)
@Requires(queries = [FeedQueries.Dislike::class, FeedQueries.SharePackage::class, FeedQueries.SharePackageBuilder::class, FeedQueries.ButtonBar::class, FeedQueries.VideoChanged::class, FeedQueries.PageSelected::class])
object DislikeButton : FeatureEntry {

    /** The part of the bar that the button goes below. */
    enum class Place { SHARE, FAVORITE, COMMENT, LIKE, AVATAR }

    val place = enumOption(Place.SHARE)
    val confirm = boolOption()

    /** Douyin's own signs, for their size. */
    private val SIGNS = setOf("DiggAnimationView", "FeedCommentImageView", "FeedShareImageView")

    // The host's own texts.
    private const val BUTTON = "按钮" // i18n-ignore
    private const val FAVORITE = "收藏" // i18n-ignore
    private const val COMMENT = "评论" // i18n-ignore
    private const val LIKE = "点赞" // i18n-ignore

    override fun FeatureScope.install() {
        var current = WeakReference<Any>(null)
        watchFeed { video, _ -> current = WeakReference(video) }
        val added = AddedViews(this)
        after(*queries.clazz(FeedQueries.ButtonBar).declaredConstructors.filter { !it.isSynthetic }.toTypedArray()) {
            val bar = receiver as? LinearLayout ?: return@after
            retry(attempts = 20, delayMs = 100) {
                val sign = bar.tree().firstOrNull { it.javaClass.simpleName in SIGNS && it.width > 0 && it.height > 0 } ?: return@retry false
                if ((0 until bar.childCount).none { bar.getChildAt(it) is DislikeView }) {
                    val button = DislikeView(bar.context, sign.width, sign.height)
                    button.setOnClickListener { post { tapped(current.get(), bar.context) } }
                    val names = List(bar.childCount) { child -> bar.getChildAt(child).tree().mapNotNull { it.contentDescription?.toString() }.toList() }
                    added.add(button, bar, slot(config[place], names))
                }
                true
            }
        }
    }

    /** Where among the children, by the names that these have for those who cannot see them; -1 is the end. */
    internal fun slot(place: Place, names: List<List<String>>): Int {
        val word = when (place) {
            Place.SHARE -> return -1
            Place.FAVORITE -> FAVORITE
            Place.COMMENT -> COMMENT
            Place.LIKE, Place.AVATAR -> LIKE
        }
        val at = names.indexOfFirst { child -> child.any { BUTTON in it && word in it } }
        return if (at < 0) -1 else if (place == Place.AVATAR) at else at + 1
    }

    private fun FeatureScope.tapped(video: Any?, context: Context) {
        if (video == null) return ui.toast(R.string.notice_dislike_failed)
        if (!config[confirm]) return dislike(video, context)
        ask(R.string.notice_dislike, Strings.get(R.string.notice_dislike_ask), R.string.notice_confirm) { dislike(video, context) }
    }

    private fun FeatureScope.dislike(video: Any, context: Context) {
        try {
            val act = queries.method(FeedQueries.Dislike).apply { isAccessible = true }
            val builder = queries.clazz(FeedQueries.SharePackageBuilder).getDeclaredConstructor().apply { isAccessible = true }.newInstance()
            Members.call(builder, "itemType", "disLike")
            val shared = make(queries.method(FeedQueries.SharePackage).declaringClass, video, builder)
            // The versions differ in the order.
            val action = make(act.declaringClass, video, shared, "homepage_hot", "click_share_button", "", 0)
                ?: make(act.declaringClass, 0, video, shared, "homepage_hot", "click_share_button", "")
            act.invoke(checkNotNull(action) { "Nothing makes ${act.declaringClass}" }, context, shared)
        } catch (e: ReflectiveOperationException) {
            failed(e)
        } catch (e: IllegalStateException) {
            failed(e)
        }
    }

    private fun FeatureScope.failed(e: Exception) {
        Log.w("dislike_failed", e)
        ui.toast(R.string.notice_dislike_failed)
    }

    /** An object of [type] by the constructor that takes [arguments]; null when it has none. */
    internal fun make(type: Class<*>, vararg arguments: Any?): Any? = type.declaredConstructors.firstOrNull { constructor ->
        val types = constructor.parameterTypes
        types.size == arguments.size && types.indices.all { types[it].kotlin.javaObjectType.isInstance(arguments[it]) }
    }?.apply { isAccessible = true }?.newInstance(*arguments)
}
