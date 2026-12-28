package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.client.CallOptions
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.model.ClaimReport
import io.github.nuke.oss.capability.model.ClaimRequest
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.i18n.R

/** Claims from all friends in as many calls as that takes. [onEnd] gets on the main thread what came of all, or the error. */
internal fun FeatureScope.claimAll(capability: Capability<ClaimRequest, ClaimReport>, onEnd: (CapResult<ClaimReport>) -> Unit) {
    fun go(skip: Int, before: ClaimReport?) {
        caps.newCall(capability, ClaimRequest(skip = skip), CallOptions(callbackOnMain = true)).enqueue { result ->
            if (result !is CapResult.Ok) return@enqueue onEnd(result)
            val sum = before?.plus(result.value) ?: result.value
            val next = result.value.next
            // One that does not get ahead would go on for ever.
            if (next != null && next > skip) go(next, sum) else onEnd(CapResult.Ok(sum))
        }
    }
    go(0, null)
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
