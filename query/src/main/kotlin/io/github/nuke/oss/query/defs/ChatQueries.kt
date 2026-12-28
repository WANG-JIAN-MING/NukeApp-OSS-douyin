package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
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

    /**
     * Gives the row of emojis above the keyboard its items. Newer versions name a size in it; the older ones call it
     * initAdapter, and that name may be there in both.
     */
    object FillQuickEmojis : MethodsQuery(version = 1, count = 1..2, find = {
        matcher {
            addAnyOf {
                declaredClass { usingStrings("normal", "role") }
                usingEqStrings("big")
            }
            addAnyOf {
                declaredClass { usingEqStrings("hideWithOwnTransition withAnimation:") }
                name = "initAdapter"
            }
        }
    })

    /** A method of the row of friends above the list of chats. */
    object FriendRow : MethodQuery(version = 1, {
        matcher { usingStrings("add_payload StoryCoverPayload pos=", "add_payload LowerRightPayload pos=", "add_payload ColorRingPayload pos=") }
    })

    /** An emoji of the chat, and the server's list of them, by what they print. */
    object Emoji : MethodQuery(version = 1, { matcher { usingStrings("OnlineSmallEmoji={uri=", ", displayName=") } })
    object EmojiList : MethodQuery(version = 1, { matcher { usingStrings("OnlineSmallEmojiResInfo{md5=", ", resDirPath=") } })

    /** A method of what plays an effect when a message has a certain word. */
    object Effects : MethodQuery(version = 1, { matcher { usingStrings("onAnimateRejectEvent notify onAnimateRejectEvent", "onAnimateRejectEvent") } })

    /** Whether a message that may be seen once was seen, and what remembers that. */
    object IsViewedOnce : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingStrings("a:once_group_msg_can_show") }
            usingStrings("s:once_view_done")
        }
    })
    object MarkViewedOnce : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingEqStrings("setLocalUserRead false when no read") }
            usingEqStrings("msgId = ")
        }
    })

    /** A method of the class that asks the server for red packets, by the request that it refuses. */
    object RedPacketApi : MethodQuery(version = 1, { matcher { usingStrings("RedPacketApi request params invalid, request=") } })

    object MessageExtras : HostMethod(MessageQueries.MESSAGE, "java.util.Map getExt()")
    object MessageIsOwn : HostMethod(MessageQueries.MESSAGE, "boolean isSelf()")

    /** Shows the days of a streak in the list of chats; the second argument is the chat, the third what it shows. */
    object ShowStreak : MethodQuery(version = 1, {
        searchPackages("com.ss.android.ugc.aweme.im.streak.core.ui")
        matcher {
            paramCount = 3
            usingStrings("single_session_cell")
        }
    })
}
