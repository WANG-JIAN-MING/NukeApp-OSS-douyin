package io.github.nuke.oss.assembly

import io.github.nuke.oss.runtime.annotation.ProcessKind
import io.github.nuke.oss.runtime.loader.HostScope

/** Douyin runs each mini app or mini game in a process of its own, numbered or, for its own ones, marked with an X. */
private val MINI_APP = Regex("mini(?:app|game)(?:[0-9]+|X)")

/** Null for a process that the module does not enter. */
internal fun HostScope.kindOf(processName: String): ProcessKind? = when {
    !accepts(processName) -> null
    processName == packageName -> ProcessKind.MAIN
    MINI_APP.matches(childName(processName).orEmpty()) -> ProcessKind.MINI_APP
    else -> ProcessKind.OTHER
}
