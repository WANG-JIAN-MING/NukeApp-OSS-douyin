package io.github.nuke.oss.assembly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class HostLoadersTest {
    private val before = object : ClassLoader() {}
    private val after = object : ClassLoader() {}
    private var changes = 0

    @Test fun aReplacedLoaderIsUsedAndReported() {
        assertSame(after, HostLoaders.current(before, after) { changes++ })
        assertEquals(1, changes)
    }

    @Test fun theUsualLoaderIsNotReported() {
        assertSame(before, HostLoaders.current(before, before) { changes++ })
        assertSame(before, HostLoaders.current(before, null) { changes++ })
        assertEquals(0, changes)
    }
}
