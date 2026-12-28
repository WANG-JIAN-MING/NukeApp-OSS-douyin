package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup
import java.lang.reflect.Modifier

/** The emoji that Douyin's own shortcut for streaks sends: an interaction names its settings, these a resource, and that becomes an emoji. */
@QueryGroup("streak")
object StreakQueries {
    private const val EMOJI = "com.ss.android.ugc.aweme.emoji.model.Emoji"
    private const val RESOURCE = "com.ss.android.ugc.aweme.emoji.model.InteractiveEmojiResource"
    private const val CONTENT = "com.ss.android.ugc.aweme.im.sdk.chat.model.EmojiContent"
    private const val HELPER = "com.ss.android.ugc.aweme.im.sdk.lightinteraction.LightInteractionDataHelper"
    private const val SETTINGS = "com.ss.android.ugc.aweme.im.sdk.resource.BaseInteractionMessageConf"

    object Interaction : MethodQuery(version = 1, {
        matcher {
            returnType = "com.ss.android.ugc.aweme.im.service.service.EntryLightInteractionConf"
            paramTypes("java.lang.String", "java.lang.String", "java.lang.String", "boolean")
            usingEqStrings("light_interaction_entry")
        }
    })

    object Settings : HostMethod(HELPER, "static $SETTINGS *($HELPER, String, boolean, String, int)")

    object ToEmoji : MethodQuery(version = 1, { matcher { modifiers(Modifier.STATIC); returnType = EMOJI; paramTypes(RESOURCE, "boolean") } })

    /** The resources that are loaded, in the class of [ToEmoji]. */
    @DependsOn(ToEmoji::class)
    object Resources : MethodQuery(version = 1, { context ->
        matcher { declaredClass = context.ownerOf(ToEmoji); returnType = "java.util.List"; paramCount = 0; usingEqStrings("getValidResources") }
    })

    /** Its class holds the object that has the [Resources]. */
    object LoaderOwner : MethodQuery(version = 1, {
        matcher {
            modifiers(Modifier.STATIC)
            returnType = "kotlin.Pair"
            paramCount = 0
            invokeMethods { add { returnType = EMOJI; paramTypes(RESOURCE, "boolean") } }
        }
    })

    object NewContent : HostMethod(CONTENT, "static $CONTENT *($EMOJI)")
}
