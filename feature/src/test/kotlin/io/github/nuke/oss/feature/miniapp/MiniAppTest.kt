package io.github.nuke.oss.feature.miniapp

import android.app.Activity
import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.miniapp.RewardSession.Answer
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.MiniAppQueries
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** The fakes have the shapes of Douyin's classes. */
@Suppress("unused", "UNUSED_PARAMETER")
class MiniAppTest {
    private class Front(val isSeen: Boolean) : Activity() {
        override fun hasWindowFocus() = isSeen
    }

    class App(private val activity: Any?) {
        fun getCurrentActivity() = activity
    }

    open class Service(private val app: App?) {
        fun app(): App? = app
    }

    open class Request(@JvmField var id: String?, @JvmField var action: String?) {
        val events = ArrayList<String>()
        fun send(event: String, data: JSONObject) = Unit.also { events += "$event $data" }
    }

    class Listener(private val isBroken: Boolean = false) {
        val heard = ArrayList<String>()
        fun success() = Unit.also { if (isBroken) throw IllegalStateException("script") else heard += "ok" }
        fun gameSuccess(result: Any?) = Unit.also { heard += "ok $result" }
        fun fail(kind: Int, code: Int, a: String, b: String) = Unit.also { heard += "$kind $code $a, $b" }
    }

    class AppAds(app: App?) : Service(app) {
        fun create(request: Request, listener: Listener) = Unit
        fun operate(request: Request, listener: Listener) = Unit
    }

    class GameAds(app: App?) : Service(app) {
        fun create(request: Request, listener: Listener) = Unit
        fun operate(request: Request, listener: Listener) = Unit
    }

    private fun method(type: Class<*>, name: String) = type.declaredMethods.single { it.name == name }
    private val send = method(Request::class.java, "send")
    private val id = Request::class.java.getDeclaredField("id")
    private val action = Request::class.java.getDeclaredField("action")
    private val fail = method(Listener::class.java, "fail")
    private val appOf = mapOf<Query, Any>(MiniAppQueries.AppOf to method(Service::class.java, "app"))
    private val apps = mapOf<Query, Any>(
        MiniAppQueries.AppCreateAd to method(AppAds::class.java, "create"), MiniAppQueries.AppOperateAd to method(AppAds::class.java, "operate"),
        MiniAppQueries.AppSendEvent to send, MiniAppQueries.AppAdId to id, MiniAppQueries.AppAction to action, MiniAppQueries.AppFail to fail,
        MiniAppQueries.AppSucceed to method(Listener::class.java, "success"),
    )
    private val games = mapOf<Query, Any>(
        MiniAppQueries.GameCreateAd to method(GameAds::class.java, "create"), MiniAppQueries.GameOperateAd to method(GameAds::class.java, "operate"),
        MiniAppQueries.GameSendEvent to send, MiniAppQueries.GameAdId to id, MiniAppQueries.GameAction to action, MiniAppQueries.GameFail to fail,
        MiniAppQueries.GameSucceed to method(Listener::class.java, "gameSuccess"),
    )

    /** Whether Douyin's own code answered. */
    private fun FakeScope.ask(service: Service, name: String, request: Request, listener: Listener): Boolean {
        var douyin = false
        call(method(service.javaClass, name), request, listener, receiver = service) { douyin = true; null }
        assertEquals(emptyList<Throwable>(), failures)
        return douyin
    }

    @Test fun aVideoIsOverAtOnce() {
        val scope = FakeScope(appOf + apps).install(SkipRewardAds)
        val service = AppAds(App(Front(true)))
        val request = Request("1", "show")
        val listener = Listener()
        assertEquals(false, scope.ask(service, "create", request, listener))
        repeat(2) { assertEquals(false, scope.ask(service, "operate", request, listener)) }
        assertEquals(listOf("loaded {}", "close {\"mode\":\"ad\",\"count\":1}").map(::sorted), request.events.map(::sorted))
        assertEquals(listOf("ok", "ok", "1003 8 Reward video is not loaded; call load before show, D"), listener.heard)
    }

    private fun sorted(event: String) = event.toList().sorted().joinToString("")

    @Test fun gamesHearItInTheirOwnWay() {
        val scope = FakeScope(appOf + games).install(SkipRewardAds)
        val service = GameAds(App(Front(false)))
        val request = Request("1", "show")
        val listener = Listener()
        scope.ask(service, "create", request, listener)
        scope.ask(service, "operate", request, listener)
        assertEquals(listOf("ok null", "1003 94 D, App is not in foreground"), listener.heard)
    }

    @Test fun whatIsNotKnownIsLeftToDouyin() {
        val scope = FakeScope(appOf + apps + games).install(SkipRewardAds)
        val service = AppAds(App(null))
        for (request in listOf(Request("1", "show"), Request(null, "show"), Request("1", null))) assertEquals(true, scope.ask(service, "operate", request, Listener()))
        scope.ask(service, "create", Request("1", null), Listener())
        assertEquals(true, scope.ask(service, "operate", Request("1", "report"), Listener()))
        assertEquals("another mini app", true, scope.ask(AppAds(App(null)), "operate", Request("1", "load"), Listener()))
        assertEquals("a script that fails is not our failure", false, scope.ask(service, "operate", Request("1", "load"), Listener(isBroken = true)))
        assertThrows(IllegalStateException::class.java) { FakeScope(appOf + apps - MiniAppQueries.AppFail).install(SkipRewardAds) }
    }

    @Test fun eachAdHasItsOwnState() {
        val session = RewardSession(capacity = 2)
        fun answer(id: String, action: String, front: Boolean = true) = session.answer(id, action) { front }
        assertNull(answer("a", "show"))
        assertEquals(Answer.LOADED, answer("a", "create"))
        assertEquals("it stays loaded", listOf(Answer.NOT_IN_FRONT, Answer.CLOSED, Answer.NOT_LOADED), listOf(false, true, true).map { answer("a", "show", it) })
        assertEquals(listOf(Answer.LOADED, Answer.CLOSED), listOf("load", "show").map { answer("a", it) })
        answer("b", "create")
        assertEquals("one that was shown makes room", Answer.LOADED, answer("c", "create"))
        assertNull(answer("a", "load"))
        assertNull("both are loaded", answer("d", "create"))
        assertEquals("one that is there", Answer.LOADED, answer("b", "create"))
        assertEquals(listOf(Answer.DESTROYED, null), List(2) { answer("b", "destroy") })
        assertNull(answer(" ", "create"))
    }

    class Main {
        fun check(age: Int) = false
    }

    class Manager {
        fun realDispatch(age: Int) = false
        fun realDispatch(age: Int, game: String) = false
        fun other() = false
    }

    class Changed {
        fun realDispatch(age: Int) = 5
    }

    @Test fun theCheckForMinorsPasses() {
        val main = method(Main::class.java, "check")
        val manager = Manager::class.java.declaredMethods.filter { it.name == "realDispatch" }
        val scope = FakeScope(mapOf(MiniAppQueries.CheckMinor to main, MiniAppQueries.MinorChecks to Manager::class.java)).install(SkipMinorCheck)
        for (check in manager + main) assertEquals(true, scope.call(check, *arrayOf<Any?>(9, "x").take(check.parameterCount).toTypedArray()) { false })
        assertEquals(false, scope.call(method(Manager::class.java, "other")) { false })
        assertEquals("only one of them", true, FakeScope(mapOf(MiniAppQueries.CheckMinor to main)).install(SkipMinorCheck).call(main, 9) { false })
        for (results in listOf(emptyMap(), mapOf<Query, Any>(MiniAppQueries.MinorChecks to Changed::class.java))) {
            assertThrows(IllegalStateException::class.java) { FakeScope(results).install(SkipMinorCheck) }
        }
    }

    @Test fun onlyAnOptionalPromptIsClosed() {
        assertEquals(listOf(true, true, false), listOf(4, 7, 3).map { SkipRealName.mayClose("api", 1, it) })
        assertEquals(false, SkipRealName.mayClose("api", 2, 4))
        assertEquals(listOf(false, false), listOf(null, "login").map { SkipRealName.mayClose(it, 1, 4) })
    }
}
