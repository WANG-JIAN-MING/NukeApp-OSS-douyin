package io.github.nuke.oss.capability.spec.account

import io.github.nuke.oss.capability.Audience
import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model
import io.github.nuke.oss.capability.Risk

/** Who the user is, so an MCP token needs the admin scope for it. */
@CapabilitySpec(id = "account.get", risk = Risk.READ, summary = "Tells which Douyin account is logged in.", audience = Audience.ADMIN)
object GetAccount : Capability<Unit, GetAccount.Response> {
    @Model
    data class Response(
        @Doc("Douyin's internal number of the account, not the Douyin ID that people see.") val uid: String,
        @Doc("Null while Douyin has not loaded the profile.") val nickname: String?,
    )
}
