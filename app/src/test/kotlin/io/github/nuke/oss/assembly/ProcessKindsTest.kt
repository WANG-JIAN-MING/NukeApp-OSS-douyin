package io.github.nuke.oss.assembly

import io.github.nuke.oss.runtime.annotation.ProcessKind
import org.junit.Assert.assertEquals
import org.junit.Test

class ProcessKindsTest {
    private fun kinds(vararg children: String) = children.map { HOST_SCOPE.kindOf(HOST_SCOPE.packageName + it) }.distinct()

    @Test fun kindsOfProcesses() {
        assertEquals(listOf(ProcessKind.MAIN), kinds(""))
        assertEquals(listOf(ProcessKind.MINI_APP), kinds(":miniapp0", ":miniapp12", ":miniappX", ":minigame1", ":minigameX"))
        assertEquals(listOf(ProcessKind.OTHER), kinds(":push", ":downloader", ":miniapp", ":miniappXY", ":miniapp0:a"))
        assertEquals(listOf<ProcessKind?>(null), kinds(":", ":sandboxed_process0", "2", ".lite"))
    }
}
