package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.runtime.annotation.QueryGroup

@QueryGroup("ads")
object AdQueries {
    /** The page of the ad at startup. The method may be inherited, so look at the receiver. */
    object SplashCreated : HostMethod(
        "com.bytedance.ies.ugc.aweme.commercialize.splash.show.SplashAdActivity",
        "void onCreate(android.os.Bundle)",
    )
}
