package io.github.nuke.oss.feature.common

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import java.util.TreeSet

internal val Context.isNight: Boolean get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/** A system dialog as light or dark as [activity]. */
internal fun dialogFor(activity: Activity): AlertDialog.Builder =
    AlertDialog.Builder(activity, if (activity.isNight) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)

/** Main thread. Shows [text] with one action beside "cancel"; false when there is nothing to show it on. */
internal fun FeatureScope.ask(title: Int, text: CharSequence, action: Int, onAction: () -> Unit): Boolean = ui.show {
    dialogFor(it).setTitle(Strings.get(title)).setMessage(text).setNegativeButton(android.R.string.cancel, null)
        // Through the scope, so that a failure does not reach Douyin.
        .setPositiveButton(Strings.get(action)) { _, _ -> post(action = onAction) }.create()
} != null

/** Main thread. Shows [items] to choose one of; false when there is nothing to show them on. */
internal fun FeatureScope.choose(title: Int, items: List<CharSequence>, onChoice: (Int) -> Unit): Boolean = ui.show {
    dialogFor(it).setTitle(Strings.get(title)).setItems(items.toTypedArray()) { _, at -> post { onChoice(at) } }
        .setNegativeButton(android.R.string.cancel, null).create()
} != null

/** The same for up to [limit] of them. [onChoice] gets their places in the order of [items], and is not called for none. */
internal fun FeatureScope.chooseMany(title: Int, items: List<CharSequence>, action: Int, limit: Int, onChoice: (List<Int>) -> Unit): Boolean = ui.show {
    val chosen = TreeSet<Int>()
    dialogFor(it).setTitle(Strings.get(title)).setNegativeButton(android.R.string.cancel, null)
        .setMultiChoiceItems(items.toTypedArray(), null) { dialog, at, isChosen ->
            if (!isChosen) chosen -= at
            else if (chosen.size < limit) chosen += at
            else {
                (dialog as AlertDialog).listView.setItemChecked(at, false)
                ui.toast(R.string.notice_choose_limit, limit)
            }
        }
        .setPositiveButton(Strings.get(action)) { _, _ -> if (chosen.isNotEmpty()) post { onChoice(chosen.toList()) } }.create()
} != null
