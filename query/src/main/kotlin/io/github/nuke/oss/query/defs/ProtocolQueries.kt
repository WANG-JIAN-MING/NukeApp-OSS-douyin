package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup
import java.lang.reflect.Modifier

/** The path of a raw request through Douyin's IM SDK (docs/08 section 4). */
@QueryGroup("protocol")
object ProtocolQueries {
    const val RESPONSE = "com.bytedance.im.core.proto.Response"
    const val REQUEST = "com.bytedance.im.core.proto.Request"
    private const val BODY = "com.bytedance.im.core.proto.RequestBody"
    private const val CONTEXT = "com.bytedance.im.core.mi.IMSdkContext"

    object SdkContext : HostMethod("com.bytedance.im.core.mi.IMSdkClient", "$CONTEXT *()")

    object BuildBody : HostMethod("$BODY\$Builder", "$BODY *()")

    /** Gives a request to the server's queue. Its class is the abstract handler of all requests. */
    object Dispatch : MethodQuery(version = 1, {
        matcher {
            modifiers(Modifier.PUBLIC or Modifier.FINAL)
            returnType = "long"
            paramTypes("int", BODY, "java.lang.Object[]")
            usingEqStrings("IMBaseHandler-sendRequest")
        }
    })

    /** The path of a command; throws for one that Douyin does not know. */
    object CommandRoute : MethodQuery(version = 1, {
        matcher {
            modifiers(Modifier.STATIC)
            returnType = "java.lang.String"
            paramTypes(CONTEXT, "int")
            usingEqStrings("cmd not find!")
        }
    })
}
