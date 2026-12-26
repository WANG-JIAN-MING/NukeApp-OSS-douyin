package io.github.nuke.oss.feature.gestures

import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.query.defs.GestureQueries
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisableDoubleTapLikeTest {
    @Suppress("unused", "UNUSED_PARAMETER")
    private class Panel {
        fun tapped(event: Any?, holder: Any?, video: Any?) = Unit
    }

    private val tapped = Panel::class.java.declaredMethods.single { it.name == "tapped" }

    private fun liked(scope: FakeScope): Boolean {
        var liked = false
        scope.call(tapped, null, null, null) { liked = true; null }
        return liked
    }

    @Test fun aDoubleTapDoesNotReachTheHost() {
        val scope = FakeScope(mapOf(GestureQueries.DoubleTapLike to tapped))
        assertTrue("untouched while it is off", liked(scope))
        assertFalse(liked(scope.install(DisableDoubleTapLike)))
    }
}
