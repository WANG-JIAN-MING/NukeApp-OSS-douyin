package io.github.nuke.oss.query.scan

import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.QueryContext

/** Searches the host's code. Never asked for a HostMethod. */
interface Scanner : AutoCloseable {
    /** The dex descriptors of every match. */
    fun find(query: Query, context: QueryContext): List<String>
}
