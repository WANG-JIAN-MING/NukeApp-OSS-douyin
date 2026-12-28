package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.ClassQuery
import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup

@QueryGroup("player")
object PlayerQueries {
    private const val SIM_KIT = "com.ss.android.ugc.aweme.simkit.SimKitService"
    internal const val PANEL = "com.ss.android.ugc.aweme.feed.panel.BaseListFragmentPanel"

    /** The first argument is the mode of the bitrate: 1 is high, others save data. */
    object SetBitrateQuality : HostMethod(SIM_KIT, "* setBitrateQuality(...)")

    object GetBitrateQuality : HostMethod(SIM_KIT, "int getBitrateQuality(...)")

    /** Whether a video may not play in the background for reasons of copyright. */
    object BackgroundBlocked : MethodQuery(version = 1, {
        matcher {
            declaredClass { annotatedWith("bg_play_have_copyright", element = "value") }
            returnType = "boolean"
            paramCount = 0
        }
    })

    /** Whether the progress bar stays hidden for a video. It is known by who asks it: the bar's default state. */
    object ProgressHidden : MethodQuery(version = 1, {
        matcher {
            returnType = "boolean"
            paramTypes(AWEME)
            addCaller { usingStrings("getDefaultState, aweme.duration = ", "shouldHide: true, duration = ") }
        }
    })

    /** Hears of events of the panel that shows the videos; their field `type` tells which. */
    object VideoEvent : MethodQuery(version = 1, {
        matcher {
            declaredClass = PANEL
            returnType = "void"
            paramCount = 1
            usingEqStrings("handleVideoEvent")
        }
    })

    /** Hears of events of the player; `getStatus` tells which. */
    object PlayerEvent : HostMethod(PANEL, "void onVideoPlayerEvent(*)")

    /** Pauses the video of the panel. */
    object Pause : MethodQuery(version = 1, {
        matcher {
            declaredClass = PANEL
            returnType = "void"
            paramTypes("boolean")
            usingStrings("handlePause")
        }
    })

    /** Follows the chapters of a long video: the video, the position in ms, …, the player. */
    object ChapterProgress : MethodQuery(version = 1, {
        matcher {
            paramTypes(null, "long", null, null, null, "int", null)
            usingStrings("chapter_sequence_num_impr", "is_landscape_status", "enter_auto_skip_marketing_chapter")
        }
    })

    /** Prepares the player for a video; the first argument has the speed. */
    object Prepare : MethodQuery(version = 1, {
        matcher { usingStrings("PrepareData-NULL", "simplify_player_prepare", "simplayer_prepare") }
    })

    /** The player behind it, and what it is prepared with, which prints the id of the video. */
    object SimplePlayer : ClassQuery(version = 1, { matcher { usingStrings("SimplifyAsyncPlayerV3", "nextPrepare()") } })
    object PrepareData : ClassQuery(version = 1, { matcher { usingStrings("PrepareData{urlSupplier=") } })

    @DependsOn(SimplePlayer::class, PrepareData::class)
    object PrepareSimple : MethodsQuery(version = 1, count = 1..8, find = { context ->
        matcher {
            declaredClass = context.className(SimplePlayer)
            returnType = "void"
            paramTypes(context.className(PrepareData))
        }
    })

    /** What takes a number in that player: the speed, or the place to seek to. The second one is known by its log. */
    @DependsOn(SimplePlayer::class)
    object SetSpeedOrSeek : MethodsQuery(version = 1, count = 1..4, find = { context ->
        matcher {
            declaredClass = context.className(SimplePlayer)
            returnType = "void"
            paramTypes("float")
        }
    })

    @DependsOn(SimplePlayer::class)
    object Seek : MethodsQuery(version = 1, count = 1..4, find = { context ->
        matcher {
            declaredClass = context.className(SimplePlayer)
            usingStrings("seekTo() progress:")
        }
    })

    /** A method of the engine, which has play() and pause(). */
    object Engine : MethodQuery(version = 1, { matcher { usingStrings("force disable native mal because play type: ", "TTVideoEngine") } })

    /** Hears how far a video is: its id, the position and the length in ms, in one of two orders. */
    object Progress : MethodQuery(version = 1, {
        matcher {
            declaredClass { addMethod { usingEqStrings("aweme_screen_ad_open_media_error_rate", "feed_video_duration") } }
            returnType = "void"
            addAnyOf { paramTypes("java.lang.String", "long", "long") }
            addAnyOf { paramTypes("long", "long", "java.lang.String") }
        }
    })

    /** Gives a video its size on the screen: first the height, then the width. */
    object Resize : MethodQuery(version = 1, { matcher { usingStrings("FeedAllScreenHelper.resizeView") } })

    /** Whether Douyin goes on to the next video by itself. */
    object AutoPlayModel : HostClass("com.ss.android.ugc.aweme.feed.plato.business.contentconsumption.autoplay.AutoPlayViewModel")
    object LiveData : HostClass("com.ss.android.ugc.aweme.kiwi.viewmodel.QLiveData")

    /** The two bars that show how far a video is. */
    object SeekBar : HostClass("com.ss.android.ugc.aweme.feed.ui.seekbar.CustomizedUISeekBar")
    object ProSeekBar : HostClass("com.ss.android.ugc.aweme.o.seekbar.views.seekbar.ProSeekBarView")

    /** Whether the mode to only listen takes a video. */
    object MayListen : MethodQuery(version = 1, {
        matcher {
            returnType = "boolean"
            paramTypes(AWEME, "java.lang.String")
            usingEqStrings("listen_video_status")
        }
    })
}
