package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup

/** Pages of users. */
@QueryGroup("profile")
object ProfileQueries {
    /** Tells the server that the user looked at somebody's page: a coroutine, known by the name it had before obfuscation. */
    object RecordVisit : MethodQuery(version = 2, {
        matcher {
            returnType = "java.lang.Object"
            declaredClass { annotatedWith("com.ss.android.ugc.aweme.profile.panda.network.PandaNetApi\$6\$1") }
            usingStrings("call to 'resume' before 'invoke' with coroutine")
        }
    })

    /** The same where that name is gone. */
    object RecordVisitByLog : MethodQuery(version = 1, {
        matcher {
            returnType = "java.lang.Object"
            usingEqStrings("RecordEnterProfile failed t: ")
        }
    })

    /** Shows tabs on the user's own page; the second argument lists their numbers. */
    object ShowTabs : MethodQuery(version = 1, {
        matcher {
            paramTypes(null, "java.util.List")
            usingEqStrings("replaceFragments tabType:")
        }
    })

    /** Opens somebody's page. */
    object OpenPage : MethodQuery(version = 1, {
        matcher {
            paramTypes("com.ss.android.ugc.aweme.profile.model.User")
            usingStrings("enter_enterprise_homepage", "target_user_origin_follow_status")
        }
    })

    /** The cover of a video on somebody's page, by the label in its corner; more than one method names that. */
    object LabelCover : MethodsQuery(version = 1, count = 1..8, find = {
        matcher { usingEqStrings("right_bottom_label_token", "right_bottom_label_str") }
    })

    /** Gives the head of somebody's page its name. */
    object NameHeader : MethodQuery(version = 1, {
        matcher {
            returnType = "java.lang.String"
            paramCount = 0
            usingEqStrings("PandaHeader")
        }
    })

    private const val ABOUT = "com.ss.android.ugc.aweme.profile.ui.header.ProfileSignatureView"

    /** Shows what somebody wrote about themselves. */
    object ShowAbout : HostMethod(ABOUT, "void *(String, java.util.List)")
    object About : HostMethod(ABOUT, "String getSignature()")

    private const val AVATAR_PAGE = "com.ss.android.ugc.aweme.profile.ui.HeaderDetailActivity"

    /** Shows somebody's picture large; its arguments are the view, a switch, the user and the addresses. */
    object ShowAvatar : HostMethod(
        AVATAR_PAGE, "void *(com.ss.android.ugc.aweme.base.ui.RemoteImageView, boolean, com.ss.android.ugc.aweme.profile.model.User, String[])",
    )

    /** Gets the touches of that page, to zoom and drag the picture. */
    object ZoomsAvatar : MethodQuery(version = 1, { matcher { returnType = "void"; paramCount = 0; usingEqStrings("pinch_zoom_avatar") } })

    @DependsOn(ZoomsAvatar::class)
    object TouchAvatar : MethodQuery(version = 1, { context ->
        matcher {
            declaredClass = context.ownerOf(ZoomsAvatar)
            name = "onTouch"
            returnType = "boolean"
            paramTypes("android.view.View", "android.view.MotionEvent")
        }
    })
}
