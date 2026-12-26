package io.github.nuke.oss.feature.api.runtime

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.Event
import io.github.nuke.oss.capability.client.Call
import io.github.nuke.oss.capability.client.CallOptions
import io.github.nuke.oss.capability.client.CapabilityClient
import io.github.nuke.oss.capability.client.EventSubscription
import io.github.nuke.oss.runtime.diagnostics.LockKind
import io.github.nuke.oss.runtime.diagnostics.LockReason

/** For a process that runs no capabilities: every one of them is locked. */
object NoContracts : ContractAccess {
    override fun state(id: String) = ContractState(listOf(LockReason(LockKind.CAPABILITY, id, "No capabilities in this process")), false)

    override fun idOf(contract: Any): String? = null

    override fun clientFor(featureId: String, declared: Set<String>): CapabilityClient = object : CapabilityClient {
        override fun <Q : Any, R : Any> newCall(capability: Capability<Q, R>, request: Q, options: CallOptions): Call<R> = missing()
        override fun <E : Any> subscribe(event: Event<E>, listener: (E) -> Unit): EventSubscription = missing()
        private fun missing(): Nothing = error("No capabilities in this process")
    }
}
