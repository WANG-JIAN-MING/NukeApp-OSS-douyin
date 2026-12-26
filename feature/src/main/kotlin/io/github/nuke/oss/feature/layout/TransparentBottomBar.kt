package io.github.nuke.oss.feature.layout

import android.graphics.drawable.Drawable
import android.view.View
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.skip
import io.github.nuke.oss.query.defs.HomeQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Lets a video show through the bar with the tabs. */
@Feature(id = "layout.transparent_bottom_bar", category = Category.LAYOUT)
@Requires(queries = [HomeQueries.TabBar::class, HomeQueries.ShowBottomSpace::class])
object TransparentBottomBar : FeatureEntry {

    override fun FeatureScope.install() {
        // Only the one of the bar itself: that of View belongs to everything.
        skip(queries.clazz(HomeQueries.TabBar).getDeclaredMethod("setBackground", Drawable::class.java))
        val show = queries.method(HomeQueries.ShowBottomSpace)
        check(View::class.java.isAssignableFrom(show.declaringClass)) { "$show is not that of a view" }
        before(show) {
            if (args[0] == View.GONE) return@before
            (receiver as View).visibility = View.GONE
            returnEarly(null)
        }
        // Not every version gives it a size of its own.
        for (layout in show.declaringClass.declaredMethods.filter { it.name == "setLayoutParams" && !it.isSynthetic }) {
            before(layout) { (receiver as View).visibility = View.GONE }
        }
    }
}
