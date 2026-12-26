package io.github.nuke.oss.query.defs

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
}
