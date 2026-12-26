package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.runtime.annotation.QueryGroup

@QueryGroup("ads")
object AdQueries {
    private const val SPLASH = "com.bytedance.ies.ugc.aweme.commercialize.splash.show.SplashAdActivity"

    /** The page of the ad at startup. */
    object SplashPage : HostClass(SPLASH)

    /** May be inherited, so look at the receiver. */
    object SplashCreated : HostMethod(SPLASH, "void onCreate(android.os.Bundle)")
}
