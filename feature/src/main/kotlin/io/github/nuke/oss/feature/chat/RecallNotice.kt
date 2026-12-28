package io.github.nuke.oss.feature.chat

import android.view.Gravity
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import java.lang.ref.WeakReference

/**
 * Main thread. The line below a message that somebody tried to take back. It is in the row's overlay, where Douyin does not
 * find it among the children. The room for it comes from the padding, or from [extend] in rows that ignore theirs.
 */
internal class RecallNotice private constructor(row: ViewGroup, private val isDrawn: Boolean) {
    private val held = WeakReference(row)
    private val padding = row.paddingBottom
    private val onLayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
    private val label = TextView(row.context).apply {
        text = Strings.get(R.string.notice_recall_kept)
        textSize = 11f
        gravity = Gravity.CENTER
        isSingleLine = true
        setTextColor(0xFF888888.toInt())
        context.dp(3f).toInt().let { setPadding(it, it, it, it) }
        measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
    }
    private val height = label.measuredHeight

    init {
        row.overlay.add(label)
        if (!isDrawn) row.setPadding(row.paddingLeft, row.paddingTop, row.paddingRight, padding + height)
        row.addOnLayoutChangeListener(onLayout)
        row.requestLayout()
        place()
    }

    private fun place() {
        val row = held.get() ?: return
        val (left, right) = row.paddingLeft to maxOf(row.paddingLeft, row.width - row.paddingRight)
        val top = maxOf(0, row.height - padding - height)
        label.measure(MeasureSpec.makeMeasureSpec(right - left, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        label.layout(left, top, right, top + height)
    }

    /** After the row has measured itself. */
    fun extend() {
        val row = held.get()?.takeIf { isDrawn } ?: return
        val taller = minOf(row.measuredHeight + height, View.MEASURED_SIZE_MASK) or (row.measuredHeightAndState and View.MEASURED_STATE_MASK)
        Members.call(row, "setMeasuredDimension", row.measuredWidthAndState, taller)
    }

    fun remove() {
        val row = held.get() ?: return
        row.removeOnLayoutChangeListener(onLayout)
        row.overlay.remove(label)
        if (!isDrawn && row.paddingBottom == padding + height) row.setPadding(row.paddingLeft, row.paddingTop, row.paddingRight, padding)
        row.requestLayout()
        row.invalidate()
    }

    companion object {
        /** Null for a row of another kind, where the line would lie over something. */
        fun show(row: ViewGroup, isDrawn: Boolean): RecallNotice? = if (isDrawn || row is FrameLayout) RecallNotice(row, isDrawn) else null
    }
}
