package io.github.nuke.oss.feature.other

import android.app.Activity
import android.content.pm.PackageManager
import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.playback.ListenToAll
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.query.defs.PermissionQueries
import io.github.nuke.oss.query.defs.PlayerQueries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The fakes have the shapes of Douyin's classes. */
@Suppress("unused", "UNUSED_PARAMETER")
class PromptsTest {
    object Reason {
        @JvmField val REVERSE_EXPERIMENT = "experiment"
    }

    interface GuideListener {
        fun onLoadFailed(reason: Any?)
    }

    interface AlertListener {
        fun done()
        fun a(reason: String, isShown: Boolean)
    }

    object Prompts {
        @JvmStatic fun guide(scene: Any?, type: Any?, listener: GuideListener?) = Unit
        @JvmStatic fun alert(activity: Activity?, count: Int, listener: AlertListener?, title: String) = Unit
        @JvmStatic fun twoListeners(one: AlertListener?, other: AlertListener?) = Unit
    }

    private class Page(private val state: Int = PackageManager.PERMISSION_DENIED) : Activity() {
        val answers = ArrayList<String>()
        var isGone = false
        override fun isFinishing() = isGone
        override fun checkSelfPermission(permission: String) = state
        override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
            answers += "$code ${permissions.toList()} ${results.toList()}"
        }
    }

    private fun method(name: String) = Prompts::class.java.declaredMethods.single { it.name == name }
    private val ask = Activity::class.java.getMethod("requestPermissions", Array<String>::class.java, Int::class.javaPrimitiveType)
    private val scope = FakeScope(
        mapOf(
            PermissionQueries.LoadGuide to method("guide"), PermissionQueries.GuideFailed to GuideListener::class.java.getMethod("onLoadFailed", Any::class.java),
            PermissionQueries.NoGuide to Reason::class.java.getDeclaredField("REVERSE_EXPERIMENT"), PermissionQueries.ShowAlert to method("alert"),
        ),
    ).install(BlockNotificationPrompts)

    private fun asks(name: String, vararg arguments: Any?): Boolean {
        var shown = false
        scope.call(method(name), *arguments) { shown = true; null }
        return shown
    }

    @Test fun douyinHearsThatItsPromptsFailed() {
        val heard = ArrayList<Any?>()
        val guide = object : GuideListener {
            override fun onLoadFailed(reason: Any?) = Unit.also { heard += reason }
        }
        val alert = object : AlertListener {
            override fun done() = Unit
            override fun a(reason: String, isShown: Boolean) = Unit.also { heard += isShown }
        }
        assertEquals(listOf(false, false), listOf(asks("guide", null, null, guide), asks("alert", null, 1, alert, "x")))
        assertEquals("not before the call is over", emptyList<Any>(), heard)
        repeat(2) { scope.runPosted() }
        assertEquals(listOf("experiment", false), heard)
        assertEquals(listOf(false, false), listOf(asks("guide", null, null, null), asks("alert", null, 1, null, "x")))
        assertEquals(0, scope.posted.size)
        assertThrows(IllegalStateException::class.java) { BlockNotificationPrompts.failureIn(method("twoListeners").parameterTypes) }
        assertThrows(IllegalStateException::class.java) { BlockNotificationPrompts.failureIn(method("guide").parameterTypes) }
    }

    @Test fun onlyNotificationsAreRefused() {
        val notify = "android.permission.POST_NOTIFICATIONS"
        fun isAsked(page: Page, vararg wanted: String): Boolean {
            var shown = false
            scope.call(ask, wanted, 5, receiver = page) { shown = true; null }
            return shown
        }
        val page = Page()
        assertEquals(false, isAsked(page, notify))
        assertEquals("later, as a user would", emptyList<String>(), page.answers)
        scope.runPosted()
        assertEquals(listOf("5 [$notify] [-1]"), page.answers)
        assertEquals(listOf(true, true, true), listOf(isAsked(page, notify, "camera"), isAsked(page, "camera"), isAsked(page)))
        assertEquals("already allowed", true, isAsked(Page(PackageManager.PERMISSION_GRANTED), notify))
        val gone = Page()
        isAsked(gone, notify)
        gone.isGone = true
        scope.runPosted()
        assertEquals(emptyList<String>(), gone.answers)
    }

    class TeenMode {
        fun a(activity: Any?, isShown: Boolean) = Unit
        fun onStateChanged(state: Any?, isOn: Boolean) = Unit
        fun c(state: Any?, isOn: Boolean) = 7
    }

    @Test fun theModeForTeenagersIsNotOffered() {
        val scope = FakeScope(mapOf(AppQueries.TeenMode to TeenMode::class.java)).install(HideTeenDialog)
        fun runs(name: String, flag: Boolean): Boolean {
            var ran = false
            scope.call(TeenMode::class.java.declaredMethods.single { it.name == name }, null, flag, receiver = TeenMode()) { ran = true; 7.takeIf { name == "c" } }
            return ran
        }
        assertEquals(listOf(false, true, true, true), listOf(runs("a", true), runs("a", false), runs("onStateChanged", true), runs("c", true)))
        assertThrows(IllegalStateException::class.java) { FakeScope(mapOf(AppQueries.TeenMode to Reason::class.java)).install(HideTeenDialog) }
    }

    object Listening {
        @JvmStatic fun mayListen(video: Any?, from: String) = false
    }

    @Test fun everyVideoCanBeListenedTo() {
        val may = Listening::class.java.getDeclaredMethod("mayListen", Any::class.java, String::class.java)
        assertEquals(true, FakeScope(mapOf(PlayerQueries.MayListen to may)).install(ListenToAll).call(may, null, "x") { false })
    }
}
