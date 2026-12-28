package io.github.nuke.oss.feature.chat

/** The last [limit] messages that something was done with. A message is known by the server's id or, before it has one, by its own. */
internal class MessageIds(private val limit: Int, initial: List<String> = emptyList()) {
    private val ids = LinkedHashSet(initial)

    /** False when it was in there. */
    @Synchronized fun add(message: ChatMessage): Boolean {
        if (message in this) return false
        ids += idsOf(message)
        while (ids.size > limit) ids -= ids.first()
        return true
    }

    @Synchronized operator fun contains(message: ChatMessage): Boolean = idsOf(message).any(ids::contains)

    /** The oldest first. */
    @Synchronized fun toList(): List<String> = ids.toList()

    private fun idsOf(message: ChatMessage): List<String> = listOfNotNull(message.id.takeIf { it > 0 }?.toString(), message.uuid.ifBlank { null })
}
