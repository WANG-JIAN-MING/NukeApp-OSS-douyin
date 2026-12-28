package io.github.nuke.oss.feature.common

import android.app.Activity
import android.app.AlertDialog
import android.content.res.Configuration
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.i18n.Strings

/** A system dialog as light or dark as [activity]. */
internal fun dialogFor(activity: Activity): AlertDialog.Builder {
    val night = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    return AlertDialog.Builder(activity, if (night) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
}

/** Main thread. Shows [text] with one action beside "cancel". */
internal fun FeatureScope.ask(title: Int, text: CharSequence, action: Int, onAction: () -> Unit) {
    ui.show {
        dialogFor(it).setTitle(Strings.get(title)).setMessage(text).setNegativeButton(android.R.string.cancel, null)
            // Through the scope, so that a failure does not reach Douyin.
            .setPositiveButton(Strings.get(action)) { _, _ -> post(action = onAction) }.create()
    }
}

/** Main thread. Shows [items] to choose one of; false when there is nothing to show them on. */
internal fun FeatureScope.choose(title: Int, items: List<CharSequence>, onChoice: (Int) -> Unit): Boolean = ui.show {
    dialogFor(it).setTitle(Strings.get(title)).setItems(items.toTypedArray()) { _, at -> post { onChoice(at) } }
        .setNegativeButton(android.R.string.cancel, null).create()
} != null
