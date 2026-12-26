package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup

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
}
