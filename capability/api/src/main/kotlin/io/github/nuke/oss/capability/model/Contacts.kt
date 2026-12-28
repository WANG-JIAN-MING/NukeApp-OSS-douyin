package io.github.nuke.oss.capability.model

import io.github.nuke.oss.capability.Doc
import io.github.nuke.oss.capability.Model

/** Somebody who follows the user and whom the user follows. */
@Model
data class Friend(
    val peer: Peer,
    @Doc("The friend's user id.") val uid: String,
    @Doc("The name that Douyin shows: the user's own name for the friend, or the nickname.") val name: String,
    val nickname: String,
    @Doc("Null when Douyin has none.") val avatarUrl: String?,
    @Doc("Days in a row with messages from both; null when Douyin does not tell.") val streakDays: Int?,
)

@Model
data class Group(
    val peer: Peer,
    val name: String,
    @Doc("Null when Douyin has none.") val avatarUrl: String?,
)
