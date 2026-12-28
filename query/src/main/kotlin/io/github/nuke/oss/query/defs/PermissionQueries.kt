package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostField
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup

/** Where Douyin asks for the permission to show notifications. */
@QueryGroup("permission")
object PermissionQueries {
    private const val PUSH = "com.ss.android.ugc.awemepushapi"

    /** Loads Douyin's own page that explains the permission, and tells the third parameter how it went. */
    object LoadGuide : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramTypes(
                "$PUSH.PermissionScene", "$PUSH.PermissionType", "$PUSH.IPushPermissionUIGuideLoadListener", "org.json.JSONObject", "org.json.JSONObject",
                "java.lang.String",
            )
            usingEqStrings(
                "tryLoadPushPermissionGuideData， permissionScene=", // i18n-ignore: the host's own text
                "notification has enable",
            )
        }
    })
    object GuideFailed : HostMethod("$PUSH.IPushPermissionUIGuideLoadListener", "void onLoadFailed(*)")

    /** The reason that Douyin itself gives when it shows no guide on purpose. */
    object NoGuide : HostField("$PUSH.FailedType", "static * REVERSE_EXPERIMENT")

    /** Shows a dialog before that of Android. One of the parameters is told how it went: the one with a (String, boolean) method. */
    object ShowAlert : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            usingEqStrings("[requestNotificationPermissionByGoogleAlert]customDialogView:")
        }
    })
}
