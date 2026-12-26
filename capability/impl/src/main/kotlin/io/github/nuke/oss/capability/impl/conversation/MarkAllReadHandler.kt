package io.github.nuke.oss.capability.impl.conversation

import io.github.nuke.oss.capability.CapabilityHandler
import io.github.nuke.oss.capability.impl.contact.ContactReader
import io.github.nuke.oss.capability.impl.notReady
import io.github.nuke.oss.capability.spec.conversation.MarkAllRead
import io.github.nuke.oss.capability.spi.Handler
import io.github.nuke.oss.capability.spi.HandlerContext
import io.github.nuke.oss.capability.spi.Reply
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.host.service.HostServices
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.ContactQueries
import io.github.nuke.oss.runtime.annotation.Requires

@CapabilityHandler(MarkAllRead::class)
@Requires(queries = [ContactQueries.ConversationModel::class])
internal class MarkAllReadHandler(private val host: HostServices, queries: QueryResults) : Handler<Unit, Unit> {
    private val contacts = ContactReader(queries)

    override fun handle(ctx: HandlerContext, request: Unit, reply: Reply<Unit>) {
        val model = host.im()?.uid?.let(contacts::model) ?: return reply.notReady()
        Members.call(model, "markAllConversationRead")
        reply.ok(Unit)
    }
}
