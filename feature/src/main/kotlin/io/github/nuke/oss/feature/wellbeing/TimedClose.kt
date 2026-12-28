package io.github.nuke.oss.feature.wellbeing

import android.app.Activity
import android.app.AlertDialog
import android.os.Process
import android.view.MotionEvent
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.Pending
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.enumOption
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.common.dialogFor
import io.github.nuke.oss.feature.common.retry
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.log.Log
import java.lang.reflect.InvocationTargetException

/** Closes Douyin after some time, in one of two ways. */
@Feature(id = "wellbeing.timed_close", category = Category.WELLBEING)
@Optional(queries = [AppQueries.StartCloseTimer::class])
object TimedClose : FeatureEntry {

    /** MODULE counts from the last touch. HOST starts the timer that Douyin has itself. */
    enum class Scheme { MODULE, HOST }

    val scheme = enumOption(Scheme.MODULE)
    val minutes = intOption(default = 30, range = 1..1440)

    private const val WARNING_S = 10
    private const val RETRY_MS = 1000L

    override fun FeatureScope.install() = if (config[scheme] == Scheme.MODULE) watchTouches() else startOwnTimer()

    private fun FeatureScope.watchTouches() {
        // Main thread.
        var wait: Pending? = null
        var dialog: AlertDialog? = null
        fun restart() {
            wait?.cancel()
            dialog?.setOnCancelListener(null)
            dialog?.dismiss()
            dialog = null
            wait = post(config[minutes] * 60_000L) {
                fun count(left: Int) {
                    if (left == 0) return close()
                    dialog?.setMessage(Strings.get(R.string.notice_timed_close, left))
                    wait = post(1000) { count(left - 1) }
                }
                dialog = ui.show {
                    dialogFor(it).setTitle(Strings.get(R.string.feature_wellbeing_timed_close_title)).setMessage("")
                        .setNegativeButton(android.R.string.cancel) { _, _ -> post { restart() } }.setOnCancelListener { post { restart() } }.create()
                }
                count(WARNING_S)
            }
        }
        before(Activity::class.java.getDeclaredMethod("dispatchTouchEvent", MotionEvent::class.java)) {
            when ((args[0] as? MotionEvent)?.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP -> restart()
            }
        }
        ui.onActivity { _, front -> if (front) restart() else wait?.cancel() }
    }

    private fun FeatureScope.close() {
        // Otherwise Android starts the Activity below again.
        ui.activity?.finishAffinity()
        post(300) { Process.killProcess(Process.myPid()) }
    }

    private fun FeatureScope.startOwnTimer() {
        val start = queries.method(AppQueries.StartCloseTimer).apply { isAccessible = true }
        val kind = checkNotNull(start.parameterTypes[1].enumConstants?.singleOrNull { (it as? Enum<*>)?.name == "STABLE_TIME" }) { "$start knows no fixed time" }
        after(*start.declaringClass.declaredConstructors.filter { !it.isSynthetic }.toTypedArray()) {
            val timer = receiver ?: return@after
            // What it needs may not be there yet.
            retry(attempts = 10, delayMs = RETRY_MS) {
                try {
                    start.invoke(timer, config[minutes] * 60L, kind, "long_press")
                    true
                } catch (e: InvocationTargetException) {
                    Log.w("timer_failed", e.targetException)
                    false
                }
            }
        }
    }
}
