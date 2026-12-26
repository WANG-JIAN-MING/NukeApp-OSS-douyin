package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup

/** Friends, groups and the conversations with them. */
@QueryGroup("contacts")
object ContactQueries {
    /** Gives Douyin's IM service, or null while it starts. */
    object ImService : HostMethod("com.ss.android.ugc.aweme.im.IMProxy", "static * get()")

    /** Gives the list of conversations of the current account, or null. */
    object ConversationModel : HostMethod("com.bytedance.ies.im.core.sdk.MultiInstanceHelperKt", "static * getConversationListModel()")

    /** All friends, that is people who follow each other; the argument only names the caller. */
    object Friends : MethodQuery(version = 1, {
        matcher {
            name = "getAllFriends"
            returnType = "java.util.List"
            paramTypes("java.lang.String")
            invokeMethods { add { usingEqStrings("follow_each_other") } }
        }
    })

    /** From a user id to the id of the conversation with that user. */
    object SingleConversationId : HostMethod("com.bytedance.ies.im.core.api.client.ConversationModel\$Companion", "static String *(String)")

    /** Days that a conversation has had messages in a row. */
    object StreakDays : HostMethod("com.ss.android.ugc.aweme.im.streak.api.StreakApiService", "int *(String)")
}
