package io.github.nuke.oss.assembly

import io.github.nuke.oss.runtime.hook.AfterFrame
import io.github.nuke.oss.runtime.hook.BeforeFrame
import io.github.nuke.oss.runtime.hook.CallFrame
import io.github.nuke.oss.runtime.hook.HookCapability
import io.github.nuke.oss.runtime.hook.HookService
import io.github.nuke.oss.runtime.hook.InterceptFrame
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.hook.Subscription
import java.lang.reflect.Executable

/** Remembers the Hooks of one handler or event source, to remove them all with [close]. Any thread. */
internal class OwnedHooks(private val backend: HookService) : HookService {
    private val subscriptions = ArrayList<Subscription>()
    private var closed = false

    override fun before(target: Executable, priority: Int, callback: BeforeFrame.() -> Unit) = own { backend.before(target, priority, callback) }
    override fun after(target: Executable, priority: Int, callback: AfterFrame.() -> Unit) = own { backend.after(target, priority, callback) }
    override fun replace(target: Executable, callback: CallFrame.() -> Outcome) = own { backend.replace(target, callback) }
    override fun intercept(target: Executable, callback: InterceptFrame.() -> Outcome) = own { backend.intercept(target, callback) }
    override fun supports(capability: HookCapability): Boolean = backend.supports(capability)

    fun close() {
        val all = synchronized(subscriptions) {
            closed = true
            subscriptions.toList().also { subscriptions.clear() }
        }
        all.asReversed().forEach { it.unsubscribe() }
    }

    private fun own(subscribe: () -> Subscription): Subscription {
        val subscription = subscribe()
        if (synchronized(subscriptions) { if (!closed) subscriptions += subscription; closed }) subscription.unsubscribe()
        return subscription
    }
}
