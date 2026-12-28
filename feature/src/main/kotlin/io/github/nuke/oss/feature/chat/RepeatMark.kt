package io.github.nuke.oss.feature.chat

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.TextView
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings

/**
 * The "+1" beside a bubble, on the side with room: left of the user's own messages, right of the others. It is moved there
 * without a part in the row's layout, so that nothing of Douyin's moves.
 */
@SuppressLint("ViewConstructor", "SetTextI18n") // Only made here; the text is a sign.
internal class RepeatMark(private val bubble: Bubble) : TextView(bubble.column.context) {
    var isOwn = false
        set(value) {
            if (field != value) post(::place)
            field = value
        }
    var onTap: () -> Unit = {}
    private var tappedAt = 0L

    init {
        tag = TAG
        text = "+1"
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        includeFontPadding = false
        // Half transparent greys go with a light and a dark chat.
        setTextColor(grey(0xCC))
        minHeight = dp(26)
        minWidth = dp(40)
        setPadding(dp(12), dp(3), dp(12), dp(3))
        contentDescription = Strings.get(R.string.notice_repeat_mark)
        background = RippleDrawable(ColorStateList.valueOf(grey(0x33)), shape(grey(0x24)).apply { setStroke(dp(1), grey(0x4D)) }, shape(Color.WHITE))
        setOnClickListener { tap() }
        // A row that shows another message gets another size, and this has none before it was laid out.
        for (view in listOf(bubble.column, this)) view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
    }

    private fun tap() {
        // One press must not send two copies.
        val now = SystemClock.uptimeMillis()
        if (now - tappedAt < 800) return
        tappedAt = now
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        animate().scaleX(1.18f).scaleY(1.18f).setDuration(90).withEndAction { animate().scaleX(1f).scaleY(1f).setDuration(90).start() }.start()
        onTap()
    }

    private fun place() {
        val row = parent as? View ?: return
        if (width == 0) return
        val column = bubble.column
        val x = if (isOwn) column.left - width - dp(6) else column.right + dp(6)
        // Inside the row, or it could not be touched.
        translationX = (x.coerceIn(0, maxOf(0, row.width - width)) - left).toFloat()
        translationY = (column.top + maxOf(0, bubble.view.bottom - height) - top).toFloat()
    }

    private fun shape(color: Int) = GradientDrawable().apply {
        cornerRadius = context.dp(26f)
        setColor(color)
    }

    private fun grey(alpha: Int) = Color.argb(alpha, 0x80, 0x80, 0x80)

    private fun dp(value: Int): Int = context.dp(value.toFloat()).toInt()

    companion object {
        const val TAG = "nuke:repeat"
    }
}
