package io.github.nuke.oss.feature.api.runtime

import io.github.nuke.oss.runtime.hook.AfterFrame
import io.github.nuke.oss.runtime.hook.BeforeFrame
import io.github.nuke.oss.runtime.hook.CallFrame
import io.github.nuke.oss.runtime.hook.HookCapability
import io.github.nuke.oss.runtime.hook.HookService
import io.github.nuke.oss.runtime.hook.InterceptFrame
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.hook.Subscription
import java.lang.reflect.Executable

internal class CountingHooks : HookService {
    var active = 0

    private fun subscribe() = object : Subscription {
        private var removed = false
        override val owner = "test"

        init {
            active++
        }

        override fun unsubscribe() {
            if (!removed) active--
            removed = true
        }
    }

    override fun before(target: Executable, priority: Int, callback: BeforeFrame.() -> Unit): Subscription = subscribe()
    override fun after(target: Executable, priority: Int, callback: AfterFrame.() -> Unit): Subscription = subscribe()
    override fun replace(target: Executable, callback: CallFrame.() -> Outcome): Subscription = subscribe()
    override fun intercept(target: Executable, callback: InterceptFrame.() -> Outcome): Subscription = subscribe()
    override fun supports(capability: HookCapability) = false
}
