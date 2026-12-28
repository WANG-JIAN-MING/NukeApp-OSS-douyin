package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.client.CapError
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.model.ClaimReport
import io.github.nuke.oss.capability.model.ClaimRequest
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.i18n.R

/** Claims from all friends. [onEnd] gets on the main thread what came of it, or the error. */
internal fun FeatureScope.claimAll(capability: Capability<ClaimRequest, ClaimReport>, onEnd: (CapResult<ClaimReport>) -> Unit) = background {
    val result = claimNow(capability, listOf(null))
    post { onEnd(result) }
}

/** Claims from these [peers], null being all friends, in as many calls as that takes. Not on the main thread. An error counts only if nothing came before it. */
internal fun FeatureScope.claimNow(capability: Capability<ClaimRequest, ClaimReport>, peers: List<Peer?>): CapResult<ClaimReport> {
    var sum: ClaimReport? = null
    for (peer in peers) {
        var skip = 0
        while (!isClosed) {
            val report = when (val result = caps.newCall(capability, ClaimRequest(peer, skip)).execute()) {
                is CapResult.Ok -> result.value
                is CapResult.Err -> return sum?.let { CapResult.Ok(it.copy(details = it.details + result.error.message)) } ?: result
            }
            sum = sum?.plus(report) ?: report
            // One that does not get ahead would go on for ever.
            skip = report.next?.takeIf { it > skip } ?: break
        }
    }
    return sum?.let { CapResult.Ok(it) } ?: CapResult.Err(CapError(ErrorCode.CANCELLED, "The feature was turned off"))
}

private fun ClaimReport.plus(later: ClaimReport) = later.copy(
    scanned = scanned + later.scanned, claimed = claimed + later.claimed, already = already + later.already, failed = failed + later.failed,
    unknown = unknown + later.unknown, unavailable = unavailable + later.unavailable, details = details + later.details,
)

/** Tells the user in one toast; [title] is the name of what was claimed. */
internal fun FeatureScope.tellClaimed(title: String, result: CapResult<ClaimReport>) = when (result) {
    is CapResult.Err -> ui.toast(R.string.notice_claim_failed, title, result.error.message)
    is CapResult.Ok -> with(result.value) {
        if (scanned + unavailable == 0) ui.toast(R.string.notice_claim_none, title)
        else ui.toast(R.string.notice_claim_done, title, claimed, already, failed + unknown + unavailable, details.firstOrNull()?.let { "\n$it" }.orEmpty())
    }
}
