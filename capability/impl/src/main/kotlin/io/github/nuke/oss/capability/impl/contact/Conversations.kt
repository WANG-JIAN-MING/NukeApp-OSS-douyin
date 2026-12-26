package io.github.nuke.oss.capability.impl.contact

import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType

/** Douyin's conversation ids: a group's is a number, that with one person is "0:1:" and both user ids. */
internal object Conversations {
    private val PRIVATE = Regex("0:1:([1-9][0-9]{0,18}):([1-9][0-9]{0,18})")
    private val GROUP = Regex("[1-9][0-9]{0,18}")

    fun isGroup(id: String): Boolean = GROUP.matches(id)

    /** The other person in a conversation of [account]; null when it is none. */
    fun friendOf(id: String, account: String): String? {
        val (a, b) = PRIVATE.matchEntire(id)?.destructured ?: return null
        return when (account) {
            a -> b
            b -> a
            else -> null
        }
    }

    /** Null for conversations that a [Peer] cannot name. */
    fun peerOf(id: String): Peer? = when {
        isGroup(id) -> Peer(PeerType.GROUP, id)
        PRIVATE.matches(id) -> Peer(PeerType.FRIEND, id)
        else -> null
    }
}
