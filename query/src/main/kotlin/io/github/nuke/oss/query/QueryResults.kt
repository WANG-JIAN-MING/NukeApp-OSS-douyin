package io.github.nuke.oss.query

import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * The results a feature or handler declared (docs/06 section 8). Asking for an undeclared query throws
 * UndeclaredQueryException, for an unavailable one IllegalStateException. Read them once while installing.
 */
interface QueryResults {
    fun isAvailable(query: Query): Boolean
    fun clazz(query: SingleClassQuery): Class<*>
    fun method(query: SingleMethodQuery): Method
    fun constructor(query: SingleMethodQuery): Constructor<*>
    fun field(query: SingleFieldQuery): Field
    fun methods(query: MethodsQuery): List<Method>
}
