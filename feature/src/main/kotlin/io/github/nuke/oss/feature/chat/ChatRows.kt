package io.github.nuke.oss.feature.chat

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.common.ObjectSearch
import io.github.nuke.oss.feature.common.tree
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.ChatScreenQueries
import io.github.nuke.oss.runtime.hook.Outcome
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Main thread. [created] hears of each new row with its list, [bound] of the message that a row shows from now on; rows are
 * used again for other messages. Needs Message, Adapter, CreateRow and BindRow of [ChatScreenQueries].
 */
internal fun FeatureScope.watchRows(created: (list: Any, row: View) -> Unit = { _, _ -> }, bound: (row: View, message: ChatMessage) -> Unit) {
    val messages = RowMessages(ObjectSearch(queries.clazz(ChatScreenQueries.Message)))
    val stores = Collections.synchronizedMap(WeakHashMap<Any, WeakReference<Any>>())
    val made = queries.clazz(ChatScreenQueries.Adapter).declaredConstructors.filter { !it.isSynthetic && it.parameterCount >= 2 }
    check(made.isNotEmpty()) { "The adapter of the chat takes no messages" }
    after(*made.toTypedArray()) {
        val adapter = receiver
        val store = args[1]
        if (outcome is Outcome.Returned && adapter != null && store != null) stores[adapter] = WeakReference(store)
    }
    after(ChatScreenQueries.CreateRow) {
        val row = (outcome as? Outcome.Returned)?.value?.let(::viewOf)
        val list = args[0]
        if (row != null && list != null) created(list, row)
    }
    after(ChatScreenQueries.BindRow) {
        if (outcome !is Outcome.Returned) return@after
        val adapter = receiver ?: return@after
        val row = args[0]?.let(::viewOf) ?: return@after
        val store = stores[adapter]?.get() ?: return@after
        messages.at(store, args[1] as Int, Members.callOrNull(adapter, "getItemCount") as? Int)?.let { bound(row, ChatMessage(it)) }
    }
}

private fun viewOf(holder: Any): View? = Members.fieldOrNull(holder, "itemView") as? View

/**
 * Finds the message of a row in the object that the adapter has its messages from. The newest is last in a list there, while
 * the adapter counts from the newest. The list is in the object itself or in one that it holds, beside a second one that
 * follows it a little later.
 */
internal class RowMessages(private val messages: ObjectSearch) {
    private val readers = ConcurrentHashMap<Class<*>, List<(Any) -> List<*>?>>()

    /** [count] is the number of rows, where the adapter tells it. */
    fun at(store: Any, position: Int, count: Int?): Any? {
        val lists = readers.getOrPut(store.javaClass) { readersOf(store.javaClass) }.mapNotNull { it(store) }
        fun find(lists: List<List<*>>) = lists.firstNotNullOfOrNull { list -> messages.find(list.getOrNull(list.size - 1 - position)) }
        return find(lists.filter { it.size == count }) ?: find(lists)
    }

    /** Only fields one object deeper: whatever is there may do work when it is asked. */
    private fun readersOf(type: Class<*>): List<(Any) -> List<*>?> {
        val getters = parents(type).flatMap { it.declaredMethods.asSequence() }
            .filter { it.parameterCount == 0 && !Modifier.isStatic(it.modifiers) && List::class.java.isAssignableFrom(it.returnType) }
            .onEach { it.isAccessible = true }.map { getter -> { store: Any -> getter.invoke(store) as? List<*> } }
        val fields = fieldsOf(type)
        val own = fields.filter(::isList).map { field -> { store: Any -> field.get(store) as? List<*> } }
        val held = fields.filter { !isList(it) && !it.type.isPrimitive && !it.type.isArray && !isPlatform(it.type) }.flatMap { holder ->
            fieldsOf(holder.type).filter(::isList).map { field -> { store: Any -> holder.get(store)?.let(field::get) as? List<*> } }
        }
        return getters.toList() + own + held
    }

    private fun isList(field: Field) = List::class.java.isAssignableFrom(field.type)

    private fun fieldsOf(type: Class<*>): List<Field> =
        parents(type).flatMap { it.declaredFields.asSequence() }.filter { !Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }.toList()

    private fun parents(type: Class<*>): Sequence<Class<*>> = generateSequence(type) { it.superclass }.takeWhile { !isPlatform(it) }

    private fun isPlatform(type: Class<*>) = listOf("java.", "android.", "kotlin.").any(type.name::startsWith)
}

/** What a message is in, and the column with that and what stands below. */
internal class Bubble(val view: View, val column: LinearLayout) {
    companion object {
        /** Null for rows without one, such as a date. */
        fun of(row: View): Bubble? {
            val view = row.tree().firstOrNull { it.javaClass.simpleName == "FixWidthFrameLayout" } ?: return null
            return (view.parent as? LinearLayout)?.let { Bubble(view, it) }
        }
    }

    /** The row's own container. */
    val row: ViewGroup? get() = column.parent as? ViewGroup
}
