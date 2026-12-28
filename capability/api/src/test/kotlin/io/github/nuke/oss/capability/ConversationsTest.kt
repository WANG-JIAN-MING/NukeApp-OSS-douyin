package io.github.nuke.oss.capability

import io.github.nuke.oss.capability.model.Conversations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationsTest {
    @Test fun theOtherOneInAConversation() {
        assertEquals(listOf("2", "2"), listOf("0:1:1:2", "0:1:2:1").map { Conversations.friendOf(it, "1") })
        for (id in listOf("0:1:2:3", "0:1:1:1", "7001", "1:2", "", "9:8:1:2", "0:1:1:x")) assertNull(id, Conversations.friendOf(id, "1"))
    }
}
