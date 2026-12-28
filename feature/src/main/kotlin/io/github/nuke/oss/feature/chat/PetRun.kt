package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.model.Conversations
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.pet.FeedPet
import io.github.nuke.oss.capability.spec.pet.GetPet
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.common.JsonBook
import io.github.nuke.oss.feature.common.MINUTE_MS
import io.github.nuke.oss.feature.common.accountNow
import io.github.nuke.oss.feature.common.friendNames
import io.github.nuke.oss.feature.common.isTooEarly
import io.github.nuke.oss.feature.common.isUncertain
import io.github.nuke.oss.host.storage.RecordBook
import io.github.nuke.oss.host.storage.RecordBook.Outcome
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import java.io.File
import org.json.JSONObject

/**
 * The rounds of [AutoPetFeed]. Food may cost money, so a feeding is on disk before it is sent, and one with an uncertain end is not sent again
 * until Douyin shows a newer food of the user's own.
 */
internal class PetRun(private val scope: FeatureScope, private val now: () -> Long = System::currentTimeMillis) {
    /** The last feeding of a pet. */
    private enum class State {
        /** It was sent; [Last.end] is the end of the food before it. */
        UNCERTAIN,

        /** [Last.end] is the end of the new food. */
        CONFIRMED,

        /** Douyin did not take it. */
        REFUSED,
    }

    private class Last(val state: State, val end: Long)

    private val config = scope.config
    private val book = JsonBook(File(scope.folder, "fed.json")) { JSONObject().put(FLOOR, now()) }
    private val records = RecordBook(scope.folder, now)
    private var account: String? = null
    private var nextAt = 0L

    /** Looks after all pets if that is due, and tells how many ms to wait. */
    fun round(): Long {
        val user = scope.accountNow() ?: return MINUTE_MS
        val interval = config[AutoPetFeed.intervalMinutes] * MINUTE_MS
        val left = nextAt - now()
        // One that is further away than an interval was set before the clock or the interval changed.
        if (user == account && left in 1..interval) return left
        val pets = config[AutoPetFeed.friends].mapNotNull { peer -> Conversations.friendOf(peer, user)?.let { peer to it } }
        if (pets.isEmpty()) return MINUTE_MS
        account = user
        val names by lazy(LazyThreadSafetyMode.NONE) { scope.friendNames() }
        var isReached = false
        for ((peer, uid) in pets) {
            if (scope.isClosed || scope.accountNow() != user) return MINUTE_MS
            if (look(peer) { names[peer] ?: uid }) isReached = true
        }
        // Until the pet's page was open once, Douyin cannot ask for any.
        nextAt = now() + if (isReached) interval else MINUTE_MS
        return nextAt - now()
    }

    /** False when it is too early to ask. */
    private fun look(peer: String, name: () -> String): Boolean {
        val pet = when (val result = scope.caps.newCall(GetPet, GetPet.Request(Peer(PeerType.FRIEND, peer))).execute()) {
            is CapResult.Ok -> result.value
            is CapResult.Err -> {
                // Many friends have no pet.
                if (result.error.code != ErrorCode.NOT_FOUND) records.add(name(), Outcome.FAILED, result.error.message)
                return !result.error.isTooEarly
            }
        }
        val fedUntil = pet.fedUntil
        val last = last(peer)
        if (fedUntil != null && pet.serverTime <= fedUntil) {
            if (last?.state == State.UNCERTAIN && fedUntil > last.end) put(peer, State.CONFIRMED, fedUntil)
            return true
        }
        val mayFeed = when (last?.state) {
            null, State.REFUSED -> true
            State.CONFIRMED -> if (fedUntil == null) pet.serverTime > last.end else fedUntil >= last.end
            State.UNCERTAIN -> fedUntil != null && fedUntil > last.end
        }
        if (!mayFeed) return true
        val foodId = config[AutoPetFeed.foodId].trim().ifEmpty { null }
        val food = pet.foods.firstOrNull { if (foodId == null) it.price == 0L else it.id == foodId }
        val limit = if (foodId != null && config[AutoPetFeed.allowPaid]) config[AutoPetFeed.maxPrice].toLong() else 0
        if (food == null || food.price > limit) {
            val why = if (food != null) Strings.get(R.string.notice_pet_too_expensive, food.name, food.price)
            else Strings.get(if (foodId == null) R.string.notice_pet_no_free_food else R.string.notice_pet_no_such_food)
            records.add(name(), Outcome.FAILED, why)
            return true
        }
        val title = name()
        if (scope.isClosed) return true
        val before = maxOf(fedUntil ?: 0, last?.end ?: 0)
        put(peer, State.UNCERTAIN, before)
        val record = records.add(title, Outcome.UNKNOWN, food.name)
        when (val result = scope.caps.newCall(FeedPet, FeedPet.Request(Peer(PeerType.FRIEND, peer), pet.cycle, foodId, limit)).execute()) {
            is CapResult.Ok -> {
                val end = result.value.fedUntil
                if (result.value.confirmed && end != null) put(peer, State.CONFIRMED, end)
                records.finish(record, if (result.value.confirmed) Outcome.DONE else Outcome.UNKNOWN, food.name)
            }
            is CapResult.Err -> {
                if (!result.error.isUncertain) put(peer, State.REFUSED, before)
                records.finish(record, if (result.error.isUncertain) Outcome.UNKNOWN else Outcome.FAILED, result.error.message)
            }
        }
        return true
    }

    private fun last(peer: String): Last? = with(book.read()) {
        optJSONObject(peer)?.let { Last(State.valueOf(it.getString("state")), it.getLong("end")) } ?: if (has(FLOOR)) Last(State.UNCERTAIN, getLong(FLOOR)) else null
    }

    private fun put(peer: String, state: State, end: Long) = book.change { it.put(peer, JSONObject().put("state", state.name).put("end", end)) }

    private companion object {
        /** Set after damage: every pet may have been fed until then. */
        const val FLOOR = "*"
    }
}
