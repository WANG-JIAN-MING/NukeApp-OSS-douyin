package io.github.nuke.oss.capability.impl.reward

import io.github.nuke.oss.capability.impl.contact.LookupException
import io.github.nuke.oss.capability.impl.contact.PrivateChat
import io.github.nuke.oss.capability.impl.network.NetworkException
import io.github.nuke.oss.capability.model.ClaimReport

/** Something that can be claimed. [key] stays the same when it is read again; [data] is what claiming it needs. */
internal class Reward(val key: Any, val data: Any)

/** One kind of rewards. Both calls block and may throw anything. */
internal interface RewardSource {
    val alreadyClaimed: Int

    /** Whether nothing more may be asked once a claim went out without an answer. */
    val endsWhenUnknown: Boolean

    /** The rewards that are ready in [chat]. */
    fun read(chat: PrivateChat): List<Reward>

    /** The server's code, 0 for success. A [NetworkException] tells whether the claim may have worked. */
    fun claim(chat: PrivateChat, reward: Reward): Int
}

/** Claims rewards one after the other. Nothing is ever claimed again without reading first that it is still there. */
internal class ClaimRun(
    private val source: RewardSource,
    /** The conversation with an id, or null when there is none; may block and throw anything. */
    private val find: (id: String) -> PrivateChat?,
    private val budgetMs: Long,
    private val now: () -> Long,
    private val mayGoOn: () -> Boolean,
) {
    private var scanned = 0
    private var claimed = 0
    private var already = 0
    private var failed = 0
    private var unknown = 0
    private var unavailable = 0
    private val details = ArrayList<String>()

    /** Goes through the conversations [ids]. */
    fun run(ids: List<String>, skip: Int): ClaimReport {
        val end = now() + budgetMs
        var reached = minOf(skip, ids.size)
        while (reached < ids.size && now() < end) {
            if (!mayGoOn()) {
                details.add(0, STOPPED)
                break
            }
            val chat = attempt { find(ids[reached++]) ?: throw RewardException("There is no such conversation") } ?: continue
            if (!claimAll(chat)) break
        }
        return ClaimReport(ids.size, reached.takeIf { it < ids.size }, scanned, claimed, already, failed, unknown, unavailable, details.take(MAX_DETAILS))
    }

    /** False when the run has to end. */
    private fun claimAll(chat: PrivateChat): Boolean {
        val rewards = read(chat) ?: return true
        scanned++
        for ((index, old) in rewards.distinctBy { it.key }.withIndex()) {
            // A claim may finish others with it, or change what claiming them needs.
            val reward = (if (index == 0) old else (read(chat) ?: return true).firstOrNull { it.key == old.key }) ?: continue
            // Reading takes a while, and Douyin would claim for whoever is logged in now.
            if (!mayGoOn()) {
                details.add(0, STOPPED)
                return false
            }
            try {
                when (val code = source.claim(chat, reward)) {
                    0 -> claimed++
                    source.alreadyClaimed -> already++
                    else -> {
                        failed++
                        details += "Douyin refused a claim with code $code"
                    }
                }
            } catch (e: Exception) {
                details += describe(e)
                if (e !is NetworkException || !e.sent) {
                    failed++
                } else {
                    unknown++
                    if (source.endsWhenUnknown) return false
                }
            }
        }
        return true
    }

    private fun read(chat: PrivateChat): List<Reward>? = attempt { source.read(chat) }

    /** Null when the rewards of a conversation are out of reach. */
    private inline fun <T> attempt(action: () -> T): T? = try {
        action()
    } catch (e: Exception) {
        unavailable++
        details += describe(e)
        null
    }

    /** Messages of Douyin's own exceptions may hold anything. */
    private fun describe(e: Exception): String = if (e is NetworkException || e is RewardException || e is LookupException) e.message!! else e.javaClass.name

    private companion object {
        const val STOPPED = "The call ended or the account changed before the last conversation"
        const val MAX_DETAILS = 3
    }
}

/** The server's answer is not what it is known to be. */
internal class RewardException(message: String) : Exception(message)
