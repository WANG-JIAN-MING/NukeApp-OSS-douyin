package io.github.nuke.oss.feature.feed

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.skip
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.Modifier

/** A video that is not public any more plays on. */
@Feature(id = "feed.keep_unavailable", category = Category.FEED, hotToggle = true)
@Requires(queries = [FeedQueries.VideoGone::class])
object KeepUnavailable : FeatureEntry {
    override fun FeatureScope.install() {
        val handlers = queries.methods(FeedQueries.VideoGone).filter { isPlain(it.declaringClass) }
        check(handlers.isNotEmpty()) { "None of the handlers is a plain one" }
        skip(*handlers.toTypedArray())
    }

    /** The handlers that skip the video hold nothing; others with the same types are made with what they act on. */
    internal fun isPlain(type: Class<*>): Boolean = type.declaredConstructors.let { all ->
        all.count { Modifier.isPublic(it.modifiers) } == 1 && all.all { it.parameterCount == 0 }
    }
}
