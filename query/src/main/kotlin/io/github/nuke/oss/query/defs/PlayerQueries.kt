package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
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
}
