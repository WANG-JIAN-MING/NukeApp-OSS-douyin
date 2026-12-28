package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup

@QueryGroup("gestures")
object GestureQueries {
    private const val PANEL = "com.ss.android.ugc.aweme.feed.panel.BaseListFragmentPanel"

    /** Likes the video that was tapped twice. The name is obfuscated, the types are not. */
    object DoubleTapLike : HostMethod(
        PANEL,
        "void *(android.view.MotionEvent, com.ss.android.ugc.aweme.feed.adapter.IFeedViewHolder, com.ss.android.ugc.aweme.feed.model.Aweme)",
    )

    /** Hears of every double tap on the list of videos, the video there, and what does things with it by a number and the video. */
    object DoubleTap : HostMethod(PANEL, "void *(android.view.MotionEvent)")
    object CurrentVideo : HostMethod(PANEL, "com.ss.android.ugc.aweme.feed.model.Aweme getCurrentAweme()")
    object VideoEvent : MethodQuery(version = 1, {
        matcher {
            declaredClass = PANEL
            returnType = "void"
            paramCount = 1
            usingEqStrings("handleVideoEvent")
        }
    })
}
