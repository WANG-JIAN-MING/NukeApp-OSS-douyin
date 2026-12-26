package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup

@QueryGroup("ads")
object AdQueries {
    private const val SPLASH = "com.bytedance.ies.ugc.aweme.commercialize.splash.show.SplashAdActivity"

    /** The page of the ad at startup. */
    object SplashPage : HostClass(SPLASH)

    /** May be inherited, so look at the receiver. */
    object SplashCreated : HostMethod(SPLASH, "void onCreate(android.os.Bundle)")

    /** Loads the episodes of a short drama. */
    object LoadDrama : MethodQuery(version = 1, { matcher { usingStrings("detail_new_load_latest_fix_index", "from_mix_video", "from_mix_detail") } })

    /** Take the list of episodes that was loaded. */
    @DependsOn(LoadDrama::class)
    object DramaEpisodes : MethodsQuery(version = 1, count = 1..8, find = { context ->
        matcher { declaredClass = context.ownerOf(LoadDrama); returnType = "void"; paramTypes("java.util.List", "boolean") }
    })
}
