package io.github.nuke.oss.feature.playback

import android.content.res.Resources
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumOption
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.arg

/** Changes the size of videos that are higher than wide. */
@Feature(id = "playback.portrait_size", category = Category.PLAYBACK, hotToggle = true)
@Requires(queries = [PlayerQueries.Resize::class])
object PortraitSize : FeatureEntry {

    /** FIT keeps the sides of a video on the screen, FILL leaves no bars above and below it. */
    enum class Mode { FIT, FILL }

    val mode = enumOption(Mode.FIT)

    /** Or of a screen; in the order in which Douyin has it. */
    internal data class Size(val height: Int, val width: Int)

    override fun FeatureScope.install() {
        val resize = queries.method(PlayerQueries.Resize)
        val all = resize.declaringClass.declaredMethods.filter { it.name == resize.name && !it.isSynthetic }
        val int = Int::class.javaPrimitiveType
        check(all.all { it.parameterCount >= 2 && it.parameterTypes[0] == int && it.parameterTypes[1] == int }) { "${resize.name} does not take the size first" }
        before(*all.toTypedArray()) {
            val metrics = Resources.getSystem()?.displayMetrics ?: return@before
            val size = sizeOf(Size(arg(0), arg(1)), Size(metrics.heightPixels, metrics.widthPixels), config[mode])
            args[0] = size.height
            args[1] = size.width
        }
    }

    internal fun sizeOf(video: Size, screen: Size, mode: Mode): Size {
        if (screen.height <= 0 || screen.width <= 0) return video
        val margin = screen.height / 5
        return when (mode) {
            Mode.FIT -> if (video.width > screen.width) Size((video.height.toLong() * screen.width / video.width).toInt(), screen.width) else video
            // Only what takes most of the height already; one that is clearly wider than high would lose too much.
            Mode.FILL -> if (video.width <= video.height + margin && video.height > screen.height - margin) screen else video
        }
    }
}
