package io.github.nuke.oss.assembly

import io.github.nuke.oss.generated.app.ModuleCatalog
import io.github.nuke.oss.mcp.McpPolicy
import io.github.nuke.oss.mcp.Scope
import io.github.nuke.oss.mcp.TokenSpec
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.query.resolve.Resolver
import io.github.nuke.oss.query.scan.QueryRunner
import org.junit.Assert.assertEquals
import org.junit.Test

class ModuleCatalogTest {
    /** An invalid version or range throws when the catalog loads, which on a device would stop the whole module. */
    @Test fun everyDeclarationLoads() {
        QueryRunner(ModuleCatalog.queries, Resolver(javaClass.classLoader!!))
        assertEquals(ModuleCatalog.features.size, ModuleCatalog.features.map { it.id }.toSet().size)
        assertEquals(ModuleCatalog.capabilities.size, ModuleCatalog.capabilities.map { it.id }.toSet().size)
    }

    @Test fun aTokenForOneConversation() {
        val spec = TokenSpec("a", Scope.entries.toSet(), peers = setOf(Peer(PeerType.GROUP, "1")))
        val open = ModuleCatalog.capabilities
            .filter { McpPolicy({ spec }, { true }).mayCall("t", it.id, it.audience, it.risk, it.inputSchema, it.outputSchema) }.map { it.id }
        assertEquals(
            listOf("account.get", "message.send", "pet.feed", "pet.get", "protocol.proto_decode", "protocol.proto_encode", "reward.claim_closeness", "reward.claim_sparks"), open,
        )
    }

    /** What each kind of access opens. A new capability is added here on purpose. */
    @Test fun accessOfMcpClients() {
        fun open(vararg scopes: Scope) = ModuleCatalog.capabilities
            .filter { McpPolicy({ TokenSpec("a", scopes.toSet()) }, { true }).mayCall("t", it.id, it.audience, it.risk, it.inputSchema, it.outputSchema) }.map { it.id }
        assertEquals(listOf("account.get", "contact.list_friends", "group.list", "pet.get", "protocol.proto_decode", "protocol.proto_encode"), open(Scope.READ))
        assertEquals(listOf("conversation.mark_all_read", "message.send", "pet.feed", "reward.claim_closeness", "reward.claim_sparks"), open(Scope.WRITE))
        assertEquals(listOf("protocol.im_send"), open(Scope.DESTRUCTIVE))
        assertEquals(emptyList<String>(), open(Scope.ADMIN))
    }
}
