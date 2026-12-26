package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.ClassQuery
import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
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

    /** The player goes on to another video, the first argument. */
    object VideoChanged : MethodQuery(version = 1, {
        matcher {
            paramTypes(AWEME, "java.lang.String")
            usingStrings("onAwemeChanged: from:", ", aweme_id: ")
        }
    })

    /** The list of videos rests on a page: its number, whether it moves smoothly, whether always, how fast. */
    object PageSelected : MethodQuery(version = 1, {
        matcher {
            paramTypes("int", "boolean", "boolean", "int")
            usingStrings("mCurItem=", "setCurrentItemInternal()", "onPageSelected()")
        }
    })

    /** A page of videos: it gets them, the list on the screen changes, and the step that waited for the server goes on. */
    object VideoPage : HostClass("com.ss.android.ugc.aweme.feed.model.FeedItemList")
    object SetVideos : HostMethod("com.ss.android.ugc.aweme.feed.model.FeedItemList", "void setItems(java.util.List)")
    object VideosChanged : MethodQuery(version = 1, {
        matcher { usingStrings(" notifyDataSetChanged() begin eventType: ", " pageType ", "AbstractFeedAdapter") }
    })
    object VideosLoaded : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingEqStrings("feed_items_is_null_or_empty, result = ") }
            usingEqStrings("call to 'resume' before 'invoke' with coroutine")
        }
    })

    /** The bar with the buttons at the right of a video, and the outermost view of a video. */
    object ButtonBar : HostClass("com.ss.android.ugc.aweme.feed.ui.FeedRightScaleView")
    object TouchVideo : HostMethod("com.ss.android.ugc.aweme.ad.feed.VideoViewHolderRootView", "boolean dispatchTouchEvent(android.view.MotionEvent)")

    /** The actions that tell the page of a video which parts to make, bind and show, and a step that uses such a set. */
    object PartsAction : HostClass("com.ss.android.ugc.aweme.flux.core.data.FluxComponentDataAction")
    object CreateParts : HostClass("com.ss.android.ugc.aweme.flux.core.data.FluxComponentDataAction\$CreateComponentsData")
    object BindParts : HostClass("com.ss.android.ugc.aweme.flux.core.data.FluxComponentDataAction\$BindComponentsData")
    object DisplayParts : HostClass("com.ss.android.ugc.aweme.flux.core.data.FluxComponentDataAction\$DisplayComponentsData")
    object UseParts : MethodQuery(version = 1, {
        matcher {
            paramCount = 2
            usingStrings("] handleLifecycleEvent: ")
        }
    })

    /** What "not interested" in the share panel does, with the Activity and what is shared; and that. */
    object Dislike : MethodQuery(version = 1, {
        matcher {
            paramCount = 2
            usingEqStrings("is_first_level_not_interesting_action", "dislike_type", "common_interest_follow_card")
        }
    })
    object SharePackage : MethodQuery(version = 1, {
        matcher { usingEqStrings("ecom_share_track_params", "UrlShorter", "thumb_url_for_share", "sslocal://aweme/detail/") }
    })
    object SharePackageBuilder : HostClass("com.ss.android.ugc.aweme.sharer.ui.SharePackage\$Builder")
}
