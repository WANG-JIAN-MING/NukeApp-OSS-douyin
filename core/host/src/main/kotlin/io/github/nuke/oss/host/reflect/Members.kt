package io.github.nuke.oss.host.reflect

import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Optional
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Reads members of host objects by name, for classes whose names are obfuscated while their members are not. Found
 * members are remembered per class for as long as the class exists.
 */
object Members {
    private class Known {
        val methods = ConcurrentHashMap<String, Optional<Method>>()
        val fields = ConcurrentHashMap<String, Optional<Field>>()
    }

    private val known = WeakHashMap<Class<*>, Known>()

    /** Calls [name] without arguments, public or not, inherited or not. Throws what the host's method throws. */
    fun call(owner: Any, name: String): Any? {
        val method = methodOrNull(owner, name) ?: throw NoSuchMethodException("${owner.javaClass.name}.$name()")
        return invoke(method, owner)
    }

    /** The same, but null when there is no such method. */
    fun callOrNull(owner: Any, name: String): Any? = methodOrNull(owner, name)?.let { invoke(it, owner) }

    /** The value of the field [name]; null when it is null or there is no such field. */
    fun fieldOrNull(owner: Any, name: String): Any? =
        knownOf(owner.javaClass).fields.getOrPut(name) { Optional.ofNullable(findField(owner.javaClass, name)) }.orElse(null)?.get(owner)

    private fun methodOrNull(owner: Any, name: String): Method? =
        knownOf(owner.javaClass).methods.getOrPut(name) { Optional.ofNullable(findMethod(owner.javaClass, name)) }.orElse(null)

    private fun invoke(method: Method, owner: Any): Any? = try {
        method.invoke(owner)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }

    private fun knownOf(type: Class<*>): Known = synchronized(known) { known.getOrPut(type, ::Known) }

    private fun findMethod(type: Class<*>, name: String): Method? =
        (superclasses(type).flatMap { it.declaredMethods.asSequence() }.filter { it.name == name && it.parameterCount == 0 }
            // A bridge method leads to the same code with a wider type.
            .minByOrNull { it.isBridge } ?: type.methods.firstOrNull { it.name == name && it.parameterCount == 0 })
            ?.apply { isAccessible = true }

    private fun findField(type: Class<*>, name: String): Field? =
        superclasses(type).flatMap { it.declaredFields.asSequence() }.firstOrNull { it.name == name && !Modifier.isStatic(it.modifiers) }
            ?.apply { isAccessible = true }

    private fun superclasses(type: Class<*>): Sequence<Class<*>> = generateSequence(type) { it.superclass }
}
