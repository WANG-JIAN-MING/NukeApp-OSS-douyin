package io.github.nuke.oss.feature.common

import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.runtime.log.Log
import java.util.Collections
import java.util.WeakHashMap

/** Main thread. Changes how Douyin's views look, and puts it back at the latest when the feature is turned off. */
internal class Looks(scope: FeatureScope) {
    private class Look(val alpha: Float, val visibility: Int)

    private val before = WeakHashMap<View, Look>()

    init {
        scope.onCloseUi(::restore)
    }

    fun hide(views: List<ScreenNode>) = change(views) { it.visibility = View.GONE }

    /** [alpha] is a part of what a view had. */
    fun fade(views: List<ScreenNode>, alpha: Float) = change(views) { it.alpha = before.getValue(it).alpha * alpha }

    private fun change(nodes: List<ScreenNode>, how: (View) -> Unit) {
        for (node in nodes) {
            val view = node.view ?: continue
            before.getOrPut(view) { Look(view.alpha, view.visibility) }
            how(view)
        }
    }

    fun restore() {
        for ((view, look) in before) {
            view.alpha = look.alpha
            if (view.visibility == View.GONE) view.visibility = look.visibility
        }
        before.clear()
    }
}

/** Main thread. Views that a feature puts among Douyin's own; they go with it. */
internal class AddedViews(scope: FeatureScope) {
    private val all = Collections.newSetFromMap(WeakHashMap<View, Boolean>())

    init {
        scope.onCloseUi { for (view in all) (view.parent as? ViewGroup)?.removeView(view) }
    }

    /** At the end when [index] is negative. */
    fun add(view: View, to: ViewGroup, index: Int = -1) {
        to.addView(view, index)
        all += view
    }
}

/** Runs [action] on the main thread once the scope is closed; nothing else can by then. */
internal fun FeatureScope.onCloseUi(action: () -> Unit) = onClose {
    Handler(Looper.getMainLooper()).post {
        try {
            action()
        } catch (e: RuntimeException) {
            Log.w("cleanup_failed", e)
        }
    }
}

/** Runs [action] on the main thread until it says that it is done, at most [attempts] times. */
internal fun FeatureScope.retry(attempts: Int, delayMs: Long, action: () -> Boolean) {
    post { if (!action() && attempts > 1) post(delayMs) { retry(attempts - 1, delayMs, action) } }
}

/** Main thread. Everything in the window in front; null when there is none. */
internal fun FeatureScope.screen(): ScreenNode? = ui.activity?.window?.decorView?.let(ScreenNode::of)
