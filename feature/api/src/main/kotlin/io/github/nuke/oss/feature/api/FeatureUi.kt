package io.github.nuke.oss.feature.api

import android.app.Activity
import android.app.Dialog
import io.github.nuke.oss.i18n.Strings

/** Douyin's screen as a feature uses it (docs/07 section 4). Everything a feature opened or registered ends with its scope. */
interface FeatureUi {
    /** The Activity in front; null while there is none. */
    val activity: Activity?

    /** Any thread. */
    fun toast(text: String)

    /** The same with one of the module's strings. */
    fun toast(id: Int, vararg args: Any) = toast(Strings.get(id, *args))

    /** Main thread. Shows what [create] makes for the Activity in front; null when there is none. [onDismiss] takes the place of the dialog's own listener. */
    fun <D : Dialog> show(onDismiss: () -> Unit = {}, create: (Activity) -> D): D?

    /** [change] hears on the main thread of each Activity that comes to the front (true) or leaves it. */
    fun onActivity(change: (activity: Activity, front: Boolean) -> Unit)
}

/** Something that waits; cancelling it twice is no mistake. */
fun interface Pending {
    fun cancel()
}
