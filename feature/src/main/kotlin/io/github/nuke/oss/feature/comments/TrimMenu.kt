package io.github.nuke.oss.feature.comments

import android.util.SparseArray
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.stringListOption
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.log.Log
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

/** Takes entries out of the menu of a comment, by Douyin's own names; the log has those that Douyin uses. */
@Feature(id = "comments.trim_menu", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.Menu::class])
object TrimMenu : FeatureEntry {

    val hidden = stringListOption()

    private const val MAX_LOGGED = 64
    private val seen: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun FeatureScope.install() {
        val menu = queries.method(CommentQueries.Menu)
        val makers = menu.declaringClass.declaredMethods.filter { it.name == menu.name && List::class.java.isAssignableFrom(it.returnType) }
        check(makers.isNotEmpty()) { "$menu makes no list" }
        after(*makers.toTypedArray()) {
            val groups = (outcome as? Outcome.Returned)?.value as? List<*> ?: return@after
            for (group in groups) if (group != null) listsIn(group).forEach { trim(it, config[hidden]) }
        }
    }

    /** A group has its entries in lists by a number. */
    private fun listsIn(group: Any): Sequence<MutableList<*>> = generateSequence<Class<*>>(group.javaClass) { it.superclass }.flatMap { it.declaredFields.asSequence() }
        .filter { it.type == SparseArray::class.java && !Modifier.isStatic(it.modifiers) }
        .mapNotNull { it.apply { isAccessible = true }.get(group) as? SparseArray<*> }
        .flatMap { array -> (0 until array.size()).asSequence().mapNotNull { array.valueAt(it) as? MutableList<*> } }

    internal fun trim(entries: MutableList<*>, hidden: List<String>) {
        val names = entries.map { entry -> entry?.let { Members.callOrNull(it, "getTag") } as? String }
        for (name in names) if (name != null && seen.size < MAX_LOGGED && seen.add(name)) Log.i("comment_entry_seen name=$name")
        val unwanted = entries.filterIndexed { at, _ -> names[at] in hidden }
        if (unwanted.isNotEmpty()) entries.removeAll(unwanted.toSet())
    }
}
