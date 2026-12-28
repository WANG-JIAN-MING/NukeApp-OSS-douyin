package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup

/** What Douyin does for a tap that the user may want to be asked about first. */
@QueryGroup("confirm")
object ConfirmQueries {
    /** Follows the author of a video by the user id. */
    object Follow : MethodQuery(version = 1, {
        matcher {
            paramTypes("java.lang.String")
            usingStrings(
                "无网络，操作失败", // i18n-ignore: the host's own text
                "feed_internal_event", "follow_from_type_pre", "follow",
            )
        }
    })

    /** The listener of the button to like a video. */
    object Like : MethodQuery(version = 1, {
        matcher {
            declaredClass {
                addMethod {
                    usingEqStrings(
                        "无网络，操作失败", "当前无网络，暂不可用", // i18n-ignore: the host's own text
                        "click_like", "offline_mode", "homepage_fresh",
                    )
                }
            }
            name = "onClick"
            returnType = "void"
            paramTypes("android.view.View")
        }
    })

    /** Opens the daily of a friend from the ring around the avatar; the presenter's other method with this text takes nothing. */
    object OpenDaily : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingEqStrings("tryPreload isLoading, do nothing") }
            returnType = "void"
            paramCount(1, 2)
            usingEqStrings("animation_type")
        }
    })

    /** Opens the live room instead of the profile when the author is live. The third parameter is the video. */
    object OpenLiveFromAvatar : MethodQuery(version = 1, {
        matcher {
            usingStrings(
                "不在直播", // i18n-ignore: the host's own text
                "FeedLiveAvatarPresenter_", "interceptTurnProfile",
            )
        }
    })

    /** Its pause callback has the same texts, but no parameters. */
    object OpenLiveFromCover : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramCount(1, 64)
            usingStrings("LivePluginEnterGuideHandler_", "isClickWhenPluginInstall")
        }
    })

    object OpenFullScreen : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            usingStrings("click_landscape_mode_entrance", "app_rotate_status_source")
        }
    })

    object OpenTopic : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            usingStrings("entrance_video_title_entity", "extra_challenge_is_hashtag", "challenge_click")
        }
    })

    object OpenSearch : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            usingStrings("SearchPageLauncher", "search_entrance_style", "homepage_author_id", "launch failed")
        }
    })

    /** Likes a comment: in the new list of comments, in the old one, or in one that is older still. */
    object LikeComment : MethodQuery(version = 1, {
        searchPackages("com.douyin.kmp.comment.comment.commentpanellist.cell.interactive.diggbury")
        matcher {
            returnType = "void"
            usingEqStrings("enterFrom", "cid", "isKmp", " : ")
        }
    })
    object LikeCommentInOldList : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramCount = 2
            usingEqStrings("like", "click_poi_comment_like")
        }
    })
    object LikeCommentInOldestList : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingEqStrings("comment_mgt_people", "previous_choice") }
            returnType = "void"
            paramCount = 2
            usingEqStrings("like")
        }
    })

    /** Adds a video to the favourites. */
    object Collect : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramTypes("kotlin.jvm.functions.Function1", "kotlin.jvm.functions.Function2")
            usingStrings("clickView", "checker.checkAllow ")
        }
    })
}
