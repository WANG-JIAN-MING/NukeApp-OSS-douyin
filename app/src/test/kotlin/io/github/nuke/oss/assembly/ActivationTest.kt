package io.github.nuke.oss.assembly

import org.junit.Assert.assertEquals
import org.junit.Test

class ActivationTest {
    private val douyin = HOST_SCOPE.packageName

    private fun service(vararg scope: String, stale: Boolean = false) = Activation.Service("LSPosed 2.0", 102, scope.toList(), stale)

    private fun state(legacy: String? = null, service: Activation.Service? = null, isa: String? = "arm64") = Activation.describe(legacy, service, isa)["state"]

    @Test fun withoutAnyFrameworkThereIsNothing() {
        assertEquals(mapOf("state" to "NONE", "framework" to null, "api" to null), Activation.describe(null, null, "arm64"))
    }

    @Test fun aFrameworkThatLoadsThisAppIsEnough() {
        assertEquals(mapOf("state" to "ACTIVE", "framework" to "LSPosed", "api" to 82), Activation.describe("LSPosed", null, "arm64"))
    }

    @Test fun aServiceKnowsTheScope() {
        assertEquals(mapOf("state" to "ACTIVE", "framework" to "LSPosed 2.0", "api" to 102), Activation.describe(null, service(douyin), "arm64"))
        assertEquals("OUT_OF_SCOPE", state(service = service("com.example")))
        // It knows better than the bare fact that this app was loaded.
        assertEquals("OUT_OF_SCOPE", state("LSPosed", service()))
    }

    @Test fun anOldBuildInDouyinNeedsARestart() {
        assertEquals("STALE", state(service = service(douyin, stale = true)))
        assertEquals("OUT_OF_SCOPE", state(service = service(stale = true)))
    }

    @Test fun onlyDouyinOn64BitArmIsSupported() {
        assertEquals("UNSUPPORTED", state("LSPosed", isa = "arm"))
        assertEquals("ACTIVE", state("LSPosed", isa = null))
        assertEquals("NONE", state(isa = "arm"))
    }
}
