package io.github.nuke.oss.assembly

import io.github.nuke.oss.runtime.diagnostics.FailureContext
import io.github.nuke.oss.runtime.diagnostics.FailureRecorder
import io.github.nuke.oss.runtime.diagnostics.OwnerType
import io.github.nuke.oss.runtime.loader.LoaderKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class ContainedTest {
    private val recorder = FailureRecorder(FailureContext("v", "i", LoaderKind.XPOSED82, "b", "p"), executor = Runnable::run)

    @Test fun failureIsRecordedAndReplaced() {
        assertEquals("fallback", recorder.contained("system.boot", "fallback") { throw IOException("disk full") })
        assertEquals(1, recorder.count(OwnerType.SYSTEM, "system.boot"))
        assertEquals("ok", recorder.contained("system.boot", "fallback") { "ok" })
    }
}
