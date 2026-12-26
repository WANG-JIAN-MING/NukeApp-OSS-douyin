package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostField
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.runtime.annotation.QueryGroup

/** Douyin's own network, as the web pages inside it use it: it signs requests and knows the account. */
@QueryGroup("network")
object NetworkQueries {
    private const val RUNTIME = "com.bytedance.sdk.xbridge.cn.runtime"
    private const val REQUESTS = "$RUNTIME.utils.XBridgeAPIRequestUtils"
    private const val CALLBACK = "$RUNTIME.utils.IResponseCallback"
    private const val PROVIDER = "$RUNTIME.depend.IHostNetworkDepend"

    object Runtime : HostField("$RUNTIME.depend.XBaseRuntime", "static * INSTANCE")

    /** Null until Douyin has shown one of its web pages. */
    object Provider : HostMethod("$RUNTIME.depend.XBaseRuntime", "$PROVIDER getHostNetworkDepend()")

    /** Address, headers, callback, provider, two flags and a limit. */
    object Get : HostMethod(REQUESTS, "static void *(String, java.util.Map, $CALLBACK, $PROVIDER, boolean, boolean, int)")

    /** Address, headers, type, body, callback, provider, two flags and a limit. */
    object Post : HostMethod(REQUESTS, "static void *(String, java.util.Map, String, org.json.JSONObject, $CALLBACK, $PROVIDER, boolean, boolean, int)")

    /** The Retrofit service of the pages: whether to add common parameters, limit, path, query, headers, body and context. */
    object ServicePost : HostMethod(
        "$RUNTIME.api.IHostNetworkRuntimeApi",
        "* doPostForString(boolean, int, String, java.util.Map, java.util.List, com.bytedance.retrofit2.mime.TypedOutput, Object)",
    )

    /** Makes a Retrofit for an address; only newer providers have it. */
    object NewRetrofit : HostMethod("$RUNTIME.depend.IHostNetworkDependV2", "* *(String, java.util.Map)")
    object NewHeader : HostMethod("com.bytedance.retrofit2.client.Header", "<init>(String, String)")

    /** Type, content and names. */
    object NewBody : HostMethod("com.bytedance.retrofit2.mime.TypedByteArray", "<init>(*, *, *)")
    object RequestContext : HostClass("com.bytedance.ttnet.http.RequestContext")
    object Callback : HostClass("com.bytedance.retrofit2.Callback")
}
