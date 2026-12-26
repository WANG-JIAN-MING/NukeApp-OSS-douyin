package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostClass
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

    /** Draws the ring around the picture of an author with a new daily post. */
    object DrawDailyRing : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingStrings("tryPreload isLoading, do nothing", "ColorRingPresenter", "tryPreload") }
            usingStrings(" onSyncBind ")
        }
    })

    /** Sets up the author's picture, with a ring while the author is live. */
    object SetUpAvatar : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramCount = 0
            usingStrings("setupAvatarShareIcon：followStatus=", ",mPageType=", ",showLive=") // i18n-ignore: the host's own text
        }
    })

    /** The parent of what sets up the parts of a video's page; it knows the video. */
    object PartPresenter : HostClass("com.ss.android.ugc.aweme.feed.quick.presenter.FeedAsyncPresenter")
}
