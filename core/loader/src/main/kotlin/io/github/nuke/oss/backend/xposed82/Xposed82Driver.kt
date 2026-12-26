package io.github.nuke.oss.backend.xposed82

import io.github.nuke.oss.runtime.hook.BackendBinding
import io.github.nuke.oss.runtime.hook.Outcome
import java.lang.reflect.Executable

/** One framework call as the classic bridge exposes it. */
interface Xposed82Invocation {
    val receiver: Any?
    var arguments: Array<Any?>

    /** Setting a value in before makes the bridge skip the original. */
    var outcome: Outcome?
    fun putState(key: String, value: Any?)
    fun state(key: String): Any?
}

interface Xposed82Callbacks {
    fun before(call: Xposed82Invocation)
    fun after(call: Xposed82Invocation)
}

/** The framework surface the backend needs; replaced by a fake in tests. */
interface Xposed82Driver {
    fun hook(target: Executable, callbacks: Xposed82Callbacks): BackendBinding
    fun invokeOriginal(target: Executable, receiver: Any?, args: Array<Any?>): Any?
    fun deoptimize(target: Executable): Boolean
    val canDeoptimize: Boolean
}
