package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup

/** Pages of users. */
@QueryGroup("profile")
object ProfileQueries {
    /** Tells the server that the user looked at somebody's page: a coroutine, known by the name it had before obfuscation, or by its log. */
    object RecordVisit : MethodQuery(version = 1, {
        matcher {
            returnType = "java.lang.Object"
            addAnyOf {
                declaredClass { annotatedWith("com.ss.android.ugc.aweme.profile.panda.network.PandaNetApi\$6\$1") }
                usingStrings("call to 'resume' before 'invoke' with coroutine")
            }
            addAnyOf { usingEqStrings("RecordEnterProfile failed t: ") }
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
}
