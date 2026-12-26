package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.runtime.annotation.QueryGroup

@QueryGroup("gestures")
object GestureQueries {
    /** Likes the video that was tapped twice. The name is obfuscated, the types are not. */
    object DoubleTapLike : HostMethod(
        "com.ss.android.ugc.aweme.feed.panel.BaseListFragmentPanel",
        "void *(android.view.MotionEvent, com.ss.android.ugc.aweme.feed.adapter.IFeedViewHolder, com.ss.android.ugc.aweme.feed.model.Aweme)",
    )
}
