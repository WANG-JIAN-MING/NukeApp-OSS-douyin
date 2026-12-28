package io.github.nuke.oss.feature.other

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.Method

/** Does not show the dialog that offers the mode for teenagers. The mode itself stays as it is. */
@Feature(id = "other.hide_teen_dialog", category = Category.OTHER, hotToggle = true)
@Requires(queries = [AppQueries.TeenMode::class])
object HideTeenDialog : FeatureEntry {

    override fun FeatureScope.install() {
        val shows = showsIn(queries.clazz(AppQueries.TeenMode))
        check(shows.isNotEmpty()) { "Nothing shows the dialog" }
        before(*shows.toTypedArray()) { if (args[1] == true) returnEarly(null) }
    }

    /** The second parameter of these methods says whether to show the dialog. */
    private fun showsIn(manager: Class<*>): List<Method> =
        manager.declaredMethods.filter { it.name != "onStateChanged" && it.parameterCount == 2 && it.returnType == Void.TYPE && !it.isSynthetic }
}
