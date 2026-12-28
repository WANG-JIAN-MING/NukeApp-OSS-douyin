package io.github.nuke.oss.feature.api

import io.github.nuke.oss.query.SingleMethodQuery
import io.github.nuke.oss.runtime.hook.AfterFrame
import io.github.nuke.oss.runtime.hook.BeforeFrame
import io.github.nuke.oss.runtime.hook.CallFrame
import io.github.nuke.oss.runtime.hook.HookService
import io.github.nuke.oss.runtime.hook.InterceptFrame
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.hook.Subscription
import io.github.nuke.oss.runtime.hook.after
import io.github.nuke.oss.runtime.hook.before
import io.github.nuke.oss.runtime.hook.forceResult
import io.github.nuke.oss.runtime.hook.intercept
import io.github.nuke.oss.runtime.hook.mapResult
import io.github.nuke.oss.runtime.hook.skip
import java.lang.reflect.Executable
import java.lang.reflect.Method

// The verbs of HookService for features (docs/07 section 4): on methods, or on the queries that find them.

fun FeatureScope.before(
    vararg targets: Executable,
    priority: Int = HookService.DEFAULT_PRIORITY,
    callback: BeforeFrame.() -> Unit,
): Subscription = hooks.before(*targets, priority = priority, callback = callback)

fun FeatureScope.before(
    vararg targets: SingleMethodQuery,
    priority: Int = HookService.DEFAULT_PRIORITY,
    callback: BeforeFrame.() -> Unit,
): Subscription = hooks.before(*found(targets), priority = priority, callback = callback)

fun FeatureScope.after(
    vararg targets: Executable,
    priority: Int = HookService.DEFAULT_PRIORITY,
    callback: AfterFrame.() -> Unit,
): Subscription = hooks.after(*targets, priority = priority, callback = callback)

fun FeatureScope.after(
    vararg targets: SingleMethodQuery,
    priority: Int = HookService.DEFAULT_PRIORITY,
    callback: AfterFrame.() -> Unit,
): Subscription = hooks.after(*found(targets), priority = priority, callback = callback)

fun FeatureScope.replace(target: Executable, callback: CallFrame.() -> Outcome): Subscription = hooks.replace(target, callback)

fun FeatureScope.replace(target: SingleMethodQuery, callback: CallFrame.() -> Outcome): Subscription =
    hooks.replace(queries.method(target), callback)

fun FeatureScope.intercept(vararg targets: Executable, callback: InterceptFrame.() -> Outcome): Subscription =
    hooks.intercept(*targets, callback = callback)

fun FeatureScope.intercept(vararg targets: SingleMethodQuery, callback: InterceptFrame.() -> Outcome): Subscription =
    hooks.intercept(*found(targets), callback = callback)

fun FeatureScope.forceResult(target: Executable, value: Any?): Subscription = hooks.forceResult(target, value)

fun FeatureScope.forceResult(target: SingleMethodQuery, value: Any?): Subscription = hooks.forceResult(queries.method(target), value)

fun FeatureScope.forceResult(vararg targets: Executable, value: Any?): Subscription = hooks.forceResult(*targets, value = value)

fun FeatureScope.forceResult(vararg targets: SingleMethodQuery, value: Any?): Subscription = hooks.forceResult(*found(targets), value = value)

fun FeatureScope.skip(vararg targets: Executable): Subscription = hooks.skip(*targets)

fun FeatureScope.skip(vararg targets: SingleMethodQuery): Subscription = hooks.skip(*found(targets))

inline fun <reified T> FeatureScope.mapResult(
    vararg targets: Executable,
    priority: Int = HookService.DEFAULT_PRIORITY,
    crossinline transform: AfterFrame.(T) -> T,
): Subscription = hooks.mapResult<T>(*targets, priority = priority) { transform(it) }

inline fun <reified T> FeatureScope.mapResult(
    vararg targets: SingleMethodQuery,
    priority: Int = HookService.DEFAULT_PRIORITY,
    crossinline transform: AfterFrame.(T) -> T,
): Subscription = hooks.mapResult<T>(*found(targets), priority = priority) { transform(it) }

@PublishedApi
internal fun FeatureScope.found(targets: Array<out SingleMethodQuery>): Array<Method> = Array(targets.size) { queries.method(targets[it]) }
