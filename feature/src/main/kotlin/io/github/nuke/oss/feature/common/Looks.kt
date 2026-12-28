package io.github.nuke.oss.feature.common

import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.runtime.log.Log
import java.util.Collections
import java.util.WeakHashMap

/**
 * Main thread. Changes how Douyin's views look, and puts it back at the latest when the feature is turned off. Several
 * features may change the same view: it is hidden while one of them wants that, and faded by all of them.
 */
internal class Looks(scope: FeatureScope) {
    private val changed = Collections.newSetFromMap(WeakHashMap<View, Boolean>())

    init {
        scope.onCloseUi(::restore)
    }

    fun hide(views: List<ScreenNode>) = views.forEach { node -> node.view?.let(::hide) }
    fun hide(view: View) = change(view) { it.hiding += this }

    /** [alpha] is a part of what a view had. */
    fun fade(views: List<ScreenNode>, alpha: Float) = views.forEach { node -> node.view?.let { view -> change(view) { it.fading[this] = alpha } } }

    fun restore() {
        for (view in changed) update(view) { it.forget(this) }
        changed.clear()
    }

    fun restore(view: View) {
        if (changed.remove(view)) update(view) { it.forget(this) }
    }

    private fun change(view: View, how: (Look) -> Unit) {
        changed += view
        update(view, how)
    }

    private fun update(view: View, how: (Look) -> Unit) {
        val look = ALL.getOrPut(view) { Look() }
        look.update(view, how)
        if (look.hiding.isEmpty() && look.fading.isEmpty()) ALL -= view
    }

    private class Look {
        val hiding = HashSet<Looks>()
        val fading = HashMap<Looks, Float>()

        // What Douyin itself wants.
        private var visibility = View.VISIBLE
        private var alpha = 1f
        private var faded = 1f

        fun forget(who: Looks) {
            hiding -= who
            fading -= who
        }

        /** Touches only what features change, or changed until now. */
        fun update(view: View, how: (Look) -> Unit) {
            val wasHidden = hiding.isNotEmpty()
            val wasFaded = fading.isNotEmpty()
            // Douyin may have set it itself in the meantime.
            if (!wasHidden || view.visibility != View.GONE) visibility = view.visibility
            if (!wasFaded || view.alpha != faded) alpha = view.alpha
            how(this)
            if (wasHidden || hiding.isNotEmpty()) view.visibility = if (hiding.isEmpty()) visibility else View.GONE
            if (wasFaded || fading.isNotEmpty()) {
                faded = fading.values.fold(alpha) { all, part -> all * part }
                view.alpha = faded
            }
        }
    }

    private companion object {
        val ALL = WeakHashMap<View, Look>()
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
