package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.ClassQuery
import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup

@QueryGroup("danmaku")
object DanmakuQueries {
    /** What the server and the user set for danmaku, and a method of what applies it. */
    object Settings : HostClass("com.ss.android.ugc.aweme.feed.danmaku.model.bean.ConfigContentBean")
    object ApplySettings : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramCount = 1
            usingEqStrings("danmaku_config_")
        }
    })

    /** One danmaku, and what a tap on it does; that gets the danmaku itself, or since Douyin 40.7.0 something that has it. */
    object Danmaku : ClassQuery(version = 1, { matcher { usingStrings("DanmakuStruct(danmakuId=") } })
    object TapDanmaku : MethodQuery(version = 1, {
        matcher { usingEqStrings("danmaku_inter_impression", "喜欢", "删除") } // i18n-ignore: the host's own text
    })

    /** The bubble that opens then. */
    object Popover : HostClass("com.bytedance.dux.popover.DuxPopover")

    /** How a danmaku looks; it prints its colour. */
    object Style : ClassQuery(version = 1, { matcher { usingStrings("DDanmakuConfig(alpha=", ", textColor=") } })
}
