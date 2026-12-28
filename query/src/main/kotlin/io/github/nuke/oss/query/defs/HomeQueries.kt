package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.ClassQuery
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.MethodsQuery
import io.github.nuke.oss.runtime.annotation.QueryGroup

/** The first screen. */
@QueryGroup("home")
object HomeQueries {
    /** Make the lists with the names of the tabs, for the bar at the bottom and for the strip at the top. */
    object ListTabs : MethodsQuery(version = 1, count = 1..8, find = {
        matcher {
            paramCount = 0
            usingStrings("buildShowingTopTabIds: ", "HomeTabDataSourceServer")
        }
    })

    /** The bar with the tabs, by what it logs when its colour changes, and the room that the main page keeps free below it. */
    object TabBar : ClassQuery(version = 1, { matcher { usingStrings("HsBottomTabVisibility", ", endColor ", "]changeColor: color ") } })
    object ShowBottomSpace : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramTypes("int", "java.lang.String")
            usingStrings("visibility update from ", "MainPage_BottomSpace")
        }
    })
}
