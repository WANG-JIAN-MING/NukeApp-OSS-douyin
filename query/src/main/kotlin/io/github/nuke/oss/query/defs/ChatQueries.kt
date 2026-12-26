package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup
import java.lang.reflect.Modifier

/** The chat page and what it tells the server. */
@QueryGroup("chat")
object ChatQueries {
    object Conversation : HostClass(MessageQueries.CONVERSATION)

    /** The number of messages that can be forwarded at once. */
    object ForwardLimit : MethodQuery(version = 1, {
        matcher {
            declaredClass { annotatedWith("im_forward_message_optimize", element = "value") }
            returnType = "int"
            paramCount = 3
        }
    })

    /** The name of the action "forward", in the class of that action. */
    object ForwardName : MethodQuery(version = 1, {
        matcher {
            modifiers(Modifier.PUBLIC or Modifier.FINAL)
            returnType = "java.lang.String"
            paramCount = 0
            usingEqStrings("forward")
        }
    })

    /** Whether the action is offered for a message, in each of its forms. */
    @DependsOn(ForwardName::class)
    object CanForward : MethodsQuery(version = 1, count = 1..8, find = { context ->
        matcher { declaredClass = context.ownerOf(ForwardName); returnType = "boolean" }
    })

    /** Tells the server that the user is typing. */
    object SendTyping : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            usingEqStrings("checkAndRefreshTypingStatus time = ")
        }
    })

    /** Two steps on the way to tell the server how far a conversation was read. */
    object MarkRead : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramCount = 1
            usingStrings("MarkConversationReadHandler doMark lastReadIndex = ")
        }
    })
    object SendRead : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramCount = 2
            usingStrings("MarkConversationReadHandler doRequest local:")
        }
    })
}
