package io.github.nuke.oss.assembly

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.res.Configuration
import android.os.Bundle
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings

/** Shows a [ScanNotice] as a system dialog inside the host. A failure here must not reach the host. */
internal class ScanDialog(
    private val restart: (Activity) -> Unit,
    /** The way to the settings page; null while there is none. */
    private val settings: () -> ((Activity) -> Unit)?,
    private val onFailure: (Throwable) -> Unit,
) : Application.ActivityLifecycleCallbacks {
    private val notice = ScanNotice<Activity>({ !it.isFinishing && !it.isDestroyed }, ::show)

    /** Main thread. */
    fun finished(content: ScanNotice.Content) = contained { notice.finished(content) }

    override fun onActivityResumed(activity: Activity) = contained { notice.resumed(activity) }
    override fun onActivityPaused(activity: Activity) = notice.paused(activity)
    override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit

    private fun show(activity: Activity, content: ScanNotice.Content) {
        val night = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val theme = if (night) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        val result = if (content.failed == 0) Strings.get(R.string.scan_all_found) else Strings.get(R.string.scan_some_missing, content.failed)
        val builder = AlertDialog.Builder(activity, theme).setTitle(Strings.get(R.string.scan_title))
        if (content.restart) {
            builder.setMessage(result + "\n\n" + Strings.get(R.string.scan_restart_needed))
                .setPositiveButton(Strings.get(R.string.scan_restart)) { _, _ -> contained { restart(activity) } }
                .setNegativeButton(Strings.get(R.string.scan_later), null)
        } else {
            builder.setMessage(result).setPositiveButton(Strings.get(R.string.scan_ok), null)
        }
        settings()?.let { open ->
            builder.setNeutralButton(Strings.get(R.string.scan_settings)) { _, _ -> contained { if (!activity.isFinishing) open(activity) } }
        }
        builder.show()
    }

    private fun contained(action: () -> Unit) {
        try {
            action()
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            onFailure(t)
        }
    }
}
