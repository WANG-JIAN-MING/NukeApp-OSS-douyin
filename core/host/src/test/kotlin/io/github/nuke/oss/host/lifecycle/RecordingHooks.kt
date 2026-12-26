package io.github.nuke.oss.host.lifecycle

import io.github.nuke.oss.runtime.hook.AfterFrame
import io.github.nuke.oss.runtime.hook.BackendBinding
import io.github.nuke.oss.runtime.hook.BackendCallbacks
import io.github.nuke.oss.runtime.hook.BackendFrame
import io.github.nuke.oss.runtime.hook.BeforeFrame
import io.github.nuke.oss.runtime.hook.CallFrame
import io.github.nuke.oss.runtime.hook.HookBackend
import io.github.nuke.oss.runtime.hook.HookCapability
import io.github.nuke.oss.runtime.hook.HookDispatcher
import io.github.nuke.oss.runtime.hook.HookService
import io.github.nuke.oss.runtime.hook.InterceptFrame
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.hook.RemovalCapability
import io.github.nuke.oss.runtime.hook.Subscription
import java.lang.reflect.Executable

/**
 * A HookService over the real dispatcher (frames have internal constructors) and a backend that only records which
 * callbacks are attached, so a test can fire a target by hand. Callback failures are rethrown.
 */
class RecordingHooks : HookService {
    private val attached = mutableMapOf<Executable, BackendCallbacks>()
    private val live = mutableMapOf<Executable, Int>()

    private val backend = object : HookBackend {
        override val id = "recording"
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

    private val service = HookDispatcher(backend) { throw it.error }.serviceFor("test")

    override fun before(target: Executable, priority: Int, callback: BeforeFrame.() -> Unit) =
        counted(target, service.before(target, priority, callback))

    override fun after(target: Executable, priority: Int, callback: AfterFrame.() -> Unit) =
        counted(target, service.after(target, priority, callback))

    override fun replace(target: Executable, callback: CallFrame.() -> Outcome): Subscription = throw UnsupportedOperationException()

    override fun intercept(target: Executable, callback: InterceptFrame.() -> Outcome): Subscription = throw UnsupportedOperationException()

    override fun supports(capability: HookCapability) = true

    fun subscriberCount(target: Executable): Int = live[target] ?: 0

    /** Runs only the before callbacks: the dispatcher's enter. */
    fun fireBefore(target: Executable, receiver: Any?, args: Array<Any?>) {
        attached[target]?.enter(BackendFrame(target, receiver, args))
    }

    /** Runs a whole call that ends with [outcome]; the before callbacks run too. */
    fun fireAfter(target: Executable, receiver: Any?, args: Array<Any?>, outcome: Outcome = Outcome.Returned(null)) {
        val callbacks = attached[target] ?: return
        val frame = BackendFrame(target, receiver, args)
        val token = callbacks.enter(frame)
        if (frame.outcome == null) frame.outcome = outcome
        callbacks.exit(frame, token)
    }

    private fun counted(target: Executable, subscription: Subscription): Subscription {
        live[target] = subscriberCount(target) + 1
        return object : Subscription by subscription {
            private var active = true
            override fun unsubscribe() {
                if (active) {
                    active = false
                    live[target] = subscriberCount(target) - 1
                }
                subscription.unsubscribe()
            }
        }
    }
}
