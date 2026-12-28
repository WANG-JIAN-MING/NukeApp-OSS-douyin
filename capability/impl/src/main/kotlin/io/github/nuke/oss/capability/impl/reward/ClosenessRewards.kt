package io.github.nuke.oss.capability.impl.reward

import io.github.nuke.oss.capability.impl.contact.PrivateChat
import io.github.nuke.oss.capability.impl.network.NetworkException
import io.github.nuke.oss.capability.impl.network.PetApi
import io.github.nuke.oss.capability.impl.network.integer
import org.json.JSONObject

/** Closeness with the pet that the user shares with a friend. */
internal class ClosenessRewards(private val api: PetApi, private val account: String) : RewardSource {
    override val alreadyClaimed = 996502

    /** The pet's requests must not overlap one that may still be on its way. */
    override val endsWhenUnknown = true

    override fun read(chat: PrivateChat): List<Reward> {
        val answer = api.post(account, chat.shortId, "/ttgame/social_pet/home/info", JSONObject().put("source", "Home"))
        when (val code = PetApi.code(answer)) {
            0 -> Unit
            // No pet, or closeness is turned off, which is up to the user.
            PetApi.NO_PET, CLOSENESS_OFF -> return emptyList()
            else -> throw RewardException("Douyin refused to show a pet with code $code")
        }
        val data = answer.optJSONObject("data") ?: throw RewardException("The answer has no pet")
        val ways = data.optJSONObject("closeness")?.optJSONArray("behavior_closeness") ?: return emptyList()
        val rewards = (0 until ways.length()).mapNotNull(ways::optJSONObject).filter { it.opt("is_claimable") == true }.map { way ->
            val id = way.integer("behavior_id")?.takeIf { it > 0 } ?: throw RewardException("A reward has no number")
            val time = if (way.isNull("reward_ts")) 0L else way.integer("reward_ts")?.takeIf { it >= 0 } ?: throw RewardException("A reward has no valid time")
            id to time
        }.distinct().sortedByDescending { it.second }
        if (rewards.distinctBy { it.first }.size < rewards.size) throw RewardException("A reward is there with two times")
        // The time is part of the key: it tells today's reward from yesterday's.
        return rewards.map { Reward(it, it.first) }
    }

    override fun claim(chat: PrivateChat, reward: Reward): Int =
        PetApi.code(api.post(account, chat.shortId, "/ttgame/social_pet/closeness/claim", JSONObject().put("behavior_id", reward.data)))
            ?: throw NetworkException("The answer to a claim has no code", sent = true)

    private companion object {
        const val CLOSENESS_OFF = 996506
    }
}
