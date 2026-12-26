package io.github.nuke.oss.ui

import android.app.Activity
import android.content.Context
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/**
 * The module's row on Douyin's settings page, made from Douyin's own row view so that it looks like the others. The page
 * is a scroll view around a vertical list of such rows, some of them in groups; when it has another shape, there is no row.
 */
internal class SettingsRow(hostClassLoader: ClassLoader) {
    private val type: Class<*> = Class.forName(ITEM, false, hostClassLoader)
    private val constructor = type.getConstructor(Context::class.java)
    private val setText: Method = type.getMethod("setLeftText", CharSequence::class.java)

    /** Not in every Douyin; without it the icon goes into the row's own image view. */
    private val setIcon: Method? = type.methods.firstOrNull {
        it.name.startsWith("setLeftIcon") && it.parameterTypes.contentEquals(arrayOf(Drawable::class.java))
    }

    fun isShown(root: ViewGroup): Boolean = root.findViewWithTag<View>(TAG) != null

    /** The list of the page below [root]; null when it is not there yet or has another shape. */
    fun findList(root: ViewGroup): LinearLayout? {
        // A group of rows is such a list as well, but only the whole one lies directly in the scroll view.
        val scrolled = descendants(root).filterIsInstance<ViewGroup>().filter(::isScrollView).flatMap(::children)
        return lists(scrolled).richest(::allRows) ?: lists(descendants(root)).richest(::ownRows)
    }

    /** Puts the row into second place, in a group of its own. */
    fun insert(activity: Activity, list: LinearLayout, title: CharSequence, icon: Drawable?, onClick: () -> Unit) {
        val row = try {
            (constructor.newInstance(activity) as View).also { view ->
                setText.invoke(view, title)
                icon?.let { setIcon(view, it) }
            }
        } catch (e: InvocationTargetException) {
            throw e.targetException
        }
        row.setOnClickListener { onClick() }
        fun dp(value: Int) = (value * activity.resources.displayMetrics.density + 0.5f).toInt()
        val group = LinearLayout(activity)
        group.tag = TAG
        group.orientation = LinearLayout.VERTICAL
        group.outlineProvider = RoundCorners(dp(CORNER).toFloat())
        group.clipToOutline = true
        group.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val around = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        around.setMargins(dp(SIDE), dp(SIDE), dp(SIDE), dp(BELOW))
        list.addView(group, minOf(1, list.childCount), around)
    }

    private fun setIcon(row: View, icon: Drawable) {
        if (setIcon != null) {
            setIcon.invoke(row, icon)
            return
        }
        val image = descendants(row).filterIsInstance<ImageView>().firstOrNull() ?: return
        image.setImageDrawable(icon)
        image.visibility = View.VISIBLE
    }

    private fun lists(views: Sequence<View>): Sequence<LinearLayout> =
        views.filterIsInstance<LinearLayout>().filter { it.orientation == LinearLayout.VERTICAL }

    private fun Sequence<LinearLayout>.richest(rows: (ViewGroup) -> Int): LinearLayout? = maxByOrNull(rows)?.takeIf { rows(it) > 0 }

    private fun ownRows(group: ViewGroup): Int = children(group).count(type::isInstance)

    private fun allRows(group: ViewGroup): Int = descendants(group).count(type::isInstance)

    /** Douyin has its own scroll view and those of two support libraries. */
    private fun isScrollView(view: ViewGroup): Boolean =
        generateSequence<Class<*>>(view.javaClass) { it.superclass }.any { it.simpleName.endsWith("ScrollView") }

    private fun descendants(view: View): Sequence<View> =
        sequenceOf(view) + if (view is ViewGroup) children(view).flatMap(::descendants) else emptySequence()

    private fun children(group: ViewGroup): Sequence<View> = (0 until group.childCount).asSequence().map(group::getChildAt)

    private class RoundCorners(private val radius: Float) : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radius)
    }

    companion object {
        /** Douyin's old and new settings page. */
        private val PAGES = setOf(
            "com.ss.android.ugc.aweme.setting.ui.DouYinSettingNewVersionActivity",
            "com.ss.android.ugc.aweme.setting.ui.SettingNewVersionActivity",
        )

        fun isPage(activity: Activity): Boolean = activity.javaClass.name in PAGES

        const val ITEM = "com.bytedance.ies.dmt.ui.common.views.CommonItemView"
        private const val TAG = "nuke:settings_entry"
        private const val CORNER = 8
        private const val SIDE = 16
        private const val BELOW = 20
    }
}
