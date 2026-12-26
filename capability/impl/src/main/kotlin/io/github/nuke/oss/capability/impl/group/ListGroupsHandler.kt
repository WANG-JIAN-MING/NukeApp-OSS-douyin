package io.github.nuke.oss.capability.impl.group

import io.github.nuke.oss.capability.CapabilityHandler
import io.github.nuke.oss.capability.impl.contact.ContactReader
import io.github.nuke.oss.capability.impl.notReady
import io.github.nuke.oss.capability.impl.page
import io.github.nuke.oss.capability.model.Group
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.group.ListGroups
import io.github.nuke.oss.capability.spi.Handler
import io.github.nuke.oss.capability.spi.HandlerContext
import io.github.nuke.oss.capability.spi.Reply
import io.github.nuke.oss.host.service.HostServices
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.ContactQueries
import io.github.nuke.oss.runtime.annotation.Requires

@CapabilityHandler(ListGroups::class)
@Requires(queries = [ContactQueries.ConversationModel::class])
internal class ListGroupsHandler(private val host: HostServices, queries: QueryResults) : Handler<ListGroups.Request, ListGroups.Response> {
    private val contacts = ContactReader(queries)

    override fun handle(ctx: HandlerContext, request: ListGroups.Request, reply: Reply<ListGroups.Response>) {
        val account = host.im()?.uid ?: return reply.notReady()
        val groups = (contacts.groups(account) ?: return reply.notReady()).filter { it.name.contains(request.name, ignoreCase = true) }
        val page = groups.page(request.offset, request.limit).map { Group(Peer(PeerType.GROUP, it.conversationId), it.name, it.avatarUrl) }
        reply.ok(ListGroups.Response(page, groups.size))
    }
}
