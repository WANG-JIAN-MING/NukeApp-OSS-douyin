package io.github.nuke.oss.feature.miniapp

import android.app.Activity
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.miniapp.RewardSession.Answer
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.FieldQuery
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.defs.MiniAppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.ProcessKind
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.log.Log
import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.WeakHashMap
import org.json.JSONObject

/**
 * Videos that give a reward are over as soon as they start: the script of the mini app hears that its ad was loaded, shown
 * and closed. What it gives for that is its own affair; nothing is told to a server.
 */
@Feature(id = "ads.skip_mini_app_videos", category = Category.ADS, process = [ProcessKind.MAIN, ProcessKind.MINI_APP], hotToggle = true)
@Requires(queries = [MiniAppQueries.AppOf::class])
@Optional(
    queries = [
        MiniAppQueries.AppCreateAd::class, MiniAppQueries.AppOperateAd::class, MiniAppQueries.AppSendEvent::class, MiniAppQueries.AppAdId::class,
        MiniAppQueries.AppAction::class, MiniAppQueries.AppSucceed::class, MiniAppQueries.AppFail::class,
        MiniAppQueries.GameCreateAd::class, MiniAppQueries.GameOperateAd::class, MiniAppQueries.GameSendEvent::class, MiniAppQueries.GameAdId::class,
        MiniAppQueries.GameAction::class, MiniAppQueries.GameSucceed::class, MiniAppQueries.GameFail::class,
    ],
)
object SkipRewardAds : FeatureEntry {

    private class Names(
        val create: MethodQuery, val operate: MethodQuery, val sendEvent: MethodQuery, val adId: FieldQuery, val action: FieldQuery,
        val succeed: MethodQuery, val fail: MethodQuery,
    )

    private val APPS = Names(
        MiniAppQueries.AppCreateAd, MiniAppQueries.AppOperateAd, MiniAppQueries.AppSendEvent, MiniAppQueries.AppAdId,
        MiniAppQueries.AppAction, MiniAppQueries.AppSucceed, MiniAppQueries.AppFail,
    )
    private val GAMES = Names(
        MiniAppQueries.GameCreateAd, MiniAppQueries.GameOperateAd, MiniAppQueries.GameSendEvent, MiniAppQueries.GameAdId,
        MiniAppQueries.GameAction, MiniAppQueries.GameSucceed, MiniAppQueries.GameFail,
    )

    override fun FeatureScope.install() {
        val appOf = queries.method(MiniAppQueries.AppOf).apply { isAccessible = true }
        val found = listOf(APPS, GAMES).filter { names -> names.run { listOf(create, operate, sendEvent, adId, action, succeed, fail) }.all(::isAvailable) }
        check(found.isNotEmpty()) { "Neither mini apps nor games were found" }
        val sessions = WeakHashMap<Any, RewardSession>()
        for (names in found) {
            val answers = Answers(queries.method(names.sendEvent), queries.method(names.succeed), queries.method(names.fail))
            val adId = queries.field(names.adId)
            val action = queries.field(names.action)
            answerCalls(names.create, sessions, appOf, answers, adId) { "create" }
            answerCalls(names.operate, sessions, appOf, answers, adId) { action.get(it) as? String }
        }
    }

    private fun FeatureScope.answerCalls(
        query: MethodQuery, sessions: MutableMap<Any, RewardSession>, appOf: Method, answers: Answers, adId: Field, actionOf: (Any) -> String?,
    ) = before(query) {
        val service = receiver ?: return@before
        val request = args[0] ?: return@before
        val listener = args[1] ?: return@before
        val id = adId.get(request) as? String ?: return@before
        val action = actionOf(request) ?: return@before
        val session = synchronized(sessions) { sessions.getOrPut(service) { RewardSession() } }
        val answer = session.answer(id, action) {
            val activity = appOf.invoke(service)?.let { Members.callOrNull(it, "getCurrentActivity") } as? Activity
            activity != null && !activity.isFinishing && !activity.isDestroyed && activity.hasWindowFocus()
        } ?: return@before
        returnEarly(null)
        try {
            answers.give(answer, request, listener)
        } catch (e: InvocationTargetException) {
            // The mini app fails in what it does with the answer.
            Log.w("reward_answer_failed", e.targetException)
        }
    }

    /** How a script hears of its ad: [succeed] or [fail] of the listener end the call, [sendEvent] of the request tells what happened. */
    private class Answers(private val sendEvent: Method, private val succeed: Method, private val fail: Method) {
        init {
            for (method in listOf(sendEvent, succeed, fail)) method.isAccessible = true
        }

        fun give(answer: Answer, request: Any, listener: Any) {
            when (answer) {
                Answer.NOT_IN_FRONT -> return refuse(listener, 94, "App is not in foreground")
                Answer.NOT_LOADED -> return refuse(listener, 8, "Reward video is not loaded; call load before show")
                else -> succeed.invoke(listener, *arrayOfNulls(succeed.parameterCount))
            }
            // What Douyin sends when the user has seen an ad to its end.
            if (answer == Answer.CLOSED) sendEvent.invoke(request, "close", JSONObject().put("mode", "ad").put("count", 1))
            if (answer == Answer.LOADED) sendEvent.invoke(request, "loaded", JSONObject())
        }

        private fun refuse(listener: Any, code: Int, reason: String) {
            // Apps get the reason before the kind of error, games after it.
            val isGame = succeed.parameterCount == 1
            fail.invoke(listener, 1003, code, if (isGame) "D" else reason, if (isGame) reason else "D")
        }
    }
}
