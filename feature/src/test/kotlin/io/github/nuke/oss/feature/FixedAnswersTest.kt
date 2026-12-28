package io.github.nuke.oss.feature

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.chat.AllowAnyForward
import io.github.nuke.oss.feature.chat.LiftForwardLimit
import io.github.nuke.oss.feature.feed.KeepOnReturn
import io.github.nuke.oss.feature.feed.KeepUnavailable
import io.github.nuke.oss.feature.other.AllowAlbumQr
import io.github.nuke.oss.feature.other.BlockPatches
import io.github.nuke.oss.feature.other.DisableUpdateChecks
import io.github.nuke.oss.feature.playback.AllowBackground
import io.github.nuke.oss.feature.playback.AlwaysShowProgress
import io.github.nuke.oss.feature.privacy.HideProfileVisits
import io.github.nuke.oss.feature.privacy.HideTyping
import io.github.nuke.oss.feature.video.AllowCaptionCopy
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.query.defs.ProfileQueries
import io.github.nuke.oss.query.defs.VideoQueries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.lang.reflect.Method

/** Features that answer for one method of Douyin, which then does not run. */
class FixedAnswersTest {
    @Suppress("unused", "UNUSED_PARAMETER")
    private class Host {
        fun yesNo(value: Any?): Boolean = error("runs")
        fun number(a: Any?, b: Any?, c: Any?): Int = error("runs")
        fun any(value: Any?): Any? = error("runs")
        fun nothing(): Unit = error("runs")
        fun patch(value: Any?): Unit = error("runs")
        fun scan(value: Any?): Boolean = error("runs")
        fun scan(value: String): Boolean = error("runs")
        fun scan(value: Int): Int = error("runs")
    }

    @Suppress("unused", "UNUSED_PARAMETER")
    class Plain { fun gone(a: Any?, b: Any?) = Unit }

    @Suppress("unused", "UNUSED_PARAMETER")
    class Made(value: Any) { fun gone(a: Any?, b: Any?) = Unit }

    private fun method(name: String, type: Class<*> = Host::class.java): Method = type.declaredMethods.first { it.name == name }

    private fun answer(entry: FeatureEntry, query: Query, name: String, multiple: Boolean = false): Any? {
        val target = method(name)
        val scope = FakeScope(mapOf(query to if (multiple) listOf(target) else target)).install(entry)
        return scope.call(target, *arrayOfNulls<Any?>(target.parameterCount)) { throw AssertionError("The host's own code ran") }
    }

    @Test fun answers() {
        assertEquals(true, answer(KeepOnReturn, FeedQueries.ResumeGate, "yesNo"))
        assertEquals(false, answer(AllowBackground, PlayerQueries.BackgroundBlocked, "yesNo"))
        assertEquals(false, answer(AlwaysShowProgress, PlayerQueries.ProgressHidden, "yesNo"))
        assertEquals(true, answer(AllowCaptionCopy, VideoQueries.CanCopyCaption, "yesNo"))
        for (known in listOf(ProfileQueries.RecordVisit, ProfileQueries.RecordVisitByLog)) assertEquals(null, answer(HideProfileVisits, known, "any"))
        assertEquals(null, answer(HideTyping, ChatQueries.SendTyping, "nothing"))
        assertEquals(1000, answer(LiftForwardLimit, ChatQueries.ForwardLimit, "number"))
        assertEquals(true, answer(AllowAnyForward, ChatQueries.CanForward, "yesNo", multiple = true))
        assertEquals(null, answer(DisableUpdateChecks, AppQueries.CheckUpdate, "any"))
    }

    @Test fun patchesAreNeitherLoadedNorFetched() {
        val start = method("patch")
        val fetch = method("nothing")
        val scope = FakeScope(mapOf(AppQueries.StartPatches to start, AppQueries.FetchPatches to fetch)).install(BlockPatches)
        scope.call(start, null) { error("runs") }
        scope.call(fetch) { error("runs") }
    }

    @Test fun onlyTheScannersYesOrNoIsAnswered() {
        val all = Host::class.java.declaredMethods.filter { it.name == "scan" }
        val scope = FakeScope(mapOf(AppQueries.RefuseScan to all.first())).install(AllowAlbumQr)
        for (m in all) {
            val own: Any = if (m.returnType == Int::class.javaPrimitiveType) 3 else true
            assertEquals(if (own == 3) 3 else false, scope.call(m, if (own == 3) 1 else null) { own })
        }
    }

    @Test fun onlyPlainHandlersOfAMissingVideoAreSkipped() {
        val plain = method("gone", Plain::class.java)
        val made = method("gone", Made::class.java)
        val scope = FakeScope(mapOf(FeedQueries.VideoGone to listOf(plain, made))).install(KeepUnavailable)
        var ran = 0
        scope.call(plain, null, null) { ran++ }
        assertEquals(0, ran)
        scope.call(made, null, null) { ran++; null }
        assertEquals(1, ran)
        assertThrows(IllegalStateException::class.java) { FakeScope(mapOf(FeedQueries.VideoGone to listOf(made))).install(KeepUnavailable) }
    }

    @Test fun severalChecksOfTheForwardActionAreRefused() {
        assertThrows(IllegalStateException::class.java) {
            FakeScope(mapOf(ChatQueries.CanForward to listOf(method("yesNo"), method("scan")))).install(AllowAnyForward)
        }
        assertFalse(KeepUnavailable.isPlain(Made::class.java))
    }
}
