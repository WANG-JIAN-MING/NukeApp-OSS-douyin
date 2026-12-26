package io.github.nuke.oss.capability.impl.contact

import io.github.nuke.oss.capability.CapabilityHandler
import io.github.nuke.oss.capability.impl.notReady
import io.github.nuke.oss.capability.impl.page
import io.github.nuke.oss.capability.model.Friend
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.contact.ListFriends
import io.github.nuke.oss.capability.spi.Handler
import io.github.nuke.oss.capability.spi.HandlerContext
import io.github.nuke.oss.capability.spi.Reply
import io.github.nuke.oss.host.service.HostServices
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.ContactQueries
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires

@CapabilityHandler(ListFriends::class)
@Requires(queries = [ContactQueries.ImService::class, ContactQueries.Friends::class, ContactQueries.SingleConversationId::class])
@Optional(queries = [ContactQueries.StreakDays::class])
internal class ListFriendsHandler(private val host: HostServices, queries: QueryResults) : Handler<ListFriends.Request, ListFriends.Response> {
    private val contacts = ContactReader(queries)

    override fun handle(ctx: HandlerContext, request: ListFriends.Request, reply: Reply<ListFriends.Response>) {
        host.im() ?: return reply.notReady()
        val friends = (contacts.friends() ?: return reply.notReady())
            .filter { it.name.contains(request.name, ignoreCase = true) || it.nickname.contains(request.name, ignoreCase = true) }
        val page = friends.page(request.offset, request.limit)
            .map { Friend(Peer(PeerType.FRIEND, it.conversationId), it.uid, it.name, it.nickname, it.avatarUrl, it.streakDays) }
        reply.ok(ListFriends.Response(page, friends.size))
    }
}
