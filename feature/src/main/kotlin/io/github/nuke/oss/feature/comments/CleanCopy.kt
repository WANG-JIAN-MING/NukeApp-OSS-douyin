package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.mapResult
import io.github.nuke.oss.feature.common.ObjectSearch
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Copies a comment without the name of whoever wrote it. */
@Feature(id = "comments.clean_copy", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.CopyEntry::class, CommentQueries.Comment::class])
object CleanCopy : FeatureEntry {

    /** Only at the front; another name is a part of the comment. */
    private val AUTHOR = Regex("^@[^:]+:\\s*")

    override fun FeatureScope.install() {
        val entry = queries.clazz(CommentQueries.CopyEntry)
        // It has two texts: its name, as every entry of the menu, and what to copy.
        val inherited = parentsOf(entry).flatMap { it.declaredMethods.asSequence() }.filter { it.parameterCount == 0 }.mapTo(HashSet()) { it.name }
        val copied = entry.declaredMethods.single { it.parameterCount == 0 && it.returnType == String::class.java && !it.isSynthetic && it.name !in inherited }
        val comments = ObjectSearch(queries.clazz(CommentQueries.Comment))
        mapResult<String?>(copied) { text ->
            val own = comments.find(receiver)?.let { CommentFacts(it).text }
            if (own.isNullOrBlank()) text?.replaceFirst(AUTHOR, "") else own
        }
    }

    private fun parentsOf(type: Class<*>): Sequence<Class<*>> =
        (listOfNotNull(type.superclass) + type.interfaces).asSequence().filter { it != Any::class.java }.flatMap { sequenceOf(it) + parentsOf(it) }
}
