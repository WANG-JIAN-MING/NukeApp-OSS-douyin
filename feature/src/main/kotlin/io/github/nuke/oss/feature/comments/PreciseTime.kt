package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.stringOption
import io.github.nuke.oss.feature.common.dateText
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.arg

/** Shows when a comment was written instead of how long ago. */
@Feature(id = "comments.precise_time", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.TimeAgo::class])
object PreciseTime : FeatureEntry {

    private const val FORMAT = "yyyy-MM-dd HH:mm:ss"

    val format = stringOption(default = FORMAT, maxLength = 40)

    override fun FeatureScope.install() {
        val at = queries.method(CommentQueries.TimeAgo).parameterTypes.indexOf(Long::class.javaPrimitiveType)
        check(at >= 0) { "It takes no time" }
        before(CommentQueries.TimeAgo) { returnEarly(dateText(arg<Long>(at), config[format])) }
    }
}
