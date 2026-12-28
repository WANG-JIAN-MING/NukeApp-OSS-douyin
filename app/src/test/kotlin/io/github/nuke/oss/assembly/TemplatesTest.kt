package io.github.nuke.oss.assembly

import io.github.nuke.oss.capability.Risk
import io.github.nuke.oss.feature.api.OptionKind
import io.github.nuke.oss.generated.app.ModuleCatalog
import io.github.nuke.oss.host.storage.AtomicFile
import io.github.nuke.oss.host.storage.ConfigStore
import io.github.nuke.oss.runtime.config.FeatureSettings
import io.github.nuke.oss.ui.bridge.BridgeError
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TemplatesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val features = ModuleCatalog.features.associateBy { it.id }

    @Test fun everyFeatureExistsOnce() {
        for ((id, chosen) in Templates.all) {
            assertEquals(id, emptyList<String>(), chosen.filter { features[it]?.system != false })
            assertEquals(id, chosen.distinct(), chosen)
        }
        assertTrue(Templates.all.getValue("recommended").containsAll(Templates.all.getValue("essentials")))
    }

    /** Such options are empty until the user fills them in, and the feature does nothing before. */
    @Test fun nothingHasToBeSetFirst() {
        val empty = setOf(OptionKind.STRING, OptionKind.STRING_LIST, OptionKind.PEER_LIST, OptionKind.PEER_GROUPS, OptionKind.PEER_NUMBERS)
        assertEquals(emptyList<String>(), Templates.all.values.flatten().filter { id -> features.getValue(id).options.any { it.kind in empty } })
    }

    @Test fun nothingActsInTheUsersName() {
        val acting = ModuleCatalog.capabilities.filter { it.risk != Risk.READ }.map { it.id }.toSet()
        assertTrue(acting.isNotEmpty())
        assertEquals(emptyList<String>(), Templates.all.values.flatten().filter { id -> features.getValue(id).run { requiredContracts + optionalContracts }.any { it in acting } })
    }

    @Test fun applyingOnlySwitchesOn() {
        val config = ConfigStore(AtomicFile(File(tmp.root, "config.json")), writable = true)
        val kept = FeatureSettings(false, mapOf("count" to 7L))
        config.update { it.copy(global = mapOf("ui.theme" to "dark"), features = mapOf("chat.x" to kept, "ads.skip_splash" to kept)) }
        var settled = 0
        val endpoints = Templates.endpoints(config) { settled++ }
        fun apply(id: String) = endpoints.getValue("module.templates.apply").call("module.templates.apply", JSONObject().put("id", id))
        apply("essentials")
        val now = config.current
        assertEquals(mapOf("ui.theme" to "dark"), now.global)
        assertEquals(kept, now.features["chat.x"])
        assertEquals(kept.copy(enabled = true), now.features["ads.skip_splash"])
        assertEquals(Templates.all.getValue("essentials").toSet() + "chat.x", now.features.keys)
        assertEquals(1, settled)
        assertEquals("INVALID_ARGUMENT", assertThrows(BridgeError::class.java) { apply("none") }.code)
    }
}
