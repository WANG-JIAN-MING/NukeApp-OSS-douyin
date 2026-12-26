package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup
import org.luckypray.dexkit.query.enums.UsingType

/** The page around one video. */
@QueryGroup("video")
object VideoQueries {
    /** Whether the text of a post with pictures may be copied. */
    object CanCopyCaption : MethodQuery(version = 1, {
        matcher {
            declaredClass = "com.bytedance.ies.ugc.aweme.photos.detail.flow.card.photos.extras.caption.CaptionSelectionPopupPresenter"
            returnType = "boolean"
            paramCount = 0
            usingFields {
                add {
                    field {
                        declaredClass = "com.ss.android.ugc.aweme.feed.model.VideoControl"
                        name = "textCopyType"
                    }
                    usingType = UsingType.Read
                }
            }
        }
    })

    /** Draws the button below the author's picture by whether the user follows the author; 0 is no. */
    object ShowFollow : MethodQuery(version = 1, {
        matcher {
            declaredClass = "com.ss.android.ugc.aweme.feed.quick.presenter.FeedAvatarPresenter"
            returnType = "void"
            paramTypes("int", "boolean")
            usingStrings("updateFollowView")
        }
    })
}
