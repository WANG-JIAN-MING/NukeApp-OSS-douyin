package io.github.nuke.oss.feature.layout

import android.content.res.Configuration
import android.content.res.Resources
import android.util.DisplayMetrics
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import kotlin.math.roundToInt

/** Lets Douyin believe in a screen with more or fewer dots per inch. */
@Feature(id = "layout.custom_dpi", category = Category.LAYOUT)
@Requires(queries = [AppQueries.ApplyDisplay::class])
object CustomDpi : FeatureEntry {

    /** 0 leaves it to Douyin. */
    val dpi = intOption(default = 0, range = 0..1000)

    /** Below this Douyin shows nothing of use, not even its settings. */
    private const val MIN = 170

    override fun FeatureScope.install() {
        val at = queries.method(AppQueries.ApplyDisplay).parameterTypes.indexOf(Resources::class.java)
        before(AppQueries.ApplyDisplay) {
            val chosen = config[dpi]
            if (chosen > 0) (args[at] as? Resources)?.let { change(it, chosen.coerceAtLeast(MIN)) }
        }
    }

    @Suppress("DEPRECATION") // A new Context would not reach what Douyin has already made.
    private fun change(resources: Resources, dpi: Int) {
        val metrics = DisplayMetrics().apply { setTo(resources.displayMetrics) }
        val configuration = Configuration(resources.configuration)
        val factor = metrics.density * DisplayMetrics.DENSITY_DEFAULT / dpi
        configuration.densityDpi = dpi
        configuration.screenWidthDp = scaled(configuration.screenWidthDp, factor)
        configuration.screenHeightDp = scaled(configuration.screenHeightDp, factor)
        configuration.smallestScreenWidthDp = scaled(configuration.smallestScreenWidthDp, factor)
        metrics.densityDpi = dpi
        metrics.density = dpi.toFloat() / DisplayMetrics.DENSITY_DEFAULT
        metrics.scaledDensity = metrics.density * configuration.fontScale
        resources.updateConfiguration(configuration, metrics)
    }

    /** 0 stands for an unknown size. */
    internal fun scaled(size: Int, factor: Float): Int = if (size <= 0) size else (size * factor).roundToInt()
}
