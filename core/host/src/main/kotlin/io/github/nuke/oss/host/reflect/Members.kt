package io.github.nuke.oss.host.reflect

import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Optional
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Reads and calls members of host objects by name, for classes whose names are obfuscated while their members are not. Found
 * members are remembered per class for as long as the class exists.
 */
object Members {
    private class Known {
        val methods = ConcurrentHashMap<String, List<Method>>()
        val fields = ConcurrentHashMap<String, Optional<Field>>()
        val serialized = ConcurrentHashMap<String, Optional<Field>>()
    }

    private val known = WeakHashMap<Class<*>, Known>()

    /**
     * Calls the method [name] that takes [arguments], public or not, inherited or not; the class itself comes before its
     * parents. Throws what the host's method throws.
     */
    fun call(owner: Any, name: String, vararg arguments: Any?): Any? {
        val method = methodOrNull(owner, name, arguments) ?: throw NoSuchMethodException("${owner.javaClass.name}.$name with ${arguments.size} arguments")
        return invoke(method, owner, arguments)
    }

    /** The same, but null when there is no such method. */
    fun callOrNull(owner: Any, name: String, vararg arguments: Any?): Any? = methodOrNull(owner, name, arguments)?.let { invoke(it, owner, arguments) }

    /** The value of the field [name]; null when it is null or there is no such field. */
    fun fieldOrNull(owner: Any, name: String): Any? = fieldNamed(owner, name)?.get(owner)

    /** What the field [name] can hold; null when there is no such field. */
    fun typeOrNull(owner: Any, name: String): Class<*>? = fieldNamed(owner, name)?.type

    /**
     * The value of the field that JSON calls [name]: Gson models keep that name in an annotation while the field's own may be
     * obfuscated. A field that is itself called so comes second.
     */
    fun serializedOrNull(owner: Any, name: String): Any? =
        knownOf(owner.javaClass).serialized.getOrPut(name) { Optional.ofNullable(findSerialized(owner.javaClass, name)) }.orElse(null)?.get(owner)

    /** Throws NoSuchFieldException when there is no field [name]. */
    fun set(owner: Any, name: String, value: Any?) {
        val field = fieldNamed(owner, name) ?: throw NoSuchFieldException("${owner.javaClass.name}.$name")
        field.set(owner, value)
    }

    private fun fieldNamed(owner: Any, name: String): Field? =
        knownOf(owner.javaClass).fields.getOrPut(name) { Optional.ofNullable(findField(owner.javaClass, name)) }.orElse(null)

    private fun methodOrNull(owner: Any, name: String, arguments: Array<out Any?>): Method? =
        knownOf(owner.javaClass).methods.getOrPut("$name/${arguments.size}") { findMethods(owner.javaClass, name, arguments.size) }
            .firstOrNull { method -> method.parameterTypes.indices.all { accepts(method.parameterTypes[it], arguments[it]) } }?.apply { isAccessible = true }

    private fun accepts(type: Class<*>, value: Any?): Boolean =
        if (value == null) !type.isPrimitive else type.kotlin.javaObjectType.isInstance(value)

    private fun invoke(method: Method, owner: Any, arguments: Array<out Any?>): Any? = try {
        method.invoke(owner, *arguments)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }

    private fun knownOf(type: Class<*>): Known = synchronized(known) { known.getOrPut(type, ::Known) }

    private fun findMethods(type: Class<*>, name: String, count: Int): List<Method> =
        (superclasses(type).flatMap { it.declaredMethods.asSequence() } + type.methods).filter { it.name == name && it.parameterCount == count }.toList()
            // A bridge method leads to the same code with a wider type.
            .sortedBy { it.isBridge }

    private fun findField(type: Class<*>, name: String): Field? =
        superclasses(type).flatMap { it.declaredFields.asSequence() }.firstOrNull { it.name == name && !Modifier.isStatic(it.modifiers) }
            ?.apply { isAccessible = true }

    private fun findSerialized(type: Class<*>, name: String): Field? =
        superclasses(type).takeWhile { it != Any::class.java }.flatMap { it.declaredFields.asSequence() }
            .firstOrNull { !Modifier.isStatic(it.modifiers) && name in serializedNames(it) }?.apply { isAccessible = true } ?: findField(type, name)

    /** The annotation is known by its name, since the host's Gson is not on the module's class path. */
    private fun serializedNames(field: Field): List<String> {
        val annotation = field.declaredAnnotations.firstOrNull { it.annotationClass.java.name == SERIALIZED_NAME } ?: return emptyList()
        fun read(element: String) = try {
            annotation.annotationClass.java.getMethod(element).invoke(annotation)
        } catch (_: ReflectiveOperationException) {
            null
        }
        return listOfNotNull(read("value") as? String) + (read("alternate") as? Array<*>).orEmpty().filterIsInstance<String>()
    }

    private const val SERIALIZED_NAME = "com.google.gson.annotations.SerializedName"

    private fun superclasses(type: Class<*>): Sequence<Class<*>> = generateSequence(type) { it.superclass }
}
