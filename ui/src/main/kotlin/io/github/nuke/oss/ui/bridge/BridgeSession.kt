package io.github.nuke.oss.ui.bridge

import io.github.nuke.oss.runtime.log.Log
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException

/** What the page may ask of its container. Called on the session's worker. */
interface UiHost {
    /** Called on the bridge thread, so that a stuck worker cannot keep the page open. */
    fun close()

    /** A short vibration for a click, or for something that was switched. Called on the bridge thread as well. */
    fun haptic(toggle: Boolean)

    /** Shows the string [key]. */
    fun toast(key: String)

    /** Lets the user choose a picture, at most [side] pixels wide and high; ui.picturePicked tells which. */
    fun pickPicture(side: Int)

    /** Starts Douyin again. */
    fun restart()

    /** Theme and window insets, merged into the ui.init result. */
    fun environment(): JSONObject
}

/** JSON-RPC 2.0 between one settings page and [backend] (docs/10 section 5). After [close] nothing is sent or run. */
class BridgeSession(
    private val backend: BridgeBackend,
    private val worker: Executor,
    /** Runs capabilities, which may wait for Douyin's servers for long, one after another; everything else goes on meanwhile. */
    private val slow: Executor,
    /** Evaluates a script in the page; called on any thread. */
    private val send: (script: String) -> Unit,
    private val host: UiHost,
) : AutoCloseable {
    private class RpcError(val code: Int, message: String) : Exception(message)

    @Volatile
    private var closed = false
    private val removeListener = backend.addListener(::notify)

    /** One message from the page, on the WebView's bridge thread. */
    fun receive(json: String) {
        if (closed) return
        if (!atOnce(json)) run(worker) { handle(json) }
    }

    private fun run(executor: Executor, work: () -> Unit) = try {
        executor.execute {
            try {
                if (!closed) work()
            } catch (t: Throwable) {
                // The thread belongs to the host's process: an escaped error would end it.
                if (t is VirtualMachineError && t !is StackOverflowError) throw t
                Log.e("bridge_failed", t)
            }
        }
    } catch (_: RejectedExecutionException) {
        // The executor was shut down together with the container.
    }

    fun notify(method: String, params: JSONObject = JSONObject()) =
        post(JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params))

    override fun close() {
        if (closed) return
        closed = true
        removeListener()
    }

    /** What cannot wait for the worker: the page must close even while that is stuck, and a vibration belongs to its touch. */
    private fun atOnce(json: String): Boolean {
        if (json.length >= AT_ONCE_LIMIT) return false
        val message = try {
            JSONObject(json)
        } catch (_: JSONException) {
            return false
        }
        return when (message.opt("method") as? String) {
            "ui.close" -> true.also { host.close() }
            "ui.haptic" -> true.also { host.haptic(toggle = message.optJSONObject("params")?.opt("toggle") == true) }
            else -> false
        }
    }

    private fun handle(json: String) {
        val message = try {
            JSONObject(json)
        } catch (e: JSONException) {
            return fail(JSONObject.NULL, RpcError(PARSE_ERROR, "Parse error: ${e.message}"))
        } catch (_: StackOverflowError) {
            return fail(JSONObject.NULL, RpcError(PARSE_ERROR, "Parse error: nested too deeply"))
        }
        val id = message.opt("id")
        val validId = isValidId(id)
        val method = message.opt("method") as? String
        if (!validId || method == null || message.opt("jsonrpc") != "2.0") {
            return fail(if (validId) id ?: JSONObject.NULL else JSONObject.NULL, RpcError(INVALID_REQUEST, "Invalid request"))
        }
        if (method == "cap.call" && isCapability(message.optJSONObject("params")?.opt("id"))) run(slow) { answer(id, method, message) } else answer(id, method, message)
    }

    private fun answer(id: Any?, method: String, message: JSONObject) {
        val result = try {
            dispatch(method, message)
        } catch (t: Throwable) {
            if (t is VirtualMachineError && t !is StackOverflowError) throw t
            if (t !is RpcError && t !is BridgeError) Log.e("bridge_failed method=$method", t)
            if (id != null) fail(id, t)
            return
        }
        if (id != null) post(JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result))
    }

    private fun dispatch(method: String, message: JSONObject): Any {
        val params = if (message.isNull("params")) JSONObject() else message.optJSONObject("params")
            ?: throw RpcError(INVALID_PARAMS, "params must be an object")
        return when (method) {
            "ui.init" -> backend.init().also { result ->
                val environment = host.environment()
                environment.keys().forEach { result.put(it, environment.get(it)) }
            }
            "ui.toast" -> JSONObject.NULL.also { host.toast(params.string("key")) }
            "ui.pickPicture" -> JSONObject.NULL.also {
                val side = params.opt("side") as? Int ?: throw RpcError(INVALID_PARAMS, "side must be a number")
                host.pickPicture(side.coerceIn(1, MAX_PICTURE_SIDE))
            }
            "ui.restart" -> JSONObject.NULL.also { host.restart() }
            "cap.list" -> backend.list()
            "cap.call" -> {
                val input = params.opt("input") ?: JSONObject()
                backend.call(params.string("id"), input as? JSONObject ?: throw RpcError(INVALID_PARAMS, "input must be an object"))
            }
            else -> throw RpcError(METHOD_NOT_FOUND, "Unknown method: $method")
        }
    }

    private fun JSONObject.string(key: String): String =
        opt(key) as? String ?: throw RpcError(INVALID_PARAMS, "$key must be a string")

    private fun fail(id: Any, error: Throwable) {
        val body = JSONObject().put("message", error.message ?: error.toString())
        when (error) {
            is RpcError -> body.put("code", error.code)
            is BridgeError -> body.put("code", SERVER_ERROR).put("data", JSONObject().put("code", error.code))
            else -> body.put("code", SERVER_ERROR).put("data", JSONObject().put("code", "INTERNAL"))
        }
        post(JSONObject().put("jsonrpc", "2.0").put("id", id).put("error", body))
    }

    private fun post(message: JSONObject) {
        if (closed) return
        // JSON is a JavaScript expression except for the two line separators; "</" could end an inline script.
        val json = message.toString().replace("\u2028", "\\u2028").replace("\u2029", "\\u2029").replace("</", "<\\/")
        send("window.__nukeBridge.receive($json)")
    }

    internal companion object {
        private const val PARSE_ERROR = -32700
        private const val INVALID_REQUEST = -32600
        private const val METHOD_NOT_FOUND = -32601
        private const val INVALID_PARAMS = -32602
        private const val SERVER_ERROR = -32000

        /** Larger ones take long to cross the bridge as text. */
        private const val MAX_PICTURE_SIDE = 2048

        /** These messages are short; longer ones are not parsed twice. */
        private const val AT_ONCE_LIMIT = 200

        /** Management endpoints only touch what is on the device. */
        private fun isCapability(id: Any?) = id is String && !id.startsWith("module.") && !id.startsWith("app.")

        /** Android's JSON parser accepts NaN and 1e999, which its writer then rejects. */
        fun isValidId(id: Any?): Boolean =
            id == null || id == JSONObject.NULL || id is String || (id is Number && id.toDouble().isFinite())
    }
}
