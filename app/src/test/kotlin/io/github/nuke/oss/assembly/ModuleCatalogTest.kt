package io.github.nuke.oss.assembly

import io.github.nuke.oss.generated.app.ModuleCatalog
import io.github.nuke.oss.mcp.McpPolicy
import io.github.nuke.oss.mcp.Scope
import io.github.nuke.oss.mcp.TokenSpec
import io.github.nuke.oss.query.resolve.Resolver
import io.github.nuke.oss.query.scan.QueryRunner
import org.junit.Assert.assertEquals
import org.junit.Test

class ModuleCatalogTest {
    /** An invalid version or range throws when the catalog loads, which on a device would stop the whole module. */
    @Test fun everyDeclarationLoads() {
        QueryRunner(ModuleCatalog.queries, Resolver(javaClass.classLoader!!))
        assertEquals(ModuleCatalog.features.size, ModuleCatalog.features.map { it.id }.toSet().size)
        assertEquals(listOf("account.get"), ModuleCatalog.capabilities.map { it.id })
    }

    @Test fun aNewTokenDoesNotLearnWhoTheUserIs() {
        fun open(vararg scopes: Scope) = ModuleCatalog.capabilities
            .filter { McpPolicy({ TokenSpec("a", scopes.toSet()) }, { true }).mayCall("t", it.id, it.audience, it.risk, it.inputSchema, it.outputSchema) }.map { it.id }
        assertEquals(emptyList<String>(), open(Scope.READ, Scope.WRITE, Scope.DESTRUCTIVE))
        assertEquals(listOf("account.get"), open(Scope.READ, Scope.ADMIN))
    }
}
