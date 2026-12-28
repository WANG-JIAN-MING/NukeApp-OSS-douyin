package io.github.nuke.oss.capability.spec.reward

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Risk
import io.github.nuke.oss.capability.model.ClaimReport
import io.github.nuke.oss.capability.model.ClaimRequest

@CapabilitySpec(
    id = "reward.claim_sparks", risk = Risk.WRITE, timeoutMs = 60_000,
    summary = "Claim the sparks that chatting with friends has earned. It never completes tasks. Looks only at friends with a streak.",
)
object ClaimSparks : Capability<ClaimRequest, ClaimReport>
