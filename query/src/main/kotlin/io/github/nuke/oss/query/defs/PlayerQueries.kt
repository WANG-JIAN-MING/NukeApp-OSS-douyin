package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.runtime.annotation.QueryGroup

@QueryGroup("player")
object PlayerQueries {
    private const val SIM_KIT = "com.ss.android.ugc.aweme.simkit.SimKitService"

    /** The first argument is the mode of the bitrate: 1 is high, others save data. */
    object SetBitrateQuality : HostMethod(SIM_KIT, "* setBitrateQuality(...)")

    object GetBitrateQuality : HostMethod(SIM_KIT, "int getBitrateQuality(...)")
}
