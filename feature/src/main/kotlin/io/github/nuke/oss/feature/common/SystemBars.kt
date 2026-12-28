package io.github.nuke.oss.feature.common

import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager

/** Main thread. A hidden bar shows for a moment after a swipe from the edge. */
@Suppress("DEPRECATION") // Before Android 11 there is nothing else.
internal fun Window.showStatusBar(visible: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        val hidden = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        val layout = View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        val now = decorView.systemUiVisibility
        decorView.systemUiVisibility = if (visible) now and hidden.inv() else now or hidden or layout
        return
    }
    val controller = insetsController ?: return
    if (visible) {
        controller.show(WindowInsets.Type.statusBars())
    } else {
        controller.hide(WindowInsets.Type.statusBars())
        controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}

/** Main thread. The window reaches below the navigation bar, which has no colour then. */
@Suppress("DEPRECATION") // As above, and the colour still counts for apps that target less than Android 15.
internal fun Window.clearNavigationBar() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        setDecorFitsSystemWindows(false)
    } else {
        decorView.systemUiVisibility = decorView.systemUiVisibility or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }
    clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
    addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
    navigationBarColor = Color.TRANSPARENT
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) isNavigationBarContrastEnforced = false
}
