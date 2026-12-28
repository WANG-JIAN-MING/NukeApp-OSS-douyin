package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup
import org.luckypray.dexkit.result.MethodData

/** The menu of a voice message. */
@QueryGroup("voice")
object VoiceQueries {
    private const val CONTENT = "com.ss.android.ugc.aweme.im.sdk.chat.model.BaseContent"
    private const val GSON = "com.ss.android.ugc.aweme.im.sdk.utils.GsonUtil"

    /** What a message has in it. */
    object Content : HostClass(CONTENT)

    /** Makes the menu of a message. The last argument tells what the message allows, and what is returned does so too. */
    object NewMenu : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingEqStrings("message_menu_star_shop_config") }
            paramCount = 5
            paramTypes("android.content.Context", "com.ss.android.ugc.aweme.im.sdk.chat.SessionInfo", MessageQueries.MESSAGE, CONTENT, null)
        }
    })

    /** Whether media can be forwarded. The same question for several messages at once also looks at their kinds. */
    object MediaGate : MethodQuery(version = 1, {
        matcher {
            returnType = "boolean"
            paramCount = 0
            addInvoke { usingEqStrings("a:disable_forward") }
        }
    }) {
        override fun accepts(method: MethodData) = method.invokes.none { it.name == "getMsgType" }
    }

    /** The same question in the interface that [NewMenu] takes. */
    @DependsOn(NewMenu::class, MediaGate::class)
    object MayForward : MethodQuery(version = 1, { context ->
        matcher {
            declaredClass = context.returnTypeOf(NewMenu)
            name = context.descriptor(MediaGate).substringAfter("->").substringBefore('(')
            returnType = "boolean"
            paramCount = 0
        }
    })

    /** What a tap on "forward" does, in a chat and in a thread of one, whose class extends the other. */
    object Forward : MethodQuery(version = 1, {
        matcher {
            declaredClass { superClass = "java.lang.Object" }
            returnType = "void"
            paramTypes("android.view.View")
            usingEqStrings("DefaultLongClickHandler_onClickShare")
        }
    })

    @DependsOn(Forward::class)
    object ForwardInThread : MethodQuery(version = 1, { context ->
        matcher {
            declaredClass { superClass = context.ownerOf(Forward) }
            returnType = "void"
            paramTypes("android.view.View")
            usingEqStrings("DefaultLongClickHandler_onClickShare")
        }
    })

    object ToJson : HostMethod(GSON, "String toJson(Object)")
    object FromJson : HostMethod(GSON, "* fromJson(String, Class)")
}
