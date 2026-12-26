package io.github.nuke.oss.capability.spec.reward

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Risk
import io.github.nuke.oss.capability.model.ClaimReport
import io.github.nuke.oss.capability.model.ClaimRequest

@CapabilitySpec(
    id = "reward.claim_closeness", risk = Risk.WRITE, timeoutMs = 60_000,
    summary = "Claim the closeness that the pets shared with friends have ready. Looks only at friends with a streak.",
)
object ClaimCloseness : Capability<ClaimRequest, ClaimReport>
