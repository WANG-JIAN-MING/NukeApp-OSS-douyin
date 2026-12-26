package io.github.nuke.oss.capability.spec.conversation

import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.CapabilitySpec
import io.github.nuke.oss.capability.Risk

@CapabilitySpec(id = "conversation.mark_all_read", risk = Risk.WRITE, summary = "Mark every conversation as read. Douyin does not tell when it is done.")
object MarkAllRead : Capability<Unit, Unit>
