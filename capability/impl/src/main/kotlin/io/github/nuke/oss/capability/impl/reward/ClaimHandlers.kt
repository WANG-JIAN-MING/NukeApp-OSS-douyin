package io.github.nuke.oss.capability.impl.reward

import io.github.nuke.oss.capability.CapabilityHandler
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.impl.contact.ChatLookup
import io.github.nuke.oss.capability.impl.contact.ContactReader
import io.github.nuke.oss.capability.impl.contact.PrivateChat
import io.github.nuke.oss.capability.impl.network.PageNetwork
import io.github.nuke.oss.capability.impl.network.PetApi
import io.github.nuke.oss.capability.impl.notReady
import io.github.nuke.oss.capability.model.ClaimReport
import io.github.nuke.oss.capability.model.ClaimRequest
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.reward.ClaimCloseness
import io.github.nuke.oss.capability.spec.reward.ClaimSparks
import io.github.nuke.oss.capability.spi.Handler
import io.github.nuke.oss.capability.spi.HandlerContext
import io.github.nuke.oss.capability.spi.Reply
import io.github.nuke.oss.host.service.HostServices
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.ContactQueries
import io.github.nuke.oss.query.defs.NetworkQueries
import io.github.nuke.oss.runtime.annotation.Requires
import java.util.concurrent.atomic.AtomicBoolean

/** Claims in the conversations with friends that have a streak, in the order of their ids, so that skip means the same ones each time. */
internal abstract class ClaimHandler(private val host: HostServices, queries: QueryResults) : Handler<ClaimRequest, ClaimReport> {
    private val contacts = ContactReader(queries)
    protected val chats = ChatLookup(contacts)
    protected val network = PageNetwork(queries)

    override fun handle(ctx: HandlerContext, request: ClaimRequest, reply: Reply<ClaimReport>) {
        if (request.peer?.type == PeerType.GROUP) return reply.err(ErrorCode.INVALID_ARGUMENT, "Groups have no rewards")
        val account = host.im()?.uid ?: return reply.notReady()
        if (!network.isStarted) return reply.err(ErrorCode.NOT_READY, PageNetwork.NOT_STARTED)
        // Both kinds hold one of the few threads that all capabilities share, for most of a minute.
        if (!RUNNING.compareAndSet(false, true)) return reply.err(ErrorCode.NOT_READY, "Another call is claiming rewards; wait for it to end", retryable = true)
        try {
            val friends = (contacts.friends() ?: return reply.notReady())
                .filter { it.uid != account && (it.streakDays ?: 0) > 0 && (request.peer == null || it.conversationId == request.peer!!.id) }.map { it.conversationId }.sorted()
            val find = finder(account) ?: return reply.notReady()
            val run = ClaimRun(source(account), find, BUDGET_MS, { System.nanoTime() / 1_000_000 }) { !ctx.isCanceled && host.im()?.uid == account }
            reply.ok(run.run(friends, request.skip))
        } finally {
            RUNNING.set(false)
        }
    }

    /** Finds a conversation by its id; null while there is no list of them. */
    protected abstract fun finder(account: String): ((id: String) -> PrivateChat?)?
    protected abstract fun source(account: String): RewardSource

    private companion object {
        val RUNNING = AtomicBoolean()

        /** Leaves time for the last conversation before a MCP client gives up after a minute. */
        const val BUDGET_MS = 35_000L
    }
}

@CapabilityHandler(ClaimSparks::class)
@Requires(
    queries = [
        ContactQueries.ImService::class, ContactQueries.Friends::class, ContactQueries.SingleConversationId::class, ContactQueries.StreakDays::class,
        ContactQueries.ConversationModel::class, NetworkQueries.Runtime::class, NetworkQueries.Provider::class, NetworkQueries.Get::class, NetworkQueries.Post::class,
    ],
)
internal class ClaimSparksHandler(host: HostServices, queries: QueryResults) : ClaimHandler(host, queries) {
    /** Only what is loaded, as those are the conversations that are in use. */
    override fun finder(account: String): ((String) -> PrivateChat?)? {
        val loaded = chats.loaded(account)?.associateBy { it.id } ?: return null
        return loaded::get
    }

    override fun source(account: String) = SparkRewards(network)
}

@CapabilityHandler(ClaimCloseness::class)
@Requires(
    queries = [
        ContactQueries.ImService::class, ContactQueries.Friends::class, ContactQueries.SingleConversationId::class, ContactQueries.StreakDays::class,
        ContactQueries.ConversationModel::class, NetworkQueries.Runtime::class, NetworkQueries.Provider::class, NetworkQueries.ServicePost::class,
        NetworkQueries.NewRetrofit::class, NetworkQueries.NewHeader::class, NetworkQueries.NewBody::class, NetworkQueries.RequestContext::class,
        NetworkQueries.Callback::class,
    ],
)
internal class ClaimClosenessHandler(host: HostServices, queries: QueryResults) : ClaimHandler(host, queries) {
    override fun finder(account: String): (String) -> PrivateChat? = { chats.find(account, it) }
    override fun source(account: String) = ClosenessRewards(PetApi(network), account)
}
