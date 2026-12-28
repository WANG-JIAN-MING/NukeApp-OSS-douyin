package io.github.nuke.oss.capability.impl

import io.github.nuke.oss.runtime.hook.BackendBinding
import io.github.nuke.oss.runtime.hook.BackendCallbacks
import io.github.nuke.oss.runtime.hook.BackendFrame
import io.github.nuke.oss.runtime.hook.HookBackend
import io.github.nuke.oss.runtime.hook.HookCapability
import io.github.nuke.oss.runtime.hook.HookDispatcher
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.hook.RemovalCapability
import java.lang.reflect.Executable

/** The real dispatcher over methods that only [end] calls. What a callback throws is thrown there. */
class FakeHooks {
    private val attached = mutableMapOf<Executable, BackendCallbacks>()

    private val backend = object : HookBackend {
        override val id = "fake"
        override val removal = RemovalCapability.PHYSICAL
        override fun supports(capability: HookCapability) = capability == HookCapability.BEFORE_AFTER
        override fun attach(target: Executable, callbacks: BackendCallbacks): BackendBinding {
            attached[target] = callbacks
            return object : BackendBinding {
                override fun retire() {
                    attached.remove(target)
                }
            }
        }
        override fun invokeOriginal(target: Executable, receiver: Any?, args: Array<Any?>): Any? = null
        override fun deoptimize(target: Executable) = false
    }

    val service = HookDispatcher(backend) { throw it.error }.serviceFor("test")

    /** Runs the callbacks of one call that ends with [outcome]. */
    fun end(target: Executable, outcome: Outcome, vararg args: Any?) {
        val callbacks = checkNotNull(attached[target]) { "$target is not hooked" }
        val frame = BackendFrame(target, null, arrayOf(*args))
        val token = callbacks.enter(frame)
        if (frame.outcome == null) frame.outcome = outcome
        callbacks.exit(frame, token)
    }
}
