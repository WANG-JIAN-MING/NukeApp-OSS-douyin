package io.github.nuke.oss.feature.playback

import android.view.View
import android.view.ViewGroup
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.Pending
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.api.enumOption
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.common.activity
import io.github.nuke.oss.feature.common.watchFeed
import io.github.nuke.oss.feature.common.watchProgress
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.hook.Outcome
import java.lang.ref.WeakReference
import java.lang.reflect.Method

/** Goes on to the next video by itself, in one of two ways; a button over the videos can stop that until Douyin starts again. */
@Feature(id = "playback.auto_play", category = Category.PLAYBACK)
@Optional(
    queries = [
        PlayerQueries.AutoPlayModel::class, PlayerQueries.LiveData::class, PlayerQueries.Engine::class, PlayerQueries.Progress::class,
        FeedQueries.VideoChanged::class, FeedQueries.PageSelected::class, FeedQueries.ButtonBar::class,
    ],
)
object AutoPlay : FeatureEntry {
    /** HOST keeps Douyin's own setting on; MODULE moves the list itself. */
    enum class Scheme { HOST, MODULE }

    val scheme = enumOption(Scheme.HOST)
    val button = boolOption()

    // Only for MODULE. Zero stays.
    val liveSeconds = intOption(default = 15, range = 0..3600)
    val imagesSeconds = intOption(default = 15, range = 0..3600)

    private const val LIVE = 101

    /** This long before the end of a video the move to the next one is planned. */
    private const val END_MS = 5000L

    override fun FeatureScope.install() {
        val way = if (config[scheme] == Scheme.HOST) hostWay() else moduleWay()
        if (config[button]) showButton(way)
    }

    private interface Way {
        var isOn: Boolean
    }

    private fun FeatureScope.hostWay(): Way {
        val live = queries.clazz(PlayerQueries.LiveData)
        val model = queries.clazz(PlayerQueries.AutoPlayModel)
        val setting = model.declaredMethods.single { it.parameterCount == 0 && it.returnType == live && !it.isSynthetic }.apply { isAccessible = true }
        val way = object : Way {
            @Volatile private var last: WeakReference<Any>? = null
            override var isOn = true
                set(value) {
                    field = value
                    last?.get()?.let { Members.call(it, "postValue", value) }
                }

            fun made(setting: Any) {
                last = WeakReference(setting)
                Members.call(setting, "postValue", isOn)
            }
        }
        after(*model.declaredConstructors.filter { !it.isSynthetic }.toTypedArray()) {
            if (outcome is Outcome.Returned) setting.invoke(receiver)?.let(way::made)
        }
        return way
    }

    private fun FeatureScope.moduleWay(): Way {
        val way = object : Way {
            @Volatile override var isOn = true
        }
        // All on the main thread.
        var current: String? = null
        var isPlaying = false
        var plan: Pending? = null
        var plannedFor: String? = null
        lateinit var next: () -> Unit
        fun goOnIn(delay: Long, mustPlay: Boolean) {
            plan?.cancel()
            plannedFor = current
            plan = post(delay) { if (way.isOn && (isPlaying || !mustPlay)) next() }
        }
        val pager = watchFeed { video, id ->
            post {
                plan?.cancel()
                current = id
                plannedFor = null
                val stay = when {
                    Members.serializedOrNull(video, "aweme_type") == LIVE -> config[liveSeconds]
                    (Members.serializedOrNull(video, "images") as? List<*>)?.isNotEmpty() == true -> config[imagesSeconds]
                    else -> 0
                }
                if (stay > 0 && way.isOn) goOnIn(stay * 1000L, mustPlay = false)
            }
        }
        next = pager::next
        val engine = queries.method(PlayerQueries.Engine).declaringClass
        before(engine.plain("play")) { post { isPlaying = true } }
        before(engine.plain("pause")) { post { isPlaying = false } }
        watchProgress { id, position, length ->
            val left = length - position
            if (way.isOn && length > 0 && left in 0 until END_MS) {
                post { if ((id == null || id == current) && plannedFor != current) goOnIn(left, mustPlay = true) }
            }
        }
        return way
    }

    private fun Class<*>.plain(name: String): Method = declaredMethods.single { it.name == name && it.parameterCount == 0 && !it.isSynthetic }

    private fun FeatureScope.showButton(way: Way) {
        val place = AutoPlaySwitch.Place()
        after(*queries.clazz(FeedQueries.ButtonBar).declaredConstructors.filter { !it.isSynthetic }.toTypedArray()) {
            val bar = receiver as? View ?: return@after
            post {
                val content = bar.context.activity()?.findViewById<ViewGroup>(android.R.id.content) ?: return@post
                val known = (0 until content.childCount).firstNotNullOfOrNull { content.getChildAt(it) as? AutoPlaySwitch }
                val switch = known ?: AutoPlaySwitch(content.context, place).also { made ->
                    made.show(way.isOn)
                    made.setOnClickListener {
                        post {
                            way.isOn = !way.isOn
                            made.show(way.isOn)
                        }
                    }
                    content.addView(made)
                }
                switch.show(way.isOn)
                switch.bars += bar
            }
        }
    }
}
