package io.github.nuke.oss.host.reflect

import java.lang.reflect.Method
import java.lang.reflect.Proxy

/** Objects that implement an interface of Douyin. */
object HostProxy {
    /** [onCall] gets every call of a method of [type]; null stands for 0 and false where the method returns a number or a boolean. */
    fun create(type: Class<*>, onCall: (method: Method, arguments: Array<Any?>) -> Any?): Any =
        Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, arguments ->
            when {
                method.declaringClass != Any::class.java -> onCall(method, arguments ?: emptyArray()) ?: zero(method.returnType)
                method.name == "hashCode" -> System.identityHashCode(proxy)
                method.name == "equals" -> proxy === arguments[0]
                else -> "Nuke${type.simpleName}"
            }
        }

    /** An array of numbers starts with zeros. */
    private fun zero(type: Class<*>): Any? =
        if (type.isPrimitive && type != Void.TYPE) java.lang.reflect.Array.get(java.lang.reflect.Array.newInstance(type, 1), 0) else null
}
