package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.forceResult
import io.github.nuke.oss.feature.api.skip
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.Method

/** Messages that may be seen once can be opened again. */
@Feature(id = "chat.keep_view_once", category = Category.CHAT, hotToggle = true)
@Requires(queries = [ChatQueries.IsViewedOnce::class, ChatQueries.MarkViewedOnce::class])
object KeepViewOnce : FeatureEntry {

    override fun FeatureScope.install() {
        forceResult(*forms(queries.method(ChatQueries.IsViewedOnce), Boolean::class.javaPrimitiveType!!), value = false)
        skip(*forms(queries.method(ChatQueries.MarkViewedOnce), Void.TYPE))
    }

    /** All methods of this name that return [type]. */
    private fun forms(found: Method, type: Class<*>): Array<Method> {
        val all = found.declaringClass.declaredMethods.filter { it.name == found.name && it.returnType == type }
        check(all.isNotEmpty()) { "${found.declaringClass.name}.${found.name} does not return ${type.name}" }
        return all.toTypedArray()
    }
}
