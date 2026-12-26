package io.github.nuke.oss.ui

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.PersistableBundle
import android.widget.Toast
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.hook.arg
import java.lang.reflect.Method

/** Opens the settings page inside the host (docs/10 section 2). Uses framework classes only, so no query can break it. */
@Feature(id = "system.settings_entry", category = Category.MISC)
class SettingsEntry : FeatureEntry {
    override fun FeatureScope.install() {
        val launcher = SettingsLauncher(::failed) { activity, onClosed ->
            SettingsDialog(activity, checkNotNull(UiEnvironment.current) { "UiEnvironment is not set" }, onClosed).also { it.show() }
        }
        val activity = Activity::class.java
        after(
            instrumentation("callActivityOnCreate", activity, Bundle::class.java),
            instrumentation("callActivityOnCreate", activity, Bundle::class.java, PersistableBundle::class.java),
        ) {
            // A restored Activity gets its old Intent again, extra included.
            if (args[1] == null) launcher.onIntent(arg<Activity>(0).intent)
        }
        for (method in newIntentMethods()) after(method) { launcher.onIntent(args[1] as? Intent) }
        after(instrumentation("callActivityOnResume", activity)) { launcher.onResumed(arg(0)) }
        after(instrumentation("callActivityOnDestroy", activity)) { launcher.onDestroyed(arg(0)) }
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
