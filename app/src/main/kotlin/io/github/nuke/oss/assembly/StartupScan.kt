package io.github.nuke.oss.assembly

import io.github.nuke.oss.query.ScanState

/**
 * The scan that a start may need. The boot marker is cleared only after it: a scan that crashes the host natively then
 * counts as a crashed start and leads to safe mode, in which no scan starts on its own. Main thread.
 */
internal class StartupScan(
    pending: Boolean,
    safeMode: Boolean,
    /** Whether results outlive this start. If not, every start scans, and announcing it each time would be noise. */
    private val identified: Boolean,
    private val start: () -> Unit,
    private val announce: (ScanState.Finished) -> Unit,
    private val clearBootMarker: () -> Unit,
) {
    private val wanted = pending && !safeMode
    private var running = false
    private var bootReady = false

    /** After the first frame. */
    fun begin() {
        if (!wanted) return
        running = true
        start()
    }

    /** The host has run long enough to count as started. */
    fun bootReady() {
        bootReady = true
        if (!running) clearBootMarker()
    }

    /** A scan has ended, with [result] unless it failed; one that the user asked for is not announced. */
    fun ended(result: ScanState.Finished?) {
        if (!running) return
        running = false
        if (result != null && identified) announce(result)
        if (bootReady) clearBootMarker()
    }
}
