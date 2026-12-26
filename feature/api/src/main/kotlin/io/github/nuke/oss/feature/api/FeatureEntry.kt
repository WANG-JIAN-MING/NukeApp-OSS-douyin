package io.github.nuke.oss.feature.api

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.Event
import io.github.nuke.oss.capability.client.CapabilityClient
import io.github.nuke.oss.capability.client.EventSubscription
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.runtime.hook.HookService
import java.io.File

/** A feature's behaviour; the class carries @Feature and its options (docs/07 section 2). */
interface FeatureEntry {
    fun FeatureScope.install()
}

/** What a feature may use while installed (docs/07 section 4). */
interface FeatureScope {
    /** Hooks owned by this feature. */
    val hooks: HookService

    /** This feature's options. */
    val config: FeatureConfig

    /** Results of the queries named in @Requires and @Optional. */
    val queries: QueryResults

    /** Calls the capabilities named in @Requires and @Optional; results that come after the scope closed are dropped. */
    val caps: CapabilityClient

    /** Listens to the events named there. */
    val events: FeatureEvents

    val ui: FeatureUi

    /** A folder of this feature's own in Douyin's private storage; it exists. */
    val folder: File

    /** Any thread. Runs [action] on the main thread after [delayMs], unless the scope closes before. */
    fun post(delayMs: Long = 0, action: () -> Unit): Pending

    /** Any thread. Runs [action] on a thread that may wait for files and the network; it is not stopped when the scope closes. */
    fun background(action: () -> Unit)

    /** True once the scope closed, for long work in [background]. */
    val isClosed: Boolean

    /** Whether an @Optional [query] can be used. */
    fun isAvailable(query: Query): Boolean = queries.isAvailable(query)

    /** Whether an @Optional [capability] can be used now. */
    fun isAvailable(capability: Capability<*, *>): Boolean

    /** Whether an @Optional [event] can be heard now. */
    fun isAvailable(event: Event<*>): Boolean

    /** Runs when the scope closes; closing releases everything the feature registered. */
    fun onClose(action: () -> Unit)
}

interface FeatureEvents {
    /** [listener] runs on the event thread until the scope closes. */
    fun <E : Any> subscribe(event: Event<E>, listener: (E) -> Unit): EventSubscription
}
