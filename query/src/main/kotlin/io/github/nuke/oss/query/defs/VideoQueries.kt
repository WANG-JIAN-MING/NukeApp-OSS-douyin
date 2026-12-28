package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.FieldQuery
import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostField
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup
import java.lang.reflect.Modifier
import org.luckypray.dexkit.query.enums.UsingType
import org.luckypray.dexkit.query.matchers.MethodMatcher

/** The page around one video. */
@QueryGroup("video")
object VideoQueries {
    /** Whether the text of a post with pictures may be copied. */
    object CanCopyCaption : MethodQuery(version = 1, {
        matcher {
            declaredClass = "com.bytedance.ies.ugc.aweme.photos.detail.flow.card.photos.extras.caption.CaptionSelectionPopupPresenter"
            returnType = "boolean"
            paramCount = 0
            usingFields {
                add {
                    field {
                        declaredClass = "com.ss.android.ugc.aweme.feed.model.VideoControl"
                        name = "textCopyType"
                    }
                    usingType = UsingType.Read
                }
            }
        }
    })

    /** Draws the button below the author's picture by whether the user follows the author; 0 is no. */
    object ShowFollow : MethodQuery(version = 1, {
        matcher {
            declaredClass = "com.ss.android.ugc.aweme.feed.quick.presenter.FeedAvatarPresenter"
            returnType = "void"
            paramTypes("int", "boolean")
            usingStrings("updateFollowView")
        }
    })

    /** Draws the ring around the picture of an author with a new daily post. */
    object DrawDailyRing : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingStrings("tryPreload isLoading, do nothing", "ColorRingPresenter", "tryPreload") }
            usingStrings(" onSyncBind ")
        }
    })

    /** Sets up the author's picture, with a ring while the author is live. */
    object SetUpAvatar : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramCount = 0
            usingStrings("setupAvatarShareIcon：followStatus=", ",mPageType=", ",showLive=") // i18n-ignore: the host's own text
        }
    })

    /** The parent of what sets up the parts of a video's page; it knows the video. */
    object PartPresenter : HostClass("com.ss.android.ugc.aweme.feed.quick.presenter.FeedAsyncPresenter")

    /** Shows the button below a video that shares it at once. */
    object ShowQuickShare : MethodQuery(version = 1, { matcher { usingEqStrings("FeedGuideShareBtnBizPresenter , ") } })

    /** Holds the author and the text of a video. */
    object Intro : HostClass("com.ss.android.ugc.aweme.feed.ui.AwemeIntroInfoLayout")

    private const val CAPTION = "com.ss.android.ugc.aweme.feed.desc.ui.FeedDescFrameLayout"
    private const val PAGE = "com.ss.android.ugc.aweme.feed.mensa.model.MensaContext"

    /** The text of a video was pressed for long: the view calls its listener, which knows the page and that the video. */
    object HoldCaption : MethodQuery(version = 1, {
        matcher { declaredClass = CAPTION; returnType = "void"; paramCount = 0; usingEqStrings("triggerLongPress by ") }
    })
    object CaptionPage : FieldQuery(version = 1, {
        matcher {
            type = PAGE
            addReadMethod { declaredClass = CAPTION; usingEqStrings("triggerLongPress by ") }
        }
    })
    object PageVideo : HostMethod(PAGE, "$AWEME *()")
    object CaptionListener : HostMethod(CAPTION, "* getLongPressListener()")

    /** The video that the press was timed for, the one that is shown, and whether the end of the touch belongs to the press. */
    object HeldCaption : HostField(CAPTION, "* tempIdentifier")
    object ShownCaption : HostField(CAPTION, "* uniqueIdentifier")
    object CaptionHeld : HostField(CAPTION, "* performedLongPress")

    /** What the parts of a video's page are bound to. */
    object PartModel : HostClass("com.ss.android.ugc.aweme.feed.model.VideoItemParams")

    /** Writes the time and the place of a video below its text. */
    object BindTime : MethodQuery(version = 1, { matcher { bindsTime() } })

    /** Whether that is to be seen, as a constant of View. */
    object TimeVisibility : MethodQuery(version = 1, {
        matcher {
            modifiers(Modifier.STATIC)
            returnType = "int"
            paramTypes(MODEL)
            addCaller {
                declaredClass = "com.ss.android.ugc.aweme.flux.register.leftbottom.FeedBellowDescTimeComponentRegister"
                returnType = "boolean"
                paramTypes(MODEL)
            }
        }
    })

    /** Gets the settings for the place, and in those how it is shown; 1 is always. */
    object PlaceSettings : MethodQuery(version = 1, {
        matcher {
            modifiers(Modifier.STATIC)
            paramCount = 0
            usingEqStrings("ip_mapping_location_settings")
            addCaller { bindsTime() }
        }
    })

    @DependsOn(PlaceSettings::class)
    object PlaceMode : MethodQuery(version = 1, { context ->
        matcher {
            declaredClass = context.returnTypeOf(PlaceSettings)
            returnType = "int"
            paramCount = 0
            addCaller { bindsTime() }
        }
    })

    private const val MODEL = "com.ss.android.ugc.aweme.kiwi.model.QModel"

    private fun MethodMatcher.bindsTime() {
        name = "onBindSafe"
        returnType = "void"
        paramTypes(MODEL)
        usingEqStrings("IP属地：", "发布时间：") // i18n-ignore: the host's own text
    }
}
