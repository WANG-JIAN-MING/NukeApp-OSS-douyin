package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.stringListOption
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Drops comments with one of the chosen words before they are shown. */
@Feature(id = "comments.filter", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.PagesLoaded::class, CommentQueries.Page::class])
object FilterComments : FeatureEntry {

    val words = stringListOption()

    override fun FeatureScope.install() {
        val page = queries.clazz(CommentQueries.Page)
        // A step has the same name for pages of different types.
        val steps = queries.methods(CommentQueries.PagesLoaded).flatMap { step -> step.declaringClass.declaredMethods.filter { it.name == step.name && !it.isSynthetic } }
            .distinct().mapNotNull { step -> pageIn(step.parameterTypes)?.let { step to it } }
        check(steps.isNotEmpty()) { "Nothing takes a page of comments" }
        for ((step, at) in steps) {
            val isTyped = step.parameterTypes[at] != Any::class.java
            before(step) { args[at]?.takeIf { isTyped || page.isInstance(it) }?.let { filter(it, config[words]) } }
        }
    }

    private fun pageIn(types: Array<Class<*>>): Int? =
        types.indexOfFirst { type -> generateSequence(type) { it.superclass }.any { owner -> owner.declaredFields.any { it.name == "items" && List::class.java.isAssignableFrom(it.type) } } }
            .takeIf { it >= 0 } ?: 0.takeIf { types.singleOrNull() == Any::class.java }

    private fun filter(page: Any, words: List<String>) {
        val all = Members.fieldOrNull(page, "items") as? MutableList<*> ?: return
        val unwanted = all.filter { comment -> comment != null && words.any { it.isNotBlank() && it in CommentFacts(comment).text } }.ifEmpty { return }
        try {
            all.removeAll(unwanted)
        } catch (_: UnsupportedOperationException) {
            Members.set(page, "items", all - unwanted.toSet())
        }
    }
}
