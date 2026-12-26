package io.github.nuke.oss.assembly

import io.github.nuke.oss.ui.bridge.BridgeError
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StandaloneBackendTest {
    private var installed = true
    private var opened = 0
    private var picker = true
    private val backend =
        StandaloneBackend(mapOf("buildId" to "b1"), { mapOf("app_name" to "X") }, { installed.also { if (it) opened++ } }) { picker }

    @Test fun initDescribesTheModuleOnly() {
        val r = backend.init()
        assertEquals("b1", r.getJSONObject("info").getString("buildId"))
        assertEquals("X", r.getJSONObject("strings").getString("app_name"))
        assertEquals("system", r.getString("language"))
    }

    @Test fun opensTheHost() {
        backend.call("app.open_host", JSONObject())
        assertEquals(1, opened)
        installed = false
        assertEquals("NOT_FOUND", assertThrows(BridgeError::class.java) { backend.call("app.open_host", JSONObject()) }.code)
    }

    @Test fun exportsTheApk() {
        assertEquals(0, backend.call("app.export_apk", JSONObject()).length())
        picker = false
        assertEquals("NOT_FOUND", assertThrows(BridgeError::class.java) { backend.call("app.export_apk", JSONObject()) }.code)
    }

    @Test fun nothingElseIsReachable() {
        assertEquals("NOT_FOUND", assertThrows(BridgeError::class.java) { backend.call("module.features.list", JSONObject()) }.code)
        assertEquals("app.open_host", backend.list().getJSONObject(0).getString("id"))
        assertEquals("app.export_apk", backend.list().getJSONObject(1).getString("id"))
        assertEquals(2, backend.list().length())
    }
}
