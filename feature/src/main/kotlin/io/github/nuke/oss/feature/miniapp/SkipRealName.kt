package io.github.nuke.oss.feature.miniapp

import android.app.Activity
import android.app.Dialog
import android.os.Bundle
import android.view.View
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.MiniAppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.ProcessKind
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome
import java.util.Collections
import java.util.WeakHashMap

/** Presses "close" on the question for the user's identity, where Douyin lets the user close it. The mini app hears that the user refused. */
@Feature(id = "other.skip_real_name", category = Category.OTHER, process = [ProcessKind.MAIN, ProcessKind.MINI_APP], hotToggle = true)
@Requires(queries = [MiniAppQueries.RealNameDialog::class, MiniAppQueries.RealNameShown::class, MiniAppQueries.RealNameState::class])
object SkipRealName : FeatureEntry {

    override fun FeatureScope.install() {
        val type = queries.clazz(MiniAppQueries.RealNameDialog)
        val state = queries.field(MiniAppQueries.RealNameState)
        fun closeButton(dialog: Any): View? {
            val arguments = Members.callOrNull(dialog, "getArguments") as? Bundle ?: return null
            val isWanted = mayClose(arguments.getString("KEY_FROM"), state.getInt(dialog), arguments.getByte("key_close_setting", 0).toInt())
            return if (isWanted) buttonOf(dialog) else null
        }
        // Once for each dialog: one that stays has its reason.
        val seen = Collections.newSetFromMap(WeakHashMap<Any, Boolean>())
        after(MiniAppQueries.RealNameShown) {
            val dialog = receiver ?: return@after
            // The method may be inherited, and other dialogs keep their state elsewhere.
            if (dialog.javaClass != type || outcome !is Outcome.Returned || closeButton(dialog) == null || !seen.add(dialog)) return@after
            post { closeButton(dialog)?.performClick() }
        }
    }

    /** Asked for by a call of the mini app, waiting for the user, and allowed to be closed. A check that the law wants has no such permission. */
    internal fun mayClose(from: String?, state: Int, closeSetting: Int): Boolean = from == "api" && state == 1 && closeSetting and 4 != 0

    /** Null unless the user could press it now. */
    private fun buttonOf(dialog: Any): View? {
        val activity = Members.callOrNull(dialog, "getActivity") as? Activity
        if (activity == null || activity.isFinishing || activity.isDestroyed || (Members.callOrNull(dialog, "getDialog") as? Dialog)?.isShowing != true) return null
        val root = Members.callOrNull(dialog, "getView") as? View ?: return null
        // The name of the button in Douyin's resources.
        val id = root.resources.getIdentifier("ij6", "id", root.context.packageName)
        return (if (id == 0) null else root.findViewById<View>(id))?.takeIf { it.isShown && it.isAttachedToWindow && it.isEnabled && it.hasOnClickListeners() }
    }
}
