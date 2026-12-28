package io.github.nuke.oss.feature.miniapp

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.forceResult
import io.github.nuke.oss.query.defs.MiniAppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.ProcessKind
import java.lang.reflect.Method

/** The check of mini games for how long a minor has played always passes. Which of the two places is there depends on the process. */
@Feature(id = "other.skip_minor_check", category = Category.OTHER, process = [ProcessKind.MAIN, ProcessKind.MINI_APP], hotToggle = true)
@Optional(queries = [MiniAppQueries.CheckMinor::class, MiniAppQueries.MinorChecks::class])
object SkipMinorCheck : FeatureEntry {

    override fun FeatureScope.install() {
        val checks = LinkedHashSet<Method>()
        if (isAvailable(MiniAppQueries.CheckMinor)) checks += queries.method(MiniAppQueries.CheckMinor)
        if (isAvailable(MiniAppQueries.MinorChecks)) checks += queries.clazz(MiniAppQueries.MinorChecks).declaredMethods.filter { it.name == "realDispatch" && !it.isSynthetic }
        check(checks.isNotEmpty() && checks.all { it.returnType == Boolean::class.javaPrimitiveType }) { "The check has another shape: $checks" }
        forceResult(*checks.toTypedArray(), value = true)
    }
}
