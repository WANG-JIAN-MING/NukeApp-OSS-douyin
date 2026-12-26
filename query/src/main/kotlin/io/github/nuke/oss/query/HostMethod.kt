package io.github.nuke.oss.query

import java.lang.reflect.Executable
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * A method or constructor of a host class whose name is known, found by reflection (docs/06 section 2). [signature] is
 * written as in Java:
 *
 *     void openWithOtherApp(android.app.Activity, String)
 *     private boolean *(float, String)
 *     int getNotificationUnreadCount(...)
 *     <init>(android.content.Context, Class)
 *
 * `*` stands for an obfuscated name or any one type, `(...)` for any parameters. A type without a package is in java.lang;
 * a nested one is "java.util.Map$Entry". The modifiers named must be there, others may be. A method that is named may be
 * inherited. A changed signature makes the cached result stale by itself.
 */
abstract class HostMethod(val className: String, val signature: String) :
    SingleMethodQuery(("$className#$signature".hashCode() and Int.MAX_VALUE).coerceAtLeast(1)) {
    internal val pattern = MethodPattern.parse(signature)
}

/** A parsed [HostMethod.signature]; null stands for "any". */
internal class MethodPattern private constructor(
    private val modifiers: Int,
    private val returns: String?,
    val name: String?,
    private val parameters: List<String?>?,
) {
    val isConstructor: Boolean get() = name == INIT

    fun matches(target: Executable): Boolean =
        fits(target) && target.modifiers and modifiers == modifiers && acceptsAll(target.parameterTypes)

    private fun fits(target: Executable): Boolean =
        if (target is Method) !isConstructor && (name == null || name == target.name) && accepts(returns, target.returnType)
        else isConstructor

    private fun acceptsAll(types: Array<Class<*>>): Boolean =
        parameters == null || parameters.size == types.size && parameters.indices.all { accepts(parameters[it], types[it]) }

    private fun accepts(wanted: String?, type: Class<*>): Boolean = wanted == null || wanted == sourceName(type)

    companion object {
        private const val INIT = "<init>"
        private val SHAPE = Regex("""([^()]+)\(([^()]*)\)""")
        private val NAME = Regex("""[\w$]+""")
        private val TYPE = Regex("""([\w$]+(?:\.[\w$]+)*)((?:\[])*)""")
        private val PRIMITIVES = setOf("void", "boolean", "byte", "char", "short", "int", "long", "float", "double")
        private val MODIFIERS = mapOf(
            "public" to Modifier.PUBLIC, "protected" to Modifier.PROTECTED, "private" to Modifier.PRIVATE,
            "static" to Modifier.STATIC, "final" to Modifier.FINAL, "abstract" to Modifier.ABSTRACT,
            "synchronized" to Modifier.SYNCHRONIZED, "native" to Modifier.NATIVE,
        )

        fun parse(signature: String): MethodPattern {
            fun bad(why: String): Nothing = throw IllegalArgumentException("$why in signature: $signature")
            fun type(text: String): String? {
                if (text == "*") return null
                val (name, array) = TYPE.matchEntire(text)?.destructured ?: bad("Bad type '$text'")
                return (if ('.' in name || name in PRIMITIVES) name else "java.lang.$name") + array
            }

            val (head, inside) = SHAPE.matchEntire(signature.trim())?.destructured ?: bad("No parameter list")
            val words = head.trim().split(Regex("\\s+")).toMutableList()
            val name = words.removeAt(words.lastIndex)
            if (name != INIT && name != "*" && !NAME.matches(name)) bad("Bad name '$name'")
            val returns = if (name == INIT) null else type(words.removeLastOrNull() ?: bad("No return type"))
            val modifiers = words.fold(0) { bits, word -> bits or (MODIFIERS[word] ?: bad("Unknown modifier '$word'")) }
            val parameters = when (inside.trim()) {
                "" -> emptyList()
                "..." -> null
                else -> inside.split(',').map { type(it.trim()) }
            }
            if (parameters != null && "void" in parameters) bad("A void parameter")
            return MethodPattern(modifiers, returns, name.takeIf { it != "*" }, parameters)
        }

        private fun sourceName(type: Class<*>): String = type.componentType?.let { sourceName(it) + "[]" } ?: type.name
    }
}
