package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.ClassQuery
import io.github.nuke.oss.query.FieldQuery
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup
import java.lang.reflect.Modifier

/** Sending and receiving chat messages the way Douyin's own chat does. */
@QueryGroup("messages")
object MessageQueries {
    const val MESSAGE = "com.bytedance.im.core.model.Message"
    const val CONVERSATION = "com.bytedance.im.core.model.Conversation"
    const val ERROR = "com.bytedance.im.core.model.IMError"
    private const val CONTENT = "com.bytedance.ies.im.core.api.model.PlatformBaseContent"
    private const val TEXT = "com.ss.android.ugc.aweme.im.sdk.chat.model.TextContent"
    private const val SEND_LOG = "MessageSender_sendMessage"

    /** Sends one message; made from a Map, then given the content and the receiver. */
    object Sender : ClassQuery(version = 1, {
        matcher {
            methods {
                add { name = "<init>"; paramTypes("java.util.Map") }
                add { paramTypes(CONTENT) }
                add { returnType = "void"; invokeMethods { add { usingEqStrings(SEND_LOG) } } }
            }
        }
    })

    @DependsOn(Sender::class)
    object NewSender : MethodQuery(version = 1, { context ->
        val sender = context.className(Sender)
        matcher { modifiers(Modifier.STATIC); returnType = sender; paramTypes("java.util.Map") }
    })

    @DependsOn(Sender::class)
    object SetContent : MethodQuery(version = 1, { context ->
        val sender = context.className(Sender)
        matcher { declaredClass = sender; returnType = sender; paramTypes(CONTENT) }
    })

    /** Takes the user id. */
    @DependsOn(Sender::class)
    object SetUser : MethodQuery(version = 1, { context ->
        val sender = context.className(Sender)
        matcher { declaredClass = sender; returnType = sender; paramTypes("java.lang.String") }
    })

    /** Takes a listener that hears of failures. The other method with one listener only puts a message into the database. */
    @DependsOn(Sender::class)
    object Send : MethodQuery(version = 1, { context ->
        matcher {
            declaredClass = context.className(Sender)
            returnType = "void"
            paramCount = 1
            invokeMethods { add { usingEqStrings(SEND_LOG) } }
            params { add { type { modifiers(Modifier.INTERFACE); methods { add { paramTypes(CONVERSATION, MESSAGE, ERROR) } } } } }
        }
    })

    object SendTask : ClassQuery(version = 1, { matcher { usingEqStrings("MessageTask{", "onConversationReady: ") } })

    /** The sender's task. */
    @DependsOn(Sender::class, SendTask::class)
    object SenderTask : FieldQuery(version = 1, { context -> matcher { declaredClass = context.className(Sender); type = context.className(SendTask) } })

    /** The conversation id in the task, for groups. */
    @DependsOn(SendTask::class)
    object TaskConversation : FieldQuery(version = 1, { context -> matcher { declaredClass = context.className(SendTask); type = "java.lang.String" } })

    object NewText : HostMethod(TEXT, "static $TEXT *(String)")

    /** Turns a message from the server, its third argument, into a Message; every one that arrives or is fetched passes here. */
    object Incoming : MethodQuery(version = 1, { matcher { usingStrings("s:basic_ext_info", "orderIndex fix before:", "ConvertUtils.convert") } })
}
