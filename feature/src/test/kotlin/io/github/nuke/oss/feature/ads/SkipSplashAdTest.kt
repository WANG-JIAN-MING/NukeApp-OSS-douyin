package io.github.nuke.oss.feature.ads

import android.app.Activity
import android.content.Intent
import com.bytedance.ies.ugc.aweme.commercialize.splash.show.SplashAdActivity
import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.query.defs.AdQueries
import org.junit.Assert.assertEquals
import org.junit.Test

class SkipSplashAdTest {
    private val log = mutableListOf<String>()

    private inner class Splash : SplashAdActivity() {
        override fun getPackageName() = "host"
        override fun startActivity(intent: Intent?) { log += "start" }
        override fun finish() { log += "finish" }
    }

    private inner class Other : Activity() {
        override fun startActivity(intent: Intent?) { log += "start" }
        override fun finish() { log += "finish" }
    }

    private val onCreate = Activity::class.java.getDeclaredMethod("onCreate", android.os.Bundle::class.java)
    private val scope = FakeScope(mapOf(AdQueries.SplashCreated to onCreate)).install(SkipSplashAd)

    @Test fun theMainScreenOpensInstead() {
        scope.call(onCreate, null, receiver = Splash()) { log += "create"; null }
        assertEquals(listOf("create", "start", "finish"), log)
    }

    /** The method may belong to a superclass that other pages share. */
    @Test fun otherPagesStay() {
        scope.call(onCreate, null, receiver = Other()) { log += "create"; null }
        assertEquals(listOf("create"), log)
    }
}
