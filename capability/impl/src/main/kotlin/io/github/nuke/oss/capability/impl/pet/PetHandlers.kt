package io.github.nuke.oss.capability.impl.pet

import io.github.nuke.oss.capability.CapabilityHandler
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.impl.contact.ChatLookup
import io.github.nuke.oss.capability.impl.contact.ContactReader
import io.github.nuke.oss.capability.impl.contact.LookupException
import io.github.nuke.oss.capability.impl.network.NetworkException
import io.github.nuke.oss.capability.impl.network.PageNetwork
import io.github.nuke.oss.capability.impl.network.PetApi
import io.github.nuke.oss.capability.impl.notReady
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.capability.spec.pet.FeedPet
import io.github.nuke.oss.capability.spec.pet.GetPet
import io.github.nuke.oss.capability.spi.Handler
import io.github.nuke.oss.capability.spi.HandlerContext
import io.github.nuke.oss.capability.spi.Reply
import io.github.nuke.oss.host.service.HostServices
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.ContactQueries
import io.github.nuke.oss.query.defs.NetworkQueries
import io.github.nuke.oss.runtime.annotation.Requires
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

/** The pet that [account] shares with one friend. */
internal class Pet(private val api: PetApi, val account: String, private val secUid: String, private val shortId: String) {
    fun read(): JSONObject = api.post(account, shortId, "/ttgame/social_pet/feed/get", JSONObject().put("is_exquisite_image", false))
    fun state(answer: JSONObject): PetState = PetState.of(answer, shortId, secUid)

    fun feed(food: GetPet.Food): JSONObject {
        val body = JSONObject().put("food_id", food.id.toLong()).put("food_price", food.price).put("same_food_id", "").put("is_post_free", false)
            .put("skip_post_free_check", false).put("is_exquisite_image", false)
        return api.post(account, shortId, "/ttgame/social_pet/feed", body)
    }
}

/** Finds the pet, and turns everything that can go wrong before a feeding into an answer. */
internal abstract class PetHandler<Q : Any, R : Any>(protected val host: HostServices, queries: QueryResults) : Handler<Q, R> {
    private val chats = ChatLookup(ContactReader(queries))
    private val network = PageNetwork(queries)

    /** Null after [reply] got the reason. */
    protected fun find(ctx: HandlerContext, peer: Peer, reply: Reply<R>): Pet? {
        if (peer.type != PeerType.FRIEND) return reply.err(ErrorCode.INVALID_ARGUMENT, "Only friends share a pet").let { null }
        // Needs the main thread, which this handler must not block.
        val account = when (val result = ctx.caps.newCall(GetAccount, Unit).execute()) {
            is CapResult.Ok -> result.value
            is CapResult.Err -> return reply.err(result.error.code, result.error.message, result.error.retryable).let { null }
        }
        val secUid = account.secUid ?: return reply.notReady().let { null }
        if (!network.isStarted) return reply.err(ErrorCode.NOT_READY, PageNetwork.NOT_STARTED).let { null }
        val chat = try {
            chats.find(account.uid, peer.id)
        } catch (e: LookupException) {
            return reply.err(ErrorCode.NOT_READY, e.message!!, retryable = true).let { null }
        } ?: return reply.err(ErrorCode.NOT_FOUND, "There is no such conversation with a friend").let { null }
        return Pet(PetApi(network), account.uid, secUid, chat.shortId)
    }

    /** Null after [reply] got the reason. */
    protected fun state(pet: Pet, reply: Reply<R>, read: () -> JSONObject = pet::read): PetState? {
        val answer = try {
            read()
        } catch (e: NetworkException) {
            return reply.err(ErrorCode.PROTOCOL_ERROR, e.message!!, retryable = true).let { null }
        }
        return when (val code = PetApi.code(answer)) {
            0 -> try {
                pet.state(answer)
            } catch (e: PetException) {
                reply.err(ErrorCode.PROTOCOL_ERROR, e.message!!).let { null }
            }
            PetApi.NO_PET -> reply.err(ErrorCode.NOT_FOUND, "The user has no pet with this friend").let { null }
            null -> reply.err(ErrorCode.PROTOCOL_ERROR, "The answer has no code").let { null }
            else -> reply.hostRejected(code, "Douyin refused to show the pet").let { null }
        }
    }
}

@CapabilityHandler(GetPet::class)
@Requires(
    queries = [
        ContactQueries.ConversationModel::class, NetworkQueries.Runtime::class, NetworkQueries.Provider::class, NetworkQueries.ServicePost::class,
        NetworkQueries.NewRetrofit::class, NetworkQueries.NewHeader::class, NetworkQueries.NewBody::class, NetworkQueries.RequestContext::class,
        NetworkQueries.Callback::class,
    ],
    capabilities = [GetAccount::class],
)
internal class GetPetHandler(host: HostServices, queries: QueryResults) : PetHandler<GetPet.Request, GetPet.Response>(host, queries) {
    override fun handle(ctx: HandlerContext, request: GetPet.Request, reply: Reply<GetPet.Response>) {
        val pet = find(ctx, request.peer, reply) ?: return
        val state = state(pet, reply) {
            try {
                pet.read()
            } catch (_: NetworkException) {
                // Reading changes nothing, so it may be done twice.
                pet.read()
            }
        } ?: return
        reply.ok(GetPet.Response(state.cycle, state.fedUntil, state.serverTime, state.foodId, state.foods))
    }
}

/** Sends at most one feeding. Whoever calls again after a TIMEOUT has to look at the pet first, and wait until it shows what happened. */
@CapabilityHandler(FeedPet::class)
@Requires(
    queries = [
        ContactQueries.ConversationModel::class, NetworkQueries.Runtime::class, NetworkQueries.Provider::class, NetworkQueries.ServicePost::class,
        NetworkQueries.NewRetrofit::class, NetworkQueries.NewHeader::class, NetworkQueries.NewBody::class, NetworkQueries.RequestContext::class,
        NetworkQueries.Callback::class,
    ],
    capabilities = [GetAccount::class],
)
internal class FeedPetHandler(host: HostServices, queries: QueryResults) : PetHandler<FeedPet.Request, FeedPet.Response>(host, queries) {
    private var uncertain = UNCERTAIN

    /** For tests, which have another time. */
    internal constructor(host: HostServices, queries: QueryResults, uncertain: Uncertain) : this(host, queries) {
        this.uncertain = uncertain
    }

    /** The cycles in which food was sent that Douyin has not shown yet. */
    internal class Uncertain(private val now: () -> Long) {
        private val since = HashMap<String, Long>()

        @Synchronized
        fun add(cycle: String) {
            since[cycle] = now()
        }

        @Synchronized
        operator fun contains(cycle: String): Boolean {
            since.values.removeIf { now() - it >= UNCERTAIN_MS }
            return cycle in since
        }

        @Synchronized
        operator fun minusAssign(cycle: String) {
            since -= cycle
        }
    }

    override fun handle(ctx: HandlerContext, request: FeedPet.Request, reply: Reply<FeedPet.Response>) {
        if (request.foodId == null && request.maxPrice > 0) return reply.err(ErrorCode.INVALID_ARGUMENT, "Food that costs something needs a foodId")
        // Two at once would both find the pet hungry, and food may cost money.
        if (!RUNNING.compareAndSet(false, true)) return reply.err(ErrorCode.NOT_READY, "Another feeding is running; wait for it to end", retryable = true)
        try {
            feed(ctx, request, reply)
        } finally {
            RUNNING.set(false)
        }
    }

    private fun feed(ctx: HandlerContext, request: FeedPet.Request, reply: Reply<FeedPet.Response>) {
        val pet = find(ctx, request.peer, reply) ?: return
        val before = state(pet, reply) ?: return
        if (before.isFed) return reply.err(ErrorCode.NOT_READY, "The user's own food lasts until ${before.fedUntil}", retryable = true)
        if (before.cycle != request.cycle) return reply.err(ErrorCode.INVALID_ARGUMENT, "The pet was fed since it was read; read it again")
        if (before.cycle in uncertain) return reply.err(ErrorCode.NOT_READY, "Food was sent a moment ago and may still show; read the pet again in some minutes", retryable = true)
        val food = before.foods.firstOrNull { if (request.foodId == null) it.price == 0L else it.id == request.foodId }
            ?: return reply.err(ErrorCode.NOT_FOUND, if (request.foodId == null) "There is no free food" else "There is no such food")
        if (food.price > request.maxPrice) return reply.err(ErrorCode.INVALID_ARGUMENT, "The food costs ${food.price}, more than maxPrice")
        // Reading took a while, and Douyin would feed for whoever is logged in now.
        if (ctx.isCanceled || host.im()?.uid != pet.account) return reply.err(ErrorCode.CANCELLED, "The call ended or the account changed before the feeding")
        uncertain.add(before.cycle)
        val answer = try {
            pet.feed(food)
        } catch (e: NetworkException) {
            if (e.sent) return reply.err(ErrorCode.TIMEOUT, "${e.message}; the pet may have been fed")
            uncertain -= before.cycle
            return reply.err(ErrorCode.NOT_READY, e.message!!, retryable = true)
        }
        when (val code = PetApi.code(answer)) {
            0 -> Unit
            in REFUSALS -> {
                uncertain -= before.cycle
                return reply.hostRejected(code!!, "Douyin refused the feeding")
            }
            else -> return reply.err(ErrorCode.TIMEOUT, "The answer has the code $code; the pet may have been fed")
        }
        // The answer shows the pet, but not always with the new food yet.
        val after = after(pet, before, food) { answer } ?: after(pet, before, food, pet::read)
        if (after != null) uncertain -= before.cycle
        reply.ok(FeedPet.Response(after != null, after?.fedUntil))
    }

    /** Null unless the new food is there. */
    private fun after(pet: Pet, before: PetState, food: GetPet.Food, read: () -> JSONObject): PetState? = try {
        pet.state(read()).takeIf { it.isFed && it.cycle != before.cycle && it.foodId == food.id && it.fedUntil!! > (before.fedUntil ?: 0) }
    } catch (_: NetworkException) {
        null
    } catch (_: PetException) {
        null
    }
    companion object {
        /** Food that arrived shows long before this. */
        const val UNCERTAIN_MS = 600_000L

        /** The codes that the pet's own page takes for a refusal. Any other may come after the food was taken. */
        private val REFUSALS = setOf(102104, 300001, 300002, 300003, PetApi.NO_PET, 996001)
        private val RUNNING = AtomicBoolean()
        private val UNCERTAIN = Uncertain { System.nanoTime() / 1_000_000 }
    }
}
