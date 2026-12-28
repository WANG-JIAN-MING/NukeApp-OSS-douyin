package io.github.nuke.oss.feature.api.runtime

import android.app.Activity
import android.app.Dialog
import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.Event
import io.github.nuke.oss.capability.client.Call
import io.github.nuke.oss.capability.client.CallOptions
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.client.CapabilityClient
import io.github.nuke.oss.capability.client.EventSubscription
import io.github.nuke.oss.feature.api.FeatureConfig
import io.github.nuke.oss.feature.api.FeatureDescriptor
import io.github.nuke.oss.feature.api.FeatureEvents
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.FeatureUi
import io.github.nuke.oss.feature.api.Option
import io.github.nuke.oss.feature.api.Pending
import io.github.nuke.oss.host.ui.Screen
import io.github.nuke.oss.runtime.hook.AfterFrame
import io.github.nuke.oss.runtime.hook.BeforeFrame
import io.github.nuke.oss.runtime.hook.CallFrame
import io.github.nuke.oss.runtime.hook.HookCapability
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.QuerySnapshot
import io.github.nuke.oss.runtime.hook.HookService
import io.github.nuke.oss.runtime.hook.InterceptFrame
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.hook.Subscription
import java.io.File
import java.lang.reflect.Executable
import java.util.concurrent.atomic.AtomicReference

/** Everything one installed feature registered; [close] releases it, newest first, exactly once. */
internal class ActiveScope(
    private val feature: FeatureDescriptor,
    private val contracts: ContractAccess,
    backend: HookService,
    /** The results the feature was started with. */
    val basis: QuerySnapshot,
    override val queries: QueryResults,
    private val surroundings: Surroundings,
    private val read: (Option<*>) -> Any?,
    /** A callback failed that no Hook called; the feature goes on (docs/11 section 3, EVENT_DELIVERY). */
    private val onCallbackFailure: (Throwable) -> Unit,
    private val onCloseFailure: (Throwable) -> Unit,
) : FeatureScope {
    private val lock = Any()
    private val closeActions = mutableListOf<() -> Unit>()
    private val changeActions = mutableListOf<() -> Unit>()
    private var closed = false

    override val isClosed: Boolean get() = synchronized(lock) { closed }

    override val hooks: HookService = ScopedHooks(backend)

    private val declared = (feature.requiredContracts + feature.optionalContracts).toSet()

    /** The optional contracts that could be used when the feature started. */
    val basisContracts: Set<String> = feature.optionalContracts.filterTo(HashSet()) { contracts.state(it).isAvailable }

    override val caps: CapabilityClient = ScopedClient(contracts.clientFor(feature.id, declared))

    override val events: FeatureEvents = object : FeatureEvents {
        override fun <E : Any> subscribe(event: Event<E>, listener: (E) -> Unit): EventSubscription = caps.subscribe(event, listener)
    }

    override fun isAvailable(capability: Capability<*, *>): Boolean = isContractAvailable(capability)

    override fun isAvailable(event: Event<*>): Boolean = isContractAvailable(event)

    override val config: FeatureConfig = object : FeatureConfig {
        @Suppress("UNCHECKED_CAST") // read returns the option's own value type.
        override fun <T> get(option: Option<T>): T = read(option) as T

        override fun onChange(action: () -> Unit) = register(changeActions, action)
    }

    override fun onClose(action: () -> Unit) = register(closeActions, action)

    override val folder: File get() = surroundings.folder(feature.id)

    override val ui: FeatureUi = ScopedUi(surroundings.screen)

    override fun post(delayMs: Long, action: () -> Unit): Pending {
        // The task may run, and the scope may close, before this thread knows how to cancel it.
        val cancel = AtomicReference<() -> Unit>()
        val forget: () -> Unit = { cancel.get()?.invoke() }
        synchronized(lock) {
            if (closed) return Pending {}
            closeActions += forget
        }
        cancel.set(
            surroundings.screen.post(delayMs) {
                synchronized(lock) { closeActions -= forget }
                contained(action)
            },
        )
        if (isClosed) forget()
        return Pending {
            synchronized(lock) { closeActions -= forget }
            forget()
        }
    }

    override fun background(action: () -> Unit) = surroundings.background { contained(action) }

    /** Runs a callback that Douyin's own code would otherwise have to survive. */
    private fun contained(action: () -> Unit) {
        try {
            whileOpen(action)
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            onCallbackFailure(t)
        }
    }

    private inner class ScopedUi(private val screen: Screen) : FeatureUi {
        override val activity: Activity? get() = screen.activity

        override fun toast(text: String) {
            if (!isClosed) screen.toast(text)
        }

        override fun <D : Dialog> show(onDismiss: () -> Unit, create: (Activity) -> D): D? {
            val activity = activity ?: return null
            val dialog = create(activity)
            // A dialog of an Activity that is gone cannot be dismissed any more.
            val dismiss: () -> Unit = { surroundings.screen.post(0) { if (!activity.isDestroyed) dialog.dismiss() } }
            dialog.setOnDismissListener {
                synchronized(lock) { closeActions -= dismiss }
                contained(onDismiss)
            }
            onClose(dismiss)
            dialog.show()
            return dialog
        }

        override fun onActivity(change: (Activity, Boolean) -> Unit) {
            val stop = screen.listen { activity, front -> contained { change(activity, front) } }
            onClose(stop)
        }
    }

    /** A failing subscription is dropped; the others go on (docs/11 section 3, EVENT_DELIVERY). */
    fun configChanged(onFailure: (Throwable) -> Unit) {
        for (action in synchronized(lock) { changeActions.toList() }) {
            if (isClosed) return
            try {
                action()
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                synchronized(lock) { changeActions -= action }
                onFailure(t)
            }
        }
    }

    fun close() {
        val actions = synchronized(lock) {
            if (closed) return
            closed = true
            closeActions.asReversed().toList()
        }
        for (action in actions) {
            try {
                action()
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                onCloseFailure(t)
            }
        }
    }

    private fun register(list: MutableList<() -> Unit>, action: () -> Unit) = synchronized(lock) {
        check(!closed) { "Feature scope is closed" }
        list += action
    }

    private fun isContractAvailable(contract: Any): Boolean {
        val id = contracts.idOf(contract)
        require(id in declared) { "${feature.id} does not declare ${id ?: contract.javaClass.name}" }
        return contracts.state(id!!).isAvailable
    }

    /** Using the scope fails once another thread closed it; for a callback under way that is no failure of the feature. */
    private fun whileOpen(action: () -> Unit) {
        if (isClosed) return
        try {
            action()
        } catch (e: IllegalStateException) {
            if (!isClosed) throw e
        }
    }

    private inner class ScopedClient(private val backend: CapabilityClient) : CapabilityClient {
        override fun <Q : Any, R : Any> newCall(capability: Capability<Q, R>, request: Q, options: CallOptions): Call<R> {
            check(!isClosed) { "Feature scope is closed" }
            val call = backend.newCall(capability, request, options)
            return object : Call<R> by call {
                override fun enqueue(callback: (CapResult<R>) -> Unit) = call.enqueue { whileOpen { callback(it) } }
            }
        }

        override fun <E : Any> subscribe(event: Event<E>, listener: (E) -> Unit): EventSubscription {
            check(!isClosed) { "Feature scope is closed" }
            val subscription = backend.subscribe(event) { whileOpen { listener(it) } }
            val cancel = { subscription.cancel() }
            try {
                onClose(cancel)
            } catch (e: IllegalStateException) {
                // Closed by another thread in the meantime.
                subscription.cancel()
                throw e
            }
            return EventSubscription {
                synchronized(lock) { closeActions -= cancel }
                subscription.cancel()
            }
        }
    }

    private inner class ScopedHooks(private val backend: HookService) : HookService {
        override fun before(target: Executable, priority: Int, callback: BeforeFrame.() -> Unit): Subscription =
            own { backend.before(target, priority, callback) }

        override fun after(target: Executable, priority: Int, callback: AfterFrame.() -> Unit): Subscription =
            own { backend.after(target, priority, callback) }

        override fun replace(target: Executable, callback: CallFrame.() -> Outcome): Subscription =
            own { backend.replace(target, callback) }

        override fun intercept(target: Executable, callback: InterceptFrame.() -> Outcome): Subscription =
            own { backend.intercept(target, callback) }

        override fun supports(capability: HookCapability): Boolean = backend.supports(capability)

        private fun own(subscribe: () -> Subscription): Subscription {
            check(!isClosed) { "Feature scope is closed" }
            val subscription = subscribe()
            try {
                onClose(subscription::unsubscribe)
            } catch (e: IllegalStateException) {
                // Closed by another thread in the meantime.
                subscription.unsubscribe()
                throw e
            }
            return subscription
        }
    }
}
