package io.github.nuke.oss.capability.runtime

import io.github.nuke.oss.capability.client.Caller
import io.github.nuke.oss.capability.client.ErrorCode

/** One finished call; [code] is null when it succeeded. Requests and answers are never kept. */
data class AuditEntry(val time: Long, val caller: Caller, val capabilityId: String, val elapsedMs: Long, val code: ErrorCode?)

/** The last [capacity] calls, in memory only. */
class AuditLog(private val capacity: Int = 200) {
    private val entries = ArrayDeque<AuditEntry>()

    @Synchronized
    fun add(entry: AuditEntry) {
        if (entries.size == capacity) entries.removeFirst()
        entries += entry
    }

    /** Oldest first. */
    @Synchronized
    fun entries(): List<AuditEntry> = entries.toList()
}
