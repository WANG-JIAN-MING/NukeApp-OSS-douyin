package io.github.nuke.oss.feature.layout

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.api.stringListOption
import io.github.nuke.oss.feature.common.Looks
import io.github.nuke.oss.feature.common.ScreenRules
import io.github.nuke.oss.feature.common.screen
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.log.Log
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

/** Keeps parts of a video's page from being made, by Douyin's own names; the log has those that Douyin uses. */
@Feature(id = "layout.hide_components", category = Category.LAYOUT)
@Requires(queries = [FeedQueries.UseParts::class, FeedQueries.ButtonBar::class])
@Optional(queries = [FeedQueries.PartsAction::class, FeedQueries.CreateParts::class, FeedQueries.BindParts::class, FeedQueries.DisplayParts::class])
object HideComponents : FeatureEntry {

    val names = stringListOption()
    val hideComment = boolOption()
    val hideShare = boolOption()

    private const val MAX_LOGGED = 128
    private val seen: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Douyin asks with every step in the life of a page. */
    private val sets = ConcurrentHashMap<Class<*>, List<Field>>()

    /** Without these the page of a video does not work; their buttons are hidden instead. */
    private val NEEDED = setOf("comment", "share")

    /** The buttons come after their bar. */
    private val AGAIN_MS = listOf(300L, 800L, 1500L, 3000L)

    override fun FeatureScope.install() {
        val use = queries.method(FeedQueries.UseParts)
        before(use) { args[0]?.let { trimAll(it, config[names]) } }
        val actions = listOf(FeedQueries.PartsAction, FeedQueries.CreateParts, FeedQueries.BindParts, FeedQueries.DisplayParts).filter(::isAvailable)
        val made = actions.flatMap { action -> queries.clazz(action).declaredConstructors.filter { it.parameterTypes.firstOrNull() == Set::class.java } }
        if (made.isNotEmpty()) {
            after(*made.toTypedArray()) {
                trim(args[0], config[names])
                receiver?.let { trimAll(it, config[names]) }
            }
        }
        val looks = Looks(this)
        after(*queries.clazz(FeedQueries.ButtonBar).declaredConstructors.filter { !it.isSynthetic }.toTypedArray()) {
            if (config[hideComment] || config[hideShare]) for (delay in AGAIN_MS) post(delay) { hideButtons(looks) }
        }
    }

    private fun FeatureScope.hideButtons(looks: Looks) {
        val screen = screen() ?: return
        if (config[hideComment]) looks.hide(ScreenRules.commentButtons(screen))
        if (config[hideShare]) looks.hide(ScreenRules.shareButtons(screen))
    }

    /** Trims the sets that [owner] has, also those of the classes above its own. */
    private fun trimAll(owner: Any, names: List<String>) {
        val fields = sets.getOrPut(owner.javaClass) {
            generateSequence<Class<*>>(owner.javaClass) { it.superclass }.flatMap { it.declaredFields.asSequence() }
                .filter { it.type == Set::class.java && !Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }.toList()
        }
        for (field in fields) trim(field.get(owner), names)?.let { field.set(owner, it) }
    }

    /** Takes the parts out of [parts]; if it cannot change, the result is one to put in its place. */
    private fun trim(parts: Any?, names: List<String>): Set<Any?>? {
        val all = parts as? MutableSet<*> ?: return null
        for (part in all) {
            val name = part.toString()
            if (seen.size < MAX_LOGGED && seen.add(name)) Log.i("component_seen name=$name")
        }
        val unwanted = all.filter { part -> part.toString().let { it in names && it !in NEEDED } }.ifEmpty { return null }
        return try {
            all.removeAll(unwanted.toSet())
            null
        } catch (_: UnsupportedOperationException) {
            all.filterTo(LinkedHashSet<Any?>()) { it !in unwanted }
        }
    }
}
