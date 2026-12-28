package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.ClassQuery
import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup
import java.lang.reflect.Modifier

/**
 * The comments of a video. Douyin has an older and a newer screen for them and chooses one by an experiment; "old" and "new" name
 * them here, and what stands in both is looked for in both.
 */
@QueryGroup("comments")
object CommentQueries {
    private const val COMMENT = "com.ss.android.ugc.aweme.comment.model.Comment"

    object Comment : HostClass(COMMENT)

    /** One page of them, as the server gives it. */
    object Page : HostClass("com.ss.android.ugc.aweme.comment.model.CommentItemList")

    /** Take a page or the replies to a comment, in the old and the new screen. */
    object PagesLoaded : MethodsQuery(version = 1, count = 1..8, find = {
        matcher {
            addAnyOf {
                paramCount = 2
                usingStrings("CommentFetchModel new data is empty", "isNewDataEmpty", "CommentFetchModel CommentItemList response in handle data")
            }
            addAnyOf {
                paramCount = 2
                usingStrings("CommentFetchModel new data is empty ", "commentlog_panel_show_list")
            }
            addAnyOf { usingStrings("#addCommentForComment#: requestType=", ", dataSize=", "CommentListDataSource") }
            addAnyOf { usingStrings("Reply list response is null. cid=", "#fetchReplyList#: cursor=", ", resultSize=") }
        }
    })

    /** The place of whoever wrote the comment. */
    object Place : MethodQuery(version = 1, {
        matcher {
            declaredClass = COMMENT
            returnType = "java.lang.String"
            paramCount = 0
            usingFields { add { field { annotatedWith("ip_label") } } }
        }
    })

    /** All that ask for it; each part of both screens does so for itself. */
    @DependsOn(Place::class)
    object PlaceReaders : MethodsQuery(version = 1, count = 1..64, find = { context ->
        matcher { addInvoke(context.descriptor(Place)) }
    })

    /** Opens the keyboard when a video has no comments: the old screen by their number, the new one by a request that tells why. */
    object OpenKeyboardOld : MethodsQuery(version = 1, count = 1..4, find = {
        matcher {
            returnType = "void"
            usingEqStrings("zero_enter_comment_board", "discussion_forum", "hotspot_discussion")
        }
    })
    object OpenKeyboardNew : MethodsQuery(version = 1, count = 1..4, find = {
        matcher {
            declaredClass { usingEqStrings("zero_enter_comment_board") }
            returnType = "void"
            usingEqStrings("click_emoji_icon", "click_text_bar")
        }
    })

    /** Which buttons a comment has in the new screen, and the list of the old one. */
    object Buttons : ClassQuery(version = 1, { matcher { usingStrings("KCmtCellInteractiveButtonsUiState") } })
    object ListAdapter : ClassQuery(version = 1, { matcher { usingEqStrings("showFooter: false", "showFooter: true") } })

    /** Makes the menu of a comment, and the view that this menu and that of a video have. */
    object Menu : MethodQuery(version = 1, { matcher { usingStrings("Comment long click panel show: {", "CommentLongPressItemProvider") } })
    object MenuView : HostClass("com.ss.android.ugc.aweme.feed.ui.masklayer2.layout.FixGentleFlingNestedScrollView")

    /** The entry in that menu which copies the text. */
    object CopyEntry : ClassQuery(version = 1, {
        matcher { usingStrings("bpea-clipboard_for_comment_copy", "BPEAException: code=", "support_read_clipboard") }
    })

    /** Shows what others searched for. */
    object ShowSearches : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramCount = 3
            usingStrings("tag_comment_rs_container_view", "tag_comment_rs_view", "comment_related_search")
        }
    })

    /** Writes a time in ms, its only long, as one that is some time ago. */
    object TimeAgo : MethodQuery(version = 1, {
        matcher {
            returnType = "java.lang.String"
            paramCount = 3
            usingEqStrings("分钟前", "刚刚", "小时前", "昨天", "天前") // i18n-ignore: the host's own text
        }
    })

    /** Whether the panel of the comments has a tab. */
    object HasTab : MethodQuery(version = 1, {
        matcher {
            declaredClass { addMethod { usingStrings("CommentListPageFragment ", "ViewPager.scrollX: ", "mFragmentLists.size: ") } }
            returnType = "boolean"
            paramTypes("com.ss.android.ugc.aweme.page.api.IPage")
        }
    })

    /** The Fragment with the list. */
    object ListPage : ClassQuery(version = 1, {
        matcher { addMethod { usingStrings("CommentListPageFragment: resetPageParam() => differentAweme = ", "search_show_comment_style") } }
    })

    /** Hears that the panel opened or closed. */
    object PanelChanged : HostMethod("com.ss.android.ugc.aweme.feed.quick.presenter.FeedCommentPresenter", "void onCommentDialogEvent(*)")

    /** Sends what its first argument says; the server's answer has the comment then. */
    object Send : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            usingStrings("comment_at_when_publish", "comment_replay_non_author", "comment_replay_author", "PUBLISH_COMMENT")
        }
    })
    object Sent : MethodQuery(version = 1, {
        matcher {
            paramCount = 2
            usingStrings("publish onSuccess", "comment_board")
        }
    })

    /** Marks a part of a text as a topic, a name or a place. */
    object TextMark : HostClass("com.ss.android.ugc.aweme.model.TextExtraStruct")

    /** A spoken comment before it is sent. */
    object Voice : ClassQuery(version = 1, { matcher { addMethod { usingStrings("AudioModel(localFile=", ", waveList=") } } })

    /** The cookies that Douyin has for its own pages on the web. */
    object WebCookie : MethodQuery(version = 1, {
        matcher {
            modifiers(Modifier.STATIC)
            returnType = "java.lang.String"
            paramCount = 0
            usingStrings("feed_cookie_key")
        }
    })
}
