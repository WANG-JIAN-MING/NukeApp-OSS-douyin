package io.github.nuke.oss.feature

import android.app.Activity
import android.app.Dialog
import android.content.res.Resources
import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.Event
import io.github.nuke.oss.capability.client.Call
import io.github.nuke.oss.capability.client.CallOptions
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.client.CapabilityClient
import io.github.nuke.oss.capability.client.EventSubscription
import io.github.nuke.oss.feature.api.FeatureConfig
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureEvents
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.FeatureUi
import io.github.nuke.oss.feature.api.Option
import io.github.nuke.oss.feature.api.Pending
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.SingleClassQuery
import io.github.nuke.oss.query.SingleFieldQuery
import io.github.nuke.oss.query.SingleMethodQuery
import io.github.nuke.oss.runtime.hook.BackendBinding
import io.github.nuke.oss.runtime.hook.BackendCallbacks
import io.github.nuke.oss.runtime.hook.BackendFrame
import io.github.nuke.oss.runtime.hook.HookBackend
import io.github.nuke.oss.runtime.hook.HookCapability
import io.github.nuke.oss.runtime.hook.HookDispatcher
import io.github.nuke.oss.runtime.hook.HookService
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.hook.RemovalCapability
import java.io.File
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.nio.file.Files

/** Every string is its id. */
@Suppress("DEPRECATION") // The only constructor.
private object FakeResources : Resources(null, null, null) {
    override fun getString(id: Int): String = "#$id"
    override fun getString(id: Int, vararg formatArgs: Any?): String = "#$id ${formatArgs.joinToString()}"
}

/** Runs a feature's Hooks through the real dispatcher; [results] has what each of its queries found, a list for a [MethodsQuery]. */
class FakeScope(private val results: Map<out Query, Any> = emptyMap()) : FeatureScope {
    init {
        Strings.install(FakeResources)
    }

    class PendingCall(val capability: Capability<*, *>, val request: Any, val callback: (CapResult<Any>) -> Unit)

    val values = HashMap<Option<*>, Any>()
    val calls = ArrayList<PendingCall>()

    /** Answers the calls that wait for their result; [asked] has their requests. */
    var answer: (Capability<*, *>, Any) -> CapResult<Any> = { capability, _ -> throw UnsupportedOperationException("$capability") }
    val asked = ArrayList<Any>()
    val toasts = ArrayList<String>()

    /** Work for later with its delay in ms; [runPosted] runs it. */
    val posted = ArrayList<Pair<Long, () -> Unit>>()

    /** Who wants to hear of Activities that come to the front or leave it. */
    val fronts = ArrayList<(Activity, Boolean) -> Unit>()

    /** What Hook callbacks threw; the dispatcher keeps it from the caller. */
    val failures = ArrayList<Throwable>()
    private val listeners = ArrayList<Pair<Event<*>, (Any) -> Unit>>()
    private val attached = HashMap<Executable, BackendCallbacks>()

    override val hooks: HookService = HookDispatcher(
        object : HookBackend {
            override val id = "fake"
            override val removal = RemovalCapability.PHYSICAL
            override fun supports(capability: HookCapability) = true
            override fun attach(target: Executable, callbacks: BackendCallbacks): BackendBinding {
                attached[target] = callbacks
                return BackendBinding { attached.remove(target) }
            }
            override fun invokeOriginal(target: Executable, receiver: Any?, args: Array<Any?>): Any? = throw UnsupportedOperationException()
            override fun deoptimize(target: Executable) = false
        },
    ) { failures += it.error }.serviceFor("test")

    override val config: FeatureConfig = object : FeatureConfig {
        @Suppress("UNCHECKED_CAST")
        override fun <T> get(option: Option<T>): T = values[option] as T? ?: option.default
        override fun onChange(action: () -> Unit) = Unit
    }

    override val queries: QueryResults = object : QueryResults {
        override fun isAvailable(query: Query) = query in results
        override fun clazz(query: SingleClassQuery): Class<*> = found(query) as Class<*>
        override fun method(query: SingleMethodQuery): Method = found(query) as Method
        override fun constructor(query: SingleMethodQuery): Constructor<*> = found(query) as Constructor<*>
        override fun field(query: SingleFieldQuery): Field = (found(query) as Field).apply { isAccessible = true }
        override fun methods(query: MethodsQuery): List<Method> = (found(query) as List<*>).map { it as Method }
        private fun found(query: Query): Any = checkNotNull(results[query]) { "The test has no result for ${query.javaClass.name}" }
    }

    override val caps: CapabilityClient = object : CapabilityClient {
        override fun <Q : Any, R : Any> newCall(capability: Capability<Q, R>, request: Q, options: CallOptions): Call<R> = object : Call<R> {
            @Suppress("UNCHECKED_CAST")
            override fun execute(): CapResult<R> {
                asked += request
                return answer(capability, request) as CapResult<R>
            }

            @Suppress("UNCHECKED_CAST")
            override fun enqueue(callback: (CapResult<R>) -> Unit) {
                calls += PendingCall(capability, request, callback as (CapResult<Any>) -> Unit)
            }
            override fun cancel() = Unit
        }
        override fun <E : Any> subscribe(event: Event<E>, listener: (E) -> Unit): EventSubscription = throw UnsupportedOperationException()
    }

    override val events: FeatureEvents = object : FeatureEvents {
        @Suppress("UNCHECKED_CAST")
        override fun <E : Any> subscribe(event: Event<E>, listener: (E) -> Unit): EventSubscription {
            listeners += event to (listener as (Any) -> Unit)
            return EventSubscription {}
        }
    }

    /** The Activity that the user sees. */
    var front: Activity? = null

    override val ui: FeatureUi = object : FeatureUi {
        override val activity: Activity? get() = front
        override fun toast(text: String) = Unit.also { toasts += text }

        /** There are no resources here: only what the string is filled with. */
        override fun toast(id: Int, vararg args: Any) = toast(args.joinToString())
        override fun <D : Dialog> show(onDismiss: () -> Unit, create: (Activity) -> D): D? = null
        override fun onActivity(change: (Activity, Boolean) -> Unit) = Unit.also { fronts += change }
    }
    override val folder: File by lazy { Files.createTempDirectory("feature").toFile().apply { deleteOnExit() } }
    override var isClosed: Boolean = false

    override fun post(delayMs: Long, action: () -> Unit): Pending {
        val task = delayMs to action
        posted += task
        return Pending { posted -= task }
    }

    fun runPosted() = posted.toList().also { posted.clear() }.forEach { it.second() }

    /** At once. */
    override fun background(action: () -> Unit) = action()

    override fun isAvailable(capability: Capability<*, *>) = true
    override fun isAvailable(event: Event<*>) = true
    override fun onClose(action: () -> Unit) = Unit

    fun install(entry: FeatureEntry): FakeScope = apply { with(entry) { this@FakeScope.install() } }

    fun <E : Any> publish(event: Event<E>, payload: E) = listeners.filter { it.first === event }.forEach { it.second(payload) }

    /** What a call of [target] returns when the host's own method answers [original]; throws what the caller would see. */
    fun call(target: Executable, vararg args: Any?, receiver: Any? = null, original: (Array<Any?>) -> Any? = { null }): Any? {
        val run = { arguments: Array<Any?> -> Outcome.Returned(original(arguments)) }
        val callbacks = attached[target] ?: return original(arrayOf(*args))
        val outcome = callbacks.around(BackendFrame(target, receiver, arrayOf(*args)), run)
        failures.firstOrNull()?.let { throw AssertionError("A Hook failed", it) }
        return when (outcome) {
            is Outcome.Returned -> outcome.value
            is Outcome.Thrown -> throw outcome.error
        }
    }
}
