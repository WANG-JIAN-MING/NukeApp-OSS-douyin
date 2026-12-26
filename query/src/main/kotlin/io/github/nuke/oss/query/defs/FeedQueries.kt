package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.ClassQuery
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup
import java.lang.reflect.Modifier

/** The stream of videos on the home page. */
@QueryGroup("feed")
object FeedQueries {
    /** Asked when the feed comes back to the screen; answering true keeps the videos it has. */
    object ResumeGate : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingEqStrings("feed_recommend_fragment_resume_duration") }
            returnType = "boolean"
            paramCount = 1
            usingNumbers(564)
        }
    })

    object SmartClientModel : ClassQuery(version = 1, { matcher { usingEqStrings(",smartClientType=") } })

    /** React to a video, their second argument, that is not public any more. More handlers have these types: see the feature. */
    @DependsOn(SmartClientModel::class)
    object VideoGone : MethodsQuery(version = 1, count = 1..64, find = { context ->
        matcher {
            modifiers(Modifier.PUBLIC or Modifier.FINAL)
            returnType = "void"
            paramTypes(context.className(SmartClientModel), AWEME)
        }
    })

    /** Opens the related videos after a click on a video's text; the third argument names the place of the click. */
    object OpenRelated : MethodQuery(version = 1, {
        matcher {
            modifiers(Modifier.STATIC)
            paramTypes("com.ss.android.ugc.aweme.feed.mensa.model.MensaContext", null, "java.lang.String", "java.lang.String")
            usingEqStrings("dpp_from_preload", "video_more", "video_title_function")
        }
    })

    /** Take the videos that the home page got, as their first argument: after a refresh, and at the end of the list. */
    object ShowRefreshed : MethodQuery(version = 1, {
        matcher {
            declaredClass = "com.ss.android.ugc.aweme.feed.panel.FullFeedFragmentPanel"
            returnType = "void"
            usingStrings("filterRecommendFeedRefreshAweme: deleteAweme, aid =")
        }
    })
    object ShowMore : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            usingStrings("FullFeedFragmentPanel receive")
        }
    })

    /** Names the kind of a post in Chinese. */
    object KindOfPost : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingEqStrings("familiar_slides_animation_duration") }
            modifiers(Modifier.STATIC)
            returnType = "java.lang.String"
            paramCount = 1
            usingEqStrings("商品图文") // i18n-ignore: the host's own text
        }
    })

    /** What the panel after a long press on a video shows. There are two equal copies, for two ways to build the panel. */
    object PanelContent : MethodsQuery(version = 1, count = 1..4, find = {
        matcher { usingStrings("ConfigModuleRepoResult(resultType=", ", modules=", ", dataVersion=") }
    })
}
