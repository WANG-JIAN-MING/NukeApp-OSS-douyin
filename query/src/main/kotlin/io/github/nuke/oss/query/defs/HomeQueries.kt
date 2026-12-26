package io.github.nuke.oss.query.defs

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
}
