package io.github.nuke.oss.capability.impl.network

import io.github.nuke.oss.host.reflect.HostProxy
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.NetworkQueries
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import org.json.JSONException
import org.json.JSONObject

/** There is no usable answer. If the request was [sent], the server may have acted all the same. */
internal class NetworkException(message: String, val sent: Boolean) : IOException(message)

/**
 * Requests that Douyin makes for the web pages inside it. It signs them and adds the account and the device, so nothing of
 * that is known here. Each blocks its thread for up to 15 seconds and is never repeated.
 */
internal class PageNetwork(private val queries: QueryResults, private val timeoutMs: Long = 15_000) {
    private sealed interface Answer {
        class Text(val status: Int?, val text: String?) : Answer
        class Failure(val error: Any?) : Answer
    }

    /** A GET without a [body], else a POST. [url] has its parameters already. */
    fun request(url: String, body: JSONObject?): JSONObject {
        val provider = provider()
        val method = queries.method(if (body == null) NetworkQueries.Get else NetworkQueries.Post)
        val answers = ArrayBlockingQueue<Answer>(1)
        val callback = HostProxy.create(method.parameterTypes[if (body == null) 2 else 4]) { event, arguments ->
            when (event.name) {
                "onSuccess" -> answers.offer(Answer.Text((arguments.getOrNull(2) as? Number)?.toInt(), arguments[0]?.toString()))
                "onFailed", "onParsingFailed" -> answers.offer(Answer.Failure(arguments.firstOrNull { it is Throwable }))
            }
            null
        }
        try {
            if (body == null) {
                call(method, null, url, HashMap<String, String>(), callback, provider, true, false, NO_LIMIT)
            } else {
                call(method, null, url, hashMapOf("Content-Type" to JSON), JSON, body, callback, provider, true, false, NO_LIMIT)
            }
        } catch (e: RuntimeException) {
            throw NetworkException("Douyin did not start the request: ${e.javaClass.name}", sent = true)
        }
        return read(answers)
    }

    /** A POST to one of the services that Douyin's own pages use, as [address] and [path]. */
    fun service(address: String, path: String, query: Map<String, String>, body: JSONObject): JSONObject {
        val provider = provider()
        val post = queries.method(NetworkQueries.ServicePost)
        val newRetrofit = queries.method(NetworkQueries.NewRetrofit)
        val retrofit = if (newRetrofit.declaringClass.isInstance(provider)) {
            call(newRetrofit, provider, address, hashMapOf("isCustomizedCookie" to false, "needAddCommonParams" to true))
        } else {
            Members.call(provider, "createRetrofit", address, false)
        }
        val api = Members.call(checkNotNull(retrofit) { "Douyin made no Retrofit" }, "create", post.declaringClass)
        val header = queries.constructor(NetworkQueries.NewHeader).apply { isAccessible = true }.newInstance("Content-Type", JSON)
        val content = queries.constructor(NetworkQueries.NewBody).apply { isAccessible = true }.newInstance(JSON, body.toString().toByteArray(), emptyArray<String>())
        val context = queries.clazz(NetworkQueries.RequestContext).getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        for (name in listOf("timeout_connect", "timeout_read", "timeout_write")) Members.set(context, name, timeoutMs)
        Members.set(context, "force_handle_response", false)
        val request = checkNotNull(call(post, api, true, NO_LIMIT, path, query, listOf(header), content, context)) { "Douyin made no request" }
        val answers = ArrayBlockingQueue<Answer>(1)
        val callback = HostProxy.create(queries.clazz(NetworkQueries.Callback)) { event, arguments ->
            when (event.name) {
                "onResponse" -> answers.offer(
                    try {
                        val response = arguments[1]!!
                        Answer.Text((Members.call(response, "code") as? Number)?.toInt(), Members.call(response, "body") as? String)
                    } catch (e: Exception) {
                        Answer.Failure(e)
                    },
                )
                "onFailure" -> answers.offer(Answer.Failure(arguments.getOrNull(1)))
            }
            null
        }
        try {
            Members.call(request, "enqueue", callback)
        } catch (e: RuntimeException) {
            throw NetworkException("Douyin did not start the request: ${e.javaClass.name}", sent = false)
        }
        try {
            return read(answers)
        } catch (e: NetworkException) {
            // It may still be on its way; the error that is thrown matters more than this one.
            runCatching { Members.callOrNull(request, "cancel") }
            throw e
        }
    }

    /** What Douyin adds to each request, such as the device. */
    fun commonParameters(): Map<*, *> = checkNotNull(Members.call(provider(), "getAPIParams") as? Map<*, *>) { "Douyin has no common parameters" }

    private fun read(answers: ArrayBlockingQueue<Answer>): JSONObject {
        val answer = answers.poll(timeoutMs, TimeUnit.MILLISECONDS) ?: throw NetworkException("No answer within $timeoutMs ms", sent = true)
        val (status, text) = when (answer) {
            is Answer.Failure -> throw NetworkException("The request failed: ${answer.error?.javaClass?.name}", sent = true)
            is Answer.Text -> answer.status to answer.text
        }
        if (status !in 200..299 || text == null) throw NetworkException("The server answered with status $status", sent = true)
        return try {
            JSONObject(text)
        } catch (_: JSONException) {
            throw NetworkException("The answer is no JSON object", sent = true)
        }
    }

    /** Douyin starts it with the first of its web pages. */
    val isStarted: Boolean get() = providerOrNull() != null

    private fun provider(): Any = providerOrNull() ?: throw NetworkException(NOT_STARTED, sent = false)

    private fun providerOrNull(): Any? = call(queries.method(NetworkQueries.Provider), queries.field(NetworkQueries.Runtime).apply { isAccessible = true }.get(null))

    private fun call(method: Method, owner: Any?, vararg arguments: Any?): Any? = try {
        method.apply { isAccessible = true }.invoke(owner, *arguments)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }

    companion object {
        const val NOT_STARTED = "Douyin's page network has not started; open a page such as the pet's in Douyin first"
        private const val JSON = "application/json"
        private const val NO_LIMIT = -1
    }
}
