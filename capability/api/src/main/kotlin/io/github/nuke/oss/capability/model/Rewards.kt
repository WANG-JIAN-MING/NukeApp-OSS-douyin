package io.github.nuke.oss.capability.model

import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Range

@Model
data class ClaimRequest(
    @Doc("Only the conversation with this friend; all friends when left out.") val peer: Peer? = null,
    @Doc("How many conversations to pass over; next from the call before.") @Range(min = 0) val skip: Int = 0,
)

/** What came of one call; it works for less than a minute, so many friends take several. */
@Model
data class ClaimReport(
    @Doc("Conversations that may hold rewards.") val total: Int,
    @Doc("Pass as skip to go on; null when this call came to the end.") val next: Int?,
    @Doc("Conversations whose rewards were read.") val scanned: Int,
    val claimed: Int,
    @Doc("Rewards that had been claimed before.") val already: Int,
    @Doc("Rewards that Douyin refused.") val failed: Int,
    @Doc("Claims without an answer; they may have worked.") val unknown: Int,
    @Doc("Conversations whose rewards could not be read.") val unavailable: Int,
    @Doc("What went wrong first.") val details: List<String>,
)
