package io.github.nuke.oss.feature.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewGroup

/** The Activity that a view with this Context belongs to. */
internal fun Context.activity(): Activity? = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.firstNotNullOfOrNull { it as? Activity }

/** This view and all below it. */
internal fun View.tree(): Sequence<View> = sequence {
    yield(this@tree)
    if (this@tree is ViewGroup) for (i in 0 until childCount) yieldAll(getChildAt(i).tree())
}

internal fun Context.dp(value: Float): Float = value * resources.displayMetrics.density
