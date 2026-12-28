package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup
import java.lang.reflect.Modifier

/** Douyin apart from videos and chats: updates, links, the scanner, the cache. */
@QueryGroup("app")
object AppQueries {
    object CheckUpdate : HostMethod("com.ss.android.ugc.aweme.requesttask.idle.CheckUpdateRequest", "* request(...)")

    /** Loads the plugin with a package name; false when it did not. */
    object LoadPlugin : MethodQuery(version = 1, {
        matcher {
            returnType = "boolean"
            paramCount = 2
            usingStrings(
                "PluginLoader modifyStatusFromMainProcess, RESOLVED, pkg = ", "PluginLoader loadPlugin, mira not init, pkg = ",
                "PluginLoader loadFinished, ",
            )
        }
    })

    /** Reparo replaces Douyin's code by patches from the server: its start and its question for new ones. */
    object StartPatches : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramTypes("com.bytedance.reparo.IReparoConfig")
            usingEqStrings("Reparo", "init failed. ")
        }
    })
    object FetchPatches : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramCount = 0
            usingEqStrings("https://security.snssdk.com/api/plugin/config/v3/", "queryRemotePatchInfo error.", "hotfix_type", "reparo")
        }
    })

    /** Whether a code from a picture is refused. Other methods of the class have the same name: see the feature. */
    object RefuseScan : MethodQuery(version = 1, { matcher { usingEqStrings("scan_to_login_block_path_list", "qr_code_scan_rejected") } })

    object LoadUrl : HostMethod("com.bytedance.ies.bullet.kit.web.SSWebView", "void loadUrl(String)")

    /** The number of videos that Douyin keeps for times without a network. */
    object CacheLimit : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingEqStrings("offline_use_data_dialog_checkbox") }
            returnType = "int"
            paramCount = 0
            usingEqStrings("cache_count")
        }
    })

    /** Round a number for the reader, with one of two signs for ten thousand. */
    object RoundCount : MethodsQuery(version = 1, count = 1..4, find = {
        matcher {
            modifiers(Modifier.PUBLIC or Modifier.STATIC)
            returnType = "java.lang.String"
            paramTypes("long")
            addAnyOf { usingEqStrings("0", "亿", "w") } // i18n-ignore: the host's own text
            addAnyOf { usingEqStrings("0", "亿", "万") } // i18n-ignore: the host's own text
        }
    })

    /** Show how many people watch a live stream: from what the server tells of the room, and from a new number. */
    object ShowRoomViewers : MethodQuery(version = 1, {
        matcher {
            paramCount = 1
            usingStrings("LiveRoomAudienceWidget", "this room enableContributor  : ")
        }
    })
    object ShowViewers : MethodQuery(version = 1, {
        matcher {
            paramTypes("long", "java.lang.String", "java.lang.String", "boolean")
            usingStrings("LiveRoomAudienceWidget", "onNewUserCountAdapter  isHidden : ")
        }
    })

    /** Applies the size of the screen again when the main screen is made anew; takes the Resources and a Context in one of two orders. */
    object ApplyDisplay : MethodQuery(version = 1, {
        matcher {
            declaredClass {
                addMethod {
                    usingStrings(
                        "FontModeHotSwitch_landingTabByRecreateMainActivity", "com.ss.android.ugc.aweme.intent.extra.EXTRA_AWEME_PUSH_TAB",
                        "navigation_notification",
                    )
                }
            }
            returnType = "void"
            addAnyOf { paramTypes("android.content.res.Resources", "android.content.Context") }
            addAnyOf { paramTypes("android.content.Context", "android.content.res.Resources") }
        }
    })

    /** Starts Douyin's own timer that closes it: the seconds, the kind of timer, and where it was started. */
    object StartCloseTimer : MethodQuery(version = 1, {
        matcher {
            paramTypes("long", null, "java.lang.String")
            usingStrings(
                "startCountDownTask 实验控制功能不生效", // i18n-ignore: the host's own text
                "startCountDownTask 未拉到配置，定时关闭功能无法启动", // i18n-ignore: the host's own text
                "startCountDownTask 任务时间无效 ", // i18n-ignore: the host's own text
            )
        }
    })

    /** Knows whether the mode for teenagers is on, and offers it. */
    object TeenMode : HostClass("com.ss.android.ugc.aweme.im.sdk.relations.IMTeenModeManager")

    /** Writes objects as JSON. */
    object GsonBuilder : HostClass("com.google.gson.GsonBuilder")
}
