package io.github.nuke.oss.ui

import android.app.Activity
import android.app.Dialog
import android.os.Bundle
import android.view.ViewGroup

/** Shows the settings page over a host Activity (docs/10 section 2). Main thread only. */
internal class SettingsDialog(
    private val activity: Activity,
    private val environment: UiEnvironment,
    private val pictures: PicturePicker,
    private val onClosed: () -> Unit,
) : Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar), AutoCloseable {
    private var page: SettingsPage? = null
    private var released = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val assets = checkNotNull(environment.resources()) { "Module resources are unavailable" }.assets
        val created = SettingsPage(activity, environment.backend, assets, environment.night, environment.debuggable, "host", window!!, pictures, environment.restart, ::dismiss)
        page = created
        setContentView(created.view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** Shows the dialog, or releases everything and rethrows. */
    override fun show() {
        try {
            super.show()
        } catch (t: Throwable) {
            release()
            throw t
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        page?.back() ?: dismiss()
    }

    override fun dismiss() {
        if (released) return
        try {
            super.dismiss()
        } finally {
            release()
            onClosed()
        }
    }

    override fun close() = dismiss()

    private fun release() {
        released = true
        page?.close()
    }
}
