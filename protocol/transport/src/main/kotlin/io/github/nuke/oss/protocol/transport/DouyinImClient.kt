package io.github.nuke.oss.protocol.transport

import io.github.nuke.oss.host.dex.HostSubclass
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.host.service.HostServices
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.ProtocolQueries
import java.lang.reflect.Field
import java.lang.reflect.InvocationHandler
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicBoolean

/** Makes an instance of the subclass of Douyin's request handler; tests have no DEX. */
typealias HandlerFactory = (handler: InvocationHandler, arguments: Array<Any?>) -> Any

/**
 * Sends a request the way Douyin's own handlers do: with a subclass of the abstract request handler. Nothing is hooked, and
 * Douyin's own requests do not pass here. Needs the queries in ProtocolQueries.
 */
class DouyinImClient(
    private val queries: QueryResults, private val host: HostServices, private val factory: ((Shape) -> HandlerFactory)? = null,
) : ImClient {
    /** The abstract request handler and the context that it hands to its two abstract methods. */
    class Shape(dispatch: Method, contextType: Class<*>) {
        val type: Class<*> = dispatch.declaringClass
        private val abstracts = type.declaredMethods.filter { Modifier.isAbstract(it.modifiers) }

        /** Told that the request is over; its second argument is to be run afterwards. */
        val handle: Method = abstracts.single { it.returnType == Void.TYPE && it.parameterCount == 2 }

        /** Asked whether the answer is a success. */
        val check: Method = abstracts.single { it.returnType == Boolean::class.javaPrimitiveType && it.parameterCount == 1 }
        val parameters: List<Class<*>> = type.declaredConstructors
            .single { it.parameterCount == 3 && it.parameterTypes[0] == Int::class.javaPrimitiveType && it.parameterTypes[1] == contextType }.parameterTypes.toList()
        val listener: Class<*> = parameters[2].also { require(it.isInterface) }
        val response: Field
        val request: Field

        init {
            val context = check.parameterTypes.single()
            require(handle.parameterTypes[0] == context && Runnable::class.java.isAssignableFrom(handle.parameterTypes[1])) { "Unexpected callbacks" }
            fun field(type: String) = context.declaredFields.single { it.type.name == type }.apply { isAccessible = true }
            response = field(ProtocolQueries.RESPONSE)
            request = field(ProtocolQueries.REQUEST)
        }
    }

    private val sdkContext by lazy { queries.method(ProtocolQueries.SdkContext) }
    private val shape by lazy { Shape(queries.method(ProtocolQueries.Dispatch), sdkContext.returnType) }
    private val handlers: HandlerFactory by lazy {
        val shape = shape
        factory?.invoke(shape) ?: HostSubclass(shape.type, shape.parameters, listOf(shape.handle, shape.check)).let { made ->
            { handler, arguments -> made.newInstance(handler, *arguments) }
        }
    }

    override fun send(request: ImRequest, callback: (ImResult) -> Unit) {
        val answered = AtomicBoolean()
        val answer = { result: ImResult -> if (answered.compareAndSet(false, true)) callback(result) }
        val im = host.im() ?: return answer(ImResult.Failed(ImFailure.NOT_READY, "Nobody is logged in to Douyin's messages"))
        val context = checkNotNull(call(sdkContext, im.client)) { "The IM SDK has no context" }
        val route = try {
            call(queries.method(ProtocolQueries.CommandRoute), null, context, request.cmd) as? String
        } catch (_: RuntimeException) {
            // This is how the SDK says that it does not know the command.
            null
        }
        if (route.isNullOrBlank()) return answer(ImResult.Failed(ImFailure.UNSUPPORTED, "Douyin has no route for command ${request.cmd}"))
        val body = body(request.body)
        val listener = Proxy.newProxyInstance(shape.listener.classLoader, arrayOf(shape.listener)) { proxy, method, args ->
            when (method.name) {
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args[0]
                "toString" -> "NukeImListener"
                else -> null.also { answer(refusal(method.name, args?.firstOrNull())) }
            }
        }
        val handler = handlers({ _, method, args -> if (method == shape.check) isSuccess(args[0]) else null.also { finished(request, args, answer) } }, arrayOf(request.cmd, context, listener))
        call(queries.method(ProtocolQueries.Dispatch), handler, request.inboxType, body, emptyArray<Any>())
    }

    private fun refusal(callback: String, error: Any?): ImResult = try {
        val code = error?.takeIf { callback == "onFailure" }?.let { Members.callOrNull(it, "getCode") as? Int }
        ImResult.Failed(ImFailure.HOST_ERROR, "Douyin's IM SDK could not deliver the request", code)
    } catch (_: Exception) {
        ImResult.Failed(ImFailure.HOST_ERROR, "Douyin's IM SDK could not deliver the request")
    }

    /** Runs inside Douyin, so nothing may be thrown. */
    private fun isSuccess(context: Any?): Boolean = try {
        shape.response.get(context)?.let { Members.fieldOrNull(it, "status_code") } == 0
    } catch (_: Exception) {
        false
    }

    private fun finished(request: ImRequest, args: Array<Any?>, answer: (ImResult) -> Unit) {
        try {
            answer(
                try {
                    read(request, args[0])
                } catch (e: Exception) {
                    ImResult.Failed(ImFailure.MALFORMED, "The answer cannot be read: ${e.javaClass.name}")
                },
            )
        } finally {
            (args[1] as? Runnable)?.run()
        }
    }

    private fun read(request: ImRequest, context: Any?): ImResult {
        val response = shape.response.get(context) ?: return ImResult.Failed(ImFailure.HOST_ERROR, "Douyin ended the request without an answer")
        val sent = shape.request.get(context)?.let { Members.fieldOrNull(it, SEQUENCE) }
        if (sent == null || sent != Members.fieldOrNull(response, SEQUENCE) || Members.fieldOrNull(response, "cmd") != request.cmd) {
            return ImResult.Failed(ImFailure.MALFORMED, "The answer belongs to another request")
        }
        return ImResult.Ok(Members.fieldOrNull(response, "status_code") as? Int, Members.call(response, "encode") as ByteArray)
    }

    /** Douyin's RequestBody whose content is exactly [bytes]: all of it goes to the fields that Wire does not know. */
    private fun body(bytes: ByteArray): Any {
        val build = queries.method(ProtocolQueries.BuildBody)
        val builder = build.declaringClass.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        val add = generateSequence<Class<*>>(builder.javaClass) { it.superclass }.flatMap { it.declaredMethods.asSequence() }
            .first { it.name == "addUnknownFields" && it.parameterCount == 1 && !it.isBridge }
        val content = add.parameterTypes[0].getDeclaredConstructor(ByteArray::class.java).apply { isAccessible = true }.newInstance(bytes.copyOf())
        call(add, builder, content)
        val body = checkNotNull(call(build, builder)) { "Douyin made no request body" }
        check((Members.call(body, "encode") as ByteArray).contentEquals(bytes)) { "Douyin changed the request body" }
        return body
    }

    private fun call(method: Method, owner: Any?, vararg arguments: Any?): Any? = try {
        method.apply { isAccessible = true }.invoke(owner, *arguments)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }

    private companion object {
        const val SEQUENCE = "sequence_id"
    }
}
