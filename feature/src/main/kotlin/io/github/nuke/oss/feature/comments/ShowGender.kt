package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Marks behind the place of whoever wrote a comment whether they are a man or a woman. */
@Feature(id = "comments.show_gender", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.PlaceReaders::class, CommentQueries.Comment::class])
object ShowGender : FeatureEntry {

    override fun FeatureScope.install() {
        val comment = queries.clazz(CommentQueries.Comment)
        // Not the method that they read it with: it is so short that Android builds it into them.
        val readers = queries.methods(CommentQueries.PlaceReaders).filter { it.declaringClass != comment && comment in it.parameterTypes }
        check(readers.isNotEmpty()) { "Nothing shows the place of a comment" }
        for (reader in readers) {
            val at = reader.parameterTypes.indexOf(comment)
            before(reader) { args[at]?.let(::mark) }
        }
    }

    /** Each comment comes here more than once. */
    private fun mark(comment: Any) {
        val mark = when (CommentFacts(comment).gender) {
            1 -> "(♂)"
            2 -> "(♀)"
            else -> return
        }
        val field = listOf("ipLabel", "ip_label").firstOrNull { Members.typeOrNull(comment, it) == String::class.java } ?: return
        val place = Members.fieldOrNull(comment, field) as? String ?: return
        if (!place.endsWith(mark)) Members.set(comment, field, place + mark)
    }
}
