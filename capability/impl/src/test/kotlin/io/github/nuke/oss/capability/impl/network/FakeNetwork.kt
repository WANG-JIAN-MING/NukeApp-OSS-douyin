package io.github.nuke.oss.capability.impl.network

import io.github.nuke.oss.capability.impl.methodOf
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.NetworkQueries
import org.json.JSONObject

/**
 * Douyin's page network. [answer] gets each path and body and gives a JSON text, an Int as bad status, a Throwable that
 * the request fails with, or null for no answer at all.
 */
@Suppress("unused", "UNUSED_PARAMETER") // Read by name.
class FakeNetwork(var answer: (path: String, body: JSONObject?) -> Any?) {
    val requests = mutableListOf<Pair<String, JSONObject?>>()
    val headers = mutableListOf<Any?>()
    var started = true
    var newRetrofit = true
    var startFails = false
    var cancelled = 0

    init {
        current = this
    }

    val queries: Map<out Query, Any> = mapOf(
        NetworkQueries.Runtime to Runtime::class.java.getDeclaredField("INSTANCE"),
        NetworkQueries.Provider to methodOf(Runtime::class.java, "getHostNetworkDepend"),
        NetworkQueries.Get to methodOf(Requests::class.java, "get"),
        NetworkQueries.Post to methodOf(Requests::class.java, "post"),
        NetworkQueries.ServicePost to methodOf(Api::class.java, "doPostForString"),
        NetworkQueries.NewRetrofit to methodOf(NewProvider::class.java, "make"),
        NetworkQueries.NewHeader to Header::class.java.declaredConstructors.single(),
        NetworkQueries.NewBody to Body::class.java.declaredConstructors.single(),
        NetworkQueries.RequestContext to Context::class.java,
        NetworkQueries.Callback to Callback::class.java,
    )

    private fun ask(address: String, body: JSONObject?): Any? {
        requests += address to body
        return answer(address, body)
    }

    interface Response {
        fun onSuccess(body: String?, headers: Map<String, String>?, status: Int?)
        fun onFailed(code: Int?, message: String?, error: Throwable?)
        fun onParsingFailed(body: String?, headers: Map<String, String>?, status: Int?, error: Throwable): Unit?
    }

    interface Provider {
        fun getAPIParams(): Map<String, Any?> = mapOf("device_id" to "77")
    }

    interface NewProvider : Provider {
        fun make(address: String, options: Map<String, Any?>): Retrofit
    }

    class Old : Provider {
        fun createRetrofit(address: String, common: Boolean) = Retrofit(address)
    }

    class New : NewProvider {
        override fun make(address: String, options: Map<String, Any?>) = Retrofit(address)
    }

    class Runtime private constructor() {
        fun getHostNetworkDepend(): Provider? = if (!current.started) null else if (current.newRetrofit) New() else Old()

        companion object {
            @JvmField val INSTANCE = Runtime()
        }
    }

    object Requests {
        @JvmStatic fun get(url: String, headers: Map<String, String>, callback: Response, provider: Provider, a: Boolean, b: Boolean, limit: Int) = run(url, null, callback)

        @JvmStatic fun post(
            url: String, headers: Map<String, String>, type: String, body: JSONObject, callback: Response, provider: Provider, a: Boolean, b: Boolean, limit: Int,
        ) = run(url, body, callback)

        private fun run(url: String, body: JSONObject?, callback: Response) {
            check(!current.startFails) { "no request" }
            when (val answer = current.ask(url, body)) {
                is String -> callback.onSuccess(answer, null, 200)
                is Int -> callback.onSuccess("{}", null, answer)
                is IllegalArgumentException -> callback.onParsingFailed("", null, 200, answer)
                is Throwable -> callback.onFailed(0, null, answer)
            }
        }
    }

    class Retrofit(private val address: String) {
        fun create(type: Class<*>): Any = object : Api {
            override fun doPostForString(
                common: Boolean, limit: Int, path: String, query: Map<String, String>, headers: List<Any?>, body: Body, context: Any,
            ) = Request("$address$path?${query.entries.joinToString("&")}", headers, body, context as Context)
        }
    }

    interface Api {
        fun doPostForString(common: Boolean, limit: Int, path: String, query: Map<String, String>, headers: List<Any?>, body: Body, context: Any): Request
    }

    data class Header(val name: String, val value: String)
    class Body(val type: String, val bytes: ByteArray, val names: Array<String>)
    open class BaseContext {
        @JvmField var timeout_connect = 0L
        @JvmField var timeout_read = 0L
        @JvmField var timeout_write = 0L
    }

    class Context : BaseContext() {
        @JvmField var force_handle_response = true
    }

    class HttpResponse(private val status: Int, private val text: String?) {
        fun code() = status
        fun body() = text
    }

    interface Callback {
        fun onResponse(request: Request, response: HttpResponse)
        fun onFailure(request: Request, error: Throwable)
    }

    class Request(private val address: String, private val headers: List<Any?>, private val body: Body, private val context: Context) {
        fun enqueue(callback: Callback) {
            check(!current.startFails) { "no request" }
            check(context.timeout_read > 0 && !context.force_handle_response)
            current.headers.addAll(headers)
            when (val answer = current.ask(address, JSONObject(String(body.bytes)))) {
                is String -> callback.onResponse(this, HttpResponse(200, answer))
                is Int -> callback.onResponse(this, HttpResponse(answer, "{}"))
                is Throwable -> callback.onFailure(this, answer)
            }
        }

        fun cancel() {
            current.cancelled++
        }
    }

    private companion object {
        lateinit var current: FakeNetwork
    }
}
