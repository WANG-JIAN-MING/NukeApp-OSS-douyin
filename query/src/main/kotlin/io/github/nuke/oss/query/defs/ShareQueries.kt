package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup

@QueryGroup("sharing")
object ShareQueries {
    /**
     * Give the row of share actions its items. The class is known by one of two logs: that of its view holder, or that of
     * a click on an item. The second one is alone since Douyin 41.0.0; before, a longer text stood in the same method.
     */
    object ShowActions : MethodsQuery(version = 1, count = 1..8, find = {
        matcher {
            returnType = "void"
            paramTypes("java.util.List")
            declaredClass {
                addAnyOf {
                    addMethod {
                        returnType = "void"
                        paramCount = 2
                        usingStrings("ShareFunctionViewHolder")
                    }
                }
                addAnyOf { addMethod { usingEqStrings("onInterceptItemClick key=") } }
            }
        }
    })

    /** Copies the link to a video with a text around it; the arguments are a configuration, the Context, the link and a callback. */
    object CopyLink : MethodQuery(version = 1, {
        searchPackages("X")
        matcher {
            declaredClass { addMethod { usingStrings("ShareLinkManager", "share_extra_params") } }
            returnType = "void"
            paramTypes(
                "com.ss.android.ugc.aweme.share.config.ShareLinkConfig", "android.content.Context", "java.lang.String", "kotlin.jvm.functions.Function1",
            )
        }
    })

    private const val THING = "com.ss.android.ugc.aweme.sharer.ui.SharePackage"
    private const val PANEL = "com.ss.android.ugc.aweme.im.share.aweme.only.sharepanel"

    /**
     * What it takes to add an action of our own: the panel gets its rows of actions, the class of all actions starts one with
     * its arguments, one action names the method for the text and another that for a tap, and a tool gets the video out of
     * what is shared.
     */
    object ShowPanel : MethodQuery(version = 1, {
        matcher {
            declaredClass = "$PANEL.ui.SharePanelDialog"
            returnType = "void"
            paramTypes("java.util.List")
            addInvoke {
                declaredClass = "$PANEL.ui.ShareFunctionAdapter"
                returnType = "void"
                paramTypes("java.util.List")
            }
        }
    })
    object StartAction : HostMethod("$PANEL.core.IShareFunction", "void *(*)")
    object ActionLabel : MethodQuery(version = 1, {
        matcher {
            declaredClass = "$PANEL.function.MoreShareFunction"
            returnType = "java.lang.String"
            paramCount = 0
            usingEqStrings("更多分享") // i18n-ignore: the host's own text
        }
    })
    object TapAction : MethodQuery(version = 1, {
        matcher {
            declaredClass = "$PANEL.function.CopyLinkFunction"
            returnType = "boolean"
            paramCount = 0
            addInvoke {
                declaredClass = "com.bytedance.timon_monitor_impl.method_tracer.MethodTracer"
                name = "push"
            }
        }
    })
    object SharedThing : HostClass(THING)
    object ShareTool : HostMethod(
        "com.ss.android.ugc.aweme.refactor.douyin.share.impl.ShareUtilImpl",
        "static com.ss.android.ugc.aweme.refactor.douyin.share.impl.ShareUtilImpl *()",
    )

    /** Makes the list of friends in the share panel, for what its argument holds. */
    object NewFriendList : MethodQuery(version = 1, { matcher { name = "<init>"; paramCount = 1; usingEqStrings("internalLoadAllContacts from ") } })

    /** Shares with friends, given as Douyin's own objects, and tells the third argument how that went. */
    object ShareWith : HostMethod(
        "com.ss.android.ugc.aweme.im.service.service.IImShareService",
        "void shareWithCallBack($THING, java.util.List, com.ss.android.ugc.aweme.im.service.share.callback.IImShareCallback, com.ss.android.ugc.aweme.sharer.ui.ITipParams)",
    )

    private const val LIST = "androidx.recyclerview.widget.RecyclerView"

    /** The list view, and what it takes to draw into it and to hear its touches. */
    object ListView : HostClass(LIST)
    object ListGrid : HostClass("androidx.recyclerview.widget.GridLayoutManager")
    object ListDecoration : HostClass("$LIST\$ItemDecoration")
    object ListTouch : HostClass("$LIST\$OnItemTouchListener")
}
