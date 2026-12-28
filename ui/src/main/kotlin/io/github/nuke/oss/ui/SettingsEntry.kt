package io.github.nuke.oss.ui

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.PersistableBundle
import android.view.ViewGroup
import android.widget.Toast
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.host.ui.FilePicker
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.hook.arg
import io.github.nuke.oss.ui.R as UiR
import java.io.File
import java.lang.reflect.Method

/** Opens the settings page inside the host (docs/10 section 2). Uses framework classes only, so no query can break it. */
@Feature(id = "system.settings_entry", category = Category.SYSTEM)
class SettingsEntry : FeatureEntry {
    override fun FeatureScope.install() {
        val pictures = PicturePicker(FilePicker(hooks, File(folder, "picked"), ::background))
        val launcher = SettingsLauncher(::failed) { activity, onClosed ->
            SettingsDialog(activity, checkNotNull(UiEnvironment.current) { "UiEnvironment is not set" }, pictures, onClosed).also { it.show() }
        }
        UiEnvironment.current?.open = launcher::openOn
        val row = RowOnPage(launcher::openOn)
        val activity = Activity::class.java
        after(
            instrumentation("callActivityOnCreate", activity, Bundle::class.java),
            instrumentation("callActivityOnCreate", activity, Bundle::class.java, PersistableBundle::class.java),
        ) {
            // A restored Activity gets its old Intent again, extra included.
            if (args[1] == null) launcher.onIntent(arg<Activity>(0).intent)
            row.show(arg(0), last = false)
        }
        for (method in newIntentMethods()) after(method) { launcher.onIntent(args[1] as? Intent) }
        after(instrumentation("callActivityOnResume", activity)) {
            // The page may fill itself only now.
            row.show(arg(0), last = true)
            launcher.onResumed(arg(0))
        }
        after(instrumentation("callActivityOnDestroy", activity)) { launcher.onDestroyed(arg(0)) }
    }

    /** The row in Douyin's settings. It is a convenience: when the page has another shape, only the fallback entry remains. */
    private class RowOnPage(private val open: (Activity) -> Unit) {
        private var row: SettingsRow? = null
        private var failed = false

        /** Adds the row unless it is there. A page without a list is a failure only when this is the [last] chance. */
        fun show(activity: Activity, last: Boolean) {
            if (failed || !SettingsRow.isPage(activity)) return
            try {
                val row = row ?: SettingsRow(activity.javaClass.classLoader!!).also { row = it }
                val root = activity.findViewById<ViewGroup>(android.R.id.content)
                if (row.isShown(root)) return
                val list = row.findList(root)
                if (list == null) {
                    if (last) throw NoSuchElementException("No list of settings in ${activity.javaClass.name}")
                    return
                }
                val icon = UiEnvironment.current?.resources()?.getDrawable(UiR.drawable.ic_settings_entry, null)
                row.insert(activity, list, Strings.get(R.string.app_name), icon) { click(activity) }
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                // Once: every visit of the page would fail the same way.
                failed = true
                UiEnvironment.current?.onFailure?.invoke(t)
            }
        }

        /** Outside of any Hook, so what is thrown here would crash the host. */
        private fun click(activity: Activity) {
            try {
                open(activity)
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                UiEnvironment.current?.onFailure?.invoke(t)
            }
        }
    }

    private fun failed(activity: Activity, error: Throwable) {
        UiEnvironment.current?.onFailure?.invoke(error)
        if (Strings.isReady) Toast.makeText(activity, Strings.get(R.string.settings_open_failed), Toast.LENGTH_LONG).show()
    }

    internal companion object {
        /** The plain overload and, from Android 15 on, the one with a ComponentCaller that new Intents go through. */
        fun newIntentMethods(): List<Method> = Instrumentation::class.java.declaredMethods.filter {
            val p = it.parameterTypes
            it.name == "callActivityOnNewIntent" && p.size >= 2 && p[0] == Activity::class.java && p[1] == Intent::class.java
        }
    }

    private fun instrumentation(name: String, vararg parameters: Class<*>) =
        Instrumentation::class.java.getDeclaredMethod(name, *parameters)
}
