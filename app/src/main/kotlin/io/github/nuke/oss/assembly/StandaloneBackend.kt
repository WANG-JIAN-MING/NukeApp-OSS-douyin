package io.github.nuke.oss.assembly

import io.github.nuke.oss.runtime.config.UiLanguage
import io.github.nuke.oss.ui.bridge.BridgeBackend
import io.github.nuke.oss.ui.bridge.BridgeError
import org.json.JSONArray
import org.json.JSONObject

/** The page's backend in the module's own app, which has no features or settings: those live in the host's data. */
internal class StandaloneBackend(
    private val info: Map<String, Any?>,
    private val strings: () -> Map<String, String>,
    /** Opens the host with its settings page; false when the host is not installed. */
    private val openHost: () -> Boolean,
    /** Asks where to save the APK; false when no app can do that. */
    private val exportApk: () -> Boolean,
) : BridgeBackend {
    override fun init(): JSONObject = JSONObject()
        .put("info", JSONObject(info)).put("language", UiLanguage.SYSTEM.key).put("strings", JSONObject(strings()))

    override fun list(): JSONArray = JSONArray(listOf(OPEN_HOST, EXPORT_APK).map { JSONObject().put("id", it).put("effect", "WRITE") })

    override fun call(id: String, input: JSONObject): JSONObject {
        when (id) {
            OPEN_HOST -> if (!openHost()) throw BridgeError("NOT_FOUND", "The host is not installed")
            EXPORT_APK -> if (!exportApk()) throw BridgeError("NOT_FOUND", "No app can save files")
            else -> throw BridgeError("NOT_FOUND", "Unknown endpoint: $id")
        }
        return JSONObject()
    }

    override fun addListener(listener: (method: String, params: JSONObject) -> Unit): () -> Unit = {}

    private companion object {
        const val OPEN_HOST = "app.open_host"
        const val EXPORT_APK = "app.export_apk"
    }
}
