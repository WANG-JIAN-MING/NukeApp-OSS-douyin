package io.github.nuke.oss.feature.common

import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Finds the object of [type] that Douyin has wrapped in objects of its own, whose field names change with every
 * obfuscation. The way to it is remembered per class of wrapper; a miss is not, since the next one may have it. A search
 * looks into [limit] objects at most, because it may run on the main thread.
 */
internal class ObjectSearch(private val type: Class<*>, private val depth: Int = 3, private val limit: Int = 2_000) {
    private val paths = ConcurrentHashMap<Class<*>, List<Field>>()
    private val fields = ConcurrentHashMap<Class<*>, List<Field>>()

    /** [holder] itself if it is one; null when there is none up to [depth] objects deep. */
    fun find(holder: Any?): Any? {
        if (holder == null || type.isInstance(holder)) return holder
        paths[holder.javaClass]?.let { path -> follow(holder, path)?.let { return it } }
        val path = search(holder) ?: return null
        paths[holder.javaClass] = path
        return follow(holder, path)
    }

    /** Null when the way was another one: a field may hold objects of several classes. */
    private fun follow(holder: Any, path: List<Field>): Any? =
        path.fold(holder as Any?) { current, field -> current?.takeIf(field.declaringClass::isInstance)?.let(field::get) }?.takeIf(type::isInstance)

    private fun search(holder: Any): List<Field>? {
        val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>()).apply { add(holder) }
        var left = limit
        var level = listOf(holder to emptyList<Field>())
        repeat(depth) {
            val next = ArrayList<Pair<Any, List<Field>>>()
            for ((owner, path) in level) {
                if (left-- == 0) return null
                for (field in fieldsOf(owner.javaClass)) {
                    val value = field.get(owner) ?: continue
                    if (type.isInstance(value)) return path + field
                    if (!isPlatform(value.javaClass) && seen.add(value)) next += value to path + field
                }
            }
            level = next
        }
        return null
    }

    private fun fieldsOf(type: Class<*>): List<Field> = fields.getOrPut(type) {
        generateSequence(type) { it.superclass }.takeWhile { !isPlatform(it) }
            .flatMap { it.declaredFields.asSequence() }.filter { !Modifier.isStatic(it.modifiers) && !it.type.isPrimitive }
            .onEach { it.isAccessible = true }.toList()
    }

    private fun isPlatform(type: Class<*>) = PLATFORM.any(type.name::startsWith)

    private companion object {
        val PLATFORM = listOf("java.", "android.", "kotlin.")
    }
}
